<<<<<<< Updated upstream
# Learning and Assessment Portal

A full-stack web application for online learning and assessments, featuring interactive coding challenges, course management, and user authentication.

## 🚀 Features

- **Interactive Code Editor**: Built-in Monaco Editor for coding assessments
- **User Authentication**: Google OAuth integration for secure login
- **Course Management**: Comprehensive learning portal with structured content
- **Assessment System**: Create and take coding assessments with real-time evaluation
- **Modern UI/UX**: Responsive design with Tailwind CSS
- **Form Validation**: Robust form handling with React Hook Form and Zod

## 🛠️ Tech Stack

### Frontend
- **React 19** - Latest React with modern features
- **Vite** - Lightning-fast build tool
- **React Router** - Client-side routing
- **TanStack Query** - Powerful data fetching and caching
- **Tailwind CSS** - Utility-first CSS framework
- **Monaco Editor** - VSCode-powered code editor
- **Lucide React** - Beautiful icon library

### Backend
- Spring Boot (Java 21) REST API with WebSocket support
- MySQL 8 database
- Python AI proctoring engine (Flask + Gunicorn)

### Key Libraries
- `@react-oauth/google` - Google authentication
- `axios` - HTTP client
- `react-hook-form` + `zod` - Form validation
- `react-hot-toast` - Elegant notifications
- `jwt-decode` - JWT token handling

## 📦 Installation

### Prerequisites
- Docker Desktop

No local Node, Java, Python, pnpm, or mkcert installation is required for the standard workflow.

### Setup

1. **Clone the repository**
   ```bash
   git clone https://github.com/SHEIKABDULLAHPM/learning-and-assessment-portal.git
   cd learning-and-assessment-portal
   ```

2. **Create environment file**
   ```bash
   cp .env.example .env
   ```
   Then update secrets in `.env` (MySQL password, Google client id, JDoodle credentials).

   For Google authentication, set both frontend and backend values:
   ```env
   VITE_GOOGLE_CLIENT_ID=your_google_oauth_client_id
   GOOGLE_CLIENT_ID=your_google_oauth_client_id
   VITE_ENABLE_GOOGLE_LOGIN=true
   ```

## 🚀 Running the Application

## Hybrid Deployment (Recommended for Your Setup)

Use this model when you want the frontend on GitHub Pages and the backend stack on Docker:

- Frontend: GitHub Pages (workflow `.github/workflows/frontend-deploy-github-pages.yml`)
- Backend services: Docker (`mysql`, `backend`, `ai-proctoring-engine`, optional proxies)

Production frontend URL:

- `https://sheikabdullahpm.github.io/learning-and-assessment-portal/`

### 1. Configure frontend build secrets in GitHub

In repository settings, add these Actions secrets:

- `VITE_API_BASE_URL` = your public backend API base URL (example: `https://api.yourdomain.com/api`)
- `VITE_WS_URL` = your public backend WebSocket endpoint (example: `https://api.yourdomain.com/ws`)

The GitHub Pages workflow injects these values at build time.

### 2. Deploy backend + AI with Docker

From repository root:

```bash
docker compose up -d --build mysql backend ai-proctoring-engine
```

To run the full connected stack in Docker (frontend + backend + mysql + ai-proctoring):

```bash
docker compose up -d --build
```

Backend API health check:

```bash
curl -I http://localhost:8081/api/health || true
```

Optional HTTPS reverse proxy profile:

```bash
docker compose --profile https up -d nginx-proxy
```

### 3. Deploy frontend via GitHub Pages

Push frontend changes to `main` and ensure Pages source is set to GitHub Actions.
The workflow only runs for frontend and frontend-pages workflow changes.

For GitHub Pages frontend to authenticate correctly with Docker backend, backend must be HTTPS and cookies must be cross-site compatible:

```env
SECURITY_COOKIE_SECURE=true
SECURITY_COOKIE_SAMESITE=None
SECURITY_COOKIE_DOMAIN=api.yourdomain.com
```

And ensure `CORS_ALLOWED_ORIGINS` includes:

```env
https://sheikabdullahpm.github.io
```

For Admin login support, configure at least one admin identifier in backend env:

