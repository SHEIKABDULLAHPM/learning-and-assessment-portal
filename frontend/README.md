# Frontend (Vite + React)

## Local development

1. Install dependencies:

```bash
pnpm install
```

2. Start dev server:

```bash
pnpm run dev
```

## GitHub Pages deployment

This repository includes an automated GitHub Pages deployment workflow:

- Workflow file: `.github/workflows/frontend-deploy-github-pages.yml`
- Frontend build location: `frontend/`
- Output directory: `frontend/dist`

### One-time GitHub setup

1. Push your changes to the `main` branch.
2. In GitHub, open repository settings.
3. Go to **Pages**.
4. Under **Build and deployment**, set **Source** to **GitHub Actions**.

### How the deployment works

- The workflow installs dependencies with `pnpm`.
- It builds with `VITE_BASE_PATH=/<repo-name>/` so assets resolve correctly on Pages.
- It creates `dist/404.html` from `dist/index.html` for SPA route refresh handling.
- It uploads the artifact and deploys via GitHub Pages actions.

### Manual local test for Pages build

Use your real repository name in place of `my-repo`:

```bash
VITE_BASE_PATH=/my-repo/ pnpm run build:github
pnpm run preview
```

## Notes

- Router basename is automatically taken from Vite base URL.
- If API URLs are environment-specific, configure them through Vite environment variables during build.
