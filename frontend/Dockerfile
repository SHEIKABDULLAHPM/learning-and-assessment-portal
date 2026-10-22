# Stage 1: Build the React app
FROM node:22-bookworm-slim AS build
WORKDIR /app

# Install pnpm (match lockfile version)
RUN corepack enable && corepack prepare pnpm@9.12.3 --activate

# Copy package files first for dependency caching
COPY package.json pnpm-lock.yaml ./
# Retry on network failure, allow up to 5s per request
RUN pnpm config set fetch-timeout 30000 && \
    pnpm install --no-frozen-lockfile --network-concurrency 3

# Accept build args for Vite environment variables
ARG VITE_GOOGLE_CLIENT_ID
ARG VITE_ENABLE_GOOGLE_LOGIN
ARG VITE_GOOGLE_ONE_TAP
ENV VITE_GOOGLE_CLIENT_ID=$VITE_GOOGLE_CLIENT_ID
ENV VITE_ENABLE_GOOGLE_LOGIN=$VITE_ENABLE_GOOGLE_LOGIN
ENV VITE_GOOGLE_ONE_TAP=$VITE_GOOGLE_ONE_TAP

# Copy source code and build
COPY . .
RUN pnpm run build

# Stage 2: Serve with nginx (includes /api and /ws reverse proxy rules)
FROM nginx:alpine

COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
# Security headers live in a snippet that is included by the server block AND
# by every location that declares its own `add_header` (nginx drops all
# inherited `add_header` directives in that case).
COPY nginx-security-headers.conf /etc/nginx/snippets/security-headers.conf

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
