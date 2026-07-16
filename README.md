# Learning and Assessment Portal

A full-stack web application for online learning and assessments, featuring interactive coding challenges, course management, AI-powered proctoring, and three distinct user roles.

## 🚀 Features

- **Role-Based Access**: Three user roles — **Instructor**, **Faculty**, and **Student** — each with distinct permissions and UI
- **Interactive Code Editor**: Built-in Monaco Editor for coding assessments
- **AI-Powered Proctoring**: Real-time face detection, head-pose tracking, object detection, and audio analysis via a Python Flask microservice
- **Secure Assessment Workflow**: Full-screen lockdown, tab-switch detection, clipboard restriction, keyboard shortcut blocking, and real-time violation reporting
- **Real-Time Monitoring**: WebSocket-based live faculty dashboard with session approval, warnings, flags, and termination
- **Course Management**: Full curriculum lifecycle — courses, modules, lessons, quizzes, and practice problems
- **Assessment System**: Create coding assessments with visible/hidden test cases, automated JDoodle grading, slot booking, and code review workflow
- **Automated Evaluation**: Code execution against test cases via JDoodle API with pass/fail/partial/error states
- **Google OAuth**: Optional single sign-on via Google accounts
- **Modern UI/UX**: Responsive design with Tailwind CSS, React 19, and TanStack Query
- **Dockerized Deployment**: Multi-service Docker Compose orchestration

## 🛠️ Tech Stack

### Frontend
- **React 19** with **Vite 7** — Latest React with modern build tooling
- **React Router v7** — Role-based client-side routing with protected guards
- **TanStack Query v5** — Server-state management with caching
- **Tailwind CSS v4** — Utility-first CSS framework
- **Monaco Editor** — VSCode-powered code editor
- **STOMP over SockJS** — Real-time WebSocket proctoring feed
- **Axios** — HTTP client with cookie-based auth
- **react-hook-form** + **Zod v4** — Form validation
- **Lucide React** — Icon library

### Backend
- **Java 21** with **Spring Boot 3.3.5**
- **Spring Security** — JWT cookie-based authentication and role authorization
- **Spring Data JPA** — ORM with MySQL
- **Spring WebSocket** — STOMP broker for real-time proctoring events
- **JDoodle API** — Remote code execution engine
- **MySQL 8** — Primary database
- **Lombok** — Boilerplate reduction

### AI/Proctoring Engine
- **Python Flask** microservice (Gunicorn)
- **YOLOv8** — Person/phone/object detection
- **DeepFace** — Face verification and identity matching
- **MediaPipe** — Head pose and eye-state analysis
- **OpenCV** — Frame processing
- **Audio signal processing** — Voice activity, noise detection

### Deployment
- **Docker Compose** — Orchestrated multi-service deployment (frontend, backend, MySQL, AI engine)
- **Nginx** — Production reverse proxy with Let's Encrypt
- **GitHub Pages** — Frontend deployment workflow

## 🏗️ Architecture

```
┌─────────────────┐     ┌──────────────────────────────────┐     ┌─────────────┐
│  React SPA      │────▶│  Spring Boot Backend              │────▶│  MySQL 8     │
│  (Vite)         │     │  ├── REST Controllers             │     └─────────────┘
│                 │     │  ├── Security (JWT + Roles)       │              │
│  Roles:         │     │  ├── Assessment Engine            │     ┌─────────────┐
│  - Student      │     │  ├── WebSocket Broker             │────▶│  AI Engine   │
│  - Instructor   │     │  └── Proctoring Orchestrator      │     │  (Flask)     │
│  - Faculty      │     └──────────────────────────────────┘     └─────────────┘
└─────────────────┘
```

## 👤 User Roles

| Role | Description |
|------|-------------|
| **Student** | Enrolls in courses, takes quizzes, books assessment slots, attends proctored coding exams, views results, requests code review |
| **Instructor** | Creates courses/modules/lessons, manages assessments and questions (CRUD), allocates student slots, reviews submissions, provides feedback, monitors proctoring sessions |
| **Faculty** | Monitors live proctoring sessions, approves/rejects session requests, sends warnings, flags suspicious behavior, terminates sessions, reviews violation logs |

## 📦 Installation

### Prerequisites
- Docker Desktop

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
   Then update secrets in `.env` (MySQL password, Google client ID, JDoodle credentials).

## 🚀 Running the Application

### Full Docker Stack (Recommended)

```bash
docker compose up -d --build
```

