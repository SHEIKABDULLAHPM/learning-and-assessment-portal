# AI Proctoring Engine (Docker-only)

This service is intended to run only in Docker containers.

## Runtime policy

- Do not install Python dependencies on the host machine.
- Do not use local virtual environments (`venv`/`.venv`) for this service.
- All dependencies are installed in the Docker image from `requirements.txt`.

## Run with Docker Compose

From repository root:

```powershell
docker compose up --build
```

To run only the AI service and its dependencies:

```powershell
docker compose up --build ai-proctoring-engine backend mysql
```

## Model configuration

YOLOv26 is retained as default.

- `YOLO_MODEL=yolo26x.pt`

## Build reproducibility and caching

- Dockerfile installs dependencies in a dedicated layer after copying `requirements.txt`.
- `.dockerignore` excludes local artifacts (`.venv`, model/runtime directories) to keep build context stable.
- Rebuilds are faster when application code changes without dependency changes.
