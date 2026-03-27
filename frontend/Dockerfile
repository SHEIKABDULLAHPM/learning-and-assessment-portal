<<<<<<< Updated upstream
# Stage 1: Build the React app
FROM node:22-bookworm-slim AS build
WORKDIR /app

# Install pnpm
RUN corepack enable && corepack prepare pnpm@latest --activate

# Copy package files first for dependency caching
COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile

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

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
=======
# Stage 1: Build the React app
FROM node:22-bookworm-slim AS build
WORKDIR /app

# Install pnpm
RUN corepack enable && corepack prepare pnpm@latest --activate

# Copy package files first for dependency caching
COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile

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

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
>>>>>>> Stashed changes
