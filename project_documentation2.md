# Learning and Assessment Portal — Complete Documentation

## 1. Project Overview

The **Learning and Assessment Portal (LAP)** is a full‑stack web application that enables educational institutions to deliver online courses, conduct automated coding assessments, and monitor exams with AI‑based proctoring. It serves three distinct user roles:

- **Admin** – oversees the entire system, manages users, creates courses and assessments, and assigns them to instructors.
- **Instructor** – manages content for assigned courses, configures assessments, monitors live proctored exams, and reviews student submissions.
- **Student** – enrolls in courses, learns through structured modules, takes quizzes, appears for proctored coding exams, and views results.

The platform integrates a **real‑time AI proctoring engine** that analyses webcam and audio streams to detect suspicious activities such as mobile phone usage, multiple persons, face mismatch, looking away, eye closure, and background speech. All violations are instantly streamed to the instructor dashboard via WebSocket, enabling immediate intervention.

---

## 2. Problem Statement

Traditional online examination systems suffer from:

| Problem | Impact |
|---------|--------|
| Cheating during online exams | Unfair grading and compromised academic integrity |
| No real‑time invigilation | Impersonation and unauthorised assistance go undetected |
| Manual course management | Excessive administrative overhead for instructors |
| Fragmented tools | Learning, assessment, and monitoring are handled separately |
| Lack of automation for coding tests | Slow, inconsistent manual evaluation |
| Scalability constraints | On‑premise solutions cannot handle large student volumes |

A single, unified platform is needed that combines course delivery, automated coding assessment, and AI‑powered proctoring with real‑time monitoring.

---

## 3. Proposed Solution

LAP provides an all‑in‑one platform with:

- **Centralised course management** – Admins create courses and assign them to instructors.
- **Interactive learning** – Lessons in video, PDF, and text formats, organised into modules.
- **Automated coding assessments** – Code compilation and test case execution via JDoodle API.
- **AI‑powered proctoring** – Multi‑modal detection (object, face, head pose, audio) for cheating.
- **Live monitoring dashboard** – Instructors view active sessions, violations, and take actions.
- **Role‑based access control** – Granular permissions per user type.
- **Docker‑based deployment** – Easy setup and scaling.

---

## 4. Key Features

| Feature | Description |
|---------|-------------|
| **Course Management** | Admin creates courses; instructors manage modules, lessons, and quizzes |
| **Coding Assessments** | Admin creates assessments; instructors manage questions, slots, and proctoring policy |
| **AI Proctoring** | Real‑time face verification, object detection, head pose tracking, audio analysis |
| **Live Monitoring** | WebSocket‑driven dashboard with active sessions and violation alerts |
| **Secure Exam Environment** | Fullscreen enforcement, keyboard blocking, tab‑switch detection, copy‑paste prevention |
| **Automated Grading** | JDoodle compilation, test case execution, and score calculation |
| **Role‑Based Access** | Tailored permissions for Admin, Instructor, and Student |
| **Bulk Upload** | CSV import for course content, questions, and practice problems |
| **Google OAuth** | Single sign‑on with Google |
| **Real‑time Notifications** | WebSocket alerts for proctoring events |
| **Docker Deployment** | One‑command setup with `docker compose` |

---

## 5. System Architecture

### 5.1 High‑Level Architecture

```mermaid
flowchart TB
    subgraph Clients
        Browser[Web Browser]
    end

    subgraph Proxy
        Nginx[Nginx Reverse Proxy]
    end

    subgraph Services["Docker Services"]
        Frontend[Frontend – React SPA]
        Backend[Backend – Spring Boot]
        AIEngine[AI Proctoring Engine – Python/Flask]
        Database[(MySQL 8)]
    end

    Browser -->|HTTP / WebSocket| Nginx
    Nginx -->|Static Files| Frontend
    Nginx -->|/api/*| Backend
    Nginx -->|/ws/*| Backend
    Backend -->|JPA| Database
    Backend -->|HTTP| AIEngine
    AIEngine -->|Violation Callbacks| Backend
    Backend -->|WebSocket Topics| Browser
```

### 5.2 Communication Flow

