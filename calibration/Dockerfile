FROM python:3.11.18-slim

RUN --mount=type=secret,id=ca \
    if [ -f /run/secrets/ca ]; then export PIP_CERT=/run/secrets/ca; fi; \
    pip install --no-cache-dir --index-url https://download.pytorch.org/whl/cpu \
    torch==2.5.1+cpu torchvision==0.20.1+cpu
RUN --mount=type=secret,id=ca \
    if [ -f /run/secrets/ca ]; then export PIP_CERT=/run/secrets/ca; fi; \
    pip install --no-cache-dir \
    huggingface-hub==0.36.2 numpy==1.26.4 onnx==1.17.0 \
    onnxruntime==1.20.1 open-clip-torch==2.32.0 pillow==11.1.0 \
    safetensors==0.8.0 timm==1.0.32 transformers==4.51.3

WORKDIR /work
ENTRYPOINT ["python", "calibration/export.py"]