This starts all services:
- **mysql** — Database (port 3307)
- **backend** — Spring Boot API (port 8081)
- **frontend** — Nginx-served React app (port 3000)
- **ai-proctoring-engine** — Flask proctoring service (port 5000)

### Access the Application

| Service | URL |
|---------|-----|
| Frontend | `http://localhost:3000` |
| Backend API | `http://localhost:8081` |
| AI Service Health | `http://localhost:5000/health` |

### Default Seed Accounts

| Role | Auth ID | Password |
|------|---------|----------|
| Instructor | `INSTRUCTOR001` | `instructor123` |
| Faculty | `FACULTY001` | `faculty123` |

Students register via the sign-up page or Google OAuth.

### Useful Commands

```bash
# Check status
docker compose ps

# View logs
docker compose logs -f backend
docker compose logs -f frontend

# Stop all services
docker compose down

# Stop and remove volumes (fresh database)
docker compose down -v
```

### Hybrid Deployment (Frontend on GitHub Pages + Backend on Docker)

1. Configure GitHub Actions secrets:
   - `VITE_API_BASE_URL` — Your public backend API URL (e.g., `https://api.yourdomain.com/api`)
   - `VITE_WS_URL` — Your public WebSocket endpoint (e.g., `https://api.yourdomain.com/ws`)

2. Deploy backend services:
   ```bash
   docker compose up -d --build mysql backend ai-proctoring-engine
   ```

3. Push frontend changes to `main` — GitHub Actions workflow deploys to Pages.

### HTTPS Setup (Nginx + Let's Encrypt)

For browser APIs (camera/microphone) to work, run in a secure context:

```bash
docker compose up -d --build mysql backend frontend ai-proctoring-engine
docker compose --profile https up -d nginx-proxy
```

Then request a Let's Encrypt certificate and restart the proxy (see full instructions in `docker-compose.yml`).

## 📁 Project Structure

```
learning-and-assessment-portal/
├── frontend/                  # React (Vite) SPA
│   ├── src/
│   │   ├── components/        # Reusable UI components
│   │   ├── pages/             # Role-based page components
│   │   │   ├── Student/       # Student assessment, learning, practice
│   │   │   ├── Instructor/    # Course, assessment, and review management
│   │   │   └── Auth/          # Login, register, role-specific login
│   │   ├── hooks/             # useSecureExam, useProctoring, useAuth
│   │   ├── features/          # Role-based layouts and services
│   │   └── routes/            # AppRoutes with ProtectedRoute guards
│   └── public/
├── backend/                   # Spring Boot (Java 21)
│   └── src/main/java/com/miniprojects/learnandassessportal/
│       ├── config/            # Security, JWT, WebSocket, CORS, migrations
│       ├── controller/        # REST controllers (Auth, Assessment, Proctoring, Course...)
│       ├── service/           # Business logic (Assessment, Proctoring, JDoodle...)
│       ├── model/             # JPA entities (Assessment, User, ProctoringSession...)
│       ├── repository/        # Spring Data JPA repositories
│       ├── dto/               # Request/response DTOs
│       └── utils/             # JWT utilities
├── ai-proctoring-engine/      # Python Flask proctoring microservice
├── document/                  # Project documentation and assets
└── infra/                     # Proxy config, SFU, media infrastructure
```

## 🧪 Development

For local non-Docker development, each service can be run independently. Prefer the Docker workflow above for dependency-free setup.

## 🔒 Security Features

- **JWT authentication** with HttpOnly cookies and refresh-token rotation
- **Role-based API authorization** at endpoint level (Spring Security)
- **Ownership verification** at service layer for assessment/course mutations
- **Session-token gating** for proctoring-sensitive operations
- **Browser lockdown** during exams: fullscreen required, clipboard blocked, keyboard shortcuts restricted, tab-switch detection
- **AI-powered violation detection**: face matching, head-pose estimation, object detection, audio analysis
- **WebSocket authentication** with role-based topic subscription
- **Real-time faculty intervention**: approve, warn, flag, terminate, mark invalid

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes
4. Push to the branch
5. Open a Pull Request

## 📝 License

This project is licensed under the MIT License.

## 👤 Author

**SHEIKABDULLAHPM** — [GitHub](https://github.com/SHEIKABDULLAHPM)

## 🙏 Acknowledgments

- React, Vite, Spring Boot, and all open-source contributors
- JDoodle for code execution API
- YOLO, DeepFace, MediaPipe for AI capabilities