```mermaid
flowchart LR
    subgraph Frontend["Frontend (React SPA)"]
        UI["User Interface"]
        WS["WebSocket Client"]
    end

    subgraph Backend["Backend (Spring Boot)"]
        REST["REST Controllers"]
        WSS["WebSocket Server"]
        Services["Services"]
        Repositories["Repositories"]
    end

    subgraph AI["AI Proctoring Engine (Python)"]
        Flask["Flask API"]
        Models["ML Models<br/>(YOLOv8, MediaPipe, DeepFace)"]
    end

    subgraph DB["Database"]
        MySQL["MySQL 8"]
    end

    UI -->|"HTTP Requests"| REST
    WS -->|"STOMP/WebSocket"| WSS
    REST --> Services
    WSS --> Services
    Services --> Repositories
    Repositories --> MySQL
    Services -->|"HTTP /api/ai/*"| Flask
    Flask --> Models
    Flask -->|"Violation Ingestion"| Services
    WSS -->|"Violation Alerts"| WS
```

---

## 6. Technology Stack

### 6.1 Frontend

| Technology | Purpose |
|---|---|
| React 19, Vite 7, React Router 7 | UI framework, build tool, routing |
| TanStack React Query 5 | Server state management |
| Tailwind CSS 4 | Utility-first styling |
| Axios, STOMP.js + SockJS | HTTP client, WebSocket client |
| Monaco Editor | Code editor for assessments |
| React Hook Form + Zod | Form validation |

### 6.2 Backend

| Technology | Purpose |
|---|---|
| Java 21, Spring Boot 3.5 | Application framework |
| Spring Security 6, Spring Data JPA, Spring WebSocket | Auth, data access, real-time messaging |
| MySQL 8 | Relational database |
| JWT (JJWT 0.12) | Token-based authentication |
| Lombok, Apache POI, PDFBox, Commons CSV | Boilerplate reduction, document parsing |
| Google API Client | Google OAuth verification |

### 6.3 AI Proctoring Engine

| Technology | Purpose |
|---|---|
| Python 3.11, Flask 3.1, Flask‑SocketIO, Gunicorn | Web framework and WebSocket server |
| Ultralytics YOLOv8 | Object detection (phones, books, persons) |
| MediaPipe 0.10 | Face mesh and head pose tracking |
| DeepFace 0.93 (Facenet) | Face recognition and verification |
| TensorFlow 2.15, PyTorch 2.5 | Deep learning backends |
| OpenCV, NumPy | Image processing and computation |
| CUDA 12.1 (optional) | GPU acceleration |

### 6.4 DevOps

| Technology | Purpose |
|---|---|
| Docker & Docker Compose | Containerization |
| Nginx (reverse proxy) | Static file serving and routing |
| Gunicorn (WSGI) | Python WSGI server |

---

## 7. Database Schema

The MySQL database consists of the following core tables (relationships shown via foreign keys):

