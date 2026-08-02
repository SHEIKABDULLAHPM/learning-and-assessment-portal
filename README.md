# Learning and Assessment Portal

A full-stack online learning and assessment platform with automated coding assessments and AI-powered exam proctoring.

## Features

- **Course Management** — structured modules, videos, PDF/text lessons, and quizzes
- **Coding Assessments** — Monaco editor, JDoodle compilation, and automated test-case evaluation
- **AI Proctoring** — real-time face verification, object detection, and audio analysis
- **Live Monitoring** — instructor dashboard with WebSocket violation alerts
- **Secure Exam Environment** — fullscreen enforcement, tab-switch detection, and identity verification
- **Role-Based Access** — Admin, Instructor, and Student with tailored permissions
- **Google OAuth** — single sign-on

## Tech Stack

| Layer | Technology |
|---|---|
| Frontend | React 19, Vite, React Router, TanStack Query, Tailwind CSS, Monaco Editor |
| Backend | Java 21, Spring Boot, Spring Security, WebSocket, MySQL 8 |
| AI Engine | Python, Flask, YOLOv8, MediaPipe, DeepFace |
| DevOps | Docker, Docker Compose, Nginx |

## Getting Started

### Prerequisites

- Docker Desktop

No local Node, Java, Python, or package managers are required for the standard setup.

### Setup

1. Clone the repository and enter the directory.

   ```bash
   git clone https://github.com/SHEIKABDULLAHPM/learning-and-assessment-portal.git
   cd learning-and-assessment-portal
   ```

2. Create the environment file and fill in your values.

   ```bash
   cp .env.example .env
   ```

3. Start all services.

   ```bash
   docker compose up -d --build
   ```

4. Verify the containers are running.

   ```bash
   docker compose ps
   ```

5. Open the application.

   - Frontend: `http://localhost:3000`
   - Backend API: `http://localhost:8081`

### Useful Commands

```bash
docker compose up -d --build    # start all services
docker compose logs -f backend  # view backend logs
docker compose down             # stop services
docker compose down -v          # stop and remove volumes (fresh DB)
```

### Local Network Access

To open the app from another device on the same network, use your host machine's IP address instead of `localhost`, and ensure inbound TCP ports `3000` and `8081` are open in the firewall.

## HTTPS (Optional)

For production, point your DNS records at the server and run the HTTPS proxy profile so browser media APIs work in a secure context.

```bash
docker compose --profile https up -d nginx-proxy
```

See `.env.example` for the required `NGINX_DOMAIN` and `LETSENCRYPT_EMAIL` values.

## Project Structure

```
learning-and-assessment-portal/
├── frontend/              # React application
├── backend/               # Spring Boot API
│   src/main/java/com/miniprojects/learnandassessportal/
├── ai-proctoring-engine/  # Python AI proctoring service
├── document/              # Project documentation
└── docker-compose.yml     # Service orchestration
```

## Documentation

- [Project Documentation](document/PROJECT_DOCUMENTATION_2.md)
- [Role-Based Access](document/Role-Based-Access-and-Control.md)

## Contributing

1. Fork the repository.
2. Create a feature branch.
3. Commit your changes.
4. Push to the branch.
5. Open a pull request.

## License

MIT - see the [LICENSE](LICENSE) file for details.

## Author

**SHEIKABDULLAHPM**

## Support

Open an issue in the repository for questions or help.