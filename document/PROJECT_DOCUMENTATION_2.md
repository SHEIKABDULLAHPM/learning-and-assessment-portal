# Learning and Assessment Portal — Complete Project Documentation

---

## 1. Project Title

**Learning and Assessment Portal (LAP)**  
An AI-powered online learning and examination platform with real-time proctoring.

---

## 2. Project Overview

The Learning and Assessment Portal is a full-stack web application designed for educational institutions to deliver online courses, conduct coding, MCQ, and Linux assessments, and monitor exams through AI-based proctoring. The platform supports three user roles — **Admin**, **Instructor**, and **Student** — each with distinct responsibilities and access levels.

Students can enroll in courses, learn through structured modules (videos, PDFs, text lessons), take quizzes, and appear for **coding, MCQ, or Linux task assessments** in a secure, proctored environment. Instructors manage course content, create assessments (with configurable pass marks, negative marking, and per-attempt question draws), set proctoring policies, and monitor live exam sessions. The Admin oversees the entire system — managing users, assigning courses/assessments to instructors, and controlling enrollments. Lesson completion is persisted server-side, so a student's course progress follows them across devices.

The AI Proctoring Engine continuously analyzes webcam frames and audio to detect suspicious behavior such as multiple faces, phone usage, face mismatch, looking away, and background speech. All violations are logged in real-time and reported to the instructor monitoring dashboard via WebSocket.

---

## 3. Problem Statement

Traditional examination systems face several critical challenges:

| Problem | Impact |
|---|---|
| **Cheating during online exams** | Unfair grading, compromised academic integrity |
| **No real-time invigilation** | Impersonation and unauthorized assistance go undetected |
| **Manual course management** | Instructors spend excessive time on administrative tasks |
| **No unified platform** | Separate tools for learning, assessment, and monitoring |
| **Coding assessments lack automation** | Manual evaluation is slow and inconsistent |
| **Scalability issues** | On-premise solutions cannot handle large student volumes at once |

There is a need for a single, unified platform that combines course delivery, automated assessments (coding, MCQ, Linux), and AI-powered proctoring with real-time monitoring — all in one place.

---

## 4. Proposed Solution

The Learning and Assessment Portal provides an all-in-one solution:

- **Centralized course management** where Admins create courses and assign them to Instructors
- **Interactive learning** with video, PDF, and text-based lessons organized into modules
- **Automated assessments in three formats** — coding (isolated Judge0 compilation + visible/hidden test cases), MCQ (auto-graded with optional negative marking), and Linux task labs (real per-student Docker terminals graded by state-based verifier scripts)
- **AI-powered proctoring** using computer vision (YOLOv8, MediaPipe, DeepFace/Facenet) to detect cheating in real-time
- **Live monitoring dashboard** where instructors see all active exam sessions, violations, and student activity
- **Role-based access control** ensuring each user type has only the permissions they need
- **Docker-based deployment** for easy setup and scaling

---

## 5. Objectives

1. **Build a secure online examination platform** with real-time AI proctoring
2. **Automate assessment evaluation** — isolated Judge0 compilation + hidden test cases for coding, auto-graded MCQ with optional negative marking, and verifier-script-graded Linux tasks
3. **Provide structured course delivery** with modular lessons, quizzes, and progress tracking
4. **Enable live monitoring** of exam sessions with instant violation alerts
5. **Implement role-based access** with clear separation of Admin, Instructor, and Student responsibilities
6. **Ensure data security** through JWT authentication, encrypted storage, and secure API communication
7. **Package everything in Docker** for one-command deployment

---

## 6. Key Features

