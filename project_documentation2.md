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

The **Learning and Assessment Portal (LAP)** is a full-stack web platform that unifies **course delivery**, **coding assessments**, and **AI-powered proctoring** into a single system. It serves three roles:

- **Admin** — oversees the system, manages users, creates and assigns courses/assessments
- **Instructor** — manages course content, configures assessments, monitors live proctored exams
- **Student** — learns through structured modules, takes quizzes, appears for proctored coding exams

The AI proctoring engine analyzes webcam and audio streams in real time (YOLOv8, MediaPipe, DeepFace) to detect cheating. Violations stream instantly to the instructor dashboard via WebSocket.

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

**How it works:** The React SPA communicates with the Spring Boot backend through Nginx (which proxies `/api/*` and `/ws/*`). The backend orchestrates business logic, persists data in MySQL, and delegates computer vision tasks to the Python AI engine. All proctoring violations are pushed to the instructor dashboard in real time via STOMP WebSocket.

---

## 4. User Roles

| Role | Key Responsibilities |
|------|---------------------|
| **Admin** | Create courses & assessments, assign them to instructors, manage all user accounts, enroll/unenroll students |
| **Instructor** | Manage assigned course content (modules, lessons, quizzes), configure assessments (questions, slots, proctoring policy), monitor live sessions, review submissions |
| **Student** | Enroll in courses, learn via video/PDF/text lessons, take quizzes, book exam slots, attend proctored coding exams, view results |

---

## 5. Key Features

| Feature | Description |
|---------|-------------|
| **Course Management** | Structured learning with modules, video/PDF/text lessons, and auto-graded quizzes |
| **Coding Assessments** | Coding problems with public + hidden test cases, slot-based booking, JDoodle compilation |
| **AI Proctoring** | Real-time face verification (DeepFace), object detection (YOLOv8), head pose tracking (MediaPipe), audio analysis |
| **Live Monitoring** | WebSocket-driven dashboard — instructors see violations, approve sessions, send warnings, terminate exams |
| **Secure Exam Environment** | Fullscreen enforcement, tab-switch detection, keyboard blocking, copy-paste prevention, single-device login |
| **Automated Grading** | Code compiled via JDoodle API, test cases evaluated, scores calculated automatically |
| **Role-Based Access** | Granular permissions per role with JWT authentication and refresh token rotation |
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

### 6.2 Student Learning Flow

```mermaid
flowchart LR
    A[Admin creates course] --> B[Assigns to Instructor]
    B --> C[Instructor adds modules, lessons, quizzes]
    C --> D[Student enrolls]
    D --> E[Learns via video/PDF/text]
    E --> F[Takes module quiz]
    F --> G[Auto-graded, results shown]
```

### 6.3 Authentication Flow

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

```mermaid
flowchart TD
    A[Student clicks Start Exam] --> B[Camera & mic access granted]
    B --> C[Session created — PENDING_APPROVAL]
    C --> D[Instructor approves session]
    D --> E[AI Engine starts analysis loop]

    subgraph Frame["Frame Analysis"]
        F1[Capture webcam frame] --> F2[YOLOv8: detect phones, books, persons]
        F1 --> F3[MediaPipe: head pose, eye closure]
        F1 --> F4[DeepFace: face verification]
        F2 --> F5{Violation?}
        F3 --> F5
        F4 --> F5
        F5 -->|Yes| F6[Violation logged + WebSocket alert]
    end

    subgraph Audio["Audio Analysis"]
        A1[Capture audio chunk] --> A2[Noise, speech, multi-speaker detection]
        A2 --> A3{Violation?}
        A3 -->|Yes| F6
    end

    subgraph Security["Browser Security"]
        B1[Fullscreen enforcement]
        B2[Tab-switch detection]
        B3[Keyboard blocking]
        B4[Copy-paste prevention]
        B5[Heartbeat every 10s]
    end

    E --> Frame
    E --> Audio
    E --> Security
    Frame --> G{Student submits?}
    Audio --> G
    Security --> G
    G -->|Yes| H[Session COMPLETED]
    G -->|No - threshold breached| I[Session TERMINATED by instructor]
```

**Detection summary:**

| Violation | Severity | Detection Method |
|-----------|----------|-----------------|
| Mobile phone detected | CRITICAL | YOLOv8 |
| Multiple persons | CRITICAL | YOLOv8 |
| Face mismatch | HIGH | DeepFace (Facenet) |
| Looking away | MEDIUM | MediaPipe head pose |
| Eyes closed | MEDIUM | MediaPipe EAR |
| No person detected | HIGH | YOLOv8 |
| Multiple speakers | HIGH | Audio analysis |

---

## 8. Security

| Layer | Measures |
|-------|----------|
| **Authentication** | JWT (HMAC-SHA512) — 15-min access + 14-day refresh tokens; HttpOnly cookies; Google OAuth; BCrypt password hashing |
| **Authorization** | URL-based `requestMatchers`, `@PreAuthorize` with granular permissions, ownership validation |
| **Data** | Face embeddings encrypted with AES/GCM via JPA converter; HMAC-signed AI callbacks with nonce; rate limiting |
| **Exam** | Fullscreen API, tab-switch (Page Visibility API), keyboard blocking (Ctrl+S/P/F12), clipboard interception, DevTools detection, single-device login |

---

## 9. Technology Stack

| Layer | Technologies |
|-------|-------------|
| **Frontend** | React 19, Vite 7, React Router 7, TanStack Query 5, Tailwind CSS 4, Axios, STOMP/SockJS, Monaco Editor |
| **Backend** | Java 21, Spring Boot 3.5, Spring Security 6, Spring Data JPA, Spring WebSocket, MySQL 8, JJWT 0.12 |
| **AI Engine** | Python 3.11, Flask, Flask-SocketIO, YOLOv8, MediaPipe, DeepFace (Facenet), OpenCV, TensorFlow/PyTorch |
| **DevOps** | Docker & Docker Compose, Nginx reverse proxy, Gunicorn |

---

## 10. Quick Interview Summary

> "I built the **Learning and Assessment Portal** — a full-stack platform where educational institutions can deliver courses and conduct coding exams with AI proctoring. The system has three roles: **Admin** (creates and assigns), **Instructor** (manages content, monitors exams), and **Student** (learns, takes exams).
>
> The frontend is **React 19**, the backend is **Spring Boot 3.5** with JWT auth and WebSocket, and the AI proctoring engine uses **YOLOv8, MediaPipe, and DeepFace** to detect violations in real time — all streamed to the instructor dashboard without page refresh.
>
> The entire platform runs in **Docker containers** with a single `docker compose up` command. I implemented role-based access control, encrypted biometric storage, automated coding assessment via JDoodle, and a comprehensive secure exam environment with fullscreen enforcement, tab-switch detection, and keyboard blocking."

---

*Document generated in July 2026 — optimized for interview presentation*
