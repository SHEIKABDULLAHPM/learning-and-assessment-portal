# Learning and Assessment Portal — Interview-Ready Documentation

---

## 1. Problem Statement

Traditional online examination systems suffer from:

| Problem | Impact |
|---------|--------|
| Cheating during online exams | Unfair grading, compromised academic integrity |
| No real-time invigilation | Impersonation goes undetected |
| Fragmented tools | Learning, assessment, and monitoring handled separately |
| Manual coding assessment evaluation | Slow and inconsistent grading |
| No unified platform | Institutions juggle multiple disconnected systems |

---

## 2. Project Overview

The **Learning and Assessment Portal (LAP)** is a full-stack web platform that unifies **course delivery**, **coding assessments**, **AI-powered proctoring**, and **student profiles** into a single system. It serves three roles:

- **Admin** — oversees the system, manages users, creates and assigns courses/assessments, manages all CRUD operations
- **Instructor** — manages course content, configures assessments, monitors live proctored exams (AI or non-AI)
- **Student** — learns through structured modules, takes quizzes, appears for proctored coding exams, manages comprehensive profile with coding platform integrations

The AI proctoring engine analyzes webcam and audio streams in real time (YOLOv8, MediaPipe, DeepFace) to detect cheating. A multi-stage identity verification pipeline ensures the registered candidate is the one taking the exam. Violations stream instantly to the instructor dashboard via WebSocket.

---

## 3. System Architecture

```mermaid
flowchart TB
    subgraph Browser["Web Browser"]
        SPA["React SPA"]
    end

    subgraph Docker["Docker Network"]
        direction TB
        Nginx["Nginx Reverse Proxy"]
        FE["Frontend (React + Nginx)\n:3000"]
        BE["Backend (Spring Boot)\n:8081"]
        AI["AI Proctoring Engine (Python)\n:5000 (internal)"]
        DB[("MySQL 8\n:3307")]
    end

    SPA -->|HTTP / WebSocket| Nginx
    Nginx -->|Static files| FE
    Nginx -->|/assessment/api/*| BE
    Nginx -->|/assessment/ws/*| BE
    BE -->|JPA| DB
    BE <-->|HTTP /api/ai/*| AI
    AI -->|Violation callbacks| BE
    BE -->|WebSocket topics| SPA
```

**How it works:** The React SPA communicates with the Spring Boot backend through Nginx (which proxies `/assessment/api/*` and `/assessment/ws/*`). The backend orchestrates business logic, persists data in MySQL, and delegates computer vision tasks to the Python AI engine. External API integrations (LeetCode, GitHub, LinkedIn) are proxied through the backend. All proctoring violations are pushed to the instructor dashboard in real time via STOMP WebSocket.

---

## 4. User Roles

| Role | Key Responsibilities |
|------|---------------------|
| **Admin** | Create courses & assessments, assign them to instructors, manage all user accounts, enroll/unenroll students, direct CRUD for courses/assessments |
| **Instructor** | Manage assigned course content (modules, lessons, quizzes), configure assessments (questions, slots, proctoring policy), monitor live sessions (AI/non-AI), review submissions, approve/reject sessions |
| **Student** | Enroll in courses, learn via video/PDF/text lessons, take quizzes, book exam slots, attend proctored coding exams, view results, manage full profile with coding platform integrations, view learning/assessment/proctoring dashboards and achievements |

---

## 5. Key Features

