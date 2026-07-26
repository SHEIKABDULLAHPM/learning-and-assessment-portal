# Start with a stable CUDA + cuDNN runtime
FROM nvidia/cuda:12.1.1-cudnn8-devel-ubuntu22.04

ENV DEBIAN_FRONTEND=noninteractive \
    PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1 \
    DEEPFACE_HOME=/app/models

WORKDIR /app

# 1. Install System Dependencies & Python 3.11 in ONE layer
RUN apt-get update && apt-get install -y --no-install-recommends \
    software-properties-common curl libgl1 libglib2.0-0 \
    && add-apt-repository ppa:deadsnakes/ppa -y \
    && apt-get update && apt-get install -y --no-install-recommends \
    python3.11 python3.11-distutils \
    && curl -sS https://bootstrap.pypa.io/get-pip.py | python3.11 \
    && apt-get purge -y software-properties-common curl \
    && apt-get autoremove -y \
    && rm -rf /var/lib/apt/lists/*

# 2. CACHE LAYER: Install the massive ML frameworks FIRST
# If the build fails later, these 2GB+ downloads are SAVED.
RUN python3.11 -m pip install --no-cache-dir tensorflow==2.15.0 tf-keras==2.15.0

# Use 2.5.1 which is confirmed to exist for cu121
RUN python3.11 -m pip install --no-cache-dir \
    torch==2.5.1+cu121 torchvision==0.20.1+cu121 \
    --extra-index-url https://download.pytorch.org/whl/cu121

# 3. CACHE LAYER: Vision & AI Libraries
RUN python3.11 -m pip install --no-cache-dir \
    ultralytics==8.4.30 mediapipe==0.10.21 deepface==0.0.93

# 4. FINAL INSTALL: The rest of the requirements
COPY requirements.txt .
RUN python3.11 -m pip install --no-cache-dir -r requirements.txt

# 5. Application Setup
COPY . .

EXPOSE 5000
# Note: Changed from gevent to gthread for better GPU stability
# mkdir at runtime in case volume mount shadows image dirs
CMD ["bash", "-lc", "mkdir -p /app/face_embeddings /app/models && gunicorn -k eventlet -w ${GUNICORN_WORKERS:-1} --threads ${GUNICORN_THREADS:-6} --bind 0.0.0.0:5000 --timeout ${GUNICORN_TIMEOUT:-120} main:flask_app"]
