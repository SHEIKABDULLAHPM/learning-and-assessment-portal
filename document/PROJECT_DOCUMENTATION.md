# Learning and Assessment Portal - Complete Technical Documentation

## Interview-Ready Executive Summary

The Learning and Assessment Portal is a secure, role-driven platform that combines:

- E-learning delivery
- Coding assessments with automatic evaluation
- Real-time AI-powered exam proctoring

### What makes this project strong for placement interviews

- Full-stack ownership: frontend, backend, database, and AI microservice integration
- Real-time architecture: WebSocket-based live monitoring and alerting
- Security-first assessment workflow: identity checks, behavior tracking, policy enforcement
- Production mindset: Dockerized multi-service deployment and modular design

### One-line project pitch

This system provides a complete online learning and assessment lifecycle, from course delivery to secure proctored coding exams with live faculty supervision and automated evaluation.

---

## Interview Presentation Flow

Use this order during HR or technical interviews:

1. Problem statement and why secure online assessments are hard
2. High-level architecture and module separation
3. Key features by user role (student, instructor, faculty, admin)
4. End-to-end workflow of a real assessment session
5. AI proctoring internals and real-time alert pipeline
6. Security and scalability considerations
7. Impact and possible future enhancements

## 1. Project Overview

The Learning and Assessment Portal is a full-stack platform for:

- Role-based learning delivery (Student, Instructor, Faculty)
- Course, module, lesson, quiz, and coding-practice management
- Secure coding assessments with automated evaluation
- AI-assisted online exam proctoring with real-time monitoring and alerts

The solution uses a distributed architecture:

- Frontend: React (Vite), role-based SPA
- Backend: Spring Boot REST + WebSocket, business logic and persistence
- Database: MySQL (JPA/Hibernate)
- AI Engine: Python Flask microservice for computer vision and audio analysis

---

## 1.1 System Design Goals

- Build a role-based learning and examination ecosystem in one platform
- Prevent malpractice during online assessments using AI and browser security controls
- Support both asynchronous learning and real-time exam monitoring
- Keep modules independently maintainable and deployable

---

## 1.2 User Roles and Responsibilities (Three Roles)

The system has exactly **three user roles**: Instructor, Faculty, and Student. The legacy ADMIN role has been removed. Users with existing ADMIN records in the database are automatically migrated to FACULTY on startup.

| Role | Primary Domain | Responsibilities | Login Method |
|------|---------------|-----------------|--------------|
| **Student** | Learning & Assessment | Enrolls in courses, consumes lesson content, takes quizzes, books assessment slots, attends proctored coding exams, writes code against visible test cases, submits against all test cases, views results, requests code review (requires ≥90% score) | Email/password registration or Google OAuth via `/login` |
| **Instructor** | Content Creation & Management | Creates/edits/deletes courses, modules, lessons, quizzes, and practice problems; creates and manages assessments (title, description, scheduling, duration, slots); manages question bank (CRUD, CSV bulk upload); allocates student slots; views all results and submissions; provides code review feedback; monitors proctoring sessions; approves/rejects/terminates sessions | Auth ID + password via `/instructor/login` |
| **Faculty** | Proctoring & Monitoring | Monitors live exam sessions via WebSocket real-time dashboard; approves pending proctoring sessions; rejects sessions with reason; sends warnings to students; flags suspicious candidates; terminates active sessions; marks sessions as invalid; reviews violation logs per assessment | Auth ID + password via `/faculty/login` |

### Key Distinctions

- **Instructors** own the content and assessment lifecycle. They have full CRUD on courses, modules, lessons, quizzes, practice problems, assessments, questions, and slots. They can view all results and provide code review feedback.
- **Faculty** have no content management permissions. They exclusively handle proctoring operations — approving sessions, monitoring live feeds, and taking disciplinary actions. They cannot create or modify assessments, questions, slots, or view results.
- **Students** are consumers. They cannot create any content but have their own workspace for learning, practice, and exams. They can only view their own results and slots, book their own assessment time slots, and request code review when eligible.

---

## 1.3 Comprehensive Role-Permission Matrix

### Assessment Module Permissions