| Feature | Description |
|---------|-------------|
| **Course Management** | Structured learning with modules, video/PDF/text lessons, and auto-graded quizzes |
| **Coding Assessments** | Coding problems with public + hidden test cases, slot-based booking, JDoodle compilation |
| **AI Proctoring** | Multi-stage identity verification (face capture → Laplacian quality check → DeepFace Facenet registration → synchronous + async continuous face matching), object detection (YOLOv8), head pose tracking (MediaPipe), audio analysis |
| **Identity Verification** | 8-frame best-shot capture, Laplacian variance blur detection, DeepFace Facenet embedding extraction, cosine similarity matching (threshold 0.55), continuous re-verification every Nth frame |
| **Profile Module** | Tabbed UI: Basic Info (editable personal/academic/professional fields), Coding Profiles (LeetCode rating/solved, GitHub repos/contributions, LinkedIn URL), Dashboard tabs (learning progress, assessment stats, proctoring history, achievements with badges), Account Settings (password, notifications, sessions) |
| **Coding Platform Integration** | LeetCode GraphQL API (rating, rank, contest rating, problems solved by difficulty), GitHub REST API (public repos, followers, contributions, pinned repos), LinkedIn profile URL |
| **Live Monitoring** | WebSocket-driven dashboard — instructors see violations, approve sessions, send warnings, terminate exams; AI mode shows webcam feed + screen feed + violations/risk/badges; Non-AI mode hides AI-specific UI |
| **Secure Exam Environment** | Fullscreen enforcement, tab-switch detection, keyboard blocking, copy-paste prevention, single-device login |
| **Admin CRUD** | Dedicated management pages for courses and assessments with create/edit/delete modals |
| **Automated Grading** | Code compiled via JDoodle API, test cases evaluated, scores calculated automatically |
| **Role-Based Access** | Granular permissions per role with JWT authentication and refresh token rotation; course/assessment creation restricted to ADMIN only |
| **Docker Deployment** | All services run in containers — single `docker compose up` command |

---

## 6. Application Workflow

### 6.1 End-to-End Assessment Flow

```mermaid
flowchart TD
    A[Admin creates assessment] --> B[Admin assigns to Instructor]
    B --> C[Instructor adds questions, creates slots, configures proctoring policy]
    C --> D[Student books a slot]
    D --> E[Student attends proctored exam]
    E --> F[Code compiled via JDoodle]
    F --> G[Test cases evaluated]
    G --> H[Result generated]
    H --> I{Code review eligible?}
    I -->|Yes| J[Instructor reviews and provides feedback]
    I -->|No| K[Done]
```

### 6.2 Admin Course/Assessment CRUD

```mermaid
flowchart LR
    A[Admin Dashboard] --> B{Manage?}
    B -->|Courses| C[/admin/courses/manage\]
    B -->|Assessments| D[/admin/assessments/manage\]
    C --> E[Table view with create/edit/delete modals]
    D --> F[Table view with create/edit/delete modals]
    E --> G[Assign to Instructor]
    F --> G
```

### 6.3 Student Learning Flow

```mermaid
flowchart LR
    A[Admin creates course] --> B[Assigns to Instructor]
    B --> C[Instructor adds modules, lessons, quizzes]
    C --> D[Student enrolls]
    D --> E[Learns via video/PDF/text]
    E --> F[Takes module quiz]
    F --> G[Auto-graded, results shown]
```

### 6.4 Profile Module Flow

```mermaid
flowchart TD
    A[Profile Page] --> B{Select Tab}
    B -->|Basic Info| C[Edit personal details,\nacademic info (student),\nprofessional info (instructor/admin)]
    B -->|Coding Profiles| D[Connect LeetCode username,\nGitHub username, LinkedIn URL]
    D --> E[Refresh LeetCode stats\nvia GraphQL API]
    D --> F[Refresh GitHub stats\nvia REST API]
    B -->|Dashboard Tabs| G[Student only]
    G --> H[Learning: enrolled, completed, progress %]
    G --> I[Assessment: taken, avg score, pass rate]
    G --> J[Proctoring: violations, compliance score]
    G --> K[Achievements: streaks, badges, completed]
    B -->|Account Settings| L[Change password,\nnotification prefs,\nsessions management]
```

### 6.5 Authentication Flow