```env
AUTH_ADMIN_EMAILS=admin@yourdomain.com
# or
AUTH_ADMIN_DOMAINS=admins.yourdomain.com
```

Admin portal endpoint in frontend: `/admin/login`

### Docker-Only (Recommended)

```bash
docker compose up -d --build
```

This starts all services in containers:
- `mysql`
- `backend`
- `frontend`
- `ai-proctoring-engine`

Check status:

```bash
docker compose ps
docker compose logs -f backend
docker compose logs -f frontend
docker compose logs -f ai-proctoring-engine
```

Stop everything:

```bash
docker compose down
```

Stop and remove volumes (fresh DB):

```bash
docker compose down -v
```

### Docker Services

`docker-compose.yml` includes:

- `frontend` (Nginx serving built React app)
- `backend` (Spring Boot API)
- `mysql`
- `ai-proctoring-engine`

### Start With Docker

```bash
docker compose up -d --build
```

## Run Complete Project (Frontend + Backend + MySQL + AI)

1. Ensure Docker Desktop is running.
2. From repository root, create `.env` from `.env.example` and update values.
3. Start all services:

```bash
docker compose up -d --build
```

4. Verify services:

```bash
docker compose ps
docker compose logs -f mysql
docker compose logs -f backend
docker compose logs -f frontend
```

5. Access apps:
- Frontend: `http://localhost:3000`
- Backend API: `http://localhost:8081`
- AI Service: `http://localhost:5000/health`

### Access From Other Devices On Same Wi-Fi (LAN)

When opening the app from another phone/laptop on your network, use your host machine IP (not `localhost`).

1. Find your host IPv4 address on Windows:

```powershell
ipconfig
```

Use the IPv4 from your active Wi-Fi adapter, for example `192.168.1.25`.

2. Open the app from other devices using:

- Frontend: `http://<HOST_IP>:3000`
- Backend API: `http://<HOST_IP>:8081`

3. Ensure Docker publishes on all interfaces (already configured in `docker-compose.yml`):

- `0.0.0.0:3000:80` for frontend
- `0.0.0.0:8081:8081` for backend

4. Allow inbound firewall traffic on Windows (run PowerShell as Administrator):

```powershell
netsh advfirewall firewall add rule name="LAP Frontend 3000" dir=in action=allow protocol=TCP localport=3000
netsh advfirewall firewall add rule name="LAP Backend 8081" dir=in action=allow protocol=TCP localport=8081
netsh advfirewall firewall add rule name="LAP AI 5000" dir=in action=allow protocol=TCP localport=5000
```

5. If your router has AP/client isolation enabled, disable it. Devices must be on the same subnet.

6. If you use custom CORS origins in `.env`, include LAN origins explicitly, for example:

```env
CORS_ALLOWED_ORIGINS=http://localhost:3000,http://127.0.0.1:3000,http://192.168.1.25:3000
```

## HTTPS In Docker (Nginx + Let's Encrypt)

Use this flow to run the portal securely on your HTTPS domain so browser APIs (camera/microphone/screen capture) run in a secure context.

### 1. Prerequisites

1. Point DNS records to your server public IP:
   - `yourdomain.com` (A)
   - `www.yourdomain.com` (A)
2. Open inbound ports `80` and `443` on your VM/firewall.
3. In `.env`, set:

```bash
NGINX_DOMAIN=yourdomain.com
LETSENCRYPT_EMAIL=admin@yourdomain.com
```

### 2. Start app + HTTP reverse proxy profile

```bash
docker compose up -d --build mysql backend frontend ai-proctoring-engine
docker compose --profile https up -d nginx-proxy
```

At first boot, `nginx-proxy` serves HTTP config automatically (for ACME validation).

### 3. Request initial certificate (Let's Encrypt)

```bash
docker compose --profile https run --rm certbot certonly \
   --webroot -w /var/www/certbot \
   -d yourdomain.com -d www.yourdomain.com \
   --email "$LETSENCRYPT_EMAIL" --agree-tos --no-eff-email
```

### 4. Reload Nginx in HTTPS mode

Restart proxy so it detects the new certificate and switches to TLS config:

```bash
docker compose --profile https restart nginx-proxy
```

### 5. Verify HTTPS