```mermaid
erDiagram
    USERS ||--o{ COURSES : "instructs"
    USERS ||--o{ COURSE_ENROLLMENTS : "enrolls"
    USERS ||--o{ ASSESSMENTS : "creates"
    USERS ||--o{ PROCTORING_SESSIONS : "attends"
    USERS ||--o{ QUIZ_ATTEMPTS : "takes"
    USERS ||--o{ REFRESH_TOKENS : "has"
    USERS ||--o{ AUDIT_EVENTS : "audits"
    USERS ||--o{ CODE_EXECUTIONS : "executes"
    COURSES ||--o{ MODULES : "contains"
    COURSES ||--o{ COURSE_ENROLLMENTS : "has"
    COURSES ||--o{ ASSESSMENTS : "has"
    MODULES ||--o{ LESSONS : "contains"
    MODULES ||--o{ QUIZZES : "has"
    QUIZZES ||--o{ QUESTIONS : "contains"
    QUIZZES ||--o{ QUIZ_ATTEMPTS : "records"
    ASSESSMENTS ||--o{ ASSESSMENT_QUESTIONS : "contains"
    ASSESSMENTS ||--|| PROCTORING_POLICY : "configures"
    ASSESSMENTS ||--o{ PROCTORING_SESSIONS : "monitors"
    ASSESSMENTS ||--o{ ASSESSMENT_SLOTS : "schedules"
    ASSESSMENTS ||--o{ ASSESSMENT_RESULTS : "produces"
    ASSESSMENT_QUESTIONS ||--o{ ASSESSMENT_TEST_CASES : "evaluates"
    ASSESSMENT_QUESTIONS ||--o{ ASSESSMENT_SUBMISSIONS : "receives"
    ASSESSMENT_SLOTS ||--o{ ASSESSMENT_SUBMISSIONS : "books"
    PROCTORING_SESSIONS ||--o{ PROCTORING_VIOLATIONS : "logs"
    PROCTORING_SESSIONS ||--o{ PROCTORING_ACTION_APPROVALS : "requires"

    USERS {
        int userId PK
        string email UK
        string authId UK
        string passwordHash
        string fullName
        enum role "ADMIN | INSTRUCTOR | STUDENT"
        enum accountStatus "ACTIVE | INACTIVE"
        datetime createdAt
    }

    COURSES {
        int courseId PK
        int instructor_id FK
        string title
        text description
        string category
        string thumbnail
        datetime createdAt
    }

    COURSE_ENROLLMENTS {
        bigint enrollmentId PK
        int course_id FK
        int student_id FK
        datetime enrolledAt
        boolean completed
        datetime completedAt
    }

    MODULES {
        int moduleId PK
        int course_id FK
        string title
        text description
        int moduleOrder
    }

    LESSONS {
        bigint lessonId PK
        int module_id FK
        string title
        text description
        enum contentType "VIDEO | PDF | TEXT"
        string videoPath
        string pdfPath
        text textContent
        int lessonOrder
        int duration
    }

    QUIZZES {
        bigint quizId PK
        int module_id FK
        string title
        text description
        int passingPercentage
    }

    QUESTIONS {
        bigint questionId PK
        bigint quiz_id FK
        text questionText
        text code
        string optionA
        string optionB
        string optionC
        string optionD
        string correctOption
    }

    QUIZ_ATTEMPTS {
        bigint attemptId PK
        bigint quiz_id FK
        int student_id FK
        int score
        int totalMarks
        double percentage
        datetime attemptDate
    }

    ASSESSMENTS {
        bigint assessmentId PK
        int instructor_id FK
        int course_id FK
        string title
        text description
        int durationMinutes
        datetime scheduledAt
        enum status "DRAFT | SCHEDULED | IN_PROGRESS | COMPLETED | CANCELLED"
        string venue
        int totalSlots
        date slotStartDate
        date slotEndDate
        int bookedSlots
        int slotStartHour
        datetime createdAt
    }

    ASSESSMENT_QUESTIONS {
        bigint questionId PK
        bigint assessment_id FK
        string title
        text description
        enum difficulty "EASY | MEDIUM | HARD"
        text inputFormat
        text outputFormat
        text constraints
        text sampleInput
        text sampleOutput
        text starterCode
    }

    ASSESSMENT_TEST_CASES {
        bigint testCaseId PK
        bigint question_id FK
        text input
        text expectedOutput
        boolean isHidden
        int testCaseOrder
    }

    ASSESSMENT_SLOTS {
        bigint slotId PK
        bigint assessment_id FK
        int student_id FK
        date slotDate
        time slotTime
        int slotIndex
        enum status "BOOKED | CONFIRMED | IN_PROGRESS | COMPLETED | CANCELLED"
        datetime bookedAt
    }

    ASSESSMENT_SUBMISSIONS {
        bigint submissionId PK
        bigint assessment_id FK
        bigint question_id FK
        int student_id FK
        text sourceCode
        string language
        int visibleTestsPassed
        int hiddenTestsPassed
        int totalTestCases
        int totalPassed
        double score
        text output
        text error
        enum status "PENDING | RUNNING | PASSED | PARTIAL | FAILED | ERROR"
        datetime submittedAt
    }

    ASSESSMENT_RESULTS {
        bigint resultId PK
        bigint assessment_id FK
        int student_id FK
        double totalScore
        double maxScore
        double percentage
        int attemptNumber
        boolean codeReviewEligible
        text studentComment
        text instructorFeedback
        enum reviewStatus "PENDING | REVIEW_REQUESTED | REVIEWED"
        datetime completedAt
    }

    PROCTORING_POLICY {
        bigint policyId PK
        bigint assessment_id FK UK
        int policyVersion
        boolean aiProctoring
        boolean tabSwitchDetectionEnabled
        boolean multiTabDetectionEnabled
        boolean fullscreenRequired
        boolean audioMonitoring
        boolean faceDetectionEnabled
        boolean multipleFaceDetection
        boolean copyPasteAllowed
        boolean pasteInAnswersAllowed
        boolean clipboardMonitoring
        boolean rightClickDisabled
        boolean keyboardBlockingEnabled
        boolean textSelectionDisabled
        int tabSwitchLimit
        int warningThreshold
        int maxViolationLimit
        int heartbeatTimeoutSeconds
        boolean autoTerminate
        boolean disconnectAutoSubmit
        boolean singleDeviceLogin
        boolean questionRandomizationEnabled
        boolean oneQuestionAtATimeMode
        boolean noBackNavigationEnabled
        boolean hiddenTestCasesEnabled
        datetime createdAt
        datetime updatedAt
    }

    PROCTORING_SESSIONS {
        bigint id PK
        string sessionId UK
        bigint assessment_id FK
        int student_id FK
        enum sessionStatus "PENDING_APPROVAL | APPROVED | IN_PROGRESS | COMPLETED | TERMINATED | ENDED | REJECTED | INVALIDATED | RECONNECTED"
        enum approvalStatus "PENDING | APPROVED | REJECTED"
        double riskScore
        boolean webcamReady
        boolean screenReady
        blob referenceEmbedding
        int totalViolations
        int totalWarnings
        int tabSwitchCount
        boolean flagged
        text flagReason
        text policySnapshotJson
        int policyVersion
        string sessionTokenHash
        datetime sessionTokenIssuedAt
        datetime sessionTokenExpiresAt
        string deviceHash
        string userAgent
        string devicePlatform
        string screenResolution
        string timezone
        string ipAddress
        datetime startedAt
        datetime endedAt
        datetime lastFrameAt
        datetime lastHeartbeatAt
        datetime reconnectedAt
        datetime approvedAt
        datetime rejectedAt
        string rejectionReason
        datetime flaggedAt
    }

    PROCTORING_VIOLATIONS {
        bigint id PK
        bigint session_id FK
        string violationType
        string severity "LOW | MEDIUM | HIGH | CRITICAL"
        double confidence
        text details
        string frameId
        datetime detectedAt
    }

    PROCTORING_ACTION_APPROVALS {
        bigint id PK
        string sessionId
        bigint assessmentId
        string actionType
        string requestedBy
        string approvedBy
        string status
        text justification
        datetime requestedAt
        datetime approvedAt
    }

    PRACTICE_PROBLEMS {
        bigint problemId PK
        string title
        text description
        enum difficulty "EASY | MEDIUM | HARD"
        enum platform "LEETCODE | HACKERRANK | NEETCODE | CUSTOM"
        string platformUrl
        text starterCode
        text examples
        text constraints
        text sampleInput
        text expectedOutput
        string tags
        int problemOrder
        string category
        datetime createdAt
    }

    REFRESH_TOKENS {
        bigint id PK
        int user_id FK
        string tokenHash UK
        string legacyTokenHash
        datetime issuedAt
        datetime createdAt
        datetime expiresAt
        datetime revokedAt
        boolean revoked
        string ipAddress
        string userAgent
    }

    AUDIT_EVENTS {
        bigint id PK
        string actorEmail
        string actorRole
        string targetType
        string targetId
        string action
        text beforeState
        text afterState
        datetime occurredAt
        string ipAddress
        string userAgent
        text justification
    }

    CODE_EXECUTIONS {
        bigint id PK
        int userId
        string language
        text sourceCode
        text stdin
        text output
        text error
        int statusCode
        string statusDescription
        string memory
        string cpuTime
        datetime executedAt
    }
```

