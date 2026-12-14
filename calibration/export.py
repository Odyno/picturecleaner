#!/usr/bin/env python3
"""Export and validate the paired PE-Core-T Android model assets."""

import argparse
import hashlib
import json
import math
import tempfile
from pathlib import Path

import numpy as np
import onnx
import onnxruntime as ort
import open_clip
import torch
from huggingface_hub import snapshot_download
from open_clip.tokenizer import HFTokenizer

MODEL = "timm/PE-Core-T-16-384"
REVISION = "7fe539ed578ac49a1c2b4f946e4b0747704c825a"
WEIGHTS_SHA256 = "477b7507c79e3484195f4e389af6d044b5d56f42ce503d6b0eb7e99439b545e5"
GROUPS = ("photo", "generated", "document")
PROMPTS = Path(__file__).with_name("prompts.json")


def load_prompts(path):
    groups = json.loads(path.read_text(encoding="utf-8"))
    if set(groups) != set(GROUPS):
        raise ValueError(f"Expected prompt groups {GROUPS}")
    for name in GROUPS:
        prompts = groups[name]
        if not isinstance(prompts, list) or not prompts or any(
            not isinstance(prompt, str) or not prompt.strip() for prompt in prompts
        ):
            raise ValueError(f"Invalid prompts in group {name}")
    return groups


def sha256_file(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def load_model():
    snapshot = Path(snapshot_download(
        MODEL, revision=REVISION, allow_patterns=[
            "open_clip_config.json", "open_clip_model.safetensors",
            "tokenizer.json", "tokenizer_config.json", "special_tokens_map.json",
            "vocab.json", "merges.txt",
        ],
    ))
    checkpoint = snapshot / "open_clip_model.safetensors"
    if sha256_file(checkpoint) != WEIGHTS_SHA256:
        raise ValueError("Unexpected checkpoint SHA-256")
    config = json.loads((snapshot / "open_clip_config.json").read_text(encoding="utf-8"))
    with tempfile.TemporaryDirectory() as directory:
        model_config = Path(directory) / "pecore-export.json"
        model_config.write_text(json.dumps(config["model_cfg"]), encoding="utf-8")
        open_clip.add_model_config(model_config)
        model = open_clip.create_model("pecore-export", pretrained=str(checkpoint), device="cpu")
    model.eval()
    context_length = config["model_cfg"]["text_cfg"]["context_length"]
    tokenizer = HFTokenizer(str(snapshot), context_length=context_length)
    return model, tokenizer, context_length


def export_text(model, tokenizer, context_length, groups):
    prompts = [prompt for name in GROUPS for prompt in groups[name]]
    for prompt in prompts:
        tokens = tokenizer.tokenizer(prompt, truncation=False)["input_ids"]
        if len(tokens) > context_length:
            raise ValueError(f"Prompt exceeds {context_length} tokens: {prompt}")
    with torch.inference_mode():
        embeddings = model.encode_text(tokenizer(prompts), normalize=True).cpu().numpy()
    if embeddings.shape != (len(prompts), 512) or not np.isfinite(embeddings).all():
        raise ValueError("Invalid text embeddings")
    np.testing.assert_allclose(np.linalg.norm(embeddings, axis=1), 1, atol=1e-5)
    logit_scale = model.logit_scale.exp().item()
    if not math.isfinite(logit_scale) or logit_scale <= 0:
        raise ValueError("Invalid model logit scale")
    result = {}
    offset = 0
    for name in GROUPS:
        count = len(groups[name])
        result[name] = embeddings[offset:offset + count].tolist()
        offset += count
    return {
        "model": MODEL,
        "revision": REVISION,
        "promptSha256": hashlib.sha256(
            json.dumps(prompts, ensure_ascii=False).encode("utf-8")
        ).hexdigest(),
        "logitScale": logit_scale,
        "embeddingDimensions": 512,
        "groups": result,
    }


def test_inputs():
    rng = np.random.default_rng(42)
    return [
        np.zeros((1, 3, 384, 384), dtype=np.float32),
        rng.uniform(-1, 1, (1, 3, 384, 384)).astype(np.float32),
    ]


def probabilities(embedding, text):
    vectors = np.asarray([vector for name in GROUPS for vector in text["groups"][name]])
    norm = np.linalg.norm(embedding, axis=1, keepdims=True)
    if not np.isfinite(embedding).all() or not np.isfinite(norm).all() or (norm == 0).any():
        raise ValueError("Invalid visual embedding norm")
    embedding = embedding / norm
    logits = text["logitScale"] * embedding @ vectors.T
    weights = np.exp(logits - logits.max(axis=1, keepdims=True))
    return weights / weights.sum(axis=1, keepdims=True)


def verify_visual(model, onnx_path, text, baseline=None):
    onnx.checker.check_model(str(onnx_path))
    session = ort.InferenceSession(str(onnx_path), providers=["CPUExecutionProvider"])
    previous = (
        ort.InferenceSession(str(baseline), providers=["CPUExecutionProvider"])
        if baseline else None
    )
    for image in test_inputs():
        with torch.inference_mode():
            expected = model.visual(torch.from_numpy(image)).cpu().numpy()
        actual = session.run(["embedding"], {"image": image})[0]
        if actual.shape != (1, 512) or not np.isfinite(actual).all():
            raise ValueError("Invalid visual embeddings")
        np.testing.assert_allclose(actual, expected, rtol=1e-3, atol=1e-4)
        np.testing.assert_allclose(
            probabilities(actual, text), probabilities(expected, text), rtol=1e-3, atol=1e-5
        )
        if previous:
            old = previous.run(None, {"image": image})[0]
            np.testing.assert_allclose(actual, old, rtol=1e-3, atol=1e-4)
            np.testing.assert_allclose(
                probabilities(actual, text), probabilities(old, text), rtol=1e-3, atol=1e-5
            )


def compare_text(text, directory):
    existing = json.loads((directory / "clip_text.json").read_text(encoding="utf-8"))
    for key in ("model", "revision", "promptSha256", "embeddingDimensions"):
        if text[key] != existing[key]:
            raise ValueError(f"Bundled text asset differs in {key}")
    np.testing.assert_allclose(text["logitScale"], existing["logitScale"], rtol=1e-5)
    for name in GROUPS:
        np.testing.assert_allclose(text["groups"][name], existing["groups"][name],
                                   rtol=1e-3, atol=1e-4)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="empty output directory")
    parser.add_argument("--compare-assets", type=Path,
                        help="also check numerical parity with existing assets")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    if any(args.output.iterdir()):
        raise ValueError("Output directory must be empty")
    groups = load_prompts(PROMPTS)
    torch.set_num_threads(4)
    model, tokenizer, context_length = load_model()
    text = export_text(model, tokenizer, context_length, groups)
    if args.compare_assets:
        compare_text(text, args.compare_assets)
    with tempfile.TemporaryDirectory(dir=args.output) as directory:
        temporary = Path(directory)
        visual = temporary / "clip_visual.onnx"
        with torch.inference_mode():
            torch.onnx.export(
                model.visual, torch.zeros((1, 3, 384, 384)), str(visual),
                input_names=["image"], output_names=["embedding"], opset_version=17,
            )
        verify_visual(model, visual, text,
                      args.compare_assets / "clip_visual.onnx" if args.compare_assets else None)
        (temporary / "clip_text.json").write_text(
            json.dumps(text, ensure_ascii=False), encoding="utf-8"
        )
        for name in ("clip_visual.onnx", "clip_text.json"):
            (temporary / name).rename(args.output / name)
    print(f"Export and numerical checks passed: {args.output}")


if __name__ == "__main__":
    main()