| Feature / Action | Student | Instructor | Faculty |
|-----------------|:-------:|:----------:|:-------:|
| **Assessment CRUD** | | | |
| Create assessment | ✗ | ✓ | ✗ |
| View assessment list | ✓ (all) | ✓ (own) | ✓ (all) |
| View assessment details | ✓ | ✓ | ✓ |
| Update assessment settings | ✗ | ✓ (own)* | ✗ |
| Delete assessment | ✗ | ✓ (own)* | ✗ |
| **Question Management** | | | |
| Add question | ✗ | ✓ | ✗ |
| View questions (incl. hidden test cases) | ✗ | ✓ | ✗ |
| View own assigned questions (visible test cases only) | ✓ | ✗ | ✗ |
| Update question | ✗ | ✓ | ✗ |
| Delete question | ✗ | ✓ | ✗ |
| Upload questions via CSV | ✗ | ✓ | ✗ |
| Download CSV template | ✓ | ✓ | ✓ |
| **Slot Management** | | | |
| View slot schedule | ✓ | ✓ | ✓ |
| Book own slot | ✓ | ✗ | ✗ |
| View own booked slots | ✓ | ✗ | ✗ |
| Create slot for any student | ✗ | ✓ | ✗ |
| View all slots (with filters) | ✗ | ✓ | ✗ |
| Update any slot | ✗ | ✓ | ✗ |
| Delete any slot | ✗ | ✓ | ✗ |
| **Code Execution** | | | |
| Run code (visible test cases only) | ✓ | ✗ | ✗ |
| Submit code (all test cases) | ✓ | ✗ | ✗ |
| Finish assessment | ✓ | ✗ | ✗ |
| **Results** | | | |
| View own result for assessment | ✓ | ✗ | ✗ |
| View own results list | ✓ | ✗ | ✗ |
| View all results for an assessment | ✗ | ✓ | ✗ |
| **Code Review** | | | |
| Request code review (≥90% required) | ✓ | ✗ | ✗ |
| View reviewable submissions | ✗ | ✓ (own assessments) | ✗ |
| Submit instructor feedback | ✗ | ✓ | ✗ |
| **Proctoring** | | | |
| Start proctoring session | ✓ | ✗ | ✗ |
| Start exam (begin coding) | ✓ | ✗ | ✗ |
| Send heartbeat | ✓ | ✗ | ✗ |
| Send webcam frame | ✓ | ✗ | ✗ |
| View pending sessions | ✗ | ✗ | ✓ |
| Monitor live sessions | ✗ | ✓ | ✓ |
| Approve session | ✗ | ✓ | ✓ |
| Reject session | ✗ | ✓ | ✓ |
| Send warning | ✗ | ✓ | ✓ |
| Flag student | ✗ | ✓ | ✓ |
| Terminate session | ✗ | ✓ | ✓ |
| Mark session invalid | ✗ | ✓ | ✓ |
| View session logs | ✗ | ✓ | ✓ |

> \* Instructor must **own** the assessment to update or delete it. Ownership is verified at the service layer.

### Course & Content Module Permissions

| Feature / Action | Student | Instructor | Faculty |
|-----------------|:-------:|:----------:|:-------:|
| View courses | ✓ | ✓ (own + all) | ✓ |
| Create/Update/Delete course | ✗ | ✓ | ✗ |
| Manage modules/lessons | ✗ | ✓ | ✗ |
| Take quizzes | ✓ | ✗ | ✗ |
| View quiz results | ✓ (own) | ✓ (all) | ✗ |
| Create/Update/Delete quizzes | ✗ | ✓ | ✗ |
| Practice problems (view/solve) | ✓ | - | ✗ |
| Manage practice problems | ✗ | ✓ | ✗ |

## 2. Technology Stack

### Frontend

- React 19 + Vite
- React Router (route segmentation by role)
- TanStack Query (server-state management)
- Axios (HTTP client with auth refresh flow)
- Monaco Editor (coding assessment and practice)
- STOMP over SockJS (real-time proctoring feed)

### Backend

- Spring Boot 3.5.x (Java 21)
- Spring Security (JWT cookie auth, role authorization)
- Spring Data JPA (ORM)
- Spring WebSocket (STOMP broker)
- MySQL 8
- JDoodle integration for code execution

### AI/Proctoring

- Flask + Flask-SocketIO
- YOLOv8 (person/phone/object detection)
- DeepFace (identity verification)
- MediaPipe (head pose and eye behavior)
- Audio signal processing (noise and voice-activity heuristics)

### Deployment

- Docker Compose orchestration for frontend, backend, database, AI service
- Optional reverse proxies and production profiles for extended infrastructure

---

## 3. High-Level Architecture

```mermaid
flowchart LR
  U[Student / Faculty / Instructor Browser] --> F[Frontend SPA - React]
  F -->|REST /api| B[Spring Boot Backend]
  F -->|STOMP /ws| B
  B -->|JPA| DB[(MySQL)]
  B -->|HTTP /api/ai/*| AI[AI Proctoring Engine - Flask]
  AI -->|Violation callbacks| B
  B -->|WebSocket Topics| F
```

## 3.1 Layered Design View

```mermaid
flowchart TB
  subgraph Client Layer
    UI[React SPA]
  end

  subgraph Application Layer
    API[Spring Boot REST APIs]
    WS[Spring WebSocket Broker]
    AUTH[Auth and Security]
    ORCH[Assessment and Proctoring Orchestration]
  end

  subgraph Intelligence Layer
    AIP[Flask AI Proctoring Engine]
    CV[YOLO + DeepFace + MediaPipe]
    AUD[Audio Analysis]
  end

  subgraph Data Layer
    MYSQL[(MySQL)]
  end

  UI --> API
  UI --> WS
  API --> AUTH
  API --> ORCH
  API --> MYSQL
  ORCH --> AIP
  AIP --> CV
  AIP --> AUD
  AIP --> API
```

## 3.2 Module Interaction Map

```mermaid
flowchart LR
  S[Student Module] --> ASMT[Assessment Module]
  I[Instructor Module] --> CONTENT[Course and Content Module]
  I --> ASMT
  F[Faculty Monitor Module] --> PROCTOR[Proctoring Module]
  ASMT --> PROCTOR
  PROCTOR --> AI[AI Engine]
  ASMT --> CODE[Code Execution Module]
  CODE --> JD[JDoodle]
  CONTENT --> DB[(Database)]
  ASMT --> DB
  PROCTOR --> DB
```

---

## 4. Implemented Features by Layer

## 4.1 Frontend Features

### 4.1.1 Authentication and Role-Based Access

