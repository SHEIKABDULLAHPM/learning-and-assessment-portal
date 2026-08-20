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
    if any(_tok in _val.lower() for _tok in ("change-me", "replace-with", "secret-key", "placeholder")):
        raise RuntimeError(
            f"{_name} uses a known placeholder value and is not allowed in this "
            "environment. Set a strong, unique secret before starting the engine."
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
YOLO_CONFIDENCE = float(os.getenv("YOLO_CONFIDENCE", "0.30"))
YOLO_MODEL = os.getenv("YOLO_MODEL", "yolov8n.pt")
YOLO_DEVICE = os.getenv("YOLO_DEVICE", "auto")
YOLO_IMGSZ = int(os.getenv("YOLO_IMGSZ", "480"))
YOLO_USE_FP16 = os.getenv("YOLO_USE_FP16", "true").lower() == "true"
# Identity-match cosine similarity threshold for continuous verification.
# FaceNet's operational threshold (DeepFace's Facenet cosine-distance threshold
# of 0.68) corresponds to a cosine similarity of ~0.32 for a same-person match.
# 0.45 is comfortably above that floor — blocking clear impostors while letting
# genuine same-person matches pass under real-world lighting, angle, and camera
# distance variation. The separate face DETECTION threshold (_MIN_FACE_CONFIDENCE)
# stays low so distant faces are still recognized as present instead of "no face
# detected".
FACE_MATCH_THRESHOLD = float(os.getenv("FACE_MATCH_THRESHOLD", "0.45"))
# Identity verification at exam start REQUIRES a profile photo. When true, the
# /register_face endpoint rejects requests without a referenceImageData (profile
# photo), and there is no confidence-only fallback: identity can only be verified
# by matching the live webcam capture against the student's profile photo.
PROFILE_PHOTO_REQUIRED = os.getenv("PROFILE_PHOTO_REQUIRED", "true").lower() == "true"
# When true, continuous verification matches every Nth frame against BOTH the
# profile-photo embedding (authoritative identity) and the start-of-exam
# registered capture (the person who passed registration). A match against either
# proves the same person is still present, since registration already proved the
# captured face matches the profile photo.
CONTINUOUS_PROFILE_MATCH_ENABLED = os.getenv("CONTINUOUS_PROFILE_MATCH_ENABLED", "true").lower() == "true"
# Consecutive continuous-verification frames where the current face matches
# NEITHER the profile photo NOR the registered capture before an
# IDENTITY_MISMATCH violation is emitted. Debounces single-frame flicker while
# still flagging a sustained different person.
IDENTITY_MISMATCH_CONSECUTIVE_FRAMES = int(os.getenv("IDENTITY_MISMATCH_CONSECUTIVE_FRAMES", "5"))
# Severity assigned to sustained continuous identity mismatches.
IDENTITY_MISMATCH_SEVERITY = os.getenv("IDENTITY_MISMATCH_SEVERITY", "HIGH")
# Yaw/pitch (degrees) beyond which the head is considered turned away from the
# screen. 30 catches reading notes / looking at a neighbour while still tolerating
# natural head movement; brief glances never alert because the violation only
# fires after LOOK_AWAY_CONSECUTIVE_FRAMES sustained frames.
HEAD_POSE_THRESHOLD = float(os.getenv("HEAD_POSE_THRESHOLD", "30.0"))
EYE_CLOSED_THRESHOLD = float(os.getenv("EYE_CLOSED_THRESHOLD", "0.25"))
EYE_CLOSED_CONSECUTIVE_FRAMES = int(os.getenv("EYE_CLOSED_CONSECUTIVE_FRAMES", "6"))
NOISE_THRESHOLD = float(os.getenv("NOISE_THRESHOLD", "0.5"))
# Consecutive head-pose frames exceeding HEAD_POSE_THRESHOLD before LOOKING_AWAY
# is emitted. With HEAD_POSE_INTERVAL=2 this is ~30 processed frames of sustained
# deviation, which blocks false alerts from brief glances.
LOOK_AWAY_CONSECUTIVE_FRAMES = int(os.getenv("LOOK_AWAY_CONSECUTIVE_FRAMES", "15"))

# Multiple face / person detection
MULTIPLE_FACE_ENABLED = os.getenv("MULTIPLE_FACE_ENABLED", "true").lower() == "true"
# Person boxes whose IoU exceeds this threshold are treated as the SAME person
# (duplicate detections of the same box). Kept high so two genuinely different
# adjacent people whose boxes merely overlap are NOT merged into one; true
# duplicates emitted by YOLO for a single person are near-identical and clear
# this bar. 0 disables IoU-based merging (nested-box containment still applies).
PERSON_BOX_IOU_THRESHOLD = float(os.getenv("PERSON_BOX_IOU_THRESHOLD", "0.60"))
# A box is also treated as the same person when one is effectively nested inside
# the other (e.g. a head/torso box inside a full-body box). This collapses YOLO's
# nested duplicate boxes even when their IoU is modest, while two side-by-side
# people (no nesting) stay distinct.
PERSON_BOX_CONTAINMENT_THRESHOLD = float(os.getenv("PERSON_BOX_CONTAINMENT_THRESHOLD", "0.85"))
# Consecutive frames with 2+ people required before MULTIPLE_FACE_DETECTED is
# emitted, so a single-frame YOLO glitch cannot fire a false alert. The streak
# decays rather than hard-resets on a missed frame so brief detection flicker of
# a real second person does not restart the debounce window forever.
MULTIPLE_FACE_CONSECUTIVE_FRAMES = int(os.getenv("MULTIPLE_FACE_CONSECUTIVE_FRAMES", "3"))
# Minimum time between MULTIPLE_FACE_DETECTED reports once an episode triggers,
# so a continuously-present second person is flagged once per episode instead of
# flooding the backend with one violation per processed frame.
MULTIPLE_FACE_COOLDOWN_SECONDS = float(os.getenv("MULTIPLE_FACE_COOLDOWN_SECONDS", "10"))
# Minimum relative area (fraction of the frame) for the SECOND-LARGEST person to
# be considered a real second occupant. Prevents reflections / partial bodies
# from causing false positives while still catching a second person entering.
MULTIPLE_FACE_MIN_SECONDARY_AREA = float(os.getenv("MULTIPLE_FACE_MIN_SECONDARY_AREA", "0.06"))
# Minimum relative area (fraction of the frame) for a detected person to be counted
# as an occupant at all. Kept low so candidates sitting further from the camera are
# still tracked; the face-presence fallback suppresses false absences.
MIN_PERSON_AREA = float(os.getenv("MIN_PERSON_AREA", "0.05"))
# Consecutive person-detection misses allowed before a NO_PERSON_DETECTED violation
# is emitted. Higher tolerance avoids false alerts from brief detection flicker.
PERSON_MISS_THRESHOLD = int(os.getenv("PERSON_MISS_THRESHOLD", "8"))
# When enabled and YOLO reports no person, a face-presence check runs on every Nth
# miss-streak frame so a clearly visible face suppresses the absence violation.
FACE_PRESENCE_FALLBACK_ENABLED = os.getenv("FACE_PRESENCE_FALLBACK_ENABLED", "true").lower() == "true"
FACE_PRESENCE_FALLBACK_INTERVAL = int(os.getenv("FACE_PRESENCE_FALLBACK_INTERVAL", "3"))

# Suspicious object detection. Override with a JSON object of COCO class -> config,
# e.g. {"cell phone": {"type": "MOBILE_PHONE_DETECTED", "severity": "CRITICAL", "message": "Mobile device identified"}}
SUSPICIOUS_OBJECTS_JSON = os.getenv("SUSPICIOUS_OBJECTS", "")

# Frame processing
FRAME_SKIP = int(os.getenv("FRAME_SKIP", "3"))
# Hard ceiling for concurrent proctored sessions (matches the backend's
# PROCTORING_AI_CAPACITY_LIMIT=20). The engine returns 503 SESSION_CAPACITY_REACHED
# when this is exhausted — the final guard behind the backend's DB admission lease.
MAX_SESSIONS = int(os.getenv("MAX_SESSIONS", "20"))
MAX_PROCESSING_WIDTH = int(os.getenv("MAX_PROCESSING_WIDTH", "640"))
FACE_VERIFY_INTERVAL = int(os.getenv("FACE_VERIFY_INTERVAL", "10"))
HEAD_POSE_INTERVAL = int(os.getenv("HEAD_POSE_INTERVAL", "2"))
MAX_VIOLATIONS_PER_SESSION = int(os.getenv("MAX_VIOLATIONS_PER_SESSION", "500"))
REST_ANALYSIS_WORKERS = int(os.getenv("REST_ANALYSIS_WORKERS", "8"))
MAX_ANALYSIS_QUEUE = int(os.getenv("MAX_ANALYSIS_QUEUE", "120"))
SESSION_TTL_SECONDS = int(os.getenv("SESSION_TTL_SECONDS", "3600"))
MAX_LATEST_FRAME_WIDTH = int(os.getenv("MAX_LATEST_FRAME_WIDTH", "320"))
MAX_FRAME_BASE64_CHARS = int(os.getenv("MAX_FRAME_BASE64_CHARS", "6000000"))
MAX_FRAME_BYTES = int(os.getenv("MAX_FRAME_BYTES", "4500000"))
MAX_AUDIO_BASE64_CHARS = int(os.getenv("MAX_AUDIO_BASE64_CHARS", "2500000"))
MAX_AUDIO_BYTES = int(os.getenv("MAX_AUDIO_BYTES", "1800000"))
DECODE_TIMEOUT_S = int(os.getenv("DECODE_TIMEOUT_S", "5"))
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
# mediapipe is far more robust than opencv for angled / poorly-lit / partially
# occluded faces, which drastically reduces false "no face detected" alerts.
FACE_DETECTOR_BACKEND = os.getenv("FACE_DETECTOR_BACKEND", "mediapipe")
# Secondary detector tried when the primary backend misses the face entirely
# (different lighting / small faces / odd angles). Both backends can be the same;
# the fallback is only reached after the primary reports no face.
FACE_DETECTOR_FALLBACK_BACKEND = os.getenv("FACE_DETECTOR_FALLBACK_BACKEND", "opencv")
# When enabled, frames that fail face detection are re-processed with a contrast
# enhancement (CLAHE) and an upscale before declaring "no face detected". This
# meaningfully reduces false negatives for dim lighting and distant faces.
FACE_DETECTION_RETRY_ENHANCE = os.getenv("FACE_DETECTION_RETRY_ENHANCE", "true").lower() == "true"
# Consecutive continuous-verification frames where the face is missed before
# NO_FACE_DETECTED is emitted. A single bad frame (motion blur, brief head turn,
# lighting change) must NOT count as a violation.
NO_FACE_CONSECUTIVE_FRAMES = int(os.getenv("NO_FACE_CONSECUTIVE_FRAMES", "5"))
DEEPFACE_FACENET_WEIGHTS_URL = os.getenv(
    "DEEPFACE_FACENET_WEIGHTS_URL",
    "https://github.com/serengil/deepface_models/releases/download/v1.0/facenet_weights.h5",
)
# facenet_weights.h5 is expected to be tens of MB; tiny files indicate a bad download.
DEEPFACE_MIN_WEIGHT_BYTES = int(os.getenv("DEEPFACE_MIN_WEIGHT_BYTES", "10485760"))
