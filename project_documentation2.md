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

The AI proctoring engine analyzes webcam and audio streams in real time (YOLOv8, MediaPipe, DeepFace) to detect cheating. A multi-stage identity verification pipeline (face capture → quality assessment → DeepFace embedding → confidence scoring) verifies the student before the exam and continuously re-verifies throughout the assessment. Violations stream instantly to the instructor dashboard via WebSocket.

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
| **AI Proctoring** | Multi-stage identity verification: face capture (8-frame sampling, Laplacian blur detection), DeepFace Facenet embedding extraction, confidence-based matching (0.55 threshold). Continuous re-verification during exam via synchronous cosine similarity check on every analyzed frame plus async DeepFace verification. Combined with YOLOv8 object detection, MediaPipe head-pose tracking, and audio analysis |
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

### 7.1 Identity Verification Pipeline

Before the exam begins, the system verifies the student's identity through a multi-stage pipeline:

```mermaid
flowchart TD
    subgraph Capture["1. Face Capture (Browser)"]
        C1[Start webcam] --> C2[Stabilize 800ms for auto-exposure]
        C2 --> C3[Capture 8 frames at 250ms intervals]
        C3 --> C4[Assess each frame: brightness + Laplacian variance]
        C4 --> C5[Score and select best frame]
        C5 --> C6{Quality acceptable?}
        C6 -->|Yes| C7[Send to backend]
        C6 -->|No| C8[Issue warning, send anyway]
        C7 --> C8
    end

    subgraph Backend["2. Backend Registration"]
        B1[Receive frame] --> B2[Save as reference in DB]
        B2 --> B3[Forward to Python AI Engine]
    end

    subgraph AIEngine["3. AI Engine (Python)"]
        P1[Decode base64 frame] --> P2[DeepFace Facenet: detect face]
        P2 --> P3{Face detected?}
        P3 -->|No| P4[Return 422 FACE_NOT_DETECTED]
        P3 -->|Yes| P5[Extract 128-dim embedding]
        P5 --> P6[Normalize L2]
        P6 --> P7[Store as reference embedding]
        P7 --> P8[Return faceConfidence + identityVerified]
    end

    subgraph Result["4. Result"]
        R1{Backend response}
        R1 -->|Verified| R2[Session PENDING_APPROVAL]
        R1 -->|FACE_NOT_DETECTED| R3[Show user guidance]
        R1 -->|Confidence below threshold| R4[Retry identity check]
        R3 --> R5[User adjusts lighting/position]
        R5 --> Capture
        R4 --> Capture
    end

    Capture --> Backend
    Backend --> AIEngine
    AIEngine --> Result
```

**Key details:**
- **Blur detection:** Laplacian variance (sum of absolute 4-neighbor differences) — replaces unreliable contrast-based heuristics
- **Embedding model:** DeepFace Facenet (128-dim, L2-normalized)
- **Registration threshold:** Face detection confidence >= 0.55 (`FACE_REGISTRATION_CONFIDENCE_THRESHOLD`)
- **Error propagation:** Python 422 responses are caught by the Java `HttpClientErrorException` handler, body is parsed, and error codes (`FACE_NOT_DETECTED`) propagate to the frontend without misleading "AI_SERVICE_UNAVAILABLE" messages

### 7.2 Continuous Identity Verification (During Exam)

```mermaid
flowchart TD
    subgraph Sync["Synchronous Path (every analyzed frame)"]
        S1[Frontend sends frame every 800ms] --> S2[Backend forwards to Python]
        S2 --> S3[Python decodes frame]
        S3 --> S4{Frame count % 3 == 0?}
        S4 -->|No - skip| S5[Return throttled response]
        S4 -->|Yes| S6[Get embedding via DeepFace]
        S6 --> S7[Cosine similarity vs reference embedding]
        S7 --> S8{Similarity >= 0.55?}
        S8 -->|No| S9[Return identityMatch=false]
        S8 -->|Yes| S10[Return identityMatch=true]
        S9 --> S11[Backend creates IDENTITY_MISMATCH violation]
        S11 --> S12[WebSocket alert to instructor]
    end

    subgraph Async["Asynchronous Path (full analysis)"]
        A1[Python submits async ThreadPool task] --> A2[YOLOv8: objects + person count]
        A1 --> A3[FaceVerifier.verify: deep comparison]
        A1 --> A4[HeadPoseTracker: gaze + eyes]
        A2 --> A5{Violation?}
        A3 --> A5
        A4 --> A5
        A5 -->|Yes| A6[HTTP callback to backend]
        A6 --> A7[Violation stored + WebSocket alert]
    end

    S3 --> Sync
    S3 --> Async
```

**Dual-path design:** The synchronous path provides immediate per-frame identity checking (returns `identityMatch`/`identityVerified` in the HTTP response). The async path runs the full YOLOv8 + DeepFace + MediaPipe pipeline and reports violations via callback. This ensures no verification gaps.

### 7.3 Exam Analysis Loop