| Feature | Description |
|---|---|
| **Course Management** | Admin creates courses; Instructors manage content (modules, lessons, quizzes) |
| **Assessments (Coding / MCQ / Linux)** | Admin or Instructors create assessments; Instructors manage questions (coding problems, MCQs, Linux tasks), slots, grading, and proctoring policy for their assigned assessments |
| **AI Proctoring** | Real-time face verification, object detection, head pose tracking, audio analysis |
| **Live Monitoring** | Instructor dashboard shows active sessions, violations, and student actions |
| **Secure Exam Environment** | Fullscreen enforcement, keyboard blocking, tab-switch detection, copy-paste prevention |
| **Automated Grading** | Coding compiled/executed on self-hosted Judge0 with hidden test cases; MCQ auto-graded with configurable negative marking; Linux tasks graded by hidden verifier scripts |
| **Role-Based Access** | Admin, Instructor, and Student each have tailored permissions |
| **File Upload** | Bulk CSV upload for course content, assessment questions (two-step parse-then-import with a no-save preview), and practice problems |
| **Google OAuth Login** | Single sign-on with Google accounts |
| **WebSocket Notifications** | Real-time violation alerts and proctoring events |
| **Docker Deployment** | One-command setup with docker-compose |
| **Profile Module** | Comprehensive user profiles with academic/professional fields, avatar upload, and coding profile integration (LeetCode, GitHub, LinkedIn) |
| **Student Dashboards** | Role-specific dashboards for learning progress, assessment history, proctoring stats, and achievements/badges |
| **Admin CRUD Pages** | Dedicated admin interface for creating/editing/deleting courses, assessments, and users with modal forms |
| **AI/Non-AI Proctoring Split** | Per-assessment webcam and screen monitoring toggles; non-AI mode retains browser security controls without AI analysis |
| **AI Identity Verification** | Three-tier identity chain: profile photo (authoritative) -> live capture (hard gate, cosine similarity >= 0.45) -> continuous matching during the exam; robust detection recovery ladder (mediapipe -> opencv -> CLAHE -> upscale); improved error propagation from AI engine |
| **Practice Submissions** | Persistent storage of coding practice attempts with status tracking, test case evaluation, and score computation |
| **Rejoin Feature** | Instructor can allow students to rejoin terminated sessions; blocked rejoin for critical violations |
| **Single-Session + Desktop-Only Exam** | In-memory **ActiveSessionRegistry** (userId to epoch) enforces one active session per user; access tokens carry a `sessEpoch` claim; `DesktopOnlyGate` + `useIsDesktop` restrict exam pages to desktop devices |
| **Threshold Calibration (0.45)** | FaceNet match threshold relaxed 0.70 to 0.45 across engine, backend (`proctoring.identity-confidence-threshold`), and frontend so genuine students are reliably verified; detection recovery ladder keeps identity matching strict |
| **Randomized Per-Student Questions** | Seeded per-student shuffle of question order for MCQ/Linux/mixed assessments (sections stay grouped); coding uses the seeded 1 EASY + 1 MEDIUM draw; the instructor report only shows the questions each student was actually given |
| **Assessment Result Settings** | Per-assessment `passMarks`, `negativeMarking` (0–100, % of a question's marks deducted per **wrong** MCQ answer — unanswered questions get **no** deduction), `marksPerQuestion` (Total Marks = Questions per Attempt × Marks per Question for MCQ/Linux; coding Total Marks + Questions per Attempt are configurable with auto-derived marks per question), `partialCredit` (fixed marks awarded for a PARTIAL grading outcome), `questionCount` (per-attempt random draw from the whole bank; blank = present every question / legacy coding draw), `attemptLimit`, `resultVisibility` (IMMEDIATE/MANUAL + publish) — proctoring details and per-question source/score are always shown |
| **Violation Evidence Capture** | Capture-on-violation snapshots the latest webcam + screen frames into `screenshotData` (evidence images shown on the instructor report) |
| **Server-Persisted Lesson Progress** | `lesson_progress` table (migration V029 + runtime schema guard) + `LessonProgressService`/`Controller`; the course player syncs completion server-side with localStorage as an offline fallback that converges |
| **Server-Enforced Module Unlock** | Sequential module unlock enforced in the backend (`assertModuleUnlocked` 403 gate + locked-module lesson stripping in `ModuleController`); the player-side lock UI is UX only |
| **Resizable Linux Workspace** | The Linux exam terminal defaults to ~55% of the pane with a drag handle (25–75%) and auto-re-fit via xterm ResizeObserver |
| **Deduplicated AI Monitoring** | Consecutive-frame + person-box IoU merging reduce single-frame false-positive violation bursts |
| **Instructor Assessment Report** | Per-student report with questions + submissions + expected test cases + proctoring violations with evidence |
| **Mixed Question Types** | Each assessment question carries an explicit `question_type` — **SINGLE_ANSWER**, **MULTIPLE_ANSWER** (order-insensitive set match), or **FILL_BLANK** (case-insensitive; `correctAnswer` may be a JSON array of accepted answers) — so single, multiple, and fill-in-the-blank questions can coexist in one assessment with a type-specific answer UI |
| **Standardized Scoring Model** | Answered = Total − Not Answered (derived, never counted independently) and Wrong = Answered − Correct; the raw-marks breakdown mirrors `scoreLatestSubmissions` exactly (correct = 100% of marks, wrong MCQ = −`negativeMarking`% of marks, partial coding = `partialCredit`% of marks, unanswered = no deduction); the result summary shows Correct / Wrong / Answered / Not Answered / Bookmarked + a Passed/Failed status |
| **Two-Step Bulk Upload** | Assessment question CSV import is parse-then-import: row-level validation, duplicate detection (within the file and against the question bank), and a **no-save preview endpoint** (`POST /assessments/{id}/questions/upload-csv/preview`) before anything is written |
| **Non-AI Webcam Monitoring** | Webcam Monitoring stays configurable when AI proctoring is off — frames are streamed to the instructor's live monitor but never AI-analyzed; only camera-required, microphone-required, and audio monitoring are force-disabled for non-AI exams |
| **Live Frame Readiness** | `FrameCacheService` records a timestamp with every cached frame; the monitor's Cam/Screen readiness is derived from actual frame flow (webcam 6 s / screen 20 s staleness thresholds) instead of stale creation-time flags — disconnected streams hide their feed and recover automatically |
| **Judge0 Sandbox Reliability** | Production images use a custom `judge0-cgv2` build: isolate sandbox id is `% 100` (the stock `% 2147483647` broke every submission once ids crossed 100), cgroup-v2 isolate mode, and a root sudoers entry — Java/Python submissions are reliably Accepted |
| **AI Capacity Admission (20 concurrent)** | Single-backend production hardening: DB-enforced `ai_capacity_leases` (migration V034) admits at most **20 concurrent AI-proctored students** via an atomic `INSERT…SELECT (SELECT COUNT(*)) < 20`; overflow returns 503; leases are refreshed by heartbeat, released on every terminal path (engine `stop_proctoring` + lease delete), and swept by a 60 s reconcile job; timezone standardized to Asia/Kolkata |
| **Attempt Lifecycle Records** | Every exam attempt is a first-class `assessment_attempts` row (migration V035): attempt number, booking ref, full lifecycle timestamps (`CREATED → ELIGIBLE → STARTED → IN_PROGRESS → SUBMITTED → EVALUATING → COMPLETED`, terminal branches ABANDONED/TERMINATED/INVALIDATED/EXPIRED), a **frozen per-attempt question set** (`question_set_json` persisted at exam open so refresh/reconnect/report all see identical questions), device/session-token binding for the single-device lock, and a `parent_attempt_id` chain — reattempts **preserve** prior attempts instead of deleting results/submissions |
| **Instructor Time Extensions** | Instructors grant per-student or **slot-wide** (all active attempts in a time window) deadline extensions from Student Allocations or Live Monitoring; each grant is an immutable `time_extensions` audit row (original deadline, minutes, reason, granter, scope INDIVIDUAL/SLOT), the attempt's `effective_deadline_at` drives auto-submit/expiry, and extension history is viewable per student or per slot |
| **Centralized Execution Architecture** | All code/task executions flow through an `execution_jobs` queue (migration V036) managed by `ExecutionSchedulerService`: jobs are routed by assessment kind to **6 isolated pools** (PROGRAMMING/LINUX/WEB_STATIC/WEB_DYNAMIC/ML/NETWORKING) with per-pool semaphore concurrency limits, SHA-256 idempotency keys (no duplicate executions), lifecycle validation before execution AND before result persistence, student-vs-infrastructure error classification with bounded retries, stuck-job recovery sweeps, WebSocket status topics, and job cancellation on finish/terminate/expiry to free pool capacity |

---

## 7. System Modules

```mermaid
flowchart TB
    subgraph LAP["Learning and Assessment Portal"]
        direction TB
        PM["Profile Module<br/>{Personal Info · Academic Fields · Coding Profiles<br/>LeetCode · GitHub · LinkedIn · Dashboards · Achievements}"]
        CM["Course Management<br/>{Create/Edit · Modules · Lessons · Quizzes · Bulk Upload · Enrollments}"]
        AE["Assessment Engine<br/>{Create · Mixed Question Types · Two-Step CSV Import<br/>Slots · Booking · Attempt Lifecycle · Time Extensions<br/>Standardized Grading · Execution Jobs · Results · Code Review}"]
        PE["Proctoring Engine<br/>{Face Verify · Object Det · Head Pose · Audio · Violations · Monitoring<br/>AI/Non-AI Split · Webcam/Screen Toggles · Rejoin}"]
        AP["Admin Panel<br/>{User Mgmt · Course/Assessment CRUD · Assignments · Enrollments}"]
    end
    subgraph AI["AI Proctoring Engine (YOLOv8 + MediaPipe + DeepFace + Audio Analysis)"]
    end
    subgraph AUTH["Authentication & Security (JWT + Google OAuth + Role-Based Access)"]
    end
    LAP --- AI
    LAP --- AUTH
```

### 7.1 Course Management Module
- CRUD operations for courses, modules, lessons, and quizzes
- CSV bulk upload for course content
- Supports video (YouTube), PDF, and text-based lessons
- Auto-graded quizzes with randomized questions

### 7.2 Assessment Engine Module
- Three assessment formats: **coding** (Monaco editor + Judge0 execution), **MCQ** (auto-graded options, optional negative marking), and **Linux** (per-student Docker terminal + state-based verifier scripts)
- Slot-based booking system for scheduling
- Code compilation via self-hosted **Judge0 CE** (supports Java, Python, C++, etc.)
- Visible + hidden test cases for fair evaluation; wrong MCQ answers deduct configurable negative marking (percentage floor at 0)
- Configurable per-attempt question count (seeded random draw per student) and question randomization for all assessment kinds
- **Mixed question types**: SINGLE_ANSWER / MULTIPLE_ANSWER / FILL_BLANK can coexist in one assessment, each with a type-specific answer UI and matching rule (set match for multiple, case-insensitive for fill-blank)
- **Standardized scoring**: instructor-configured marks per question and partial credit (a PARTIAL grading outcome earns `partialCredit` marks); Total Marks = Questions per Attempt × Marks per Question for MCQ/Linux, auto-derived marks for coding
- **Two-step CSV import**: parse → validate (row-level + duplicate detection) → no-save preview → import
- **Attempt lifecycle**: each booking + exam run is tracked as an `assessment_attempts` row with a frozen question set, device binding, and lifecycle timestamps; reattempts chain via `parent_attempt_id` and never destroy prior attempt data
- **Time extensions**: instructors extend deadlines per student or for a whole slot window; the effective deadline gates auto-submit, execution, and expiry paths
- **Execution jobs**: coding submissions are tracked as `execution_jobs` routed to isolated pools (programming via Judge0; Linux/Web/ML/Networking pools scaffolded) with idempotency, backpressure, retries, and real-time status
- Reattempt and code review workflows

### 7.3 Proctoring Engine Module
- **Face Verification**: DeepFace Facenet model — verifies student identity against registered face
- **Object Detection**: YOLOv8 — detects phones, books, unauthorized devices, multiple persons
- **Head Pose Tracking**: MediaPipe FaceMesh — detects looking away and eye closure
- **Audio Analysis**: Detects excessive noise, speech patterns, and multiple speakers
- Real-time violation reporting to backend via HTTP and WebSocket

### 7.4 Profile Module
- Comprehensive user profiles with personal info (name, phone, bio, department, avatar)
- Academic fields for students (rollNumber, program, year, semester)
- Professional fields for instructors/admins (employeeId, designation)
- **Coding Profiles**: LeetCode (rating, rank, problems solved by difficulty, contest rating, submission calendar); GitHub (repos, followers, contributions, stars, forks, pinned repos, languages); LinkedIn URL
- External API integration: LeetCode GraphQL API, GitHub REST API
- **Student Dashboards**:
  - **Learning Dashboard**: enrolled/completed courses, progress %, practice sessions, certificates
  - **Assessment Dashboard**: assessments taken/upcoming, avg/highest score, pass rate, attempts
  - **Proctoring Dashboard**: proctored sessions, clean/suspicious/violations, compliance score
  - **Achievements**: learning streak, completed courses, quiz badges (9 badge types with earned/locked states)
- Password change with current password validation and confirm dialog
- Avatar upload/remove with multipart file support

### 7.5 Admin Panel Module
- User management (create, edit, delete, activate/deactivate, role assignment)
- Course CRUD with modal forms (create, edit, delete)
- Assessment CRUD with modal forms (create, edit, delete)
- Course assignment to instructors
- Assessment assignment to instructors
- Enrollment management (enroll/unenroll students)
- System settings

---

## 8. User Roles and Responsibilities

### Admin
- Create and manage all courses and assessments in the system (full CRUD with modal forms)
- Assign courses and assessments to specific Instructors
- Manage all user accounts (create, edit, delete, activate/deactivate, assign roles)
- Enroll and unenroll students in courses
- Access the entire system including profile management
- View role-specific dashboard stats (total users, courses, assessments)

### Instructor
- Manage course content (modules, lessons, quizzes) **only for courses assigned to them**
- Manage assessment settings, questions, slots, and proctoring policy **only for assessments assigned to them**
- View student results and review code submissions
- Monitor live proctoring sessions and take actions (warn, terminate, override, allow rejoin)
- **Cannot** create new courses — this is Admin-only; **can** create assessments for their assigned courses
- Manage coding profiles (LeetCode, GitHub, LinkedIn) and personal profile settings

### Student
- Enroll in courses and access learning materials
- Take quizzes and coding, MCQ, and Linux assessments
- Book exam slots
- Appear for proctored exams with webcam and microphone
- View results and feedback
- Practice coding problems with persistent submission tracking
- Manage comprehensive profile: personal info, academic fields, coding profiles (LeetCode, GitHub, LinkedIn)
- View learning, assessment, proctoring dashboards and achievements/badges
- Change password and configure notification preferences

---

## 9. Technology Stack

### Frontend
| Technology | Purpose |
|---|---|
| React 19 | UI framework |
| Vite 7 | Build tool and dev server |
| React Router 7 | Client-side routing |
| TanStack React Query 5 | Server state management and caching |
| Tailwind CSS 4 | Utility-first CSS framework |
| Axios | HTTP client with interceptor for auth refresh |
| STOMP.js + SockJS | WebSocket client for real-time proctoring |
| Monaco Editor | Code editor for coding assessments |
| React Hook Form + Zod | Form validation |
| Lucide React | Icon library |
| react-hot-toast | Toast notifications |

### Backend
| Technology | Purpose |
|---|---|
| Java 21 | Programming language |
| Spring Boot 3.5 | Application framework |
| Spring Security 6 | Authentication and authorization |
| Spring Data JPA / Hibernate | Database access |
| Spring WebSocket | Real-time messaging (STOMP) |
| MySQL 8 | Relational database |
| JWT (JJWT 0.12) | Token-based authentication |
| Lombok | Boilerplate reduction |
| Apache POI | DOCX/PPTX text extraction |
| Apache PDFBox | PDF text extraction |
| Commons CSV | CSV parsing |
| Google API Client | Google OAuth verification |
| Judge0 CE client | Isolated code execution (compile + visible/hidden test cases) — self-hosted, replaces external JDoodle |
| Docker Engine API | Per-student Linux assessment container lifecycle (create/exec/teardown) |

### AI Proctoring Engine
| Technology | Purpose |
|---|---|
| Python 3.11 | Programming language |
| Flask 3.1 | Web framework |
| Flask-SocketIO | WebSocket server |
| Gunicorn | WSGI server |
| Ultralytics YOLOv8 | Object detection (phones, books, persons) |
| MediaPipe 0.10 | Face mesh and head pose tracking |
| DeepFace 0.93 (Facenet) | Face recognition and verification |
| TensorFlow 2.15 | Deep learning backend for FaceNet |
| PyTorch 2.5 | Deep learning backend for YOLOv8 |
| OpenCV | Image processing |
| NumPy | Numerical computation |
| CUDA 12.1 | GPU acceleration (optional, falls back to CPU) |

### DevOps
| Technology | Purpose |
|---|---|
| Docker & Docker Compose | Containerization |
| Nginx | Reverse proxy and static file serving |
| Gunicorn | Python WSGI server |

---

## 10. System Architecture Diagram

```mermaid
flowchart LR
    subgraph CLIENT["Client Browser"]
        SPA["React 19 SPA<br/>(port 3000 → Nginx :80)"]
        SP[Student Pages]
        IP[Instructor Pages]
        AP[Admin Pages]
        AUP[Auth Pages]
        SPA --- SP
        SPA --- IP
        SPA --- AP
        SPA --- AUP
    end
    subgraph PROXY["Nginx Routing — prod: external reverse-proxy forwards /assessment/* → frontend container; the frontend nginx splits the subsections"]
        R0["external reverse-proxy (prod): pcdp.bitsathy.ac.in /assessment/* → assessment-frontend (via docker.sock)"]
        R1["frontend nginx: /assessment/api/* → backend_pool/api/*<br/>{single backend node}"]
        R2["frontend nginx: /assessment/ws/* → backend_pool/ws/*<br/>{WebSocket upgrade}"]
        R3["frontend nginx: /* and /assessment/* → SPA index.html"]
        R4["frontend nginx: /assessment/uploads/* → backend_pool/uploads/*<br/>{avatars}"]
    end
    subgraph DOCKER["Docker Network (lap-network)"]
        FE["frontend (Nginx)<br/>:80 → React SPA"]
        BE[("Backend (Java 21 · Spring Boot)<br/>:8081 · single node<br/>{DB lease gate for AI capacity}")]
        DB[("MySQL 8<br/>:3307 (host-bound 127.0.0.1)")]
        AIE["AI Proctoring<br/>Engine (Python)<br/>:5000 (internal)"]
        LX["Linux exam envs<br/>{per (assessment, student) containers}"]
        subgraph JC["Judge0 CE (same network)"]
            JSR["judge0-server<br/>:2358 (loopback-only host map)"]
            JDB[("judge0-db")]
            JR["judge0-redis<br/>{job queue}"]
            JW["judge0-workers<br/>{isolate sandbox}"]
        end
    end
    subgraph BC["Backend Components"]
        RC[REST Controllers<br/>14 controllers]
        SV[Services<br/>37 classes · Judge0Service · LinuxEnvironmentService<br/>LessonProgressService · FrameCacheService · AiCapacityService<br/>ExecutionSchedulerService + 6 pool executors]
        JP[JPA Repositories<br/>34 entities · 35 tables]
        WS[WebSocket STOMP]
        JT[JWT Auth + session_epoch]
        AIF[AI Security<br/>AiIngestFilter · AiIngestSecurityService]
    end
    subgraph AIC["AI Components"]
        YO[YOLOv8]
        MP[MediaPipe]
        DF[DeepFace]
        ND[Noise Detector]
    end
    CLIENT -->|HTTP / STOMP| PROXY
    PROXY -->|"/assessment/*"| FE
    FE -->|"proxy_pass backend_pool<br/>{single backend node}"| BE
    BE -->|JPA| DB
    BE <-->|HTTP /api/ai/*| AIE
    AIE -->|Violation callbacks| BE
    BE -->|WebSocket topics| CLIENT
    BE -->|submitCode / runCode| JSR
    JSR --> JDB
    JSR --> JR
    JR --> JW
    BE -->|docker.sock| LX
    BE --- RC
    BE --- SV
    BE --- JP
    BE --- WS
    BE --- JT
    AIE --- YO
    AIE --- MP
    AIE --- DF
    AIE --- ND
```

### Communication Flow

```mermaid
flowchart LR
    RS[React SPA] -->|HTTP/HTTPS| N1[Nginx] -->|proxy_pass| BB[Spring Boot Backend]
    RS -->|STOMP/WS| N2[Nginx] -->|proxy_pass| BB
    BB -->|HTTP /api/ai/*| AE[AI Engine]
    AE -->|HTTP POST /api/proctoring/violations/ingest| BB
    BB -->|HTTP submitCode / runCode| J0[Judge0 CE server]
    J0 -->|redis job queue| JW[Judge0 workers]
    BB -->|docker exec / marked sheet| LX["Linux exam container<br/>{per (assessment, student)}"]
    RS -->|WebSocket SocketIO| AE
```
---

## 11. Overall Project Flow

### User Interaction Diagram

```mermaid
flowchart TB
    subgraph AdminFlow["Admin Flow"]
        A1[Admin Logs In] --> A2["Dashboard<br/>(Total Users/Courses/Assessments)"]
        A2 --> A3["User Management<br/>(Create/Edit/Delete/Activate/Deactivate/Assign Role)"]
        A3 --> A4["Course CRUD<br/>(Create/Edit/Delete via Modal)"]
        A4 --> A5["Assessment CRUD<br/>(Create/Edit/Delete via Modal)"]
        A5 --> A6[Assign Course to Instructor]
        A6 --> A7[Assign Assessment to Instructor]
        A7 --> A8[Enroll Students in Courses]
        A8 --> A9[System Settings]
        A2 -.-> A10["Profile Management<br/>(Personal Info, Coding Profiles,<br/>Password Change)"]
    end

    subgraph InstructorFlow["Instructor Flow"]
        I1[Instructor Logs In] --> I2[View Assigned Courses]
        I2 --> I3["Add Modules & Lessons<br/>(Video/PDF/Text)"]
        I3 --> I4[Create Quizzes with MCQs]
        I4 --> I5[View Assigned Assessments]
        I5 --> I6[Add Questions - coding, MCQ, or Linux tasks]
        I6 --> I7[Create Exam Slots]
        I7 --> I8[Configure Proctoring Policy]
        I8 --> I9[Live Monitor Exam Sessions]
        I9 --> I10[View & Review Student Submissions]
        I10 --> I11[Provide Feedback / Grant Reattempts]
    end

    subgraph StudentFlow["Student Flow"]
        S1[Student Logs In] --> S2[Browse & Enroll in Courses]
        S2 --> S3[View Course Content]
        S3 --> S4[Watch Videos / Read PDF/Text]
        S4 --> S5[Take Module Quizzes]
        S5 --> S6[View Quiz Results]
        S6 --> S7[View Available Assessments]
        S7 --> S8[Book Exam Slot]
        S8 --> S9[Attend Proctored Exam]
        S9 --> S9a{Assessment type?}
        S9a -->|Coding| S10[Write Code in Monaco Editor]
        S10 --> S11[Compile & Run via Judge0]
        S9a -->|MCQ| S10b[Answer MCQ questions]
        S9a -->|Linux| S10c[Work in Linux terminal + Verify Task]
        S10 --> S12[Submit Answers]
        S10b --> S12
        S10c --> S12
        S12 --> S13[View Assessment Results]
        S13 --> S14[Request Code Review if Eligible]
        S1 --> S15["Profile Management<br/>(Personal Info · Academic Fields ·<br/>Avatar Upload · Password Change)"]
        S15 --> S16["Coding Profiles<br/>(LeetCode · GitHub · LinkedIn)"]
        S16 --> S17["Dashboards<br/>(Learning · Assessment ·<br/>Proctoring · Achievements)"]
    end

    subgraph Interactions["Cross-Role Interactions"]
        AdminFlow -->|"Assigns"| InstructorFlow
        AdminFlow -->|"Enrolls"| StudentFlow
        InstructorFlow -->|"Provides Content & Exams"| StudentFlow
        StudentFlow -->|"Submits Work"| InstructorFlow
        InstructorFlow -->|"Monitors & Intervenes"| StudentFlow
    end

    subgraph AIEngine["AI Proctoring Engine (Background)"]
        AI1[Analyzes Webcam Frames]
        AI2[Detects: Phones, Multiple Persons, Face Mismatch, Looking Away]
        AI3[Analyzes Audio: Noise, Speech, Multiple Speakers]
        AI4[Sends Violations to Backend]
        AI1 --> AI2
        AI1 --> AI3
        AI2 --> AI4
        AI3 --> AI4
    end

    StudentFlow -->|"Camera + Audio Stream"| AIEngine
    AIEngine -->|"Violation Alerts"| InstructorFlow

    subgraph RealTime["Real-Time Monitoring"]
        R1[WebSocket Connection]
        R2[Live Violation Dashboard]
        R3[Instructor Actions: Warn, Terminate, Approve]
        R1 --> R2
        R2 --> R3
        R3 -->|"Actions"| StudentFlow
    end

    InstructorFlow --> R1
    StudentFlow --> R1
```

### Detailed User Journey Timeline

```mermaid
flowchart TD
    Start[Project Start] --> Phase1[Phase 1: Setup]
    Phase1 --> P1A[Admin: Creates Course & Assessment]
    P1A --> P1B[Admin: Assigns to Instructor]
    P1B --> P1C[Admin: Enrolls Students]

    Phase1 --> Phase2[Phase 2: Content Creation]
    Phase2 --> P2A[Instructor: Adds Modules/Lessons/Quizzes]
    P2A --> P2B[Instructor: Adds Questions - coding, MCQ, or Linux tasks]
    P2B --> P2C[Instructor: Creates Exam Slots & Sets Proctoring Policy]

    Phase2 --> Phase3[Phase 3: Student Learning]
    Phase3 --> P3A[Student: Enrolls in Course]
    P3A --> P3B[Student: Learns via Videos/PDFs/Text]
    P3B --> P3C[Student: Takes Quizzes & Gets Auto-Graded]

    Phase3 --> Phase4[Phase 4: Exam Booking]
    Phase4 --> P4A[Student: Views Available Assessments]
    P4A --> P4B[Student: Books a Slot]

    Phase4 --> Phase5[Phase 5: Exam & Proctoring]
    Phase5 --> P5A[Student: Starts Exam with Camera/Mic]
    P5A --> P5B[AI Engine: Analyzes Frames & Audio]
    P5B --> P5C[Instructor: Live Monitoring Dashboard]
    P5C --> P5D[Instructor: Takes Actions if Needed]

    Phase5 --> Phase6[Phase 6: Evaluation]
    Phase6 --> P6T{Assessment type?}
    P6T -->|Coding| P6A[Student: Writes Code in Monaco Editor]
    P6A --> P6B[Code Compiled via Judge0]
    P6B --> P6C["Test Cases Evaluated (Visible + Hidden)"]
    P6T -->|MCQ| P6E[Answers auto-graded; wrong = -negativeMarking%]
    P6T -->|Linux| P6F[Hidden verifier scripts grade container state]
    P6C --> P6D[Score Calculated & Stored]
    P6E --> P6D
    P6F --> P6D

    Phase6 --> Phase7[Phase 7: Review]
    Phase7 --> P7A[Student: Views Results]
    P7A --> P7B[Student: Requests Code Review]
    P7B --> P7C[Instructor: Reviews & Provides Feedback]
    P7C --> P7D[Instructor: Grants Reattempt if Eligible]

    Phase7 --> End[Project End]
```


## 12. Role-Based Workflow
### Admin Workflow

```mermaid
flowchart TD
    A[Login as ADMIN] --> B[Admin Dashboard]
    B --> C[User Management]
    C --> C1[View/Edit/Create/Delete users]
    C --> C2[Activate/Deactivate accounts]
    C --> C3[Assign roles to users]
    B --> D["Course Management<br/>(CRUD with Modal Forms)"]
    D --> D1[Create new course - modal form]
    D --> D2[Edit course - modal form]
    D --> D3[Delete course - confirm dialog]
    D --> D4[Assign course to Instructor]
    B --> E["Assessment Management<br/>(CRUD with Modal Forms)"]
    E --> E1[Create new assessment - modal form]
    E --> E2[Edit assessment - modal form]
    E --> E3[Delete assessment - confirm dialog]
    E --> E4[Assign assessment to Instructor]
    B --> F[Enrollment Management]
    F --> F1[View courses]
    F1 --> F2[Enroll/Unenroll students]
    B --> G[System Settings]
    B --> H["Profile<br/>(Personal Info · Coding Profiles · Password)"]
```

### Instructor Workflow

```mermaid
flowchart TD
    A[Login as INSTRUCTOR] --> B[Instructor Dashboard]
    B --> C[My Courses]
    C --> C1[Manage modules - add/edit/reorder]
    C --> C2[Manage lessons - video/PDF/text]
    C --> C3[Manage quizzes - CSV upload]
    C --> C4[Edit course details]
    B --> D[My Assessments]
    D --> D1["Manage questions - two-step CSV upload (parse → preview → import)"]
    D --> D2[Manage exam slots / bookings]
    D --> D3[Configure proctoring policy - 30+ settings]
    D --> D3a[Toggle AI/Non-AI Monitoring]
    D --> D3b[Toggle Webcam/Screen Monitoring]
    D --> D4[View student allocations]
    D --> D5[View results and submissions]
    D --> D6[Code review - provide feedback]
    D --> D7["Grant time extensions<br/>{per student or slot-wide, with audit history}"]
    B --> E[Live Monitoring]
    E --> E1[See violations in real-time via WebSocket]
    E --> E2[Approve / Reject session requests]
    E --> E3[Send warnings to students]
    E --> E4[Terminate sessions]
    E --> E5[Override proctoring decisions]
    E --> E6["Allow Rejoin - unblock terminated sessions"]
    E --> E7["Extend time mid-exam<br/>{deadline + auto-submit shift for that attempt}"]
    B --> F[Practice Problems]
    F --> F1[Manage coding practice questions]
    B --> G["Profile<br/>(Personal Info · Coding Profiles · Password)"]
```

### Student Workflow

```mermaid
flowchart TD
    A[Login as STUDENT] --> B[Student Dashboard]
    B --> C[My Courses]
    C --> C1[Enrolled courses list]
    C1 --> C2[Open course player]
    C2 --> C2a[Watch videos - YouTube embedded]
    C2 --> C2b[Read PDF/text lessons]
    C2 --> C2c[Take module quizzes]
    C2 --> C2d[Track progress]
    B --> D[My Assessments]
    D --> D1[View available assessments]
    D1 --> D2[Book a slot - date/time]
    D2 --> D3[View exam guidelines]
    D3 --> D4[Proctoring setup - camera/mic check & face registration]
    D4 --> D5[Take exam - full-screen proctored]
    D5 --> D5t{Assessment type?}
    D5t -->|Coding| D5a[Code in Monaco editor]
    D5a --> D5b[Compile and run code]
    D5t -->|MCQ| D5e[Select options]
    D5t -->|Linux| D5f[Work in Linux terminal + Verify Task]
    D5b --> D5c[Submit answers]
    D5e --> D5c
    D5f --> D5c
    D5c --> D5d[View results]
    B --> E[Practice]
    E --> E1[Solve coding practice problems]
    E1 --> E2[Submit code & view test case results]
    B --> F[Results]
    F --> F1[Assessment results and feedback]
    B --> G["Profile Page (Tabbed)"]
    G --> G1["Basic Info tab<br/>(edit personal/academic fields, avatar, password)"]
    G --> G2["Coding Profiles tab<br/>(LeetCode/GitHub/LinkedIn connect & refresh)"]
    G --> G3["Learning Dashboard tab<br/>(enrolled/completed, progress %, certificates)"]
    G --> G4["Assessment Dashboard tab<br/>(taken/upcoming, avg/highest score, pass rate)"]
    G --> G5["Proctoring Dashboard tab<br/>(proctored, violations, compliance score)"]
    G --> G6["Achievements tab<br/>(streak, badges - 9 types, earned/locked)"]
    G --> G7["Settings tab<br/>(password, notifications, sessions)"]
```

---

## 13. Module Explanation

### 13.1 User Module
The User entity stores all authentication and profile data. It supports three roles (`ADMIN`, `INSTRUCTOR`, `STUDENT`) and two account statuses (`ACTIVE`, `INACTIVE`). Registration can be done via email/password or Google OAuth. The `authId` field is a unique short identifier used for role-specific login (e.g., ADMIN001, INSTRUCTOR001).

### 13.2 Course Module
Courses are the top-level content container. Each course has:
- An **Instructor** assigned by Admin
- **Modules** (ordered sections)
- **Lessons** within each module (video/PDF/text)
- **Quizzes** within each module (auto-graded MCQs)
- **Enrollments** linking students to courses

Course content can be uploaded via CSV for bulk module/lesson creation.

### 13.3 Assessment Module
Assessments are exams tied to a course, in one of three formats (**CODING**, **MCQ**, **LINUX**). Key components:
- **Questions**: For coding — problem description, starter code, difficulty (EASY/MEDIUM/HARD), and test cases (visible + hidden); for MCQ — question text, options, correct answer, marks, and a `question_type` (**SINGLE_ANSWER / MULTIPLE_ANSWER / FILL_BLANK** — fill-blank matching is case-insensitive with optional JSON-array accepted answers); for Linux — task description plus a hidden `verification_script` and an optional per-assessment `linuxMarkedSheet` (bundled default if blank); mixed types may coexist in one assessment
- **Per-attempt configuration**: `passMarks`, `negativeMarking` (0–100, % of a question's marks deducted per wrong MCQ — unanswered questions are never deducted, percentage clamped ≥ 0), `marksPerQuestion` + `partialCredit` (Total Marks = Questions per Attempt × Marks per Question for MCQ/Linux), `questionCount` (random draw of N questions from the whole bank, seeded per student; blank keeps the default: all questions for MCQ/Linux, 1 EASY + 1 MEDIUM for coding), and `questionRandomizationEnabled` (seeded shuffle of question order for MCQ/Linux/mixed with sections kept grouped)
- **Slots**: Date/time slots that students can book; slot windows enforce start/end (including midnight-wrapping late slots) with capacity and attempt-limit checks; `capacity_per_slot` (V035) can override the legacy global `total_slots` cap per time window
- **Attempts**: every attempt is an `assessment_attempts` row (V035) — attempt number, slot ref, lifecycle status (`CREATED → ELIGIBLE → STARTED → IN_PROGRESS → SUBMITTED → EVALUATING → COMPLETED`, terminal ABANDONED/TERMINATED/INVALIDATED/EXPIRED), the frozen per-attempt question set (`question_set_json`), device/session-token hash binding, and a `parent_attempt_id` reattempt chain; submissions/results/sessions carry `attempt_id` so a reattempt never mixes data from prior tries and old attempts are never deleted
- **Time Extensions**: instructors grant extra minutes per student or slot-wide (all active attempts in the window); each grant is an immutable `time_extensions` audit row and the attempt's `effective_deadline_at` drives auto-submit/expiry/execution gating
- **Submissions**: For coding — code per question with compile/test results; for MCQ — answers per question; for Linux — verifier-script results (PASSED/PARTIAL/FAILED) with manual-review fallback (PENDING excluded from the denominator); `assessment_submissions.question_id` is nullable with a JSON `question_snapshot`, so deleting questions preserves historical answers (migration V030)
- **Results**: Aggregated scores, percentages (attempt-numbered), attempt tracking, publish gating, plus the raw-marks breakdown (Correct / Wrong / Answered / Not Answered / Bookmarked / Total Marks / Negative Marks / Final Score) — Answered is derived as Total − Not Answered so the counts can never disagree
- **Code Review**: Instructors can review and provide feedback on coding submissions

### 13.4 Proctoring Module
The proctoring system ensures exam integrity:
- **Sessions**: Each exam attempt creates a proctoring session with status tracking
- **Policy**: Configurable per-assessment settings (30+ flags for face detection, tab switch, audio monitoring, etc.)
- **Violations**: Real-time violation detection from AI engine
- **Action Approvals**: Instructors can approve, reject, warn, terminate, or override sessions
- **WebSocket**: Real-time streaming of violation events to the monitoring dashboard

### 13.5 Quiz Module
Quizzes are within course modules:
- Multiple choice questions with 4 options
- Randomized question order
- Auto-graded with percentage score
- Passing percentage threshold
- Attempt tracking per student

### 13.6 Profile Module
The Profile module is a comprehensive user identity and achievement tracking system:
- **Personal Profile**: Editable fields for name, phone, bio, department, and avatar upload/removal
- **Academic Info** (Student): rollNumber, program, year, semester
- **Professional Info** (Instructor/Admin): employeeId, designation
- **Password Change**: Current password validation with confirmation dialog
- **Coding Profiles**: Integration with LeetCode (GraphQL API — rating, rank, problems solved by difficulty, contest rating, contest history, submission calendar), GitHub (REST API — repos, followers, following, contributions, stars, forks, pinned repos, languages, recent activity), and LinkedIn (URL display)
- **Student Dashboards**:
  - **Learning**: Courses enrolled/completed, composite progress %, practice sessions count, certificates earned
  - **Assessment**: Assessments taken, upcoming assessments, average score, highest score, pass rate (with progress bar), total attempts
  - **Proctoring**: Total proctored sessions, clean sessions, violations count, suspicious sessions, compliance score %, last proctored date
  - **Achievements**: Learning streak (computed from quiz attempt dates), completed courses count, quiz passes count, 9 badge types (First Course, Quiz Master, Perfect Score, Streak Master, Course Collector, Assessment Ace, Coding Ninja, Practice Guru, Fast Learner) with earned/locked states and gradient colors
- **Notification Preferences**: Email notifications, assessment reminders, course updates, proctoring alerts checkboxes
- **Session Management**: Current session display, logout all other sessions option

### 13.7 Practice Module
Coding practice problems:
- Supports multiple difficulty levels (Easy, Medium, Hard)
- Can link to external platforms (LeetCode, HackerRank) or custom problems
- CSV upload for bulk problem management
- **Practice Submissions**: Persistent storage of each coding attempt with source code, language, execution output/errors, status (PENDING, RUNNING, PASSED, PARTIAL, FAILED, ERROR), passed/total test case counts, score, and timestamp
- **Test Cases**: Separate `test_cases` table for practice problems with input, expected output, hidden flag, and ordering — enables automated evaluation similar to assessment test cases

---

## 14. AI Proctoring Workflow

```mermaid
flowchart TD
    A[Student clicks Start Exam] --> B[ProctoringSetup Page]
    B --> C[Camera and Microphone access granted]
    C --> C2[Face Registration - capture best frame]
    C2 --> C2a["assessFrameQuality() - brightness + sharpness scoring (samples up to 5 frames, 800ms settle)"]
    C2a --> C2b{Quality OK?}
    C2b -->|No, poor lighting/blurry| C2c[FACE_CAPTURE_FAILED - retry with message]
    C2c --> C2
    C2b -->|Yes| C2d[Register face with profile photo - POST register_face]
    C2d --> C2e{Profile photo present?}
    C2e -->|No| C2f[422 PROFILE_PHOTO_REQUIRED - upload profile photo]
    C2f --> C2
    C2e -->|Yes| C2g{AI detects face in profile?}
    C2g -->|No face| C2h[422 PROFILE_FACE_NOT_DETECTED - retry]
    C2h --> C2
    C2g -->|Face detected| C2i[Both embeddings stored - similarity >= 0.45]
    C2i --> CAP{"DB capacity lease acquired?<br/>acquireLease() on ai_capacity_leases<br/>(atomic INSERT…SELECT COUNT(*) < 20)"}
    CAP -->|No — 20 already admitted| CAPR[503 SERVICE_UNAVAILABLE<br/>"AI proctoring capacity reached…"<br/>release stale same-student lease + single retry]
    CAPR --> CAP
    CAP -->|Yes| C2j{Continuous identity enabled?}
    C2j -->|Yes - continuous profile match| C2k[Every Nth frame matched against registration + profile embeddings]
    C2j -->|No| C2l[Registered once - no continuous re-check]
    C2k --> C2m[IDENTITY_MISMATCH debounced across 3 consecutive frames]
    C2i --> D[StartProctoringSession]
    D --> E[Backend creates session - PENDING_APPROVAL]
    E --> F[Instructor approves session]
    F --> G{Permits AI Proctoring?}
    G -->|Yes - aiProctoring=true| H[AI Engine starts analysis loop]
    G -->|No - aiProctoring=false| I["Non-AI Mode<br/>(browser security only, no frame/audio analysis)"]

    H --> J{webcamMonitoring?}
    J -->|Yes| FRAME[Frame Analysis Loop]
    J -->|No| SKIP_FRAME[Skip frame analysis]
    H --> K{screenMonitoring?}
    K -->|Yes| SCREEN[Screen Feed Monitoring]
    K -->|No| SKIP_SCREEN[Skip screen feed]
    H --> L{audioMonitoring?}
    L -->|Yes| AUDIO[Audio Analysis Loop]
    L -->|No| SKIP_AUDIO[Skip audio analysis]

    subgraph FRAME["Every N Frames (AI Mode)"]
        F1[Capture webcam frame - base64] --> F2[POST /api/ai/analyze_frame]
        F2 --> F3[YOLOv8]
        F2 --> F4[MediaPipe]
        F2 --> F5[DeepFace]
        F3 --> F3a[Person-box IoU merging - dedup overlapping boxes]
        F3a --> F6[Detect phones, books, persons]
        F4 --> F7[Head pose tracking - looking away, eyes]
        F5 --> F8[Face verification - recovery ladder: mediapipe -> opencv -> CLAHE -> upscale]
        F6 --> F8all{Any violation?}
        F7 --> F8all
        F8 --> F8all
        F8all -->|Yes| F9[Debounce across consecutive frames before firing]
        F9 --> F10[POST /api/proctoring/violations/ingest]
        F10 --> F11[Backend stores violation + evidence screenshot]
        F11 --> F12[WebSocket notification to monitor]
    end

    subgraph AUDIO["Every N Seconds (AI Mode)"]
        A1[Capture audio chunk - base64] --> A2[POST /api/ai/analyze_audio]
        A2 --> A3[Noise detection]
        A2 --> A4[Speech detection]
        A2 --> A5[Multi-speaker detection]
        A3 --> A6{Any violation?}
        A4 --> A6
        A5 --> A6
        A6 -->|Yes| A7[Same violation pipeline as above]
    end

    subgraph CONT["Continuous Monitoring (All Modes)"]
        C1[STOMP heartbeat every 10s to backend]
        C2[Tab switch detection - browser API]
        C3[Fullscreen enforcement]
        C4[Keyboard shortcut blocking - Ctrl+S, Ctrl+P, etc.]
        C5[Copy-paste prevention]
        C6[Client-side security events reported]
        C7[Backend validates against policy snapshot]
    end

    FRAME --> M{Student submits exam?}
    AUDIO --> M
    CONT --> M
    M -->|No, violation threshold reached| N[Instructor terminates session]
    M -->|Yes| O[Student submits exam]
    N --> P[Session marked TERMINATED]
    O --> Q[Session marked COMPLETED]
    P --> REL[releaseAiSession<br/>engine stop_proctoring + DB lease delete]
    Q --> REL
    REL --> R[Violations summary saved]
    P --> R
    Q --> R
    REL -.60s reconcile sweep: hard-expired / deactivated leases.-> REL

    subgraph REJOIN["Rejoin Flow"]
        R1[Student reconnects to terminated session]
        R1 --> R2{Rejoin blocked?}
        R2 -->|Yes - critical violation| R3[Block rejoin - must request instructor]
        R2 -->|No - soft termination| R4[Auto-rejoin allowed]
        R3 --> R5[Instructor POST allow-rejoin]
        R5 --> R6[Session unblocked - student can rejoin]
    end

    M -->|Session terminated| REJOIN
```

### AI Models Used in the Pipeline

| Model | Purpose | Input | Output |
|---|---|---|---|
| **YOLOv8n** | Object detection | Webcam frame (640×640) | Bounding boxes for person, cell phone, book, remote |
| **MediaPipe FaceMesh** | Head pose + eye tracking | Webcam frame (RGB) | 468 facial landmarks, head rotation (yaw/pitch), eye aspect ratio |
| **DeepFace (Facenet)** | Face verification | Cropped face region | 128-dim embedding, similarity score |
| **Noise Detector** (custom) | Audio analysis | 16kHz PCM audio | RMS energy, voice band ratio, spectral entropy |

### AI Session Capacity & Lifecycle (production hardening, 20 concurrent students)

The platform is hardened for a fixed ceiling of **20 concurrent AI-proctored students** on a **single backend instance** (no Redis/Kafka/RabbitMQ clustering, no MySQL clustering). Admission and lifecycle are enforced in the database so the ceiling is race-free even under 20 simultaneous registrations:

- **Capacity gate (DB authoritative)**: `AiCapacityService.acquireLease(studentId, sessionId, assessmentId)` runs an atomic `INSERT … SELECT WHERE (SELECT COUNT(*)) < 20` against the new **`ai_capacity_leases`** table (`student_id` UNIQUE, `session_id` UNIQUE, `acquired_at`, `last_activity_at`, `expires_at`). The 21st concurrent registration is denied with **503 `SERVICE_UNAVAILABLE`** ("AI proctoring capacity reached"), after first releasing any stale same-student lease and retrying once (self-healing). A same-session re-registration idempotently refreshes the existing lease.
- **Engine backstop**: the Python engine's in-memory store is capped at **`MAX_SESSIONS=20`**; its 21st `POST /api/ai/start_proctoring` returns **503 `SESSION_CAPACITY_REACHED`**. The DB lease is the source of truth; the engine cap is the final backstop.
- **Heartbeat touch**: every 10s proctoring `heartbeat` calls `touchLease()` so a lease whose `last_activity_at` exceeds the 20-minute idle timeout is treated as stale.
- **Lifecycle release**: every terminal path — student `end`, instructor `terminate`/`reject`/`mark-invalid`, slot cancellation/completion — calls `releaseAiSession()` = engine `POST /api/ai/stop_proctoring` (best-effort, non-throwing) + lease delete, so capacity slots are returned and never leak.
- **Reconcile sweep**: a 60s `@Scheduled` job (`reconcileLeases()`) removes hard-expired leases and leases whose `proctoring_sessions.status` left the active set (`PENDING_APPROVAL`/`APPROVED`/`IN_PROGRESS`/`RECONNECTED`), and stops the engine session best-effort per removed lease.
- **Resilience**: backend restart keeps all DB leases; engine restart clears its in-memory store while DB leases survive (re-seeded on demand via `reseedAiSession`); an engine-down `end` still returns 200 and releases the lease (release path is non-throwing).
- **Timezone standardization**: all slot windows/fixtures run on **Asia/Kolkata** (backend container `TZ`, JDBC `serverTimezone=Asia/Kolkata`, MySQL `TZ`), keeping `AssessmentSlotTimeUtil` gating consistent with wall-clock IST.
- **HMAC ingest (untouched, verified)**: violation callbacks sign `base64(HMAC-SHA256(timestamp.nonce.body))`; replay/expired/bad-sign all → 403; key rotation proven (restart with a new `AI_CALLBACK_SECRET` → old key 403, new key accepted).

---

## 15. Assessment Workflow

```mermaid
flowchart TD
    A[Admin creates Assessment] --> B[Admin assigns to Instructor]
    B --> C["Instructor adds questions - manual or two-step CSV (parse → validate → preview)"]
    C --> D[Instructor adds test cases - public + hidden]
    D --> E[Instructor creates exam slots]
    E --> F[Instructor configures proctoring policy]
    F --> G[Student books a slot - date + time]
    G --> H[Student attends exam]

    subgraph EXAM["Exam Session"]
        H1[Guidelines page - Read instructions + drawn question count]
        H2[Proctoring setup - Camera/mic check, face register]
        H3[Full-screen exam starts - Proctoring begins]
        H3a[Read question spec - collapsible input/output/constraints/examples]
        H3b{Assessment type?}
        H3b -->|Coding| H3c[Write code in Monaco Editor - Run/Submit via Judge0]
        H3b -->|MCQ| H3d[Answer - Single / Multiple / Fill-blank - saved per question]
        H3b -->|Linux| H3e[Work in resizable Docker terminal - Verify Task]
        H3f[View output and test case results]
        H3g[Submit answer]
        H1 --> H2 --> H3
        H3 --> H3a --> H3b
        H3c --> H3f
        H3d --> H3f
        H3e --> H3f
        H3f --> H3g
        H3g --> H4[Finish exam - Exam submitted]
    end

    H --> EXAM
    H4 --> I[Backend evaluates]
    I --> I1[Coding: each test case runs against submitted code on Judge0]
    I --> I1a["MCQ: exact-match scoring; wrong = -negativeMarking% of marks; FILL_BLANK case-insensitive; unanswered = no deduction"]
    I --> I1b[Linux: hidden verifier scripts auto-grade live container state]
    I --> I2["Score = passed / total × 100 (percentage clamped >= 0)"]
    I --> I3[Hidden test cases not shown during exam]
    I --> I4[Result stored with attempt number]
    I2 --> J[Student views result]
    J --> K[Instructor reviews code - optional]
    K --> L[Instructor provides feedback]
    L --> M[Reattempt granted - optional]
```

### Code Execution Flow

```mermaid
sequenceDiagram
    participant S as Student
    participant F as Frontend
    participant B as Backend
    participant JD as Judge0 CE API

    S->>F: Click Run / Submit
    F->>B: POST /api/assessments/run or /api/assessments/submit
    Note over F,B: Sends code + language + test cases + assessmentId in body
    B->>JD: Compile + Execute submission (isolated container)
    JD-->>B: stdout, stderr, exit code, execution time, memory
    B->>B: Evaluate output against expected test case output
    B-->>F: Return results
    F-->>S: Display output and test results
```

### Execution Job Flow (Centralized Async Architecture)

Every student code/task submission is also tracked as an **`execution_jobs`** row (migration V036) managed by `ExecutionSchedulerService`, giving the platform pool-isolated concurrency, idempotency, and observability across all assessment kinds:

```mermaid
flowchart TD
    A["Submission / task trigger"] --> B["ExecutionJob created<br/>{idempotency key = assessmentId:attemptId:questionId + SHA-256 of code, first 16 hex}"]
    B --> C{Duplicate key?}
    C -->|Yes| C1[Return existing job - no re-execution]
    C -->|No| D["Lifecycle validation<br/>{attempt active? belongs to student? deadline not passed? code present?}"]
    D --> E["Route by assessment kind → pool<br/>PROGRAMMING · LINUX · WEB_STATIC · WEB_DYNAMIC · ML · NETWORKING"]
    E --> F{Pool capacity available?<br/>per-pool semaphore + DB count}
    F -->|No| G[Job stays QUEUED - 2s scheduler sweep assigns when a slot frees]
    F -->|Yes| H[ASSIGNED → dispatched to PoolExecutor @Async]
    H --> I["RUNNING via Judge0Service.executeJobAsync<br/>{submit + poll, 45s budget, permit held for the run}"]
    I --> J{Outcome}
    J -->|"COMPILE_ERROR / RUNTIME_ERROR /<br/>WRONG_ANSWER / TIMEOUT / MEMORY_LIMIT"| K["STUDENT_ERROR - no retry,<br/>result persisted to the submission"]
    J -->|SUCCESS| L[COMPLETED - result persisted to the submission]
    J -->|"WORKER_UNAVAILABLE / EXECUTION_SERVICE_ERROR /<br/>SYSTEM_ERROR …"| M["INFRASTRUCTURE_ERROR -<br/>re-queued up to maxRetries=2"]
    K & L & M --> N["WebSocket status topics<br/>/topic/execution/{assessmentId}/status<br/>/topic/execution/student/{userId}/status"]
    O["Recovery sweeps"] -.->|"stuck ASSIGNED/RUNNING > 120s → retry or fail"| H
    P["Finish / terminate / attempt expiry"] -.->|"cancelJobsForAttempt / cancelJobsForStudentOnAssessment"| Q[CANCELLED - pool capacity freed]
```

Key properties:
- **Pool isolation**: each pool has its own concurrency limit (`EXEC_POOL_PROGRAMMING=20`, `LINUX=10`, `WEB_STATIC=15`, `WEB_DYNAMIC=10`, `ML=5`, `NETWORKING=8`) enforced by `ExecutionPoolManager` semaphores plus a DB active-count check — one heavy category can never starve another.
- **Error taxonomy**: `ResultStatus` normalizes outcomes across executors; `ErrorCategory` separates student errors (never retried) from infrastructure errors (bounded retry), and `canRetry()` gates re-queueing.
- **Lifecycle safety**: jobs are validated before dispatch AND before result persistence (`canAcceptResult`) — results from expired/terminated attempts or cancelled/archived assessments are rejected.
- **Executors**: `ProgrammingPoolExecutor` runs real async Judge0 executions; `LinuxPoolExecutor` records tracking outcomes (the live Linux flow remains the interactive terminal + finish-time verifier evaluation); Web/WebDynamic/ML/Networking executors are registered placeholders pending their dedicated runtime infrastructure.
- **Monitoring endpoints**: `GET /assessments/pools/status` (instructor/admin), `GET /assessments/execution/system-status` (instructor/admin — utilization, queue depth, error rates, stuck jobs), `GET /assessments/execution/worker-health` (admin), and per-question/per-attempt job status for students (`GET /assessments/{id}/execution-status`, `/execution-jobs` — students see only their own jobs).

---

## 16. Monitoring Workflow

```mermaid
flowchart TD
    A[Instructor opens Monitoring Dashboard] --> B["GET /api/proctoring/assessments/{assessmentId}/summary"]
    B --> C[Dashboard shows summary]
    C --> C1[Active sessions count]
    C --> C2[Pending approval sessions]
    C --> C3[Violation statistics by type]
    C --> C4[Session list with status, risk score, duration]
    C --> C5["Live webcam/screen frames - staleness-derived readiness<br/>{webcam 6s · screen 20s · AI and non-AI}"]
    C --> D[WebSocket connection established via STOMP]
    D --> E1["Subscribe to /topic/proctoring/assessment/{assessmentId}/alerts"]
    D --> E2["Subscribe to /topic/proctoring/assessment/{assessmentId}/pending"]
    D --> E3["Subscribe to /topic/proctoring/assessment/{assessmentId}/live"]

    subgraph EVENTS["Real-time Events Received"]
        V1[VIOLATION_ALERT - New violation card appears]
        V2[SESSION_STATUS_CHANGE - Session list updates]
        V3[SESSION_WARNING - Warning sent to student]
        V4[SESSION_TERMINATED - Session forcefully ended]
        V5[RISK_SCORE_UPDATE - Risk score recalculated]
    end

    E1 --> EVENTS
    E2 --> EVENTS
    E3 --> EVENTS

    subgraph ACTIONS["Instructor Actions"]
        A1["Approve session - POST /api/proctoring/sessions/{sessionId}/approve"]
        A2["Reject session - POST /api/proctoring/sessions/{sessionId}/reject"]
        A3["Send warning - POST /api/proctoring/sessions/{sessionId}/warn"]
        A4["Terminate session - POST /api/proctoring/sessions/{sessionId}/terminate"]
        A5["Flag session - POST /api/proctoring/sessions/{sessionId}/flag"]
        A6["Mark invalid - POST /api/proctoring/sessions/{sessionId}/mark-invalid"]
        A7["Override - POST /api/proctoring/session/override"]
        A8["Allow rejoin - POST /api/proctoring/sessions/{sessionId}/allow-rejoin"]
    end

    EVENTS --> ACTIONS
    ACTIONS --> F[Action persisted in database]
    F --> G[Student receives real-time notification via WebSocket]
```

---

## 17. Frontend Architecture

### Component Tree

```mermaid
flowchart TD
    APP["App.jsx"] --> AP["AuthProvider<br/>{user context, login/logout/refresh}"]
    AP --> QP["QueryClientProvider<br/>{TanStack Query}"]
    QP --> AR["AppRoutes.jsx"]

    AR --> LOG["/login → LoginPage<br/>{role selection + credentials}"]
    AR --> REG["/register → RegisterPage"]
    AR --> ADM["Admin routes - ProtectedRoute: ADMIN"]
    AR --> INS["Instructor routes - ProtectedRoute: INSTRUCTOR"]
    AR --> STD["Student routes - ProtectedRoute: STUDENT"]

    ADM --> AL["AdminLayout<br/>{sidebar + header}"]
    AL --> AD["AdminDashboard stats, charts"]
    AL --> UM["UserManagementPage CRUD table + UserFormModal"]
    AL --> CA["CourseAndAssessmentPage<br/>{Courses + Assessments tables, CRUD modals}"]
    AL --> EM["EnrollmentManagementPage"]
    AL --> SS["SystemSettingsPage"]
    AL --> PP["ProfilePage<br/>{Basic Info · Coding Profiles · Settings}"]

    INS --> IL["InstructorLayout<br/>{sidebar + header}"]
    IL --> ID["InstructorDashboard"]
    IL --> MC["MyCoursesPage → CourseManagerPage"]
    MC --> MA["ModuleAccordion → LessonSection"]
    MC --> MM["AddModuleModal / EditModuleModal"]
    MC --> LM["AddLessonModal / EditLessonModal"]
    MC --> QM["QuizModal"]
    IL --> MAP["ManageAssessmentsPage"]
    MAP --> CAP["CreateAssessmentPage"]
    MAP --> ASP["AssessmentSettingsPage"]
    MAP --> MAQP["ManageAssessmentQuestionsPage"]
    MAP --> ESP["ExamSecuritySettingsPage<br/>{AI/Non-AI · Webcam/Screen Toggles · 30+ settings}"]
    MAP --> SAP["StudentAllocationsPage"]
    MAP --> ARP["AssessmentResultsPage"]
    IL --> RSP["ReviewSubmissionsPage"]
    IL --> IMD["InstructorMonitorDashboard<br/>{live monitoring, AI/Non-AI separation, rejoin}"]
    IL --> PIP["ProfilePage<br/>{Basic Info · Coding Profiles · Settings}"]

    STD --> SL["StudentLayout<br/>{sidebar + header}"]
    SL --> SD["StudentDashboard"]
    SL --> CL["CourseListPage → CoursePlayerPage"]
    CL --> CR["ContentRenderer"]
    CL --> CS["CourseSidebar"]
    CL --> LP["LessonProgressSync<br/>{server-persisted + localStorage fallback}"]
    CL --> QIP["QuizInProgress / QuizResults"]
    SL --> PP["PracticePage"]
    PP --> PS["ProblemSidebar"]
    PP --> PD["ProblemDescription"]
    PP --> PE["PracticeEditor Monaco"]
    PP --> OP["OutputPanel"]
    SL --> ASL["AssessmentSlotsPage SlotCalendar"]
    SL --> AGL["AssessmentGuidelinesPage"]
    SL --> PSP["ProctoringSetupPage<br/>{WebcamPreview · Face Registration · quality check}"]
    SL --> SAPG["SecureAssessmentPage"]
    SAPG --> ET["ExamTimer"]
    SAPG --> AQP["AssessmentQuestionPanel<br/>{LeetCode-style spec, collapsible sections}"]
    SAPG --> CE["CodeEditor Monaco (coding)"]
    SAPG --> MCQ["McqAnswerPanel (MCQ)"]
    SAPG --> LTP["LinuxTerminalPanel<br/>{resizable xterm workspace}"]
    SAPG --> VA["ViolationAlert"]
    SAPG --> OP2["Output panel"]
    SL --> ARPG["AssessmentResultPage"]
    SL --> PRP["ProfilePage<br/>{Basic Info · Academic · Coding Profiles<br/>Learning · Assessment · Proctoring · Achievements · Settings}"]
```

### State Management

| State Type | Mechanism | Used For |
|---|---|---|
| Server state | TanStack React Query | Courses, assessments, users, results, profile, coding profiles, dashboards, achievements |
| Auth state | React Context (useAuth) | Current user, role, login/logout |
| Proctoring state | Custom hook (useProctoring) | Camera stream, face capture/quality analysis, violations |
| Exam security | Custom hook (useSecureExam) | Fullscreen, keyboard blocking, tab switch |
| Real-time | STOMP WebSocket (useWebSocket) | Proctoring events, violation alerts |
| Execution status | Custom hook (useExecutionStatus) | Live execution-job status via `/topic/execution/*` WebSocket topics with an HTTP polling fallback (`getExecutionStatus`) when WS is unavailable — **infrastructure only**; not yet consumed by any page or component |

### Routing

React Router 7 with nested layouts:
- `/student/*` — StudentLayout (sidebar with Courses, Assessments, Practice, Results)
- `/instructor/*` — InstructorLayout (sidebar with Dashboard, Courses, Assessments, Monitoring, Practice)
- `/admin/*` — AdminLayout (sidebar with Dashboard, Users, Courses, Assessments, Enrollments, Settings)
- Auth routes are standalone (LoginPage, RegisterPage)

---

## 18. Backend Architecture

### Package Structure

```mermaid
flowchart LR
    subgraph ROOT["com.miniprojects.learnandassessportal"]
        direction TB
        EP["LearnandassessportalApplication.java<br/>{entry point}"]

        subgraph CFG["config/"]
            SC["SecurityConfig.java<br/>{Spring Security filter chain}"]
            JF["JwtAuthenticationFilter.java<br/>{JWT extraction from cookie/header}"]
            WC["WebConfig.java<br/>{CORS configuration}"]
            WSC["WebSocketConfig.java<br/>{STOMP broker configuration}"]
            WAI["WebSocketAuthInterceptor.java<br/>{WebSocket JWT validation}"]
            WHI["WebSocketHandshakeInterceptor.java<br/>{Cookie extraction for WS}"]
            SMC["SchemaMigrationConfig.java<br/>{Idempotent schema guard V001–V035}"]
            DI["DataInitializer.java<br/>{Seed admin/instructor accounts}"]
        end

        CTRL["controller/<br/>{REST endpoints}"]
        DTO["dto/<br/>{Request/Response objects}"]
        MODEL["model/<br/>{JPA entities}"]
        REPO["repository/<br/>{Spring Data JPA interfaces}"]

        subgraph SEC["security/"]
            APS["AuthorizationPolicyService.java<br/>{Ownership checks}"]
            PERM["Permission.java<br/>{Enum of granular permissions}"]
            PS["PermissionService.java<br/>{Role→Permission mapping}"]
            AISS["AiIngestSecurityService.java<br/>{HMAC validation for AI callbacks}"]
            EEKP["EvidenceEncryptionKeyProvider.java<br/>{AES key for encrypted storage}"]
            ESC["EncryptedStringConverter.java<br/>{JPA AES/GCM attribute converter}"]
        end

        subgraph SVC["service/"]
            AI["ai/"]
            AIG["AiProctoringGateway.java<br/>{Interface}"]
            HAI["HttpAiProctoringGateway.java<br/>{HTTP implementation, retry/fallback, response parsing}"]
            SVC_CLASSES["* 37 service classes & interfaces"]
            SVC_NEW["CodingProfileService.java<br/>{LeetCode GraphQL · GitHub REST · LinkedIn}"]
            SVC_NEW2["PracticeSubmissionService.java<br/>{Submission lifecycle · scoring}"]
            SVC_NEW3["FrameCacheService.java<br/>{Frame deduplication · caching}"]
            SVC_NEW4["LessonProgressService.java<br/>{Server-persisted lesson completion}"]
            SVC_NEW5["Judge0Service.java · LinuxEnvironmentService.java<br/>{Code execution · per-student Linux containers}"]
            SVC_EXEC["ExecutionSchedulerService.java<br/>{Job queue · pool routing · idempotency · retries}<br/>ExecutionPoolManager.java + PoolExecutor interface<br/>+ 6 pool executors {Programming · Linux · Web ×2 · ML · Networking}"]
            UTILS["utils/"]
            JWTU["JwtUtils.java<br/>{JWT generation/validation}"]
            AI --> AIG
            AI --> HAI
            UTILS --> JWTU
        end

        subgraph NEW_SEC["New Security Components"]
            AIF["AiIngestFilter.java<br/>{HMAC + nonce validation for AI callbacks}"]
            CBS["CachedBodyHttpServletRequest.java<br/>{Wraps request for body re-reading}"]
        end

        subgraph EXC["exception/"]
            GEH["GlobalExceptionHandler.java<br/>{@ControllerAdvice}"]
            ERR["ApiErrorResponse.java, ForbiddenException.java, UnauthorizedException.java"]
        end
    end

    EP --> CFG
    EP --> CTRL
    EP --> DTO
    EP --> MODEL
    EP --> REPO
    EP --> SEC
    EP --> SVC
    EP --> EXC
```

### Design Patterns Used

| Pattern | Implementation |
|---|---|
| **MVC** | Controller → Service → Repository |
| **Dependency Injection** | Spring @Autowired and constructor injection |
| **Factory** | `create_app()` in Python AI Engine |
| **Singleton** | `ProctoringAnalyzer` instance per app |
| **Observer** | WebSocket STOMP pub/sub for proctoring events |
| **Strategy** | `AiProctoringGateway` interface with HTTP implementation; `PoolExecutor` strategy interface with one executor per execution pool |
| **Producer/Consumer (Job Queue)** | `ExecutionSchedulerService` persists `execution_jobs` and a 2 s sweep assigns queued jobs to pool executors as semaphore permits free up |
| **Interceptor** | `JwtAuthenticationFilter` for request auth |
| **DTO** | Separate request/response objects for API layer |
| **Builder** | Lombok @Builder on entity classes |
| **DAO** | Spring Data JPA Repository pattern |

### Security Architecture

```mermaid
flowchart TD
    REQ[Request] --> JAF[JwtAuthenticationFilter]
    JAF --> DEC{Token present?}
    DEC -->|No| CONT[Continue - permitAll or 401]
    DEC -->|Yes| VAL[jwtUtils.validateToken token]
    VAL --> INVAL{Valid?}
    INVAL -->|Invalid| CONT2[Continue - 401]
    INVAL -->|Valid| EXT[Extract email, role]
    EXT --> UD[Create UserDetails]
    UD --> R1["ROLE_{role}"]
    UD --> R2[COURSE_CREATE - if ADMIN only]
    UD --> R3[COURSE_EDIT]
    UD --> R4[COURSE_DELETE]
    UD --> R5[MODULE_EDIT]
    UD --> R6[ASSESSMENT_REVIEW]
    UD --> R7[PROCTOR_OVERRIDE, PROCTOR_TERMINATE]
    R7 --> SCTX[Set SecurityContext]
    SCTX --> SCF[SecurityConfig filter chain checks]
    SCF --> CHK1["URL patterns - /api/admin/** → ADMIN only"]
    SCF --> CHK2["@PreAuthorize annotations on service methods"]
    SCF --> CHK3["AuthorizationPolicyService ownership checks"]
```

---

## 19. Database Design

### Database: MySQL 8.0

Schema evolution is managed by idempotent SQL migrations (`sql/migrations/V001…V036`). V001–V035 are also applied automatically at startup by the `SchemaMigrationConfig` guard; **V036 (`execution_jobs`) must be applied manually** under `ddl-auto=validate` (or run once with `SPRING_JPA_HIBERNATE_DDL_AUTO=update`).

### Key Tables

| Table | Records Concept | Purpose |
|---|---|---|
| `users` | All system users | Authentication, roles, profiles, academic/professional fields, `session_epoch` (cross-instance single-session enforcement, V031) |
| `courses` | Learning courses | Course metadata and instructor assignment |
| `modules` | Course sections | Ordered content sections within courses |
| `lessons` | Individual lessons | Video/PDF/text content with ordering |
| `quizzes` | Module quizzes | MCQ assessments within modules |
| `questions` | Quiz questions | MCQ options and correct answer |
| `quizattempts` | Student quiz results | Scores and attempt tracking (table: `quizattempts`) |
| `course_enrollments` | Student-course links | Enrollment records with completion status |
| `lesson_progress` | Student lesson completion | Server-persisted per (user, lesson) completion with timestamps — the course player's source of truth (localStorage is the offline fallback) |
| `assessments` | Exams (CODING / MCQ / LINUX) | Exam metadata, type, scheduling, `passMarks`, `negativeMarking`, `questionCount`, `marksPerQuestion`, `partialCredit`, `linuxMarkedSheet`, `capacity_per_slot` (per-window booking cap, V035), and instructor assignment |
| `assessment_categories` / `assessment_types` | Exam taxonomy | Categories (e.g. Programming) and types (CODING, MCQ, LINUX) managed by Admin |
| `assessment_questions` | Exam questions | Coding problems (description, starter code, difficulty, `verification_script`), MCQ items (options + correct answer + marks + `question_type` SINGLE_ANSWER/MULTIPLE_ANSWER/FILL_BLANK, V033), or Linux tasks |
| `assessment_test_cases` | Test cases | Input/output pairs for code evaluation |
| `assessment_slots` | Exam time slots | Bookable date/time slots per assessment |
| `assessment_attempts` | Per-attempt lifecycle (V035) | One immutable row per (assessment, student, attempt): status machine, slot ref, `parent_attempt_id` reattempt chain, frozen `question_set_json`, device/session-token hashes, lifecycle timestamps, `effective_deadline_at` + `total_extension_minutes` |
| `time_extensions` | Deadline extension audit | Immutable grant log per attempt: original deadline, minutes, new deadline, reason, granter, scope (`INDIVIDUAL`/`SLOT`), optional slot ref for slot-wide grants |
| `assessment_submissions` | Student code submissions | Submitted code and test results per question **scoped by `attempt_id`**; nullable `question_id` + JSON `question_snapshot` so deleting questions preserves historical answers (V030); unique index is attempt-scoped `(assessment_id, question_id, student_id, attempt_id)` so a reattempt can save the same question again |
| `assessment_results` | Exam results | Aggregated scores per student per assessment, linked to its attempt via `attempt_id` |
| `proctoring_policies` | Exam security settings | 30+ proctoring configuration flags (AI/Non-AI, webcam/screen toggles, etc.) |
| `proctoring_sessions` | Active exam sessions | Session lifecycle, status tracking, policy snapshot, `attempt_id` link (V035) |
| `proctoring_violations` | Detected violations | Type, severity, timestamp, confidence, risk score |
| `proctoring_action_approvals` | Instructor actions | Approve/reject/warn/terminate/flag/mark-invalid/allow-rejoin logs |
| `practice_problems` | Coding practice | Practice problem definitions |
| `practice_submissions` | Practice attempts | Submitted code, status, test results, score per attempt |
| `test_cases` | Practice problem test cases | Input/output/hidden flag for automated practice evaluation |
| `coding_profiles` | External coding profiles | LeetCode stats (rating, rank, solved, contest), GitHub (repos, followers, contributions, stars, forks, languages, pinned repos), LinkedIn URL |
| `refresh_tokens` | Auth tokens | JWT refresh token storage and rotation |
| `audit_events` | Audit log | Before/after snapshots for sensitive operations |
| `code_executions` | Code compilation history | Judge0 execution results, stdout, stderr |
| `ai_capacity_leases` | AI proctoring capacity gate (V034) | One row per admitted AI student (`student_id`/`session_id` UNIQUE), with `acquired_at`, heartbeat-refreshed `last_activity_at`, and `expires_at` — atomic `INSERT…SELECT` enforces the 20-session ceiling (see §14 AI Session Capacity) |
| `execution_jobs` | Centralized execution queue (V036) | One row per code/task execution: idempotency key (UNIQUE), assessment/attempt/submission/question/student refs, `assessment_kind` + `language_runtime` + `execution_pool`, status machine (`QUEUED → ASSIGNED → RUNNING → COMPLETED/FAILED/TIMEOUT/CANCELLED`), normalized `result_status`, student-vs-infrastructure `error_category`, output/error/cpu/memory, worker id, retry counters |

### Key Relationships

- **Users → Courses**: One instructor has many courses (assigned by Admin)
- **Users → Assessments**: One instructor has many assessments (assigned by Admin)
- **Courses → Modules → Lessons/Quizzes**: Cascade delete when course is removed
- **Courses → Assessments**: One course can have many assessments
- **Users → CourseEnrollments**: Many-to-many through enrollment table
- **Users → Lessons → LessonProgress**: One row per (user, lesson), cascade-deleted with the user or lesson
- **Assessments → ProctoringPolicy**: One-to-one
- **Assessments → ProctoringSessions**: One assessment has many sessions
- **Assessments → AssessmentAttempts**: One assessment has many attempts per student (unique per attempt number); each attempt links its slot, parent attempt (reattempt chain), and finished result
- **AssessmentAttempts → Submissions/Results/Sessions**: `attempt_id` on each artifact so every row is scoped to exactly one attempt
- **AssessmentAttempts → TimeExtensions**: One attempt has many extension grants (cascade-deleted with the attempt)
- **ExecutionJobs → Assessment/Attempt/Submission/Question/Student**: FK-scoped job records; deleting the assessment cascades, other refs are SET NULL for audit survival
- **ProctoringSessions → ProctoringViolations**: One session has many violations

### Indexing

- Unique constraints on `course_enrollments(course_id, student_id)`
- Unique constraints on `users(email)` and `users(authId)`
- Unique constraint on `lesson_progress(user_id, lesson_id)` — idempotent toggles
- Unique constraints on `assessment_results(assessment_id, student_id, attempt_number)` and `assessment_submissions(assessment_id, question_id, student_id, attempt_id)` (attempt-scoped cross-instance safety nets — a reattempt can legitimately save the same question again)
- Unique constraint on `assessment_attempts(assessment_id, student_id, attempt_number)` — one lifecycle row per attempt
- Unique constraints on `ai_capacity_leases(student_id)` and `ai_capacity_leases(session_id)` — one admitted AI session per student, one lease per live engine session; indexed on `expires_at` (reconcile sweep) and `assessment_id`
- Unique index on `execution_jobs(idempotency_key)` — duplicate executions collapse to the existing job; composite indexes on `(status, execution_pool)` drive the scheduler sweeps
- Foreign key indexes on all join columns

---

## 20. API Communication Flow

### Request Flow (Example: Instructor fetches their courses)

```mermaid
sequenceDiagram
    participant B as Browser
    participant R as React Router
    participant A as Axios Instance
    participant N as Nginx
    participant J as JwtAuthFilter
    participant S as SecurityConfig
    participant C as CourseController
    participant SV as CourseService
    participant DB as Database

    B->>R: GET /instructor/courses
    R->>R: Renders MyCoursesPage
    R->>A: api.get('/courses/mine')
    A->>N: GET /assessment/api/courses/mine
    Note over A,N: Cookie: access_token=eyJ...
    N->>N: proxy_pass http://backend:8081/api/courses/mine
    N->>J: Forwarded request
    J->>J: Extract access_token from Cookie
    J->>J: Validate JWT signature
    J->>J: Create SecurityContext ROLE_INSTRUCTOR
    J->>S: Check authorization
    S->>S: hasAnyRole INSTRUCTOR, ADMIN
    S->>C: GET /api/courses/mine
    C->>SV: getCoursesByInstructor(email)
    SV->>DB: findByInstructor_Email(email)
    DB-->>SV: Course entities
    SV-->>C: Course list
    C-->>J: JSON response
    J-->>N: Response
    N-->>A: JSON array
    A-->>R: Course data
    R-->>B: Render course list
```

### WebSocket Flow (Real-time violation notification)

```mermaid
sequenceDiagram
    participant I as Instructor UI
    participant F as Frontend STOMP
    participant N as Nginx
    participant B as Backend
    participant AI as AI Engine
    participant DB as Database

    I->>F: Open Monitoring Dashboard
    F->>N: STOMP connect to /assessment/ws
    Note over F,N: Cookie: access_token=eyJ...
    N->>B: proxy_pass to http://backend:8081/ws/
    B->>B: WebSocketAuthInterceptor validates JWT
    B->>B: Check role permissions
    B-->>F: Connection established
    F->>B: Subscribe /topic/proctoring/assessment/{assessmentId}/alerts
    AI->>B: POST /api/proctoring/violations/ingest
    Note over AI,B: HMAC signed callback with nonce replay protection
    B->>DB: Store violation record
    B-->>F: messagingTemplate.convertAndSend
    Note over B,F: /topic/proctoring/assessment/{assessmentId}/alerts
    F-->>I: Update dashboard UI
    Note over I: New violation card, sound alert
```

---

## 21. Project Folder Structure

```
learning-and-assessment-portal/
│
├── docker-compose.yml              # Multi-service orchestration
├── .env                            # Environment variables
├── README.md                       # Project README
│
├── backend/                        # Spring Boot Backend
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/java/com/miniprojects/learnandassessportal/
│       ├── controller/             # REST API endpoints (14 controllers: +ProfileController, +LessonProgressController)
│       ├── service/                # Business logic (37 classes & interfaces: +CodingProfileService, +PracticeSubmissionService, +LessonProgressService, Judge0Service, LinuxEnvironmentService, AiCapacityService, ExecutionSchedulerService, ExecutionPoolManager, PoolExecutor + 6 pool executors)
│       ├── model/                  # JPA entities (34 @Entity classes in 36 files — +CodingProfile, +PracticeSubmission, +TestCase, +LessonProgress, +AssessmentAttempt, +TimeExtension, +ExecutionJob; ViolationSeverity/ViolationTypes are enum holders)
│       ├── repository/             # Data access (33 repositories: +AssessmentAttemptRepository, +TimeExtensionRepository, +ExecutionJobRepository)
│       ├── dto/                    # Request/Response DTOs (50+ files: +ProfileResponse, +ProfileUpdateRequest, +ChangePasswordRequest, +LessonProgressRequest, +TimeExtensionRequest/Response)
│       ├── config/                 # Security, WebSocket, CORS config
│       ├── security/               # Permissions, auth policies (+AiIngestFilter, +CachedBodyHttpServletRequest)
│       └── exception/              # Global error handling
│
├── frontend/                       # React Frontend
│   ├── Dockerfile
│   ├── nginx.conf                  # Nginx config for SPA + API proxy
│   ├── package.json
│   └── src/
│       ├── pages/                  # Page components (Admin/Instructor/Student/Auth)
│       ├── components/             # Reusable components
│       ├── features/               # Feature modules (layouts, services)
│       ├── hooks/                  # Custom React hooks
│       └── lib/                    # Axios config, utilities, admin service
│
├── ai-proctoring-engine/           # Python AI Proctoring
│   ├── Dockerfile
│   ├── requirements.txt
│   ├── config.py
│   ├── main.py
│   ├── yolov8n.pt                  # YOLO model weights
│   ├── models/.deepface/weights/facenet_weights.h5
│   └── app/
│       ├── detectors/              # YOLO, FaceVerifier, HeadPose, NoiseDetector
│       ├── routes/                 # Flask blueprints (health, sessions, analysis)
│       ├── services/               # Session store, violation reporter
│       ├── websocket/              # SocketIO event handlers
│       └── utils/                  # Frame decoding utilities
│
├── infra/                          # Infrastructure
│   ├── proxy/                      # Nginx/Caddy templates for HTTPS
│   └── media/                      # SFU/Coturn config for WebRTC
│
└── document/                       # Project documentation
```

---

## 22. Security Features

### Authentication

| Feature | Implementation |
|---|---|
| **JWT-based auth** | HMAC-SHA512 signed tokens with configurable expiration |
| **Two-token system** | Short-lived access_token (15 min) + long-lived refresh_token (14 days) |
| **Cookie-based** | HttpOnly, SameSite cookies for token storage |
| **Google OAuth** | Server-side token verification with Google API client |
| **Role-specific login** | `/login/admin`, `/login/instructor` endpoints enforce role match |
| **Password hashing** | BCrypt with configurable strength |
| **Password change validation** | Current password required; server-side verification before update |

### Authorization

| Feature | Implementation |
|---|---|
| **URL-based rules** | Spring Security `requestMatchers` with role checks |
| **Method-level** | `@PreAuthorize` with granular permissions (COURSE_CREATE, etc.) |
| **Ownership checks** | `AuthorizationPolicyService` validates entity ownership |
| **Permission matrix** | `PermissionService` maps roles to granted authorities |
| **Server-side module unlock** | Students get 403 on any content read of a module whose predecessor quiz is not passed; locked modules' lessons are stripped from course responses (`assertModuleUnlocked` + `isStudentModuleLocked`) |
| **Progress ownership** | Lesson progress is always keyed to the JWT user (never a client-supplied userId) and enrollment-gated via `assertCourseAccess` |

### Data Security

| Feature | Implementation |
|---|---|
| **Encrypted storage** | Face embeddings encrypted with AES/GCM via JPA AttributeConverter |
| **HMAC signing** | AI-to-backend callbacks validated with HMAC-SHA256 + nonce replay protection |
| **AI Callback Filter** | `AiIngestFilter` — dedicated `OncePerRequestFilter` validates `X-AI-Api-Key`, `X-AI-Signature`, `X-AI-Nonce`, `X-AI-Timestamp` on `/api/proctoring/violations/ingest` POST requests; sets `ROLE_AI_ENGINE` authentication context |
| **Nonce replay protection** | Each AI callback carries a unique nonce; backend rejects duplicates |
| **Rate limiting** | Sliding window rate limiter for API endpoints |
| **CORS** | Configurable allowed origins with pattern matching |
| **Input validation** | Request DTOs validated with `@Valid` annotations |
| **SQL injection prevention** | JPA parameterized queries |
| **Delete-user cascade** | `@Transactional` full cascade order: refresh_tokens → quiz_attempts → enrollments → submissions → results → slots → proctoring sessions/violations → course/assessment instructor nullification → user deletion |

### Exam Security

| Feature | Implementation |
|---|---|
| **Fullscreen enforcement** | Browser Fullscreen API, exit triggers violation |
| **Tab switch detection** | `visibilitychange` event, limits configurable in policy |
| **Keyboard blocking** | Ctrl+S, Ctrl+P, Ctrl+U, F12, right-click blocked |
| **Copy-paste prevention** | Clipboard events intercepted |
| **DevTools detection** | Multiple methods to detect DevTools opening |
| **Single device session** | Concurrent session invalidation |
| **AI Identity Verification** | Three-tier chain: profile photo embedding (authoritative) + live capture embedding registered at exam start (cosine similarity >= 0.45, hard gate), then continuous matching during the exam |
| **Face Quality Gating** | `assessFrameQuality()` scores brightness + sharpness across sampled frames; rejects poor frames before sending to AI registration |
| **Non-AI Secure Mode** | When `aiProctoring=false`, browser security controls remain active; AI frame/audio analysis bypassed; backend still enforces policy thresholds from snapshot |
| **Webcam/Screen Feed Toggles** | Per-policy `webcamMonitoring` and `screenMonitoring` flags control feed visibility on instructor dashboard grid |

---

## 23. AI Models and Algorithms Used

### 23.1 YOLOv8n — Object Detection

- **Model**: Ultralytics YOLOv8 nano (5.2M parameters)
- **Purpose**: Detect unauthorized objects and count persons in the webcam frame
- **Input**: 640×640 RGB image
- **Output**: Bounding boxes with class labels and confidence scores
- **Classes monitored**: `person`, `cell phone`, `book`, `remote`
- **Violations detected**:
  - `MOBILE_PHONE_DETECTED` — Phone detected in frame (CRITICAL)
  - `UNAUTHORIZED_MATERIAL_DETECTED` — Book detected (LOW)
  - `MULTIPLE_PERSON_DETECTED` — More than one person (CRITICAL)
  - `NO_PERSON_DETECTED` — Person disappears for N frames (HIGH)
- **Configurable**: Confidence threshold, frame size, device (CPU/GPU), FP16 inference

### 23.2 MediaPipe FaceMesh — Head Pose Tracking

- **Model**: MediaPipe FaceMesh (478 landmarks, 3D)
- **Purpose**: Track head orientation and eye openness
- **Input**: RGB frame
- **Output**: 468 face landmarks, 3D head pose (yaw, pitch, roll), eye aspect ratio (EAR)
- **Algorithms**:
  - `solvePnP` (OpenCV): 6 facial reference points → head rotation angles
  - EAR (Eye Aspect Ratio): Distance between upper/lower eyelid landmarks
- **Violations detected**:
  - `LOOKING_AWAY` — Yaw or pitch exceeds threshold for N frames
  - `EYES_CLOSED` — EAR below threshold for N consecutive frames
- **Configurable**: Pose threshold (default 20°), eye threshold, consecutive frame limits

### 23.3 DeepFace (Facenet) — Face Verification

- **Model**: Google FaceNet with Inception ResNet v1 (88MB weights)
- **Purpose**: Verify student identity throughout the exam
- **Input**: Cropped face region (aligned)
- **Output**: 128-dimensional embedding vector
- **Algorithm**: Cosine similarity against BOTH the live-registered embedding and the profile-photo embedding (`verify_multi`); matching either proves the same person who passed registration is still present
- **Recovery ladder** (`get_embedding_with_confidence`): primary mediapipe detector → OpenCV fallback → CLAHE contrast enhancement (dim/backlit scenes) → upscale of small/distant faces (≥640px min-dim). Runs only to avoid false "no face detected".
- **Violations detected**:
  - `FACE_MISMATCH` — Similarity below threshold (HIGH, debounced over 3 consecutive frames)
  - `NO_FACE_DETECTED` — Face not visible (MEDIUM, debounced over 3 consecutive frames)
  - `IDENTITY_MISMATCH` — Continuous check fails for N consecutive frames (HIGH)
- **Configurable**: Match threshold (default 0.45), verification interval (every 10 frames), detection backend fallback (`opencv`), retry-enhance flag

### 23.4 Noise Detector — Audio Analysis

- **Algorithm**: Custom spectral analysis (not a pre-trained model)
- **Purpose**: Detect suspicious audio activity in the exam environment
- **Input**: 16kHz PCM audio buffer
- **Analysis**:
  - RMS energy calculation for sudden loud noises
  - FFT-based voice band ratio (500Hz–3000Hz)
  - Spectral entropy for speech vs. noise discrimination
- **Violations detected**:
  - `EXCESSIVE_NOISE` — Sudden loud noise (LOW)
  - `VOICE_ACTIVITY_DETECTED` — Speech patterns detected (MEDIUM)
  - `MULTIPLE_SPEAKERS_DETECTED` — Overlapping voices (HIGH)
- **Adaptive**: Background noise floor adapts to room conditions

### 23.5 Behavior Pattern Analysis

- **Algorithm**: Custom state-machine in `ProctoringAnalyzer.analyze_frame()`
- **Tracks**:
  - `no_person_streak` — Student absent from frame
  - `looking_away_events` — Repeated gaze deviation
  - `yolo_person_miss_streak` — YOLO doesn't detect a person
  - `no_face_streak` — Missing face (debounced over `NO_FACE_CONSECUTIVE_FRAMES`, default 3)
  - `multiple_face_streak` — 2+ people (debounced over `MULTIPLE_FACE_CONSECUTIVE_FRAMES`)
  - `identity_mismatch_streak` — Continuous identity check failure (debounced over `IDENTITY_MISMATCH_CONSECUTIVE_FRAMES`)
  - Person-box IoU merging — YOLO overlapping duplicate person boxes collapsed via `PERSON_BOX_IOU_THRESHOLD` (default 0.35) so one person is never counted twice
- **Derived violations**: `SUSPICIOUS_ABSENCE`, `PROLONGED_GAZE_DEVIATION`, `MULTIPLE_FACE_DETECTED`, `IDENTITY_MISMATCH`

---

## 24. Docker Deployment Architecture

### Service Topology

```mermaid
flowchart TB
    subgraph PROD["Production (pcdp.bitsathy.ac.in · compose project aiproc)"]
        RP["shared reverse-proxy<br/>{external network · nginx · docker.sock}"]
        RP -->|"/assessment/*"| FE2["assessment-frontend<br/>{served via proxy rules}"]
    end
    subgraph DC["Docker Compose (8 services + Linux exam envs)"]
        direction TB
        DB[("mysql<br/>:3307 (host-bound 127.0.0.1)")]
        BE["backend<br/>:8081 · single node<br/>{TZ=Asia/Kolkata, JDBC serverTimezone=Asia/Kolkata}]"
        AI["ai-proctoring-engine<br/>:5000 (internal)<br/>{MAX_SESSIONS=20}"]
        FE["frontend<br/>:3000 (nginx)<br/>{single-upstream backend_pool}"]
        JDB[("judge0-db")]
        JR["judge0-redis"]
        JS["judge0-server<br/>{prod image judge0-cgv2:latest}"]
        JW["judge0-workers"]
        LXE["Linux exam envs<br/>{per (assessment, student) Docker containers<br/>provisioned via backend → docker.sock}"]
        DOCKERD["host docker daemon<br/>{docker.sock → backend}"]
        DOCKERD -.docker run.-> LXE

        DB <--> BE
        BE <--> AI
        BE --> FE
        BE --> JS
        JS --> JDB
        JS --> JR
        JS --> JW
        BE --> DOCKERD

        subgraph OPT["Optional Profiles (dev)"]
            CD["caddy<br/>:80/443<br/>{profile: prod}"]
            NX["nginx<br/>:80/443<br/>{profile: https}"]
        end
    end
```

### Docker Compose Commands

```bash
# Start all services
docker compose up -d --build

# Start only backend stack
docker compose up -d mysql backend ai-proctoring-engine

# Start with HTTPS reverse proxy
docker compose --profile https up -d nginx-proxy

# View logs
docker compose logs -f backend

# Stop everything
docker compose down

# Fresh start (delete volumes)
docker compose down -v
```

### Container Details

| Service | Dockerfile | Base Image | Health Check | Key Port |
|---|---|---|---|---|
| `mysql` | Official image | `mysql:8.0` | mysqladmin ping | 127.0.0.1:3307:3306 |
| `backend` | Custom | `eclipse-temurin:21-jdk-alpine` | netcat TCP check | 8081:8081 |
| `frontend` | Custom | `nginx:stable-alpine` | wget to localhost | 3000:80 |
| `ai-proctoring-engine` | Custom | `nvidia/cuda:12.1.1-cudnn8-devel-ubuntu22.04` | curl health endpoint | (internal only) |
| `judge0-db` / `judge0-redis` / `judge0-server` / `judge0-workers` | Judge0 CE | official Judge0 images | TCP checks | (internal only) |
| Linux exam envs | Dynamic | `linux-assessment-systemd` (created per assessment+student by the backend via the Docker API) | — | (internal) |
| `nginx-proxy` (profile) | Official | `nginx:1.27-alpine` | — | 80, 443 |
| `certbot` (profile) | Official | `certbot/certbot` | — | — |

### Network and Volumes

- All services share `lap-network` bridge network
- `mysql_data` volume for database persistence
- `uploads_data` volume for file storage
- `ultralytics_config` volume for YOLO cache
- Environment variables managed through `.env` file
- **Capacity & timezone envs**: backend `PROCTORING_AI_CAPACITY_LIMIT: 20` (DB admission lease, `ai_capacity_leases`) ≤ engine `MAX_SESSIONS: 20` (hard backstop); `TZ=Asia/Kolkata` on backend/mysql/frontend + JDBC `serverTimezone=Asia/Kolkata` so slot windows and heartbeat sweeps agree on IST wall-clock
- **Execution pool envs**: `EXEC_POOL_PROGRAMMING=20`, `EXEC_POOL_LINUX=10`, `EXEC_POOL_WEB_STATIC=15`, `EXEC_POOL_WEB_DYNAMIC=10`, `EXEC_POOL_ML=5`, `EXEC_POOL_NETWORKING=8` (per-pool concurrency caps) + `EXEC_STUCK_JOB_TIMEOUT=120` (seconds before a stuck ASSIGNED/RUNNING job is retried or failed); scheduler intervals via `EXEC_SCHEDULER_PROCESS_MS` / `EXEC_SCHEDULER_RECOVERY_MS` / `EXEC_SCHEDULER_RETRY_MS`

### Production Deployment (pcdp.bitsathy.ac.in)

- **Live layout**: the deployed stack is the compose project **`aiproc`** on `aiserver` (`/Data/aiproc/docker-compose.yml`), sharing an external `reverse-proxy` nginx with several other projects; data persists in bind mounts (`/Data/aiproc/mysql`, `/Data/aiproc/uploads`), MySQL is host-bound `0.0.0.0:3307`, `CORS_ALLOWED_ORIGINS=*`, secrets inlined (no `${VAR}` substitution); project references are documented repo-side in `document/deploy/docker-compose.pcdp.yml`
- **aug17 update was a minimal in-place compose edit**: backend + frontend images bumped `v2.0 → v2.1` (`harry1709/assessment-backend:v2.1`, `harry1709/assessment-frontend:v2.1`), backend gained `/var/run/docker.sock` (per-student Linux assessment containers); rollback copy kept as `/Data/aiproc/docker-compose.yml.pre-aug17`
- **Capacity hardening (current)**: single backend node (warm-standby `backend-2` removed — in-process proctoring state, frame cache, WS relays, and AI callbacks made a second node a liability at the 20-student ceiling); AI admission is DB-enforced (`ai_capacity_leases`, migration **V034**, `PROCTORING_AI_CAPACITY_LIMIT=20`) with the engine's `MAX_SESSIONS=20` as the final 503 backstop; timezone standardized to **Asia/Kolkata**; both root compose and `document/deploy/docker-compose.pcdp.yml` carry the capacity + `TZ` envs
- **Judge0 runs a custom on-server image `judge0-cgv2:latest`** (sources in `/Data/aiproc/judge0-cgv2`): `isolate_job.rb` uses `@box_id = submission.id % 100` (+ cg-mem fallback) instead of the stock `% 2147483647` — the stock form failed every submission once ids crossed 100 (empty sandbox → `No such file or directory - /box/Main.java` → status 13); `root` added to sudoers (`root ALL=(ALL) NOPASSWD: ALL`), `ENABLE_PER_PROCESS_AND_THREAD_*_LIMIT=true` for cgroup-v2 isolate mode; Java language id 62 may additionally be pinned to a small heap via `document/deploy/judge0-java-jvm-memory-limit.sql`
- **Shared-proxy note**: after recreating the frontend container the shared nginx kept a stale upstream IP (502 on `/assessment/`); a reload (`docker exec proxy nginx -s reload`) fixed it without restarting the proxy or touching the other projects

---

## 25. Challenges Faced

### 25.1 AI Model GPU Compatibility
**Challenge**: The AI Proctoring Engine uses TensorFlow (for FaceNet), PyTorch (for YOLOv8), and OpenCV simultaneously. On systems without NVIDIA GPU, TensorFlow would error or PyTorch would fail to initialize CUDA. The Docker image was based on `nvidia/cuda` image, which is 3GB+ and requires GPU drivers.

**Impact**: Container wouldn't start on laptops without NVIDIA GPU. The `docker-compose.yml` GPU `deploy` block blocked startup on non-GPU machines.

**Solution**: 
- Set `YOLO_DEVICE` to `cpu` as the default
- Made the GPU `deploy` block optional (commented out with instructions)
- Added `CUDA_MODULE_LOADING=LAZY` to prevent TensorFlow from crashing if CUDA is absent
- Configured the engine to gracefully fall back to CPU for all models

### 25.2 FaceNet Weight Download Failures
**Challenge**: DeepFace downloads `facenet_weights.h5` (~88MB) on first run. The download often fails (especially from within Docker build) or results in a truncated/corrupt file. A corrupted weight file causes silent model loading failure later.

**Solution**:
- Pre-downloaded the weights into the image at `/app/models/.deepface/weights/facenet_weights.h5`
- Added `DEEPFACE_MIN_WEIGHT_BYTES` check to validate file size (minimum 10MB)
- Set `DEEPFACE_HOME` to `/app/models` in the container so it uses the pre-downloaded weights

### 25.3 Real-Time Frame Processing Performance
**Challenge**: Analyzing every webcam frame with YOLOv8 + MediaPipe + DeepFace is computationally expensive. On CPU, this would cause significant lag between frame capture and violation detection.

**Solution**:
- Frame skip counter (process every Nth frame, default every 2nd)
- Async processing: frames accepted immediately (HTTP 202), analyzed in background thread pool
- Frame resize before processing (max 640px width)
- Configurable analysis interval for face verification (every 20 frames) and head pose (every 2 frames)
- GPU batch processing with FP16 inference when available
- In-flight frame deduplication to prevent queue buildup

### 25.4 JPA Serialization with Hibernate Proxies
**Challenge**: When fetching `CourseEnrollment`, the lazy-loaded `course` and `student` fields are Hibernate proxies. Jackson failed to serialize these proxies with `InvalidDefinitionException: No serializer found for class ByteBuddyInterceptor`.

**Solution**:
- Added `@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})` to `Course` and `User` entities
- This tells Jackson to ignore the Hibernate-specific proxy fields

### 25.5 Frontend Face Quality Assessment Rejects Valid Faces
**Challenge**: The `assessFrameQuality()` function used center-region contrast as a sharpness proxy. Even illumination (ideal for AI face recognition) produces low center-region contrast because there are no harsh shadows. The condition `maxLocalContrast > 25 || avgGlobalContrast > 15` failed for evenly-lit faces, causing all frames to be rejected before reaching the AI engine. The post-capture quality gate prevented frames from ever being sent to AI registration.

**Impact**: Users saw "Blurry Camera Image" or "No Face Detected" despite a clearly visible face.

**Solution**:
- Changed sharpness detection to use **Laplacian variance** (a standard blur detection metric) instead of center-region contrast
- Adjusted brightness threshold to work with both global average and center-region average
- Added frame quality scoring that weighs brightness and sharpness together for "best frame" selection
- The quality gate now passes well-lit, sharp faces while still rejecting genuinely blurry or dark frames

### 25.6 422 FACE_NOT_DETECTED Becomes Misleading "AI_SERVICE_UNAVAILABLE"
**Challenge**: `HttpAiProctoringGateway.postWithFallback()` uses `restTemplate.exchange()` which throws on ANY non-2xx response. The Python AI engine returns HTTP 422 with a meaningful body `{error: "FACE_NOT_DETECTED", message: "No face detected"}` when DeepFace cannot find a face in the frame. The backend caught the exception and eventually returned `{identityVerified: false, errorCode: "AI_SERVICE_UNAVAILABLE"}` — a completely misleading error.

**Solution**:
- Added response parsing in `HttpAiProctoringGateway` to distinguish between server errors (5xx) and business logic errors (422)
- 422 responses are handled gracefully: the error code from the AI response body is propagated as-is instead of being replaced with `"AI_SERVICE_UNAVAILABLE"`
- Frontend receives the correct error and can show "No face detected — please adjust your camera" instead of "AI service unavailable"

### 25.7 DeepFace Model First-Load Latency
**Challenge**: DeepFace downloads `facenet_weights.h5` (~88MB from GitHub) on the first inference request. During download (30-60 seconds), all requests return 422 FACE_NOT_DETECTED because the model isn't loaded yet.

**Solution**:
- Model warmup in `ProctoringAnalyzer.warmup()` called at application startup with a dummy frame
- Pre-downloaded weights included in the Docker image at `/app/models/.deepface/weights/facenet_weights.h5`
- `DEEPFACE_HOME` environment variable points to `/app/models` to use pre-downloaded weights
- Minimum weight file size check (`DEEPFACE_MIN_WEIGHT_BYTES`) to validate weight file integrity

### 25.7b Identity Match Threshold Too Strict (0.70 → 0.45)
**Challenge**: The identity pipeline enforced a cosine-similarity threshold of **0.70** (engine `FACE_MATCH_THRESHOLD`, backend `proctoring.identity-confidence-threshold`, frontend fallback). FaceNet's operational same-person threshold is ~0.32, so the strict 0.70 rejected genuine students under normal lighting and blocked the exam entirely (`FACE_MISMATCH`).

**Solution**:
- Lowered the threshold to **0.45** consistently across all layers (engine config, `Analysis.py`, `FaceVerifier`, backend `application.properties`, compose env, frontend `useProctoring`)
- Kept the detection-confidence floor low (it only answers "is a face present?"), while identity matching stays strict at 0.45 ("is it the right person?")
- Added a **detection recovery ladder** in `FaceVerifier.get_embedding_with_confidence()` (mediapipe → opencv → CLAHE → upscale) so a real face in dim/distant light is not misreported as "no face"
**Challenge**: The application originally had a `FACULTY` role, which was removed during development. Existing database rows had `FACULTY` values, and the schema migration had to handle this transition.

**Solution**:
- Created `SchemaMigrationConfig` to convert `FACULTY` → `INSTRUCTOR` in the database on startup
- Updated all constants, method names, and frontend routes that referenced FACULTY

### 25.9 Concurrent Session Management
**Challenge**: Students could log in from multiple devices, creating security and fairness concerns. Proctoring sessions needed to be unique per student per assessment.

**Solution**:
- Concurrent login detection: when a user logs in, any existing refresh tokens for that user are revoked
- The login response includes `concurrentLoginDetected: true` and `revokedSessions: count`
- Proctoring sessions enforce one active session per student per assessment
- Session token hashing and validation for secure session identification

### 25.10 Large File Upload Handling
**Challenge**: Bulk CSV uploads for course content, assessment questions, and practice problems could be large (50MB maximum). The system needed to handle file parsing efficiently.

**Solution**:
- Configured `spring.servlet.multipart.max-file-size=50MB` and `max-request-size=50MB`
- Dedicated upload services (`BulkUploadService`, `AssessmentQuestionUploadService`, `QuizUploadService`) with CSV parsing using `commons-csv`
- Validation of each row before processing to provide detailed error messages

### 25.11 WebSocket Authentication
**Challenge**: STOMP WebSocket connections need authentication, but WebSocket handshake doesn't support custom headers. The JWT token needed to be extracted from cookies during the handshake.

**Solution**:
- Created `WebSocketHandshakeInterceptor` to extract `access_token` and `jwt` cookies from the HTTP upgrade request
- Created `WebSocketAuthInterceptor` (ChannelInterceptor) to validate JWT on CONNECT messages and check session ownership for subscribed topics
- Added role-based topic access control

### 25.12 Cross-Origin and HTTPS Requirements
**Challenge**: Browser camera and microphone APIs require a secure context (HTTPS or localhost). When accessing from LAN IP addresses, the browser blocked media access. CORS configuration also needed careful handling.

**Solution**:
- Provided Nginx and Caddy HTTPS proxy configurations with Let's Encrypt
- Added `infra/proxy/` directory with HTTP/HTTPS template configurations
- CORS configuration supports pattern-based origin matching in Spring Security
- Added Windows firewall script for LAN access
- Configurable `SameSite=None; Secure` cookie settings for cross-origin auth

### 25.13 Judge0 Sandbox "Internal Error" Under Load (Sandbox ID Collision)
**Challenge**: After ~100 real submissions, Java (and then Python) assessments failed with status 13 Internal Error and `No such file or directory @ rb_sysopen - /box/Main.java`. It looked like a JVM heap problem (`Could not reserve enough space for 256000KB object heap`), but was actually a sandbox-id bug: the running Judge0 image used `isolate_job.rb` with `@box_id = submission.id % 2147483647`, so once the submission id reached 100 the sandbox directory could not be initialized and the compile failed.

**Solution**:
- Root-caused it as **not** a heap issue — the JVM flags were a red herring; the executor never reached `javac`
- Rebuilt a custom `judge0-cgv2:latest` image from `/Data/aiproc/judge0-cgv2` with `@box_id = submission.id % 100` plus a cg-mem fallback, a `root ALL=(ALL) NOPASSWD: ALL` sudoers entry, and cgroup-v2 isolate configuration
- Recreated `judge0-server` + `judge0-workers`; verified Java (`HELLO`, ~53 MB, 0.038 s) and Python now return **Accepted** (status 42)
- Optional `document/deploy/judge0-java-jvm-memory-limit.sql` still caps the Java heap if needed (a lasting in-image fix is preferred over a SQL tweak that image re-seeding wipes)



## 26. Project Novelty

1. **Multi-modal AI Proctoring**: Combines YOLOv8 (object detection), DeepFace (face verification), MediaPipe (head pose), and audio analysis (speech detection) in a single pipeline — most proctoring systems use only one or two modalities.

2. **Real-time WebSocket Monitoring**: Violations are streamed to the instructor dashboard in real-time via STOMP WebSocket, enabling immediate intervention (warn, terminate, approve) — unlike batch-processing systems that only provide post-exam reports.

3. **All-in-One Platform**: Courses, assessments, practice, and proctoring in one system with shared authentication and role management — eliminates the need for multiple separate tools.

4. **Hidden Test Cases**: Assessment evaluation uses both visible and hidden test cases, ensuring fair grading even if students see the visible test outputs during the exam.

5. **Comprehensive Student Profiles & Dashboards**: Students get an integrated profile with LeetCode/GitHub/LinkedIn integration plus 4 role-specific dashboards (learning, assessment, proctoring, achievements) — turning the platform into a portfolio-ready career companion, not just an exam tool.

6. **Configurable Proctoring Policy Per Assessment**: Each assessment has 30+ independently configurable proctoring flags (face detection, tab switch, audio monitoring, AI/Non-AI mode, webcam/screen toggles), allowing instructors to tailor security to each exam's requirements.

7. **Intelligent Face Quality Gating**: The frontend performs pre-AI face quality assessment (brightness + Laplacian sharpness analysis) before sending frames to the AI engine, reducing false rejections and improving the identity verification success rate.

8. **AI/Non-AI Proctoring Split**: Assessments can run in full AI mode or non-AI mode (browser security only), with independent webcam/screen monitoring toggles — enabling flexible proctoring policies for different exam types.

9. **Code Review with Reattempt Workflow**: Students can request code reviews, instructors provide feedback, and reattempts can be granted — supporting an iterative learning process within the assessment system.

10. **Instructor Rejoin Feature**: Instructors can selectively unblock terminated sessions for rejoin, with intelligent blocking for critical violations (tab switches, fullscreen exits, AI violations) vs. permissive rejoin for soft terminations.

11. **Docker-first Deployment**: All eight services (frontend, backend, MySQL, AI engine, Judge0 server, Judge0 workers, Judge0 DB, Judge0 Redis) plus per-student Linux exam environments run in containers with health checks, dependency ordering, and zero-configuration networking.

---

## 27. Advantages

| Advantage | Description |
|---|---|---|
| **Comprehensive** | Single platform for learning, assessment, proctoring, and career profile management |
| **AI-Powered** | Real-time detection of 12+ violation types using multiple ML models |
| **Scalable** | Docker-based microservices architecture with independent scaling |
| **Configurable** | Per-assessment proctoring policies with 30+ settings (AI/Non-AI, webcam/screen toggles) |
| **Automated** | Auto-graded assessments (coding via Judge0 + hidden test cases, MCQ with negative marking, Linux verifier scripts) |
| **Real-Time** | WebSocket-based live monitoring and instant violation alerts |
| **Secure** | JWT auth, encrypted storage, HMAC verification, AI callback filter, role-based access |
| **Profile-Rich** | Comprehensive user profiles with academic fields, coding platform integration (LeetCode, GitHub, LinkedIn), and student dashboards |
| **User-Friendly** | Modern React UI with Tailwind CSS, intuitive navigation, loading skeletons, empty states, confirm dialogs |
| **Portable** | Works on any OS with Docker Desktop; GPU support optional |
| **Audit Trail** | Complete logging of all sensitive operations with before/after snapshots |
| **Resilient** | AI engine retry/fallback logic, frame deduplication, heart-beat timeout handling, graceful error propagation |

---

## 28. Limitations

| Limitation | Description | Potential Fix |
|---|---|---|
| **CPU-bound AI** | Without GPU, frame processing is slow (2-3 FPS) | Cloud inference or GPU-equipped server |
| **Single AI engine instance** | Not horizontally scalable for large exams | Add load balancer + multiple AI workers |
| **20-student AI ceiling (single node)** | The production target is **20 concurrent AI-proctored students** (DB lease gate + engine `MAX_SESSIONS`). One MySQL + one GPU is the hard ceiling; `FrameCacheService` is in-memory per instance | Scale out with clustering (Redis/Kafka + sharded MySQL) when the workload exceeds 20 |
| **Engine restart clears in-memory sessions** | AI engine restart drops its in-memory session store; DB leases survive (authoritative) and sessions are re-seeded on demand (`reseedAiSession`) | Event-sourced engine store / persistence layer |
| **Judge0 sandbox runs unprivileged** | cgroup/ulimit resource limits on the Judge0 workers are documented but not hard-enforced | Harden with stricter sandbox policy / resource quotas |
| **No screen content analysis** | Screen feed is shown to the monitor but its content is not analyzed (no OCR) | Add OCR/screen analysis module |
| **No plagiarism detection** | Code submissions not compared against peers | Integrate MOSS or similar tool |
| **No true real-time video** | Monitor shows cached webcam/screen frames (connected-only, best-effort), not a live WebRTC stream | Add WebRTC/LiveKit streaming (`infra/media/` present) |
| **Basic notification system** | Only toast notifications, no email/SMS | Add email notification service |
| **No offline support** | Requires continuous internet connection | PWA offline capabilities |
| **Judge0 language set bounded** | Judge0 CE ships a fixed compiler allow-list | Extend the Judge0 language allow-list |
| **Non-programming execution pools are placeholders** | The Linux/Web/WebDynamic/ML/Networking pool executors are registered and tracked in `execution_jobs`, but only Programming runs real async executions — Linux grading still uses the interactive terminal + finish-time verifiers, and Web/ML/Networking record tracking outcomes pending dedicated runtime infrastructure | Deploy per-pool container fleets (pre-warmed Ubuntu/Node/ML images, network namespaces) behind the existing `PoolExecutor` interface |
| **Linux env depends on Docker daemon** | Per-student Linux containers need Docker API access; stale-container name conflicts can block startup | Auto-clean stale containers on assignment |
| **Basic learning analytics** | Student dashboards show summary stats but lack visual charts | Add charts/graphs for progress trends |

---

## 29. Future Enhancements

1. **Video Streaming for Monitoring**: Add WebRTC-based live video feed from student webcam to instructor dashboard using LiveKit/SFU infrastructure (already present in `infra/media/`)

2. **Plagiarism Detection**: Integrate MOSS (Measure of Software Similarity) or JPlag to compare code submissions

3. **Web / ML / Networking assessment kinds**: the execution architecture already scaffolds them — `execution_jobs` routing, dedicated pools (WEB_STATIC/WEB_DYNAMIC/ML/NETWORKING) with registered executors, and kind detection from category/type names; deploying each pool's runtime infrastructure (Node.js containers, ML images, network namespaces) turns on real Web/ML/Networking exams, with essay/diagram question types beyond that

4. **AI-Based Auto-Scheduling**: Automatically assign assessment slots based on student preferences and availability

5. **Proctoring Dashboard Analytics**: Charts showing violation trends, session durations, and risk score distributions

6. **Email/SMS Notifications**: Notify students about upcoming exams, results, and instructor actions

7. **PWA Support**: Offline access to course materials, push notifications

8. **Multi-language Code Execution**: Add support for more programming languages (Go, Rust, Kotlin)

9. **Voice Biometrics**: Use voice recognition as an additional identity verification factor

10. **Gaze Tracking**: Detect if student is looking at another monitor or reading from a book using finer-grained eye tracking

11. **Learning Path Recommendations**: AI-based course recommendations based on student performance

12. **White-Label Branding**: Allow institutions to customize the platform with their logos and colors

13. **Expanded Coding Profile Integrations**: Add CodeChef, Codeforces, HackerRank, and other competitive programming platform integrations

14. **Profile Badge Sharing**: Allow students to share achievement badges and coding profile stats on social media or embed on personal portfolios

15. **Leaderboard & Gamification**: Add coding contest leaderboards, experience points, and level progression based on learning activity

---

## 30. Project Outcome

The Learning and Assessment Portal successfully delivers:

- ✅ **Working online course delivery** with video, PDF, and text lessons organized into structured modules
- ✅ **Automated assessments in three formats** — coding (Judge0 compilation + hidden test cases + instant scoring), MCQ (auto-graded with optional negative marking), and Linux task labs (verifier-script grading in per-student containers)
- ✅ **AI-powered proctoring** detecting phones, multiple persons, face mismatch, looking away, eye closure, and suspicious audio — with configurable AI/Non-AI mode and webcam/screen feed toggles
- ✅ **Real-time monitoring dashboard** with WebSocket-based violation alerts and instructor intervention capabilities (approve, reject, warn, terminate, override, allow rejoin)
- ✅ **Role-based access** with Admin creating/assigning/CRUD, Instructors managing owned content, and Students learning/exams
- ✅ **Comprehensive profile management** with personal info, academic/professional fields, avatar upload, and integrated LeetCode/GitHub/LinkedIn coding profiles
- ✅ **Student learning/assessment/proctoring dashboards** with progress tracking, compliance scoring, and gamified achievement badges (9 types)
- ✅ **AI identity verification** with face quality gating (brightness + sharpness), DeepFace Facenet registration, and continuous cosine-similarity verification
- ✅ **Secure exam environment** with fullscreen enforcement, keyboard blocking, tab-switch detection, copy-paste prevention, and identity verification
- ✅ **Practice submission system** with persistent attempt tracking, test case evaluation, and status/score computation
- ✅ **Server-persisted lesson progress** (V029 + schema guard) with localStorage offline fallback — progress follows the student across devices
- ✅ **Server-enforced sequential module unlock** — students cannot read/take locked modules' content by URL
- ✅ **Per-attempt question configuration** — negative marking, question count, and seeded per-student randomization across all assessment kinds
- ✅ **Mixed question types** — single-answer, multiple-answer (order-insensitive), and fill-in-the-blank (case-insensitive, accepted-answer lists) can coexist in one assessment
- ✅ **Standardized scoring** — instructor-configured marks per question and partial credit, negative marking applied only to wrong answers, Answered derived from submissions and Never/Not-Answered always Total − Answered
- ✅ **Two-step bulk import** — parse → validate (row-level + duplicate detection) → **no-save preview** → import for assessment questions
- ✅ **Non-AI webcam monitoring** — frames stream to the live monitor without AI analysis; monitor Cam/Screen readiness derives from actual frame flow (6 s / 20 s staleness)
- ✅ **Production Judge0 sandbox** — custom `judge0-cgv2` image fixes the isolate sandbox-id collision (submissions ≥ id 100) so Java/Python are reliably Accepted
- ✅ **Instructor rejoin feature** allowing selective unblocking of terminated sessions for legitimate reconnections
- ✅ **Docker deployment** — 8-service compose topology (frontend, single backend node, AI engine, MySQL, Judge0 ×4, Linux exam envs) that start in a single command, plus a production `aiproc` deployment sharing a reverse proxy on aiserver (pcdp.bitsathy.ac.in)
- ✅ **Production capacity hardening** — **20 concurrent AI-proctored students** on a single backend with DB-enforced AI admission (`ai_capacity_leases` V034, atomic `INSERT…SELECT`, 503 on overflow), engine `stop_proctoring` on every terminal path, 60s lease-reconcile sweep, and heartbeat-driven lease refresh; timezone standardized to **Asia/Kolkata**
- ✅ **First-class attempt lifecycle** — `assessment_attempts` (V035) with frozen per-attempt question sets, device/session binding, and non-destructive reattempts (parent chain; submissions/results/sessions scoped by `attempt_id`)
- ✅ **Instructor time extensions** — per-student or slot-wide deadline grants with an immutable `time_extensions` audit trail, surfaced in Student Allocations and Live Monitoring, enforced via `effective_deadline_at`
- ✅ **Centralized execution architecture** — `execution_jobs` (V036) + scheduler with 6 isolated pools (per-pool concurrency caps), idempotent execution keys, student-vs-infrastructure error classification with bounded retries, stuck-job recovery, WebSocket status topics, and job cancellation on finish/terminate/expiry
- ✅ **Verified resilience** — 40/40 backend tests (temurin-21), engine + backend capacity rejected the 21st session with 503, backend restart preserved leases, engine-down `end` still released capacity, HMAC ingest (Base64 HMAC-SHA256) + key rotation, Judge0 C/C++/Java/Python/JS regression, SockJS through the single upstream, and a full live student exam flow (start → approve → start-exam → register-face → heartbeat → analyze-frame → terminate)
- ✅ **Scalable architecture** with independent services communicating via REST and WebSocket

The platform serves as a production-ready solution for educational institutions transitioning to online assessment with academic integrity guarantees.



---

*Document generated in July 2026 · updated August 2026 (CODING/MCQ/LINUX assessment types, Judge0 code execution, mixed question types SINGLE/MULTIPLE/FILL_BLANK, standardized scoring with marks-per-question + partial credit + negative-marking-only-on-wrong, negative marking + per-attempt question draw, two-step CSV import with no-save preview, non-AI webcam monitoring with live frame-readiness, resizable Linux workspace, server-persisted lesson progress, server-side module unlock, production capacity hardening — single backend, DB lease-gated AI admission for 20 concurrent proctored students, Asia/Kolkata timezone, HMAC-verified ingest — attempt lifecycle records with non-destructive reattempts (V035), instructor time extensions (individual + slot-wide), centralized execution architecture with 6 isolated pools (V036), and an updated 8-service Docker topology + production pcdp/judge0-cgv2 deployment)*
