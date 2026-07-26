"""
AI Proctoring Engine - Configuration
"""
import os
from dotenv import load_dotenv

load_dotenv()

# Flask
SECRET_KEY = os.getenv("SECRET_KEY")
DEBUG = os.getenv("DEBUG", "false").lower() == "true"

# Backend communication
BACKEND_URL = os.getenv("BACKEND_URL", "http://backend:8081")
BACKEND_VIOLATION_ENDPOINT = os.getenv(
    "BACKEND_VIOLATION_ENDPOINT",
    f"{BACKEND_URL}/api/proctoring/violations/ingest",
)
AI_CALLBACK_SECRET = os.getenv("AI_CALLBACK_SECRET")
AI_SERVICE_API_KEY = os.getenv("AI_SERVICE_API_KEY")

# ── Validate required secrets ──────────────────────────────────────────────────
_REQUIRED_SECRETS = {
    "SECRET_KEY": SECRET_KEY,
    "AI_CALLBACK_SECRET": AI_CALLBACK_SECRET,
    "AI_SERVICE_API_KEY": AI_SERVICE_API_KEY,
}
for _name, _val in _REQUIRED_SECRETS.items():
    if not _val:
        raise RuntimeError(
            f"{_name} is not configured. "
            f"Set the {_name} environment variable before starting the engine."
        )

# CORS / Socket origin allow-list
CORS_ALLOWED_ORIGINS = [
    origin.strip()
    for origin in os.getenv("CORS_ALLOWED_ORIGINS", "http://localhost:3000,http://127.0.0.1:3000,http://localhost:8081,http://backend:8081").split(",")
    if origin.strip()
]
SOCKET_ALLOWED_ORIGINS = [
    origin.strip()
    for origin in os.getenv("SOCKET_ALLOWED_ORIGINS", ",".join(CORS_ALLOWED_ORIGINS)).split(",")
    if origin.strip()
]

# Detection thresholds
YOLO_CONFIDENCE = float(os.getenv("YOLO_CONFIDENCE", "0.35"))
YOLO_MODEL = os.getenv("YOLO_MODEL", "yolov8n.pt")
YOLO_DEVICE = os.getenv("YOLO_DEVICE", "auto")
YOLO_IMGSZ = int(os.getenv("YOLO_IMGSZ", "640"))
YOLO_USE_FP16 = os.getenv("YOLO_USE_FP16", "true").lower() == "true"
FACE_MATCH_THRESHOLD = float(os.getenv("FACE_MATCH_THRESHOLD", "0.55"))
HEAD_POSE_THRESHOLD = float(os.getenv("HEAD_POSE_THRESHOLD", "20.0"))
EYE_CLOSED_THRESHOLD = float(os.getenv("EYE_CLOSED_THRESHOLD", "0.25"))
EYE_CLOSED_CONSECUTIVE_FRAMES = int(os.getenv("EYE_CLOSED_CONSECUTIVE_FRAMES", "4"))
NOISE_THRESHOLD = float(os.getenv("NOISE_THRESHOLD", "0.5"))

# Frame processing
FRAME_SKIP = int(os.getenv("FRAME_SKIP", "3"))
MAX_SESSIONS = int(os.getenv("MAX_SESSIONS", "50"))
MAX_PROCESSING_WIDTH = int(os.getenv("MAX_PROCESSING_WIDTH", "640"))
FACE_VERIFY_INTERVAL = int(os.getenv("FACE_VERIFY_INTERVAL", "10"))
HEAD_POSE_INTERVAL = int(os.getenv("HEAD_POSE_INTERVAL", "2"))
MAX_VIOLATIONS_PER_SESSION = int(os.getenv("MAX_VIOLATIONS_PER_SESSION", "500"))
REST_ANALYSIS_WORKERS = int(os.getenv("REST_ANALYSIS_WORKERS", "4"))
MAX_FRAME_BASE64_CHARS = int(os.getenv("MAX_FRAME_BASE64_CHARS", "6000000"))
MAX_FRAME_BYTES = int(os.getenv("MAX_FRAME_BYTES", "4500000"))
MAX_AUDIO_BASE64_CHARS = int(os.getenv("MAX_AUDIO_BASE64_CHARS", "2500000"))
MAX_AUDIO_BYTES = int(os.getenv("MAX_AUDIO_BYTES", "1800000"))
OMP_NUM_THREADS = os.getenv("OMP_NUM_THREADS", "2")
MKL_NUM_THREADS = os.getenv("MKL_NUM_THREADS", "2")
TF_NUM_INTRAOP_THREADS = os.getenv("TF_NUM_INTRAOP_THREADS", "2")
TF_NUM_INTEROP_THREADS = os.getenv("TF_NUM_INTEROP_THREADS", "2")
WARMUP_MODELS = os.getenv("WARMUP_MODELS", "true").lower() == "true"

# Face embeddings storage
FACE_EMBEDDINGS_DIR = os.getenv("FACE_EMBEDDINGS_DIR", "/app/face_embeddings")

# DeepFace model management
DEEPFACE_HOME = os.getenv("DEEPFACE_HOME", os.path.expanduser("~/.deepface"))
FACE_MODEL_NAME = os.getenv("FACE_MODEL_NAME", "Facenet")
FACE_DETECTOR_BACKEND = os.getenv("FACE_DETECTOR_BACKEND", "mediapipe")
DEEPFACE_FACENET_WEIGHTS_URL = os.getenv(
    "DEEPFACE_FACENET_WEIGHTS_URL",
    "https://github.com/serengil/deepface_models/releases/download/v1.0/facenet_weights.h5",
)
# facenet_weights.h5 is expected to be tens of MB; tiny files indicate a bad download.
DEEPFACE_MIN_WEIGHT_BYTES = int(os.getenv("DEEPFACE_MIN_WEIGHT_BYTES", "10485760"))