```mermaid
flowchart TD
    A[User opens app] --> B[Select role & login]
    B --> C{Credentials valid?}
    C -->|No| D[Error message]
    D --> B
    C -->|Yes| E[JWT issued — access + refresh tokens]
    E --> F{Role-based redirect}
    F -->|Admin| G[/admin/*]
    F -->|Instructor| H[/instructor/*]
    F -->|Student| I[/student/*]
```

---

## 7. AI Proctoring Process

### 7.1 Identity Verification Pipeline (Pre-Exam)

```mermaid
flowchart TD
    A[Student clicks Start Setup] --> B[Webcam + screen share initialized]
    B --> C[800ms camera stabilization delay]
    C --> D[Capture 8 frames at 250ms intervals]
    D --> E[For each frame: assess quality]
    E --> F[Quality check: Laplacian variance blur detection,\nbrightness (min 10/255),\ncenter-region brightness]
    F --> G[Score & pick best frame]
    G --> H{Has frame?}
    H -->|No| I[FACE_CAPTURE_FAILED]
    H -->|Yes| J{Quality OK?}
    J -->|No| K[Send warning to user,\nproceed anyway]
    J -->|Yes| L[Send frame to backend]
    K --> L
    L --> M[Backend forwards to Python\n/api/ai/register_face]
    M --> N[Python: DeepFace Facenet\nget_embedding_with_confidence]
    N --> O{Face detected?}
    O -->|No| P[Return 422 FACE_NOT_DETECTED]
    O -->|Yes| Q[Store reference embedding\nin analyzer + session_store]
    Q --> R[Return 200 with\nidentityVerified + confidence]
    P --> S[Backend propagates error code\nto frontend]
    S --> T[User sees error + guidance]
    T --> U[User retries]
    U --> D
    R --> V[Frontend shows verified status]
    V --> W[Session → PENDING_APPROVAL]
```

### 7.2 Continuous Identity Verification (During Exam)

```mermaid
flowchart TD
    A[Frame captured every 800ms] --> B[Sent to backend /analyze-frame]
    B --> C[Backend forwards to\nPython /api/ai/analyze_frame]
    C --> D{Frame skipped?\n(FRAME_SKIP=3)}
    D -->|Skipped| E[Return early]
    D -->|Not skipped| F[Decode frame]
    F --> G[Get current embedding\nvia DeepFace]
    G --> H[Compare with reference\nembedding via cosine similarity]
    H --> I[Return identityMatch,\nidentityVerified,\nidentityConfidence]
    I --> J[Backend checks identityMatch]
    J -->|identityMatch=false| K[Create IDENTITY_MISMATCH violation\n→ WebSocket alert to instructor]
    J -->|identityMatch=true| L[No violation]
    K --> M[Async analysis also runs:]
    M --> N[YOLOv8: phones, persons]
    M --> O[MediaPipe: head pose, gaze]
    M --> P[DeepFace: face verify]
    N --> Q{Violations?}
    O --> Q
    P --> Q
    Q -->|Yes| R[HTTP callback to backend\n→ violation stored + WebSocket alert]
```

### 7.3 Instructor Monitoring (AI vs Non-AI)

```mermaid
flowchart TD
    A[Instructor opens Monitor Dashboard] --> B{Proctoring mode?}
    B -->|AI-proctored| C[Show webcam feed + screen feed]
    C --> D[Show AI violations / risk score / badges]
    B -->|Non-AI proctored| E[Hide AI-specific UI]
    E --> F[Show only feeds enabled\nby proctoring policy]
    F --> G{webcamMonitoring?}
    G -->|Yes| H[Show webcam feed]
    G -->|No| I[Hide webcam feed]
    F --> J{screenMonitoring?}
    J -->|Yes| K[Show screen feed]
    J -->|No| L[Hide screen feed]
    C --> M[Grid auto-adjusts 2-col / 1-col / hidden]
    H --> M
    K --> M
```

### 7.4 Violation Detection Summary