- Login/register flows for students
- Dedicated role login for instructor/faculty/admin
- Cookie-based session handling
- Protected route guards per role
- Automatic session refresh and retry on token expiry

### 4.1.2 Student Learning Experience

- Student dashboard and enrolled/available course access
- Course player with module and lesson progression
- Lesson content rendering for text/video/pdf-type resources
- Quiz participation and quiz result display
- Practice coding workspace

### 4.1.3 Instructor Content and Assessment Management

- Create/update/delete courses
- Create/manage modules and lessons
- Quiz creation and CSV upload workflows
- Practice problem management and CSV upload workflows
- Assessment lifecycle management:
  - Assessment creation and scheduling
  - Question bank setup (manual and CSV)
  - Student slot allocation and schedule control
  - Review of submissions and result analytics

### 4.1.4 Secure Assessment Experience

- Full-screen secure exam workspace
- Anti-cheating guardrail hooks (tab switching, blur, fullscreen exit, multi-tab detection)
- Restricted interactions (clipboard/context menu/shortcut monitoring)
- Real-time risk score and warning/violation tracking
- Forced termination path when policy thresholds are breached

### 4.1.5 Proctoring UX

- Pre-exam setup page for webcam and screen-share readiness
- Face registration before session approval
- Auto-resume of existing active proctoring sessions
- Faculty warning messages displayed to candidates in real time
- Session status transitions reflected instantly (pending, approved, rejected, terminated)

### 4.1.6 Faculty Monitoring Dashboard

- Pending session approval queue
- Live monitoring dashboard for active sessions
- Polling of latest webcam/screen frames
- Real-time alerts feed (AI and client-reported violations)
- Faculty actions:
  - Approve/reject session
  - Send warning
  - Flag candidate
  - Terminate session
  - Mark invalid
- Summary analytics and logs per assessment

---

## 4.2 Backend Features

### 4.2.1 Authentication and Session Security

- Registration and role-based login
- Google OAuth token verification flow
- JWT access and refresh token issuance
- HttpOnly cookie transport for auth tokens
- Refresh-token rotation and session guard for concurrent login control
- Logout with token revocation

### 4.2.2 Role-Based API Authorization

- Fine-grained endpoint protection via Spring Security
- Distinct privileges for STUDENT, FACULTY, and INSTRUCTOR (ADMIN role removed)
- Open endpoints for auth, public catalog reads, and specific proctoring ingress paths
- Service-layer ownership verification for assessment and course mutations (instructor must own the resource)

### 4.2.3 Course and Curriculum Management

- Course CRUD with ownership checks
- Module CRUD under courses
- Lesson CRUD under modules
- Bulk upload support for content import

### 4.2.4 Quiz Engine

- CSV-based question upload and preview
- Quiz randomization (question and option order)
- Server-side evaluation and attempt persistence
- Pass-status enforcement to prevent unnecessary reattempts

### 4.2.5 Coding and Practice Services

- Compiler execution integration via JDoodle
- Language catalog and execution history
- Global practice-problem repository and CRUD

### 4.2.6 Assessment Engine

- Assessment creation, update, deletion, and course binding
- Assessment question bank with visible/hidden test cases
- Deterministic student question assignment
- Slot schedule generation, booking, and lifecycle updates
- Code run (visible tests) vs submit (all tests)
- Submission persistence with pass/fail/partial/error states
- Assessment result aggregation and review workflow

### 4.2.7 Proctoring Orchestration

- Session lifecycle:
  - start
  - pending approval
  - approved
  - in-progress
  - completed/terminated/invalidated
- Session token verification for sensitive proctoring requests
- Heartbeat validation and inactivity timeout handling
- Media-status updates (webcam/screen) and security-reason enforcement
- AI frame/audio analysis orchestration through AI microservice
- Violation persistence, risk scoring, warning counting
- Auto-termination on high-risk violations
- WebSocket push topics for pending/live/alerts/session-status

---

## 4.3 Database Layer and Persistence Model

The backend uses Spring Data JPA repositories over MySQL.

### 4.3.1 Core Domain Tables

- Users
- Courses
- Modules
- Lessons
- Quizzes
- Questions
- QuizAttempts

### 4.3.2 Assessment Domain Tables

- Assessments
- AssessmentQuestions
- AssessmentTestCases
- AssessmentSlots
- AssessmentSubmissions
- AssessmentResults

### 4.3.3 Proctoring Domain Tables

- ProctoringSessions
- ProctoringViolations

### 4.3.4 Persistence Behavior

- Services orchestrate business rules and call repositories
- Entity relationships enforce ownership and referential integrity
- Transactional operations ensure consistency during multi-step workflows
- Explicit dependent cleanup is applied for destructive operations (for example, course deletion)

---

## 4.4 AI/Proctoring Module Internals

### 4.4.1 AI Service Responsibilities

- Receives session start/stop instructions
- Accepts webcam frames and audio chunks
- Runs asynchronous analysis to reduce request blocking
- Reports normalized violations to backend
- Maintains temporary in-memory session metadata

### 4.4.2 Detection Pipeline

1. Frame decode and optional resizing
2. YOLO object/person analysis
3. Face verification against registered reference embedding
4. Head pose and eye-state analysis
5. Behavior pattern accumulation over time
6. Violation object generation with type/severity/confidence/details

### 4.4.3 Audio Analysis Pipeline