---

## 8. User Roles and Responsibilities

| Role | Key Responsibilities |
|------|---------------------|
| **Admin** | Create courses and assessments; assign them to instructors; manage all user accounts; enrol/unenrol students; access system settings. |
| **Instructor** | Manage course content (modules, lessons, quizzes) for assigned courses; configure assessments (questions, slots, proctoring policy); monitor live proctoring sessions; review submissions and provide feedback. |
| **Student** | Enrol in courses; access learning materials; take quizzes; book exam slots; attend proctored exams; view results and request code reviews. |

---

## 9. User Workflows

### 9.1 Overall User Interaction Flow

```mermaid
flowchart TD
    User((User)) --> Login[Login Page]
    Login --> SelectRole[Select Role]
    SelectRole --> EnterCredentials[Enter Credentials]
    EnterCredentials --> Validate{Credentials Valid?}
    Validate -->|No| Login
    Validate -->|Yes| Dashboard{Dashboard}
    Dashboard -->|Admin| AdminPortal[Admin Portal]
    Dashboard -->|Instructor| InstructorPortal[Instructor Portal]
    Dashboard -->|Student| StudentPortal[Student Portal]
```

### 9.2 Course Creation and Learning

```mermaid
flowchart LR
    A[Admin creates course] --> B[Admin assigns instructor]
    B --> C[Instructor adds modules, lessons, quizzes]
    C --> D[Student enrols]
    D --> E[Student learns via video/PDF/text]
    E --> F[Student takes module quiz]
    F --> G[Quiz auto‑graded, results shown]
```