| Violation | Severity | Detection Method |
|-----------|----------|-----------------|
| Mobile phone detected | CRITICAL | YOLOv8 |
| Multiple persons | CRITICAL | YOLOv8 |
| Face mismatch | HIGH | DeepFace Facenet (cosine similarity < 0.55) |
| Looking away | MEDIUM | MediaPipe head pose (> 20°) |
| Eyes closed | MEDIUM | MediaPipe EAR (< 0.25 for 4+ frames) |
| No person detected | HIGH | YOLOv8 (3+ consecutive frames) |
| No face detected | MEDIUM | DeepFace confidence < 0.15 |
| Multiple speakers | HIGH | Audio analysis |
| Tab switch | HIGH | Page Visibility API |
| Screen scope violation | MEDIUM | getDisplayMedia displaySurface |

---

## 8. Security

| Layer | Measures |
|-------|----------|
| **Authentication** | JWT (HMAC-SHA512) — 15-min access + 14-day refresh tokens; HttpOnly cookies; Google OAuth; BCrypt password hashing |
| **Authorization** | URL-based `requestMatchers`, `@PreAuthorize` with granular permissions, ownership validation, course/assessment creation restricted to ADMIN |
| **Data** | Face embeddings encrypted with AES/GCM via JPA converter; HMAC-signed AI callbacks with nonce; rate limiting |
| **Exam** | Fullscreen API, tab-switch (Page Visibility API), keyboard blocking (Ctrl+S/P/F12), clipboard interception, DevTools detection, single-device login |
| **Framework** | CSRF protection, CORS whitelist, HTTPS enforcement, secure HTTP-only cookies, input validation, parameterized queries (JPA) |

---

## 9. Technology Stack

| Layer | Technologies |
|-------|-------------|
| **Frontend** | React 19, Vite 7, React Router 7, TanStack Query 5, Tailwind CSS 4, Axios, STOMP/SockJS, Monaco Editor, Lucide React icons |
| **Backend** | Java 21, Spring Boot 3.5, Spring Security 6, Spring Data JPA, Spring WebSocket, MySQL 8, JJWT 0.12, JDoodle API |
| **AI Engine** | Python 3.11, Flask, Flask-SocketIO, YOLOv8 (Ultralytics), MediaPipe (Face Mesh), DeepFace (Facenet), OpenCV, TensorFlow/PyTorch |
| **DevOps** | Docker & Docker Compose, Nginx reverse proxy, Gunicorn (eventlet) |
| **External APIs** | LeetCode GraphQL (profile stats), GitHub REST API (user/events/repos), LinkedIn (profile URL) |
| **Code Quality** | ESLint (frontend), Spring Boot Actuator (backend health) |

---

## 10. Quick Interview Summary

> "I built the **Learning and Assessment Portal** — a full-stack platform where educational institutions can deliver courses, conduct coding exams with AI proctoring, and manage comprehensive student profiles. The system has three roles: **Admin** (creates/assigns), **Instructor** (manages content, monitors exams), and **Student** (learns, takes exams, manages profile with coding platform integration).
>
> The frontend is **React 19**, the backend is **Spring Boot 3.5** with JWT auth and WebSocket, and the AI proctoring engine uses **YOLOv8, MediaPipe, and DeepFace (Facenet)** for multi-stage identity verification and real-time violation detection. I built a robust identity verification pipeline: the frontend captures 8 frames using Laplacian variance for blur detection, sends the best frame to DeepFace for embedding extraction, and continuously verifies identity during the exam via synchronous cosine similarity checks every Nth frame plus async DeepFace verification. Violations from all three layers (YOLO, MediaPipe, DeepFace) stream to the instructor dashboard via WebSocket without page refresh.
>
> I also implemented a **comprehensive profile module** with LeetCode, GitHub, and LinkedIn integration, student dashboard analytics (learning progress, assessment stats, proctoring history, achievements with badges), and a full admin CRUD interface. The entire platform runs in **Docker containers** with a single `docker compose up` command."

---

*Document generated in July 2026 — optimized for interview presentation*