- RMS loudness analysis
- Voice-band energy ratio estimation
- Spectral entropy heuristics
- Noise/voice/multi-speaker pattern detection

### 4.4.4 AI Session Management

- Per-session counters and state tracking in memory
- Frame-skipping strategy to control compute load
- Background executor pools for frame/audio processing
- Capacity guard for max concurrent AI sessions

---

## 5. Frontend to Backend Interaction Model

The frontend uses a centralized Axios client configured with:

- Base URL from environment or same-origin fallback
- Cookie credentials for all requests
- Interceptor to refresh access token when 401 occurs

Functional interaction groups:

- Auth APIs for login/register/me/refresh/logout
- Course/module/lesson APIs for learning content
- Quiz and practice APIs for coding and MCQ workflows
- Assessment APIs for slotting, questions, run/submit/finish, results, review
- Proctoring APIs for session lifecycle, analysis, logs, and faculty actions
- WebSocket subscription for real-time proctoring state and alerts

---

## 6. Backend to Database Communication

Backend flow per request:

1. Controller receives REST request and validates shape/identity
2. Service enforces business rules and role constraints
3. Service calls repository methods to read/write entities
4. JPA/Hibernate translates operations into SQL
5. Entities are returned and serialized to response DTO/payload

Data consistency controls:

- Transaction boundaries for compound operations
- Constraint checks (unique slot constraints, ownership checks, status checks)
- Status transitions persisted for auditable workflow progression

---

## 7. Backend to AI Engine Communication

- Backend invokes AI endpoints through HTTP using configured AI base URL
- Payload includes session identity and frame/audio content
- AI returns detection outputs (violations, confidence, metadata)
- Backend stores violations, updates risk counters, emits monitoring topics
- AI can also report directly back to backend violation endpoint for asynchronous paths

---

## 8. End-to-End Workflow (Sequential)

## 8.0 End-to-End Flowchart (Complete System)

```mermaid
flowchart TD
  A[User Login] --> B{Role}
  B -->|Student| C[Open Course or Assessment]
  B -->|Instructor| D[Manage Content and Assessments]
  B -->|Faculty| E[Open Proctoring Dashboard]

  C --> F{Learning or Exam}
  F -->|Learning| G[Read lessons and take module quiz]
  F -->|Exam| H[Book slot and open proctoring setup]

  H --> I[Enable webcam and screen share]
  I --> J[Register face]
  J --> K[Session pending for faculty approval]
  K --> L[Faculty approves]
  L --> M[Start secure exam]

  M --> N[Code run and submit]
  M --> O[Continuous frame and audio monitoring]
  O --> P{Violation detected}
  P -->|No| Q[Continue exam]
  P -->|Yes| R[Log violation and alert faculty]
  R --> S{Faculty action}
  S -->|Warn| Q
  S -->|Terminate or Invalidate| T[End session]

  Q --> U[Student finishes assessment]
  N --> U
  U --> V[Backend computes final result]
  V --> W[Result and review workflow]
```

### 8.1 Student Login and Session Establishment

```mermaid
sequenceDiagram
  participant U as User Browser
  participant F as Frontend
  participant B as Backend
  participant DB as MySQL

  U->>F: Submit login form
  F->>B: POST /api/auth/login
  B->>DB: Validate user credentials
  DB-->>B: User record + role
  B-->>F: Set access/refresh cookies + role payload
  F->>B: GET /api/auth/me
  B-->>F: Authenticated user context
```

### 8.2 Course Learning and Quiz Attempt

```mermaid
sequenceDiagram
  participant S as Student
  participant F as Frontend
  participant B as Backend
  participant DB as MySQL

  S->>F: Open course player
  F->>B: GET courses/modules/lessons
  B->>DB: Fetch course hierarchy
  DB-->>B: Course/module/lesson entities
  B-->>F: Structured content payload

  S->>F: Start quiz
  F->>B: GET randomized quiz
  B->>DB: Load question pool and build randomized set
  B-->>F: Quiz payload
  S->>F: Submit answers
  F->>B: POST quiz submit
  B->>DB: Save attempt + score
  B-->>F: Quiz result response
```

### 8.3 Secure Assessment with Proctoring

```mermaid
sequenceDiagram
  participant S as Student
  participant F as Frontend
  participant B as Backend
  participant AI as AI Engine
  participant DB as MySQL
  participant Fac as Faculty

  S->>F: Open proctoring setup
  F->>B: POST start proctoring session
  B->>DB: Create ProctoringSession(PENDING_APPROVAL)
  B->>AI: POST start_proctoring
  B-->>F: SessionId

  S->>F: Register face + enable screen/camera
  F->>B: POST register-face / PATCH media-status
  B->>AI: POST register_face
  AI-->>B: Identity confidence
  B->>DB: Update session readiness state

  Fac->>F: Open monitor dashboard
  F->>B: GET pending sessions
  Fac->>F: Approve session
  F->>B: POST approve
  B->>DB: Session APPROVED
  B-->>F: WS status update

  S->>F: Start exam
  F->>B: POST start-exam
  B->>DB: Session IN_PROGRESS + session token
  B-->>F: Session token

  loop During exam
    F->>B: analyze-frame / analyze-audio + heartbeat
    B->>AI: Forward frame/audio for AI analysis
    AI-->>B: Violations (if any)
    B->>DB: Persist violations + update risk/session
    B-->>F: WS alerts/status to student and faculty dashboards
  end

  S->>F: Finish exam
  F->>B: POST finish assessment
  B->>DB: Save final result + close slot/session
  B-->>F: Result summary
```

