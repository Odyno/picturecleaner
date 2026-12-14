import json
import tempfile
import unittest
from pathlib import Path

import numpy as np

import export


class ExportValidationTest(unittest.TestCase):
    def test_prompts_require_nonempty_named_groups(self):
        groups = {name: ["prompt"] for name in export.GROUPS}
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "prompts.json"
            path.write_text(json.dumps(groups), encoding="utf-8")
            self.assertEqual(export.load_prompts(path), groups)
            groups["document"] = []
            path.write_text(json.dumps(groups), encoding="utf-8")
            with self.assertRaises(ValueError):
                export.load_prompts(path)

    def test_comparison_rejects_mismatched_prompts(self):
        text = {
            "model": export.MODEL,
            "revision": export.REVISION,
            "promptSha256": "expected",
            "embeddingDimensions": 512,
            "logitScale": 100.0,
            "groups": {name: [[1.0, 0.0]] for name in export.GROUPS},
        }
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            (path / "clip_text.json").write_text(json.dumps(text), encoding="utf-8")
            export.compare_text(text, path)
            changed = dict(text, promptSha256="different")
            with self.assertRaisesRegex(ValueError, "promptSha256"):
                export.compare_text(changed, path)

    def test_probabilities_are_normalized(self):
        text = {
            "logitScale": 100.0,
            "groups": {name: [[1.0, 0.0]] for name in export.GROUPS},
        }
        probabilities = export.probabilities(np.array([[1.0, 0.0]]), text)
        np.testing.assert_allclose(probabilities, [[1 / 3] * 3])
        with self.assertRaises(ValueError):
            export.probabilities(np.array([[0.0, 0.0]]), text)


if __name__ == "__main__":
    unittest.main()
