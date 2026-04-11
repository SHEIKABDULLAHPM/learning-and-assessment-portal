"""
AI Proctoring Engine - Configuration
"""
import os
from dotenv import load_dotenv

load_dotenv()

# Flask
SECRET_KEY = os.getenv("SECRET_KEY", "proctoring-secret-key-change-in-production")
DEBUG = os.getenv("DEBUG", "false").lower() == "true"

# Backend communication
BACKEND_URL = os.getenv("BACKEND_URL", "http://backend:8081")
BACKEND_VIOLATION_ENDPOINT = f"{BACKEND_URL}/api/proctoring/violations/report"

# Detection thresholds
YOLO_CONFIDENCE = float(os.getenv("YOLO_CONFIDENCE", "0.5"))
YOLO_MODEL = os.getenv("YOLO_MODEL", "yolov8n.pt")
YOLO_DEVICE = os.getenv("YOLO_DEVICE", "auto")
YOLO_IMGSZ = int(os.getenv("YOLO_IMGSZ", "640"))
YOLO_USE_FP16 = os.getenv("YOLO_USE_FP16", "true").lower() == "true"
FACE_MATCH_THRESHOLD = float(os.getenv("FACE_MATCH_THRESHOLD", "0.6"))
HEAD_POSE_THRESHOLD = float(os.getenv("HEAD_POSE_THRESHOLD", "25.0"))
EYE_CLOSED_THRESHOLD = float(os.getenv("EYE_CLOSED_THRESHOLD", "0.22"))
EYE_CLOSED_CONSECUTIVE_FRAMES = int(os.getenv("EYE_CLOSED_CONSECUTIVE_FRAMES", "10"))
NOISE_THRESHOLD = float(os.getenv("NOISE_THRESHOLD", "0.7"))

# Frame processing
FRAME_SKIP = int(os.getenv("FRAME_SKIP", "3"))
MAX_SESSIONS = int(os.getenv("MAX_SESSIONS", "50"))
MAX_PROCESSING_WIDTH = int(os.getenv("MAX_PROCESSING_WIDTH", "640"))
FACE_VERIFY_INTERVAL = int(os.getenv("FACE_VERIFY_INTERVAL", "15"))
HEAD_POSE_INTERVAL = int(os.getenv("HEAD_POSE_INTERVAL", "2"))
MAX_VIOLATIONS_PER_SESSION = int(os.getenv("MAX_VIOLATIONS_PER_SESSION", "500"))
REST_ANALYSIS_WORKERS = int(os.getenv("REST_ANALYSIS_WORKERS", "4"))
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
FACE_DETECTOR_BACKEND = os.getenv("FACE_DETECTOR_BACKEND", "opencv")
DEEPFACE_FACENET_WEIGHTS_URL = os.getenv(
    "DEEPFACE_FACENET_WEIGHTS_URL",
    "https://github.com/serengil/deepface_models/releases/download/v1.0/facenet_weights.h5",
)
# facenet_weights.h5 is expected to be tens of MB; tiny files indicate a bad download.
DEEPFACE_MIN_WEIGHT_BYTES = int(os.getenv("DEEPFACE_MIN_WEIGHT_BYTES", "10485760"))