### 8.4 Faculty Real-Time Monitoring and Action Loop

```mermaid
sequenceDiagram
  participant Fac as Faculty UI
  participant F as Frontend
  participant B as Backend
  participant DB as MySQL

  Fac->>F: Subscribe to monitoring view
  F->>B: STOMP subscribe pending/live/alerts topics

  B-->>F: Live status and alert events
  F->>B: Optional polling latest-frame endpoint
  B-->>F: Current webcam/screen frame snapshot

  Fac->>F: Warn / Flag / Terminate / Mark Invalid
  F->>B: Corresponding action API call
  B->>DB: Persist action + update session state
  B-->>F: Broadcast updated state on WebSocket topics
```

### 8.5 Data Flow Summary by Runtime Phase

1. Authentication phase
  Frontend sends credentials to backend, backend validates with Users table, and returns secure cookies.

2. Learning phase
  Frontend fetches courses, modules, and lessons; backend reads relational content from MySQL.

3. Assessment setup phase
  Frontend books slots and starts proctoring; backend creates session state and coordinates with AI service.

4. Exam runtime phase
  Frontend streams periodic frame and audio payloads; backend forwards to AI and stores violations in database.

5. Monitoring and intervention phase
  Backend publishes live state and alerts via WebSocket; faculty actions update session status in real time.

6. Evaluation and closure phase
  Backend executes code against test cases, computes score, persists result, and returns final report.

---

## 9. Security and Compliance Controls

### 9.1 Authentication

- **Stateless JWT auth** with refresh-token rotation
- **HttpOnly cookie strategy** for token transport (access + refresh tokens)
- **Google OAuth** integration for alternative sign-in
- **Role-specific login endpoints**: `/api/auth/login/instructor`, `/api/auth/login/faculty` — enforce role match at service layer
- **JWT claims**: user email, role, and userId embedded in access token; verified by `JwtAuthenticationFilter` on every request
- **Token validation**: signature verification, expiration check, claim parsing

### 9.2 Authorization (Three-Tier)

| Tier | Mechanism | Enforcement Point |
|------|-----------|------------------|
| **1. URL Pattern** | Spring Security `hasRole()` / `hasAnyRole()` in `SecurityConfig` | Before controller method |
| **2. Service Layer** | Programmatic role checks and ownership verification | Inside service methods |
| **3. WebSocket** | JWT validation on STOMP CONNECT + role-based topic subscription | `WebSocketAuthInterceptor` |

### 9.3 Role-Based API Access (Assessment Endpoints)

| HTTP Method | URL Pattern | Allowed Roles |
|------------|-------------|---------------|
| POST | `/api/assessments`, `/api/assessments/ensure-for-course/**` | INSTRUCTOR |
| PUT | `/api/assessments/*/settings`, `/api/assessments/questions/**`, `/api/assessments/slots/**` | INSTRUCTOR |
| DELETE | `/api/assessments/**` | INSTRUCTOR |
| POST | `/api/assessments/*/questions/**`, `/api/assessments/review/feedback` | INSTRUCTOR |
| POST | `/api/assessments/*/book`, `/api/assessments/run`, `/api/assessments/submit`, `/api/assessments/*/finish`, `/api/assessments/review/request` | STUDENT |
| GET | `/api/assessments/*/my-questions`, `/api/assessments/my-slots`, `/api/assessments/my-results` | STUDENT |
| GET | `/api/assessments/mine`, `/api/assessments/review/submissions`, `/api/assessments/*/results`, `/api/assessments/*/slots` | INSTRUCTOR |
| GET | `/api/assessments/available` | Public (no auth) |
| Proctoring management (approve, reject, warn, terminate, flag, mark-invalid, logs) | FACULTY, INSTRUCTOR | |
| Proctoring student actions (start, start-exam, heartbeat, analyze-frame) | STUDENT | |

### 9.4 Exam Security Controls

- **Fullscreen enforcement**: `requestFullscreen()` called on exam mount; exiting fullscreen triggers violation
- **Tab-switch detection**: `visibilitychange` and `blur` events monitored
- **Clipboard restriction**: copy, cut, paste disabled outside the editor
- **Context menu disabled**: right-click blocked
- **Keyboard shortcut blocking**: Ctrl+P, Ctrl+S, Ctrl+U, F12, Ctrl+Shift+I, Ctrl+Shift+J, Alt+Tab restricted
- **Multi-tab detection**: checks `window.open` and focus events
- **Real-time violation reporting**: violations sent to backend with fire-and-forget pattern

### 9.5 Proctoring Security

- **Session-token gating**: sensitive proctoring endpoints require a per-session token (random UUID, stored as SHA-256 hash)
- **Heartbeat validation**: sessions auto-terminated after configurable timeout (default 45s) with no heartbeat
- **AI callback authentication**: violation reports from AI service verified via shared secret (`X-AI-Callback-Secret` header)
- **WebSocket authorization**: role-based topic subscription — students can only subscribe to their own session; faculty/instructor topics restricted
- **Risk score tracking**: per-session cumulative risk score based on violation severity and frequency

### 9.6 Known Security Considerations

