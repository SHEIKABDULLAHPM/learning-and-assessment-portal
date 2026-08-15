# Learning and Assessment Portal

An AI-powered online learning and examination platform with real-time proctoring for educational institutions.

## Features

- **AI Proctoring** — Real-time face verification, object detection, head pose tracking, and audio analysis
- **Coding Assessments** — Monaco editor, JDoodle compilation, hidden test cases
- **Course Management** — Structured modules, lessons, quizzes with progress tracking
- **Live Monitoring** — Instructor dashboard with real-time WebSocket violation alerts
- **Role-Based Access** — Admin, Instructor, and Student with tailored permissions
- **Profile Module** — Comprehensive profiles with LeetCode, GitHub, and LinkedIn integration
- **Docker Deployment** — One-command setup with `docker compose`

## Tech Stack

| Layer | Technology |
|---|---|
| Frontend | React 19, Vite, Tailwind CSS, React Router, TanStack Query |
| Backend | Java 21, Spring Boot 3.5, Spring Security, MySQL 8 |
| AI Engine | Python 3.11, Flask, YOLOv8, MediaPipe, DeepFace (Facenet) |
| DevOps | Docker, Docker Compose, Nginx |

## Quick Start

### Prerequisites

- Docker Desktop

### Setup

```bash
git clone https://github.com/SHEIKABDULLAHPM/learning-and-assessment-portal.git
cd learning-and-assessment-portal
cp .env.example .env
# Update secrets in .env (MySQL password, Google client ID, JDoodle credentials)
```

### Run

```bash
docker compose up -d --build
```

### Access

- **Frontend**: `http://localhost:3000`
- **Backend API**: `http://localhost:8081`
- **AI Engine**: `http://localhost:5000/health`

### Admin Credentials

- `admin@example.com` / `admin123` (seeded by `DataInitializer` under the `dev` profile; override with `SPRING_PROFILES_ACTIVE`)

## Project Structure

```
learning-and-assessment-portal/
├── frontend/              # React SPA
├── backend/               # Spring Boot API
├── ai-proctoring-engine/  # Python AI proctoring service
├── docker-compose.yml     # Multi-service orchestration
└── sql/migrations/        # Database migrations
```

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes
4. Push to the branch
5. Open a Pull Request

## License

MIT — see [LICENSE](LICENSE) file for details.

---

Made with by SHEIKABDULLAHPM