```bash
curl -I https://yourdomain.com
```

Then open `https://yourdomain.com` in browser and allow camera permissions.

### 6. Certificate renewal

Run periodically (for example every 12 hours via cron):

```bash
docker compose --profile https run --rm certbot renew --webroot -w /var/www/certbot
docker compose --profile https exec nginx-proxy nginx -s reload
```

Linux cron example:

```cron
0 */12 * * * cd /path/to/learning-and-assessment-portal && docker compose --profile https run --rm certbot renew --webroot -w /var/www/certbot && docker compose --profile https exec nginx-proxy nginx -s reload
```

### Notes

- Existing Caddy-based production profile remains available (`--profile prod`).
- Nginx + Certbot profile in this repo is `--profile https`.
- Do not run Caddy and `nginx-proxy` together on the same host ports `80/443`.

## 📁 Project Structure

```
learning-and-assessment-portal/
├── frontend/              # React frontend application
│   ├── src/
│   │   ├── components/   # Reusable UI components
│   │   ├── pages/        # Page components
│   │   ├── hooks/        # Custom React hooks
│   │   ├── lib/          # Utilities and helpers
│   │   └── App.jsx       # Main app component
│   ├── public/           # Static assets
│   └── package.json
├── backend/              # Spring Boot backend
│   └── ...
├── ai-proctoring-engine/ # Python AI proctoring service
│   └── ...
└── README.md
```

## 🧪 Development

If you want local non-Docker development, each service can still be run independently. For dependency-free setup, prefer the Docker workflow above.

## 🤝 Contributing

Contributions are welcome! Please follow these steps:

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add some amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

## 📝 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 👤 Author