```mermaid
flowchart TD
    A[Student clicks Start Exam] --> B[Camera & mic access granted]
    B --> C[Identity verification: capture → DeepFace → match]
    C --> D{Identity verified?}
    D -->|No| E[Show error + guidance, retry]
    E --> B
    D -->|Yes| F[Session created — PENDING_APPROVAL]
    F --> G[Instructor approves session]
    G --> H[AI Engine starts analysis loop]

    subgraph Frame["Frame Analysis"]
        F1[Capture webcam frame every 800ms] --> F2[Sync face match]
        F1 --> F3[YOLOv8: detect phones, books, persons]
        F1 --> F4[MediaPipe: head pose, eye closure]
        F1 --> F5[Async DeepFace: face verification]
        F2 --> F6{Violation?}
        F3 --> F6
        F4 --> F6
        F5 --> F6
        F6 -->|Yes| F7[Violation logged + WebSocket alert]
    end

    subgraph Audio["Audio Analysis"]
        A1[Capture audio chunk] --> A2[Noise, speech, multi-speaker detection]
        A2 --> A3{Violation?}
        A3 -->|Yes| F7
    end

    subgraph Security["Browser Security"]
        B1[Fullscreen enforcement]
        B2[Tab-switch detection]
        B3[Keyboard blocking]
        B4[Copy-paste prevention]
        B5[Heartbeat every 10s]
    end

    H --> Frame
    H --> Audio
    H --> Security
    Frame --> I{Student submits?}
    Audio --> I
    Security --> I
    I -->|Yes| J[Session COMPLETED]
    I -->|No - threshold breached| K[Session TERMINATED by instructor]
```

### 7.4 Model Warmup

To avoid 30-60 second delays on the first real request (DeepFace model download from GitHub), the AI engine runs an asynchronous warmup at startup:

1. **`FaceVerifier.ensure_ready()`** — calls `DeepFace.build_model("Facenet")` to download/load `facenet_weights.h5` (~100 MB)
2. **`YOLODetector.ensure_loaded()`** — loads YOLOv8n.pt
3. **Synthetic face inference** — runs `get_embedding_with_confidence()` on a generated face-like pattern (skin oval + eye circles + mouth arc) instead of a blank black frame, ensuring the full inference graph is compiled

### 7.5 Detection Summary

| Violation | Severity | Detection Method | Trigger |
|-----------|----------|-----------------|---------|
| Mobile phone detected | CRITICAL | YOLOv8 | Object confidence > 0.35 |
| Multiple persons | CRITICAL | YOLOv8 | Person count > 1 |
| Face mismatch | HIGH | DeepFace Facenet (cosine similarity) | Similarity < 0.55 |
| Identity not verified | HIGH | DeepFace registration confidence | Detection confidence < 0.55 |
| No person detected | HIGH | YOLOv8 | Person missing for 3+ consecutive frames |
| Looking away | MEDIUM | MediaPipe head pose | Deviation > 20° for 15+ frames |
| Eyes closed | MEDIUM | MediaPipe EAR | EAR < 0.25 for 4+ consecutive frames |
| Suspicious absence | HIGH | Combined YOLOv8 + behavior analysis | No person for 6+ frames |
| Prolonged gaze deviation | MEDIUM | HeadPoseTracker behavior analysis | Looking away for 10+ events |
| Multiple speakers | HIGH | Audio noise detection | Speech/speaker count > threshold |

---

## 8. Security

| Layer | Measures |
|-------|----------|
| **Authentication** | JWT (HMAC-SHA512) — 15-min access + 14-day refresh tokens; HttpOnly cookies; Google OAuth; BCrypt password hashing |
| **Authorization** | URL-based `requestMatchers`, `@PreAuthorize` with granular permissions, ownership validation |
| **Data** | Face embeddings encrypted with AES/GCM via JPA converter; HMAC-signed AI callbacks with nonce; rate limiting |
| **Exam** | Fullscreen API, tab-switch (Page Visibility API), keyboard blocking (Ctrl+S/P/F12), clipboard interception, DevTools detection, single-device login, pre-exam identity verification via DeepFace Facenet, continuous identity re-verification during exam (synchronous cosine similarity + async DeepFace) |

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
> Identity verification is a multi-stage pipeline: the browser captures 8 frames, assesses them with Laplacian blur detection, sends the best to the AI engine for DeepFace Facenet embedding extraction, and matches against a reference embedding with a 0.55 cosine similarity threshold. During the exam, every analyzed frame is synchronously checked for identity match, plus a full async verification runs in the background. Python 4xx errors propagate cleanly through the Java backend instead of being swallowed as generic failures.
>
> The entire platform runs in **Docker containers** with a single `docker compose up` command. I implemented role-based access control, encrypted biometric storage, automated coding assessment via JDoodle, and a comprehensive secure exam environment with fullscreen enforcement, tab-switch detection, and keyboard blocking."

---

*Document generated in July 2026 — optimized for interview presentation*