The following items are documented as areas requiring attention (see Section 15 for detailed analysis):

1. `GET /api/assessments/{id}/result` is accessible by any authenticated user — needs ownership verification
2. `GET /api/assessments/{id}/questions` is accessible by any authenticated user — should be restricted to INSTRUCTOR
3. Race condition in slot booking (non-atomic check-then-insert)
4. Missing ownership checks on question CRUD, slot update/delete, CSV upload, and feedback submission
5. No input size validation on code execution, frame upload, and CSV upload

---

## 10. Operational Notes

- Primary runtime topology is Docker Compose with separate service containers
- Backend and AI service addresses are externally configurable via environment variables
- AI engine is GPU-aware and includes runtime toggles for model/performance tuning
- System supports scaling read/write monitoring operations through async processing and websocket push

---

## 11. Summary

This system is an integrated learning and examination platform with a clear separation of concerns:

- Frontend handles role-based UX, secure exam controls, and live monitoring screens
- Backend handles business rules, persistence, authorization, and orchestration
- Database stores academic, assessment, and proctoring audit data
- AI module performs frame/audio intelligence and feeds violation signals

Together, these components deliver a full end-to-end lifecycle from learning to assessment to proctored verification and review.

---

## 12. Interview-Focused Design Highlights

### 12.1 Why this architecture works

- Separation of concerns: UI, business logic, data, and AI are independently modular
- Real-time readiness: WebSocket topics allow low-latency monitoring updates
- Strong observability: violations, risk score, and status transitions are persisted and queryable
- Secure-by-design exam controls: browser-level checks plus AI-level checks

### 12.2 Real-time feature demonstration points

- Faculty approval instantly changes student session state
- AI-detected violations appear on faculty dashboard without page reload
- Faculty warning or termination actions propagate immediately to student session

### 12.3 Suggested closing statement in interviews

This project demonstrates not only CRUD and UI development, but also real-time systems design, AI-service orchestration, secure workflow management, and production-grade integration across multiple technologies.

---

## 13. Policy-Driven Exam Proctoring (Implemented)

### 13.1 Centralized ProctoringPolicy Object

Each assessment has a dedicated persisted policy object (`proctoring_policies`) that controls runtime exam behavior.

Implemented policy fields:

- `aiProctoring`
- `tabSwitchDetectionEnabled`
- `multiTabDetectionEnabled`
- `tabSwitchLimit`
- `copyPasteAllowed`
- `pasteInAnswersAllowed`
- `fullscreenRequired`
- `clipboardMonitoring`
- `rightClickDisabled`
- `keyboardBlockingEnabled`
- `textSelectionDisabled`
- `faceDetectionEnabled`
- `multipleFaceDetection`
- `audioMonitoring`
- `warningThreshold`
- `autoTerminate`
- `maxViolationLimit`
- `heartbeatTimeoutSeconds`
- `disconnectAutoSubmit`
- `singleDeviceLogin`
- `questionRandomizationEnabled`
- `oneQuestionAtATimeMode`
- `noBackNavigationEnabled`
- `hiddenTestCasesEnabled`
- `policyVersion`

### 13.2 Dedicated Instructor Security Settings Page

Route:

- `/instructor/assessments/:assessmentId/security`

UI groups:

1. Security Controls
2. Session and Network Controls
3. Question and Coding Flow
4. AI Monitoring Controls
5. Violation Rules
6. Actions (Save, Reset to Default, Preview Summary)

### 13.3 Database Model Extensions

Added/updated persistence model:

- `proctoring_policies` table
- `proctoring_sessions.policy_snapshot_json`
- `proctoring_sessions.policy_version`
- `proctoring_sessions.tab_switch_count`
- Device/session metadata stored per session for traceability:
  - `device_hash`
  - `user_agent`
  - `device_platform`
  - `screen_resolution`
  - `timezone`
  - `ip_address`

### 13.4 Backend Authority and Runtime Enforcement

Backend remains the only enforcement authority.

- Frontend detects and reports events; backend validates and decides enforcement.
- Session policy snapshot JSON is used as runtime source of truth.
- Disabled controls are ignored server-side (for example, AI-only violations when `aiProctoring=false`).
- Threshold checks are backend-driven:
  - warning threshold notifications
  - tab switch limit checks
  - max violation auto-termination
- Heartbeat/disconnect behavior is policy-driven (`heartbeatTimeoutSeconds`, `disconnectAutoSubmit`).
- Single-device enforcement is policy-driven (`singleDeviceLogin`).

### 13.5 Policy Update Behavior During Active Exams

Policy updates are currently allowed even when an exam is active.

Current behavior:

- Policy state API returns `editable=true`.
- UI shows an explicit warning before changing policy during active sessions.
- On save, backend syncs updated policy snapshot to non-terminal sessions:
  - `PENDING_APPROVAL`
  - `APPROVED`
  - `IN_PROGRESS`
  - `RECONNECTED`

### 13.6 Non-AI Secure Mode (Implemented)

When AI monitoring is disabled (`aiProctoring=false`):

- Proctoring session/token flow still runs.
- Browser and session security controls remain active according to policy.
- AI-specific frame/audio violation paths are bypassed.
- Backend still ingests client security events and applies policy thresholds.

### 13.7 REST APIs

Assessment policy APIs:

- `GET /api/assessments/{assessmentId}/proctoring-policy`
- `PUT /api/assessments/{assessmentId}/proctoring-policy`
- `POST /api/assessments/{assessmentId}/proctoring-policy/reset`
- `GET /api/assessments/{assessmentId}/proctoring-policy/preview`
- `GET /api/assessments/{assessmentId}/proctoring-policy/state`

Proctoring endpoints also include secure aliases used by UI integrations:

- `GET /api/proctoring/session/status/{sessionId}`
- `POST /api/proctoring/violation/event`
- `POST /api/proctoring/violations/ingest` (AI service callback with `X-AI-Callback-Secret`)
- `POST /api/proctoring/session/terminate`
- `POST /api/proctoring/session/override`
- `GET /api/proctoring/integration/health`

### 13.8 WebSocket Event Types

Standardized runtime events emitted in session/assessment channels include:

- `VIOLATION_ALERT`
- `VIOLATION_DETECTED`
- `SESSION_WARNING`
- `SESSION_TERMINATED`
- `SESSION_BLOCKED`
- `RISK_SCORE_UPDATE`
- `SESSION_STATUS_CHANGE`
- `AI_MONITORING_ENABLED`
- `AI_MONITORING_DISABLED`
- `OVERRIDE_UPDATED`

### 13.9 End-to-End Runtime Flow

1. Instructor configures policy on Security Settings page.
2. Policy is saved per assessment and versioned.
3. Student starts proctoring session.
4. Backend writes policy snapshot into session.
5. Frontend reports browser/AI-related events.
6. Backend validates events against session policy snapshot.
7. Backend persists violations and updates risk/threshold counters.
8. Backend broadcasts real-time websocket updates to student and faculty clients.
9. Backend auto-terminates session when policy thresholds require it.

---

## 14. Verification Report (As of 2026-07-16)

This section captures direct runtime verification performed on the current codebase.

### 14.1 Build and Test Status

| Check | Status | Notes |
|-------|--------|-------|
| Frontend lint | ✅ Passed | ESLint passes on all `src/` files |
| Backend compile | ✅ Passed | Maven compiles all sources successfully |
| Backend tests | ✅ Passed | Spring Boot context loads against H2 test database |
| Docker Compose | ✅ All healthy | mysql, backend, frontend, ai-proctoring-engine all report healthy |

### 14.2 Verified Behavioral Scenarios

| Scenario | Status | Notes |
|----------|--------|-------|
| Student registration (email/password) | ✅ | Creates user with STUDENT role |
| Student Google OAuth login | ✅ | Auto-creates account with STUDENT role |
| Instructor login via dedicated endpoint | ✅ | Enforces INSTRUCTOR role match |
| Faculty login via dedicated endpoint | ✅ | Enforces FACULTY role match |
| Role-based route protection | ✅ | ProtectedRoute redirects unauthorized roles to their dashboard |
| Assessment CRUD (instructor) | ✅ | Create, read, update, delete with ownership checks |
| Question management (instructor) | ✅ | Add, edit, delete, CSV upload |
| Slot booking (student) | ✅ | With duplicate-prevention constraints |
| Slot creation by instructor | ✅ | Can book on behalf of any student |
| Code run (visible test cases only) | ✅ | Hidden test cases filtered from response |
| Code submit (all test cases) | ✅ | Visible + hidden test cases evaluated |
| Finish assessment and result computation | ✅ | Score aggregation, percentage, code-review eligibility |
| Code review request (≥90% score) | ✅ | Enforces eligibility threshold |
| Proctoring session lifecycle | ✅ | PENDING → APPROVED → IN_PROGRESS → COMPLETED/TERMINATED |
| WebSocket real-time updates | ✅ | Session state changes broadcast to subscribed clients |
| ADMIN role removal | ✅ | ADMIN removed from enum; legacy records migrated to FACULTY; all `hasAnyRole("INSTRUCTOR", "ADMIN")` changed to `hasRole("INSTRUCTOR")` |

### 14.3 Known Non-Blocking Runtime Notes

- Backend test logs include startup warnings (e.g., `open-in-view` default, generated security password, schema migration guard). These do not fail tests.
- AI proctoring engine requires camera permissions in a secure context (HTTPS or localhost).
- WebSocket connections require JWT token; tokens expire after 15 minutes (configurable).

## 15. Known Issues and Recommendations

Based on a comprehensive code review of the Assessment module, the following issues have been documented with severity ratings.

### 15.1 Critical Issues

| ID | Issue | File(s) | Recommendation |
|----|-------|---------|---------------|
| C1 | Empty DTO files (`SubmissionResult.java`, `SubmitCodeRequest.java`) break compilation if referenced | `backend/.../dto/` | Delete or implement the DTOs |
| C2 | Proctoring `startSession()` accepts client-supplied `studentId` — allows impersonation | `ProctoringService.java:63-65` | Always derive student ID from the authenticated principal |
| C3 | `POST /api/proctoring/violations/report` is completely unauthenticated | `SecurityConfig.java:46` | Authenticate the endpoint with JWT and session token |
| C4 | Default JWT secret hardcoded — production vulnerability | `JwtUtils.java` | Fail at startup if `JWT_SECRET` is not configured |
| C5 | CSV question upload has no authorization check | `AssessmentQuestionUploadService.java` | Verify the caller owns the assessment |

### 15.2 High Issues