### 9.3 Assessment Workflow

```mermaid
flowchart TD
    A[Admin creates assessment] --> B[Admin assigns to Instructor]
    B --> C[Instructor manages questions, slots, proctoring policy]
    C --> D[Student books a slot]
    D --> E[Student attends proctored exam]
    E --> F[Code compiled via JDoodle]
    F --> G[Test cases evaluated]
    G --> H[Result generated]
    H --> I{Code review eligible?}
    I -->|Yes| J[Instructor reviews results and provides feedback]
    I -->|No| K[Process complete]
```

### 9.4 Authentication Flow

```mermaid
flowchart TD
    Start[User opens application] --> Login[Login Page]
    Login --> SelectRole[Select role]
    SelectRole --> EnterCredentials[Enter credentials]
    EnterCredentials --> ValidateCredentials{Credentials valid?}
    ValidateCredentials -->|No| ShowError[Show error message]
    ShowError --> Login
    ValidateCredentials -->|Yes| IssueJWT[Issue JWT tokens]
    IssueJWT --> SetCookies[Set access_token + refresh_token cookies]
    SetCookies --> RoleRedirect{Role-based redirect}
    RoleRedirect -->|Admin| AdminDashboard[/admin/*]
    RoleRedirect -->|Instructor| InstructorDashboard[/instructor/*]
    RoleRedirect -->|Student| StudentDashboard[/student/*]
```

---

## 10. AI Proctoring Engine

### 10.1 Proctoring Workflow

```mermaid
flowchart TD
    Start[Student clicks Start Exam] --> Setup[ProctoringSetup Page]
    Setup --> GrantAccess[Camera and Microphone access granted]
    GrantAccess --> CreateSession[StartProctoringSession]
    CreateSession --> PendingApproval[Backend creates session - PENDING_APPROVAL]
    PendingApproval --> InstructorApproval[Instructor approves session]
    InstructorApproval --> AnalysisLoop[AI Engine starts analysis loop]

    subgraph FrameAnalysis["Frame Analysis (Every N Frames)"]
        Capture[Capture webcam frame - base64] --> Analyze[POST /api/ai/analyze_frame]
        Analyze --> YOLO[YOLOv8 - Object Detection]
        Analyze --> MediaPipe[MediaPipe - Head Pose Tracking]
        Analyze --> DeepFace[DeepFace - Face Verification]
        YOLO --> Detect[Detect phones, books, persons]
        MediaPipe --> Track[Track head pose, eye closure]
        DeepFace --> Verify[Verify identity against registered face]
        Detect --> ViolationCheck{Any violation?}
        Track --> ViolationCheck
        Verify --> ViolationCheck
        ViolationCheck -->|Yes| Ingest[POST /api/proctoring/violations/ingest]
        Ingest --> Store[Backend stores violation]
        Store --> Notify[WebSocket notification to monitor]
    end

    subgraph AudioAnalysis["Audio Analysis (Every N Seconds)"]
        CaptureAudio[Capture audio chunk - base64] --> AnalyzeAudio[POST /api/ai/analyze_audio]
        AnalyzeAudio --> Noise[Noise detection]
        AnalyzeAudio --> Speech[Speech detection]
        AnalyzeAudio --> MultiSpeaker[Multi-speaker detection]
        Noise --> AudioViolation{Any violation?}
        Speech --> AudioViolation
        MultiSpeaker --> AudioViolation
        AudioViolation -->|Yes| Ingest
    end

    subgraph Continuous["Continuous Monitoring"]
        Heartbeat[STOMP heartbeat every 10s to backend]
        TabSwitch[Tab switch detection - browser API]
        Fullscreen[Fullscreen enforcement]
        Keyboard[Keyboard shortcut blocking - Ctrl+S, Ctrl+P, etc.]
        CopyPaste[Copy-paste prevention]
    end

    AnalysisLoop --> FrameAnalysis
    AnalysisLoop --> AudioAnalysis
    AnalysisLoop --> Continuous
    FrameAnalysis --> SubmitCheck{Student submits exam?}
    AudioAnalysis --> SubmitCheck
    Continuous --> SubmitCheck
    SubmitCheck -->|No, violation threshold| Terminate[Instructor terminates session]
    SubmitCheck -->|Yes| Submit[Student submits exam]
    Terminate --> MarkTerminated[Session marked TERMINATED]
    Submit --> MarkCompleted[Session marked COMPLETED]
    MarkTerminated --> SaveViolations[Violations summary saved]
    MarkCompleted --> SaveViolations
```