**SHEIKABDULLAHPM**
- GitHub: [@SHEIKABDULLAHPM](https://github.com/SHEIKABDULLAHPM)

## 🙏 Acknowledgments

- React team for the amazing framework
- Vite for the blazing-fast build tool
- All open-source contributors whose libraries made this project possible

## 📞 Support

If you have any questions or need help, please open an issue in the repository.

---

Made with ❤️ by SHEIKABDULLAHPM
=======
# Learning and Assessment Portal

A full-stack web application for online learning and assessments, featuring interactive coding challenges, course management, and user authentication.

## 🚀 Features

- **Interactive Code Editor**: Built-in Monaco Editor for coding assessments
- **User Authentication**: Google OAuth integration for secure login
- **Course Management**: Comprehensive learning portal with structured content
- **Assessment System**: Create and take coding assessments with real-time evaluation
- **Modern UI/UX**: Responsive design with Tailwind CSS
- **Form Validation**: Robust form handling with React Hook Form and Zod

## 🛠️ Tech Stack

### Frontend
- **React 19** - Latest React with modern features
- **Vite** - Lightning-fast build tool
- **React Router** - Client-side routing
- **TanStack Query** - Powerful data fetching and caching
- **Tailwind CSS** - Utility-first CSS framework
- **Monaco Editor** - VSCode-powered code editor
- **Lucide React** - Beautiful icon library

### Backend
- Spring Boot (Java 21) REST API with WebSocket support
- MySQL 8 database
- Python AI proctoring engine (Flask + Gunicorn)

### Key Libraries
- `@react-oauth/google` - Google authentication
- `axios` - HTTP client
- `react-hook-form` + `zod` - Form validation
- `react-hot-toast` - Elegant notifications
- `jwt-decode` - JWT token handling

## 📦 Installation

### Prerequisites
- Docker Desktop

No local Node, Java, Python, pnpm, or mkcert installation is required for the standard workflow.

### Setup

1. **Clone the repository**
   ```bash
   git clone https://github.com/SHEIKABDULLAHPM/learning-and-assessment-portal.git
   cd learning-and-assessment-portal
   ```

2. **Create environment file**
   ```bash
   cp .env.example .env
   ```
   Then update secrets in `.env` (MySQL password, Google client id, JDoodle credentials).

   For Google authentication, set both frontend and backend values:
   ```env
   VITE_GOOGLE_CLIENT_ID=your_google_oauth_client_id
   GOOGLE_CLIENT_ID=your_google_oauth_client_id
   VITE_ENABLE_GOOGLE_LOGIN=true
   ```

## 🚀 Running the Application

## Hybrid Deployment (Recommended for Your Setup)

Use this model when you want the frontend on GitHub Pages and the backend stack on Docker:

- Frontend: GitHub Pages (workflow `.github/workflows/frontend-deploy-github-pages.yml`)
- Backend services: Docker (`mysql`, `backend`, `ai-proctoring-engine`, optional proxies)

Production frontend URL:

- `https://sheikabdullahpm.github.io/learning-and-assessment-portal/`

### 1. Configure frontend build secrets in GitHub

In repository settings, add these Actions secrets:

- `VITE_API_BASE_URL` = your public backend API base URL (example: `https://api.yourdomain.com/api`)
- `VITE_WS_URL` = your public backend WebSocket endpoint (example: `https://api.yourdomain.com/ws`)

The GitHub Pages workflow injects these values at build time.

### 2. Deploy backend + AI with Docker

From repository root:

```bash
docker compose up -d --build mysql backend ai-proctoring-engine
```

To run the full connected stack in Docker (frontend + backend + mysql + ai-proctoring):

```bash
docker compose up -d --build
```

Backend API health check:

```bash
curl -I http://localhost:8081/api/health || true
```

Optional HTTPS reverse proxy profile:

```bash
docker compose --profile https up -d nginx-proxy
```

### 3. Deploy frontend via GitHub Pages

Push frontend changes to `main` and ensure Pages source is set to GitHub Actions.
The workflow only runs for frontend and frontend-pages workflow changes.

For GitHub Pages frontend to authenticate correctly with Docker backend, backend must be HTTPS and cookies must be cross-site compatible:

```env
SECURITY_COOKIE_SECURE=true
SECURITY_COOKIE_SAMESITE=None
SECURITY_COOKIE_DOMAIN=api.yourdomain.com
```

And ensure `CORS_ALLOWED_ORIGINS` includes:

```env
https://sheikabdullahpm.github.io
```

For Admin login support, configure at least one admin identifier in backend env:

```env
AUTH_ADMIN_EMAILS=admin@yourdomain.com
# or
AUTH_ADMIN_DOMAINS=admins.yourdomain.com
```

Admin portal endpoint in frontend: `/admin/login`

### Docker-Only (Recommended)

```bash
docker compose up -d --build
```

This starts all services in containers:
- `mysql`
- `backend`
- `frontend`
- `ai-proctoring-engine`

Check status:

```bash
docker compose ps
docker compose logs -f backend
docker compose logs -f frontend
docker compose logs -f ai-proctoring-engine
```

Stop everything:

```bash
docker compose down
```

Stop and remove volumes (fresh DB):

```bash
docker compose down -v
```

### Docker Services

`docker-compose.yml` includes:

- `frontend` (Nginx serving built React app)
- `backend` (Spring Boot API)
- `mysql`
- `ai-proctoring-engine`

### Start With Docker

```bash
docker compose up -d --build
```

## Run Complete Project (Frontend + Backend + MySQL + AI)

1. Ensure Docker Desktop is running.
2. From repository root, create `.env` from `.env.example` and update values.
3. Start all services:

```bash
docker compose up -d --build
```

4. Verify services:

```bash
docker compose ps
docker compose logs -f mysql
docker compose logs -f backend
docker compose logs -f frontend
```

5. Access apps:
- Frontend: `http://localhost:3000`
- Backend API: `http://localhost:8081`
- AI Service: `http://localhost:5000/health`

### Access From Other Devices On Same Wi-Fi (LAN)

When opening the app from another phone/laptop on your network, use your host machine IP (not `localhost`).

1. Find your host IPv4 address on Windows:

```powershell
ipconfig
```

Use the IPv4 from your active Wi-Fi adapter, for example `192.168.1.25`.

2. Open the app from other devices using:

- Frontend: `http://<HOST_IP>:3000`
- Backend API: `http://<HOST_IP>:8081`

3. Ensure Docker publishes on all interfaces (already configured in `docker-compose.yml`):

- `0.0.0.0:3000:80` for frontend
- `0.0.0.0:8081:8081` for backend

4. Allow inbound firewall traffic on Windows (run PowerShell as Administrator):

```powershell
netsh advfirewall firewall add rule name="LAP Frontend 3000" dir=in action=allow protocol=TCP localport=3000
netsh advfirewall firewall add rule name="LAP Backend 8081" dir=in action=allow protocol=TCP localport=8081
netsh advfirewall firewall add rule name="LAP AI 5000" dir=in action=allow protocol=TCP localport=5000
```

5. If your router has AP/client isolation enabled, disable it. Devices must be on the same subnet.

6. If you use custom CORS origins in `.env`, include LAN origins explicitly, for example:

```env
CORS_ALLOWED_ORIGINS=http://localhost:3000,http://127.0.0.1:3000,http://192.168.1.25:3000
```

## HTTPS In Docker (Nginx + Let's Encrypt)

Use this flow to run the portal securely on your HTTPS domain so browser APIs (camera/microphone/screen capture) run in a secure context.

### 1. Prerequisites

1. Point DNS records to your server public IP:
   - `yourdomain.com` (A)
   - `www.yourdomain.com` (A)
2. Open inbound ports `80` and `443` on your VM/firewall.
3. In `.env`, set:

```bash
NGINX_DOMAIN=yourdomain.com
LETSENCRYPT_EMAIL=admin@yourdomain.com
```

### 2. Start app + HTTP reverse proxy profile

```bash
docker compose up -d --build mysql backend frontend ai-proctoring-engine
docker compose --profile https up -d nginx-proxy
```

At first boot, `nginx-proxy` serves HTTP config automatically (for ACME validation).

### 3. Request initial certificate (Let's Encrypt)

```bash
docker compose --profile https run --rm certbot certonly \
   --webroot -w /var/www/certbot \
   -d yourdomain.com -d www.yourdomain.com \
   --email "$LETSENCRYPT_EMAIL" --agree-tos --no-eff-email
```

### 4. Reload Nginx in HTTPS mode

Restart proxy so it detects the new certificate and switches to TLS config:

```bash
docker compose --profile https restart nginx-proxy
```

### 5. Verify HTTPS

```bash
curl -I https://yourdomain.com
```

Then open `https://yourdomain.com` in browser and allow camera permissions.

### 6. Certificate renewal

Run periodically (for example every 12 hours via cron):

```bash
docker compose --profile https run --rm certbot renew --webroot -w /var/www/certbot
docker compose --profile https exec nginx-proxy nginx -s reload
```

Linux cron example:

```cron
0 */12 * * * cd /path/to/learning-and-assessment-portal && docker compose --profile https run --rm certbot renew --webroot -w /var/www/certbot && docker compose --profile https exec nginx-proxy nginx -s reload
```

### Notes

- Existing Caddy-based production profile remains available (`--profile prod`).
- Nginx + Certbot profile in this repo is `--profile https`.
- Do not run Caddy and `nginx-proxy` together on the same host ports `80/443`.

## 📁 Project Structure

```
learning-and-assessment-portal/
├── frontend/              # React frontend application
│   ├── src/
│   │   ├── components/   # Reusable UI components
│   │   ├── pages/        # Page components
│   │   ├── hooks/        # Custom React hooks
│   │   ├── lib/          # Utilities and helpers
│   │   └── App.jsx       # Main app component
│   ├── public/           # Static assets
│   └── package.json
├── backend/              # Spring Boot backend
│   └── ...
├── ai-proctoring-engine/ # Python AI proctoring service
│   └── ...
└── README.md
```

## 🧪 Development

If you want local non-Docker development, each service can still be run independently. For dependency-free setup, prefer the Docker workflow above.

## 🤝 Contributing

Contributions are welcome! Please follow these steps:

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add some amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

## 📝 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 👤 Author

**SHEIKABDULLAHPM**
- GitHub: [@SHEIKABDULLAHPM](https://github.com/SHEIKABDULLAHPM)

## 🙏 Acknowledgments

- React team for the amazing framework
- Vite for the blazing-fast build tool
- All open-source contributors whose libraries made this project possible

## 📞 Support

If you have any questions or need help, please open an issue in the repository.

---

Made with ❤️ by SHEIKABDULLAHPM
>>>>>>> Stashed changes
