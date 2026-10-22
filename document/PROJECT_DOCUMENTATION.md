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

- Role-based learning delivery (Student, Faculty, Instructor, Admin)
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

## 1.2 User Roles and Responsibilities

- Student: learns course content, takes quizzes, books assessment slots, attends proctored exams
- Instructor: creates courses, modules, lessons, assessments, and reviews submissions
- Faculty: approves proctoring sessions, monitors live candidates, and takes disciplinary actions
- Admin: privileged operations, routed through instructor dashboard access (no separate admin UI module)

---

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
  U[Student / Faculty / Instructor / Admin Browser] --> F[Frontend SPA - React]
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
- Face registration before auto-approval (integrated into attendance roll-call)
- Auto-resume of existing active proctoring sessions
- Faculty warning messages displayed to candidates in real time
- Session status transitions reflected instantly (pending, approved, rejected, terminated)

### 4.1.6 Faculty Monitoring Dashboard

- Attendance auto-approval (integrated into roll-call, no separate approval queue)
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
- Distinct privileges for STUDENT, FACULTY, INSTRUCTOR, ADMIN
- Open endpoints for auth, public catalog reads, and specific proctoring ingress paths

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
  B -->|Faculty| E[Open Monitoring Dashboard]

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

- Role-based API authorization at endpoint level
- Stateless JWT auth with refresh-token rotation
- HttpOnly cookie strategy for token transport
- Session-token gating for proctoring-sensitive endpoints
- Browser-behavior monitoring in secure exam mode
- Real-time violation logging and faculty intervention controls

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

## 14. Verification Report (As of 2026-04-20)

This section captures direct runtime verification performed on the current codebase.

### 14.1 Commands Executed

1. Frontend lint

```powershell
Set-Location "frontend"
pnpm -s lint
```

Result:

- `FRONTEND_LINT_EXIT=0`

2. Backend compile

```powershell
Set-Location "backend"
.\mvnw.cmd -q -DskipTests compile
```

Result:

- `BACKEND_COMPILE_EXIT=0`

3. Backend tests

```powershell
Set-Location "backend"
.\mvnw.cmd -q test
```

Result:

- `BACKEND_TEST_EXIT=0`
- Spring Boot context test starts successfully against H2 test database.

4. Container runtime status

```powershell
Set-Location "."
docker compose ps
```

Result:

- `lap-frontend`: Up (healthy)
- `lap-backend`: Up (healthy)
- `lap-ai-proctoring`: Up (healthy)
- `lap-mysql`: Up (healthy)

### 14.2 Verified Summary

- Build pipeline status: passing for frontend lint, backend compile, backend tests.
- Deployment status: all core containers healthy in Docker Compose runtime.
- Proctoring policy feature status: implemented and aligned between UI, backend policy APIs, and runtime enforcement.
- AI callback ingest security: verified (`403` with invalid secret, request reaches business validation with correct secret).
- Admin access model: verified as instructor-portal access (no separate admin route module used).

### 14.3 Known Non-Blocking Runtime Notes

- Backend test logs include startup warnings (for example `open-in-view` default, generated security password, schema migration guard warning). These did not fail tests in current verification run.
