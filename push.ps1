export DOCKER_USERNAME="harry1709"
export IMG_TAG="v2.0"

# NOTE: plain `docker build` does NOT read ./.env, so the VITE_GOOGLE_* build
# args must be passed explicitly (--build-arg). Without them the frontend image
# bakes in an EMPTY VITE_GOOGLE_CLIENT_ID and the "Sign in with Google" button
# silently disappears from the login page. Build with `docker compose build`
# (which reads .env) OR pass the args here.

# Read .env values (matching the compose file)
set -a; . ./.env; set +a

# 1. Build the images
docker build -t ${DOCKER_USERNAME}/assessment-backend:${IMG_TAG} ./backend
docker build \
  --build-arg VITE_GOOGLE_CLIENT_ID="${VITE_GOOGLE_CLIENT_ID}" \
  --build-arg VITE_ENABLE_GOOGLE_LOGIN="${VITE_ENABLE_GOOGLE_LOGIN}" \
  --build-arg VITE_GOOGLE_ONE_TAP="${VITE_GOOGLE_ONE_TAP}" \
  -t ${DOCKER_USERNAME}/assessment-frontend:${IMG_TAG} ./frontend
# (For AI, if built from source): docker build -t ${DOCKER_USERNAME}/assessment-ai:${IMG_TAG} ./ai

# 2. Push to Docker Hub
docker push ${DOCKER_USERNAME}/assessment-backend:${IMG_TAG}
docker push ${DOCKER_USERNAME}/assessment-frontend:${IMG_TAG}
# docker push ${DOCKER_USERNAME}/assessment-ai:${IMG_TAG}