### 10.2 AI Models

| Model | Purpose | Input | Output |
|---|---|---|---|
| **YOLOv8n** | Object detection | 640x640 frame | Bounding boxes for person, phone, book, remote |
| **MediaPipe FaceMesh** | Head pose + eye tracking | RGB frame | 468 landmarks, yaw/pitch/roll, EAR |
| **DeepFace (Facenet)** | Face verification | Cropped face region | 128-dim embedding, similarity score |
| **Noise Detector (custom)** | Audio analysis | 16kHz PCM | RMS, voice band ratio, spectral entropy |

### 10.3 Violation Types

| Violation | Severity | Detection |
|---|---|---|
| `MOBILE_PHONE_DETECTED` | CRITICAL | YOLOv8 |
| `MULTIPLE_PERSON_DETECTED` | CRITICAL | YOLOv8 |
| `FACE_MISMATCH` | HIGH | DeepFace |
| `LOOKING_AWAY` | MEDIUM | MediaPipe |
| `EYES_CLOSED` | MEDIUM | MediaPipe |
| `NO_PERSON_DETECTED` | HIGH | YOLOv8 |
| `NO_FACE_DETECTED` | MEDIUM | DeepFace/MediaPipe |
| `MULTIPLE_SPEAKERS_DETECTED` | HIGH | Audio analysis |
| `EXCESSIVE_NOISE` | LOW | Audio analysis |
| `VOICE_ACTIVITY_DETECTED` | MEDIUM | Audio analysis |
| `UNAUTHORIZED_MATERIAL_DETECTED` | LOW | YOLOv8 |
| `TAB_SWITCH_DETECTED` | MEDIUM | Browser API |

---

## 11. Code Assessment & Execution

### 11.1 Assessment Flow

```mermaid
flowchart TD
    A[Admin creates Assessment] --> B[Admin assigns to Instructor]
    B --> C[Instructor adds questions - manual or CSV]
    C --> D[Instructor adds test cases - public + hidden]
    D --> E[Instructor creates exam slots]
    E --> F[Instructor configures proctoring policy]
    F --> G[Student books a slot - date + time]
    G --> H[Student attends exam]

    subgraph ExamSession["Exam Session"]
        H1[Guidelines page - Read instructions]
        H2[Proctoring setup - Camera/mic check, face register]
        H3[Full-screen exam starts - Proctoring begins]
        H3a[Read question description]
        H3b[Write code in Monaco Editor]
        H3c[Compile and Run via JDoodle API]
        H3d[View output and test case results]
        H3e[Submit answer]
        H1 --> H2 --> H3
        H3 --> H3a --> H3b --> H3c --> H3d --> H3e
        H3e --> H4[Finish exam - Exam submitted]
    end

    H --> ExamSession
    H4 --> I[Backend evaluates submission]
    I --> I1[Each test case runs against submitted code]
    I --> I2[Score = passed test cases / total test cases x 100]
    I --> I3[Hidden test cases not shown during exam]
    I --> I4[Result stored with attempt number]
    I2 --> J[Student views result]
    J --> K[Instructor reviews code - optional]
    K --> L[Instructor provides feedback]
    L --> M[Reattempt granted - optional]
```