| ID | Issue | File(s) | Recommendation |
|----|-------|---------|---------------|
| H1 | `GET /api/assessments/{id}/result?userId=` accessible by any authenticated user (data leak) | `SecurityConfig.java`, `AssessmentController.java:250-255` | Restrict result to owning student or assessment instructor |
| H2 | `GET /api/assessments/{id}/questions` accessible by any authenticated user (exposes hidden test cases) | `SecurityConfig.java`, `AssessmentController.java:123-126` | Restrict to INSTRUCTOR role |
| H3 | Race condition in slot booking (non-atomic check-then-insert) | `AssessmentService.java:334-384` | Use pessimistic locking or unique constraint with retry |
| H4 | Missing ownership checks on question CRUD, slot updates, CSV upload, feedback | `AssessmentController.java:115-281` | Add ownership verification in service layer |
| H5 | Proctoring management endpoints lack assessment-level authorization | `ProctoringService.java` | Scope actions to the faculty's assigned assessments |
| H6 | Most request DTOs lack validation annotations | All DTOs | Add `@NotNull`, `@NotBlank`, `@Size`, `@Min`/`@Max` |
| H7 | No size limits on uploads (frames, CSV rows, source code) | `ProctoringService.java`, `AssessmentQuestionUploadService.java`, `JDoodleService.java` | Enforce explicit limits |
| H8 | JDoodleService has no HTTP timeout — thread blocking | `JDoodleService.java` | Configure connect/read timeouts on RestTemplate |
| H9 | ExamTimer resets on every parent re-render (exam integrity bug) | `ExamTimer.jsx:10` | Store end timestamp in useRef, not initial value from props |

### 15.3 Medium Issues

| ID | Issue | Recommendation |
|----|-------|----------------|
| M1 | Student can view other student's results via userId parameter | Derive userId from auth principal instead of request param |
| M2 | `finishAssessment` doesn't verify slot ownership or time window | Add server-side validation of slot ownership and time window |
| M3 | Re-submission allowed after finishing assessment | Reject submissions if assessment is already finished |
| M4 | Proctoring risk score only increases, never decays | Implement time-based score decay |
| M5 | Mutation `isPending` shared across all items in lists (all buttons disabled during one action) | Track pending state per item (Set-based) |
| M6 | Hardcoded question count on guidelines page | Fetch from API instead of hardcoding "2 (1 Easy + 1 Medium)" |
| M7 | No unsaved-changes protection on instructor forms | Add beforeunload handler and navigation guard |
| M8 | CSV upload case-sensitive extension check | Use `.toLowerCase().endsWith('.csv')` |
| M9 | Faculty can view assessment details/questions unnecessarily | Restrict non-proctoring endpoints from FACULTY role |
| M10 | No tie handling in assessment results ranking | Use standard competition ranking |
| M11 | No edit feedback option for instructors | Add edit capability for existing feedback |
| M12 | `ensureAssessmentForCourse` creates assessments on view | Require explicit action to create |
| M13 | `slotStartHour` at 13+ produces invalid time "24:00" | Cap or wrap past-midnight hours |
| M14 | No validation of slot status state transitions | Validate allowed transitions (BOOKED→CONFIRMED→IN_PROGRESS→COMPLETED) |

### 15.4 Low Issues

| ID | Issue | Recommendation |
|----|-------|----------------|
| L1 | Inconsistent error handling patterns across frontend | Standardize toast error formatting |
| L2 | Mobile/tablet unsupported (no touch events, no playsInline) | Add responsive layout and touch handlers |
| L3 | Keyboard shortcut blockers miss Ctrl+Shift+C | Add additional DevTools shortcut combinations |
| L4 | Fullscreen request silently fails on exam start | Notify user if fullscreen cannot be activated |
| L5 | Violations are fire-and-forget with no retry | Implement local queue with retry logic |
| L6 | ViolationAlert auto-dismisses after 4 seconds | Keep visible until explicitly dismissed |
| L7 | `setInterval` drift in ExamTimer | Use `Date.now()` for elapsed time computation |
| L8 | Missing database indexes on sort columns | Add indexes on `percentage`, `bookedAt`, etc. |
| L9 | FrameCacheService stores base64 in memory unbounded | Use bounded cache (Caffeine) or offload to disk |
| L10 | `submittedQuestions` set doesn't require ALL questions answered | Validate all assigned questions submitted before finish |
| L11 | No server-side check for previous attempt completion | Check attempt status before allowing finish |

### 15.5 Missing Features

| Feature | Priority | Rationale |
|---------|----------|-----------|
| Assessment attempt limit enforcement | High | Currently only 100% scorers blocked; others can retry infinitely |
| Assessment time window enforcement | High | No server-side check that submission occurs within booked slot |
| Bulk student allocation | Medium | Instructors must add students one by one |
| Auto-grading with partial credit | Medium | Currently all-or-nothing per test case |
| Notifications (email/in-app) | Medium | Students not notified of assessment creation, slot confirmation, or feedback |
| Assessment analytics | Medium | No per-question analysis, pass-rate trends, or class performance breakdown |
| Export results (CSV/PDF) | Medium | Instructors cannot download results for offline analysis |
| Draft auto-save for instructor forms | Medium | Long assessment creation process has no recovery on navigation loss |
| Question bank / re-use | Low | Questions are tied to specific assessments; no cross-assessment reuse |
| Plagiarism detection | Low | No comparison of code submissions across students