### 11.2 Code Execution (JDoodle)

```mermaid
sequenceDiagram
    participant Student
    participant Frontend
    participant Backend
    participant JDoodle

    Student->>Frontend: Click Run / Submit
    Frontend->>Backend: POST /api/assessments/run or /api/assessments/submit
    Note over Frontend,Backend: Sends code + language + test cases + assessmentId
    Backend->>JDoodle: Compile + Execute request
    JDoodle-->>Backend: stdout, stderr, exit code, execution time, memory
    Backend->>Backend: Evaluate output against expected test case output
    Backend-->>Frontend: Return results
    Frontend-->>Student: Display output and test results
```

---

## 12. Live Monitoring Workflow

```mermaid
flowchart TD
    A[Instructor opens Monitoring Dashboard] --> B[GET /api/proctoring/assessments/{assessmentId}/summary]
    B --> C[Dashboard shows summary]
    C --> C1[Active sessions count]
    C --> C2[Pending approval sessions]
    C --> C3[Violation statistics by type]
    C --> C4[Session list with status, risk score, duration]
    C --> D[WebSocket connection established via STOMP]
    D --> E1[Subscribe to /topic/proctoring/assessment/{assessmentId}/alerts]
    D --> E2[Subscribe to /topic/proctoring/assessment/{assessmentId}/pending]
    D --> E3[Subscribe to /topic/proctoring/assessment/{assessmentId}/live]

    subgraph Events["Real-Time Events Received"]
        V1[VIOLATION_ALERT - New violation card appears]
        V2[SESSION_STATUS_CHANGE - Session list updates]
        V3[SESSION_WARNING - Warning sent to student]
        V4[SESSION_TERMINATED - Session forcefully ended]
        V5[RISK_SCORE_UPDATE - Risk score recalculated]
    end

    E1 --> Events
    E2 --> Events
    E3 --> Events

    subgraph Actions["Instructor Actions"]
        A1[Approve session - POST /api/proctoring/sessions/{sessionId}/approve]
        A2[Reject session - POST /api/proctoring/sessions/{sessionId}/reject]
        A3[Send warning - POST /api/proctoring/sessions/{sessionId}/warn]
        A4[Terminate session - POST /api/proctoring/sessions/{sessionId}/terminate]
        A5[Flag session - POST /api/proctoring/sessions/{sessionId}/flag]
        A6[Mark invalid - POST /api/proctoring/sessions/{sessionId}/mark-invalid]
        A7[Override - POST /api/proctoring/session/override]
        A8[Allow rejoin - POST /api/proctoring/sessions/{sessionId}/allow-rejoin]
    end

    Events --> Actions
    Actions --> F[Action persisted in database]
    F --> G[Student receives real-time notification via WebSocket]
```

---

## 13. Security Architecture

### 13.1 Authentication & Authorization

```mermaid
flowchart TD
    Request[Incoming Request] --> Filter[JwtAuthenticationFilter]
    Filter --> TokenCheck{Token present?}
    TokenCheck -->|No| Continue[Continue - permitAll or 401]
    TokenCheck -->|Yes| Validate[jwtUtils.validateToken]
    Validate --> ValidCheck{Valid?}
    ValidCheck -->|Invalid| Unauthorized[Continue - 401]
    ValidCheck -->|Valid| Extract[Extract email, role]
    Extract --> UserDetails[Create UserDetails]
    UserDetails --> Roles[ROLE_{role}]
    UserDetails --> Permissions[Granted Authorities]
    Permissions --> SetContext[Set SecurityContext]
    SetContext --> SecurityFilter[SecurityConfig filter chain]
    SecurityFilter --> URLCheck[URL pattern checks]
    SecurityFilter --> PreAuthorize[@PreAuthorize annotations]
    SecurityFilter --> Ownership[AuthorizationPolicyService ownership checks]
```

### 13.2 Security Features

| Category | Feature | Implementation |
|---|---|---|
| **Authentication** | JWT with HMAC-SHA512 | Access (15 min) + Refresh (14 days) |
| | Cookie-based | HttpOnly, SameSite |
| | Google OAuth | Server-side verification |
| | Role-specific login | /login/admin, /login/instructor |
| | Password hashing | BCrypt |
| **Authorization** | URL-based | requestMatchers |
| | Method-level | @PreAuthorize with granular permissions |
| | Ownership | AuthorizationPolicyService |
| **Data Security** | Encrypted storage | AES/GCM via AttributeConverter |
| | HMAC signing | AI callbacks with nonce |
| | Rate limiting | Sliding window |
| | CORS | Pattern-based allowed origins |
| | Input validation | @Valid DTOs |
| **Exam Security** | Fullscreen | Fullscreen API |
| | Tab switch | Page Visibility API |
| | Keyboard blocking | Ctrl+S, Ctrl+P, F12, right-click |
| | Copy-paste | Clipboard interception |
| | DevTools detection | Multiple methods |
| | Single device login | Session invalidation |

---

## 14. Docker Deployment

### 14.1 Service Topology

```mermaid
flowchart TB
    subgraph DockerCompose["Docker Compose Services"]
        DB[("MySQL 8<br/>:3307")]
        BE["Backend (Spring Boot)<br/>:8081"]
        AI["AI Proctoring Engine (Python)<br/>:5000 (internal)"]
        FE["Frontend (React SPA via Nginx)<br/>:3000"]

        DB <--> BE
        BE <--> AI
        BE --> FE

        subgraph Optional["Optional Profiles"]
            CD["Caddy<br/>:80/443 (prod)"]
            NX["Nginx<br/>:80/443 (https)"]
        end
    end
```

### 14.2 Container Details

| Service | Base Image | Health Check | Port |
|---|---|---|---|
| `mysql` | `mysql:8.0` | mysqladmin ping | 3307:3306 |
| `backend` | `eclipse-temurin:21-jdk-alpine` | netcat | 8081:8081 |
| `frontend` | `nginx:stable-alpine` | wget | 3000:80 |
| `ai-proctoring-engine` | `nvidia/cuda:12.1.1-cudnn8-devel-ubuntu22.04` | curl | internal only |
| `nginx-proxy` (profile) | `nginx:1.27-alpine` | — | 80, 443 |

### 14.3 Commands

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

---

## 15. Challenges and Solutions

| Challenge | Solution |
|---|---|
| GPU not available on non-NVIDIA machines | CPU fallback with configurable YOLO_DEVICE; commented GPU deploy block |
| Frame processing performance on CPU | Async thread pool, frame skip, resize before processing |
| FaceNet weights download failures | Pre-download weights in Docker image with file size validation |
| Hibernate proxy serialization errors | @JsonIgnoreProperties on entity classes |
| FACULTY→INSTRUCTOR role migration | SchemaMigrationConfig startup runner |
| Concurrent login management | Token revocation on new login with notification |
| Large file upload handling | 50MB multipart config with dedicated upload services |
| WebSocket authentication | Cookie extraction + JWT validation during handshake |
| HTTPS requirement for camera/mic | Nginx/Caddy reverse proxy with Let's Encrypt |
| LAN access and CORS | Firewall script and pattern-based CORS configuration |

---

## 16. Project Outcome

The Learning and Assessment Portal successfully delivers:

- ✅ Online course delivery with video, PDF, and text lessons
- ✅ Automated coding assessments with JDoodle and test case evaluation
- ✅ AI-powered proctoring (YOLOv8, MediaPipe, DeepFace, audio analysis)
- ✅ Real-time monitoring dashboard with WebSocket alerts
- ✅ Role-based access with clear separation of duties
- ✅ Secure exam environment (fullscreen, keyboard blocking, tab-switch detection)
- ✅ Docker deployment with four containers starting in one command

---

## 17. Quick Interview Summary

> "I built the Learning and Assessment Portal – a full‑stack platform where educational institutions can deliver courses and conduct coding exams with AI proctoring. The system has three roles: Admin (creates and assigns), Instructor (manages content, monitors exams), and Student (learns, takes exams).
>
> The frontend is React 19, backend is Spring Boot 3.5, and the AI proctoring engine uses YOLOv8, MediaPipe, DeepFace, and custom audio analysis to detect violations in real time. All violations are streamed to the instructor dashboard via WebSocket.
>
> The entire platform runs in Docker containers with a single docker-compose command. I implemented JWT authentication with refresh tokens, role‑based access, encrypted biometric storage, and automated grading via the JDoodle API."

---

*Document generated in July 2026*
