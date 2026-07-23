# Learning and Assessment Portal — Complete Project Documentation

---

## 1. Project Overview

The Learning and Assessment Portal (LAP) is a full-stack web application designed for educational institutions to deliver online courses, conduct coding assessments, and monitor exams through AI-based proctoring. The platform supports three user roles — Admin, Instructor, and Student — each with distinct responsibilities and access levels.

Students can enroll in courses, learn through structured modules (videos, PDFs, text lessons), take quizzes, and appear for coding assessments in a secure, proctored environment. Instructors manage course content, create assessments, set proctoring policies, and monitor live exam sessions. The Admin oversees the entire system — managing users, assigning courses and assessments to instructors, and controlling enrollments.

The AI Proctoring Engine continuously analyzes webcam frames and audio to detect suspicious behavior such as multiple faces, phone usage, face mismatch, looking away, and background speech. All violations are logged in real-time and reported to the instructor monitoring dashboard via WebSocket.

---

## 2. Problem Statement

Traditional examination systems face several critical challenges:

| Problem | Impact |
|---|---|
| Cheating during online exams | Unfair grading, compromised academic integrity |
| No real-time invigilation | Impersonation and unauthorized assistance go undetected |
| Manual course management | Instructors spend excessive time on administrative tasks |
| No unified platform | Separate tools for learning, assessment, and monitoring |
| Coding assessments lack automation | Manual evaluation is slow and inconsistent |
| Scalability issues | On-premise solutions cannot handle large student volumes |

There is a need for a single, unified platform that combines course delivery, automated coding assessments, and AI-powered proctoring with real-time monitoring — all in one place.

---

## 3. Solution Overview

The Learning and Assessment Portal provides an all-in-one solution:

- **Centralized course management** where Admins create courses and assign them to Instructors
- **Interactive learning** with video, PDF, and text-based lessons organized into modules
- **Automated coding assessments** with compilation and test case evaluation via JDoodle API
- **AI-powered proctoring** using computer vision (YOLOv8, MediaPipe, DeepFace/Facenet) to detect cheating in real-time
- **Live monitoring dashboard** where instructors see all active exam sessions, violations, and student activity
- **Role-based access control** ensuring each user type has only the permissions it needs
- **Docker-based deployment** for easy setup and scaling

---

## 4. Key Features

| Feature | Description |
|---|---|
| **Course Management** | Admin creates courses; Instructors manage content (modules, lessons, quizzes) |
| **Coding Assessments** | Admin creates assessments; Instructors manage questions, slots, and proctoring policy |
| **AI Proctoring** | Real-time face verification, object detection, head pose tracking, audio analysis |
| **Live Monitoring** | Instructor dashboard shows active sessions, violations, and student actions |
| **Secure Exam Environment** | Fullscreen enforcement, keyboard blocking, tab-switch detection, copy-paste prevention |
| **Automated Grading** | Code compilation via JDoodle, test case execution, score calculation |
| **Role-Based Access** | Admin, Instructor, and Student each have tailored permissions |
| **File Upload** | Bulk CSV upload for course content, assessment questions, and practice problems |
| **Google OAuth Login** | Single sign-on with Google accounts |
| **WebSocket Notifications** | Real-time violation alerts and proctoring events |
| **Docker Deployment** | One-command setup with docker-compose |

---

## 5. System Architecture

### 5.1 High-Level Architecture

```mermaid
flowchart TB
    subgraph Clients["Clients"]
        Browser["Web Browser"]
    end

    subgraph Proxy["Reverse Proxy"]
        Nginx["Nginx"]
    end

    subgraph Services["Docker Services"]
        Frontend["Frontend (React SPA)"]
        Backend["Backend (Spring Boot)"]
        AIEngine["AI Proctoring Engine (Python/Flask)"]
        Database["MySQL 8"]
    end

    Browser -->|"HTTP / WebSocket"| Nginx
    Nginx -->|"Static Files"| Frontend
    Nginx -->|"/api/* →"| Backend
    Nginx -->|"/ws/* →"| Backend
    Backend -->|"JPA"| Database
    Backend -->|"HTTP"| AIEngine
    AIEngine -->|"Violation Callbacks"| Backend
    Backend -->|"WebSocket Topics"| Browser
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
| React 19 | UI framework |
| Vite 7 | Build tool and dev server |
| React Router 7 | Client-side routing |
| TanStack React Query 5 | Server state management and caching |
| Tailwind CSS 4 | Utility-first CSS framework |
| Axios | HTTP client with auth refresh interceptor |
| STOMP.js + SockJS | WebSocket client for real-time proctoring |
| Monaco Editor | Code editor for coding assessments |
| React Hook Form + Zod | Form validation |
| Lucide React | Icon library |
| react-hot-toast | Toast notifications |

### 6.2 Backend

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

### 6.3 AI Proctoring Engine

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

### 6.4 DevOps

| Technology | Purpose |
|---|---|
| Docker & Docker Compose | Containerization |
| Nginx | Reverse proxy and static file serving |
| Gunicorn | Python WSGI server |

---

## 7. Database Schema

### 7.1 Entity Relationship Diagram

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

### 7.2 Key Tables

| Table | Purpose |
|---|---|
| `users` | Authentication, roles, profiles |
| `courses` | Course metadata and instructor assignment |
| `modules` | Ordered content sections within courses |
| `lessons` | Video/PDF/text content with ordering |
| `quizzes` | MCQ assessments within modules |
| `questions` | MCQ options and correct answer |
| `quiz_attempts` | Scores and attempt tracking |
| `course_enrollments` | Enrollment records with completion status |
| `assessments` | Exam metadata, scheduling, and instructor assignment |
| `assessment_questions` | Problem descriptions and starter code |
| `assessment_test_cases` | Input/output pairs for code evaluation |
| `assessment_slots` | Bookable date/time slots per assessment |
| `assessment_submissions` | Submitted code and test results per question |
| `assessment_results` | Aggregated scores per student per assessment |
| `proctoring_policies` | 30+ proctoring configuration flags |
| `proctoring_sessions` | Session lifecycle and status tracking |
| `proctoring_violations` | Type, severity, timestamp, confidence |
| `proctoring_action_approvals` | Approve/reject/warn/terminate logs |
| `practice_problems` | Practice problem definitions |
| `refresh_tokens` | JWT refresh token storage and rotation |
| `audit_events` | Before/after snapshots for sensitive operations |
| `code_executions` | JDoodle execution results, stdout, stderr |

---

## 8. User Roles and Responsibilities

### 8.1 Admin
- Create and manage all courses and assessments
- Assign courses and assessments to specific Instructors
- Manage all user accounts (activate, deactivate, edit)
- Enroll and unenroll students in courses
- Access the entire system

### 8.2 Instructor
- Manage course content (modules, lessons, quizzes) for assigned courses only
- Manage assessment settings, questions, slots, and proctoring policy for assigned assessments only
- View student results and review code submissions
- Monitor live proctoring sessions and take actions (warn, terminate, override)
- Cannot create new courses or assessments — this is Admin-only

### 8.3 Student
- Enroll in courses and access learning materials
- Take quizzes and coding assessments
- Book exam slots
- Appear for proctored exams with webcam and microphone
- View results and feedback
- Practice coding problems

---

## 9. User Workflows

### 9.1 Authentication Flow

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

### 9.2 Course Creation and Learning Flow

```mermaid
flowchart LR
    A[Admin creates course] --> B[Admin assigns course to Instructor]
    B --> C[Instructor adds modules, lessons, quizzes]
    C --> D[Student enrolls in course]
    D --> E[Student learns via video/PDF/text]
    E --> F[Student takes module quiz]
    F --> G[Quiz auto-graded, results shown]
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

---

## 10. Module Explanations

### 10.1 User Module
The User entity stores all authentication and profile data. It supports three roles (`ADMIN`, `INSTRUCTOR`, `STUDENT`) and two account statuses (`ACTIVE`, `INACTIVE`). Registration can be done via email/password or Google OAuth. The `authId` field is a unique short identifier used for role-specific login (e.g., ADMIN001, INSTRUCTOR001).

### 10.2 Course Module
Courses are the top-level content containers. Each course has:
- An **Instructor** assigned by Admin
- **Modules** (ordered sections)
- **Lessons** within each module (video/PDF/text)
- **Quizzes** within each module (auto-graded MCQs)
- **Enrollments** linking students to courses

Course content can be uploaded via CSV for bulk module/lesson creation.

### 10.3 Assessment Module
Assessments are coding exams tied to a course. Key components:
- **Questions**: Coding problems with descriptions, starter code, difficulty level, and test cases (public + hidden)
- **Slots**: Date/time slots that students can book
- **Submissions**: Student code submissions per question with compile/test results
- **Results**: Aggregated scores, percentages, attempt tracking
- **Code Review**: Instructors can review and provide feedback on submissions

### 10.4 Proctoring Module
The proctoring system ensures exam integrity:
- **Sessions**: Each exam attempt creates a proctoring session with status tracking
- **Policy**: Configurable per-assessment settings (30+ flags for face detection, tab switch, audio monitoring, etc.)
- **Violations**: Real-time violation detection from AI engine
- **Action Approvals**: Instructors can approve, reject, warn, terminate, or override sessions
- **WebSocket**: Real-time streaming of violation events to the monitoring dashboard

### 10.5 Quiz Module
Quizzes are within course modules:
- Multiple-choice questions with 4 options
- Randomized question order
- Auto-graded with percentage score
- Passing percentage threshold
- Attempt tracking per student

### 10.6 Practice Module
Coding practice problems:
- Supports multiple difficulty levels (Easy, Medium, Hard)
- Can link to external platforms (LeetCode, HackerRank) or custom problems
- CSV upload for bulk problem management

---

## 11. AI Proctoring

### 11.1 Proctoring Workflow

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

### 11.2 AI Models Used

| Model | Purpose | Input | Output |
|---|---|---|---|
| **YOLOv8n** | Object detection | Webcam frame (640x640) | Bounding boxes for person, cell phone, book, remote |
| **MediaPipe FaceMesh** | Head pose + eye tracking | Webcam frame (RGB) | 468 facial landmarks, head rotation (yaw/pitch), eye aspect ratio |
| **DeepFace (Facenet)** | Face verification | Cropped face region | 128-dim embedding, similarity score |
| **Noise Detector** (custom) | Audio analysis | 16kHz PCM audio | RMS energy, voice band ratio, spectral entropy |

### 11.3 Violation Types Detected

| Violation | Severity | Detection Method |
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

## 12. Code Assessment Workflow

### 12.1 Assessment Flow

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

### 12.2 Code Execution Flow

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

## 13. Monitoring Workflow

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

## 14. Security Architecture

### 14.1 Authentication and Authorization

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

### 14.2 Security Features

| Category | Feature | Implementation |
|---|---|---|
| **Authentication** | JWT-based auth | HMAC-SHA512 signed tokens |
| | Two-token system | Access (15 min) + Refresh (14 days) |
| | Cookie-based | HttpOnly, SameSite cookies |
| | Google OAuth | Server-side token verification |
| | Role-specific login | /login/admin, /login/instructor enforce role match |
| | Password hashing | BCrypt with configurable strength |
| **Authorization** | URL-based rules | Spring Security requestMatchers |
| | Method-level | @PreAuthorize with granular permissions |
| | Ownership checks | AuthorizationPolicyService validates entity ownership |
| | Permission matrix | PermissionService maps roles to granted authorities |
| **Data Security** | Encrypted storage | AES/GCM via JPA AttributeConverter |
| | HMAC signing | AI-to-backend callbacks with nonce replay protection |
| | Rate limiting | Sliding window rate limiter |
| | CORS | Configurable allowed origins with pattern matching |
| | Input validation | @Valid annotations on request DTOs |
| | SQL injection prevention | JPA parameterized queries |
| **Exam Security** | Fullscreen enforcement | Browser Fullscreen API |
| | Tab switch detection | Page Visibility API |
| | Keyboard blocking | Ctrl+S, Ctrl+P, Ctrl+U, F12, right-click blocked |
| | Copy-paste prevention | Clipboard events intercepted |
| | DevTools detection | Multiple detection methods |
| | Single device login | Concurrent session invalidation |

---

## 15. Frontend Architecture

### 15.1 Component Tree

```mermaid
flowchart TD
    APP[App.jsx] --> AP[AuthProvider - user context, login/logout/refresh]
    AP --> QP[QueryClientProvider - TanStack Query]
    QP --> AR[AppRoutes.jsx]

    AR --> LOG[/login → LoginPage - role selection + credentials]
    AR --> REG[/register → RegisterPage]
    AR --> ADM[Admin routes - ProtectedRoute: ADMIN]
    AR --> INS[Instructor routes - ProtectedRoute: INSTRUCTOR]
    AR --> STD[Student routes - ProtectedRoute: STUDENT]

    ADM --> AL[AdminLayout - sidebar + header]
    AL --> AD[AdminDashboard - stats, charts]
    AL --> UM[UserManagementPage - CRUD table]
    AL --> CA[CourseAssignmentPage - assign instructors]
    AL --> AA[AssessmentAssignmentPage]
    AL --> EM[EnrollmentManagementPage]
    AL --> SS[SystemSettingsPage]

    INS --> IL[InstructorLayout - sidebar + header]
    IL --> ID[InstructorDashboard]
    IL --> MC[MyCoursesPage → CourseManagerPage]
    MC --> MA[ModuleAccordion → LessonSection]
    MC --> MM[AddModuleModal / EditModuleModal]
    MC --> LM[AddLessonModal / EditLessonModal]
    MC --> QM[QuizModal]
    IL --> MAP[ManageAssessmentsPage]
    MAP --> CAP[CreateAssessmentPage]
    MAP --> ASP[AssessmentSettingsPage]
    MAP --> MAQP[ManageAssessmentQuestionsPage]
    MAP --> ESP[ExamSecuritySettingsPage]
    MAP --> SAP[StudentAllocationsPage]
    MAP --> ARP[AssessmentResultsPage]
    IL --> RSP[ReviewSubmissionsPage]
    IL --> FMD[FacultyMonitorDashboard - live monitoring]

    STD --> SL[StudentLayout - sidebar + header]
    SL --> SD[StudentDashboard]
    SL --> CL[CourseListPage → CoursePlayerPage]
    CL --> CR[ContentRenderer]
    CL --> CS[CourseSidebar]
    CL --> QIP[QuizInProgress / QuizResults]
    SL --> PP[PracticePage]
    PP --> PS[ProblemSidebar]
    PP --> PD[ProblemDescription]
    PP --> PE[PracticeEditor - Monaco]
    PP --> OP[OutputPanel]
    SL --> ASL[AssessmentSlotsPage - SlotCalendar]
    SL --> AGL[AssessmentGuidelinesPage]
    SL --> PSP[ProctoringSetupPage - WebcamPreview]
    SL --> SAPG[SecureAssessmentPage]
    SAPG --> ET[ExamTimer]
    SAPG --> AQP[AssessmentQuestionPanel]
    SAPG --> CE[CodeEditor - Monaco]
    SAPG --> VA[ViolationAlert]
    SAPG --> OP2[Output panel]
    SL --> ARPG[AssessmentResultPage]
```

### 15.2 State Management

| State Type | Mechanism | Used For |
|---|---|---|
| Server state | TanStack React Query | Courses, assessments, users, results |
| Auth state | React Context (useAuth) | Current user, role, login/logout |
| Proctoring state | Custom hook (useProctoring) | Camera stream, analysis, violations |
| Exam security | Custom hook (useSecureExam) | Fullscreen, keyboard blocking, tab switch |
| Real-time | STOMP WebSocket (useWebSocket) | Proctoring events, violation alerts |

---

## 16. Backend Architecture

### 16.1 Package Structure

```mermaid
flowchart LR
    subgraph Root["com.miniprojects.learnandassessportal"]
        EP[LearnandassessportalApplication.java - entry point]

        subgraph Config["config/"]
            SC[SecurityConfig.java - Spring Security filter chain]
            JF[JwtAuthenticationFilter.java - JWT extraction]
            WC[WebConfig.java - CORS configuration]
            WSC[WebSocketConfig.java - STOMP broker configuration]
            WAI[WebSocketAuthInterceptor.java - WebSocket JWT validation]
            WHI[WebSocketHandshakeInterceptor.java - Cookie extraction]
            SMC[SchemaMigrationConfig.java - DB schema migration]
            DI[DataInitializer.java - Seed admin/instructor accounts]
        end

        CTRL[controller/ - REST endpoints]
        DTO[dto/ - Request/Response objects]
        MODEL[model/ - JPA entities]
        REPO[repository/ - Spring Data JPA interfaces]

        subgraph Security["security/"]
            APS[AuthorizationPolicyService.java - Ownership checks]
            PERM[Permission.java - Granular permissions enum]
            PS[PermissionService.java - Role→Permission mapping]
            AISS[AiIngestSecurityService.java - HMAC validation]
            EEKP[EvidenceEncryptionKeyProvider.java - AES key]
            ESC[EncryptedStringConverter.java - AES/GCM converter]
        end

        subgraph Services["service/"]
            AI[ai/]
            AIG[AiProctoringGateway.java - Interface]
            HAI[HttpAiProctoringGateway.java - HTTP implementation]
            SVC[* 22+ service classes]
            UTILS[utils/]
            JWTU[JwtUtils.java - JWT generation/validation]
            AI --> AIG
            AI --> HAI
            UTILS --> JWTU
        end

        subgraph Exceptions["exception/"]
            GEH[GlobalExceptionHandler.java - @ControllerAdvice]
            ERR[ApiErrorResponse.java, ForbiddenException.java, UnauthorizedException.java]
        end
    end

    EP --> Config
    EP --> CTRL
    EP --> DTO
    EP --> MODEL
    EP --> REPO
    EP --> Security
    EP --> Services
    EP --> Exceptions
```

### 16.2 Design Patterns

| Pattern | Implementation |
|---|---|
| **MVC** | Controller → Service → Repository |
| **Dependency Injection** | Spring @Autowired and constructor injection |
| **Factory** | create_app() in Python AI Engine |
| **Singleton** | ProctoringAnalyzer instance per app |
| **Observer** | WebSocket STOMP pub/sub for proctoring events |
| **Strategy** | AiProctoringGateway interface with HTTP implementation |
| **Interceptor** | JwtAuthenticationFilter for request auth |
| **DTO** | Separate request/response objects for API layer |
| **Builder** | Lombok @Builder on entity classes |
| **DAO** | Spring Data JPA Repository pattern |

---

## 17. Docker Deployment

### 17.1 Service Topology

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

### 17.2 Container Details

| Service | Dockerfile | Base Image | Health Check | Key Port |
|---|---|---|---|---|
| `mysql` | Official image | `mysql:8.0` | mysqladmin ping | 3307:3306 |
| `backend` | Custom | `eclipse-temurin:21-jdk-alpine` | netcat TCP check | 8081:8081 |
| `frontend` | Custom | `nginx:stable-alpine` | wget to localhost | 3000:80 |
| `ai-proctoring-engine` | Custom | `nvidia/cuda:12.1.1-cudnn8-devel-ubuntu22.04` | curl health endpoint | (internal only) |
| `nginx-proxy` (profile) | Official | `nginx:1.27-alpine` | — | 80, 443 |
| `certbot` (profile) | Official | `certbot/certbot` | — | — |

### 17.3 Docker Compose Commands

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

## 18. Challenges and Solutions

| Challenge | Solution |
|---|---|
| GPU not available on non-NVIDIA machines | CPU fallback with configurable YOLO_DEVICE; commented GPU deploy block |
| Frame processing performance on CPU | Async thread pool, frame skip, frame resize before processing |
| FaceNet weights download failures | Pre-downloaded weights in Docker image with file size validation |
| Hibernate proxy serialization errors | @JsonIgnoreProperties annotation on entity classes |
| FACULTY→INSTRUCTOR role migration | SchemaMigrationConfig startup runner for database conversion |
| Concurrent login management | Token revocation on new login with notification |
| Large file upload handling | 50MB multipart config with dedicated upload services |
| WebSocket authentication | Cookie extraction + JWT validation during handshake |
| HTTPS requirement for camera/mic | Nginx/Caddy reverse proxy with Let's Encrypt |
| LAN access and CORS | Firewall script and pattern-based CORS configuration |

---

## 19. Limitations and Future Enhancements

### 19.1 Current Limitations

| Limitation | Potential Fix |
|---|---|
| CPU-bound AI processing (2-3 FPS without GPU) | Cloud inference or GPU-equipped server |
| No screen recording analysis | Add OCR/screen analysis module |
| Single AI engine instance | Load balancer + multiple AI workers |
| No plagiarism detection | Integrate MOSS or JPlag |
| Only coding assessments supported | Extend for MCQ, fill-in-the-blank |
| No video streaming in monitoring | Add WebRTC-based video streaming |
| Basic notification system | Add email/SMS notifications |
| No offline support | PWA offline capabilities |
| JDoodle language limitations | Add more compiler APIs |
| Basic learning analytics | Add analytics dashboard with charts |

### 19.2 Future Enhancements

1. **Video Streaming**: WebRTC-based live video feed to instructor dashboard
2. **Plagiarism Detection**: MOSS or JPlag integration for code similarity
3. **Multiple Assessment Types**: MCQ, fill-in-the-blank, essay questions
4. **AI-Based Scheduling**: Automatic slot assignment based on preferences
5. **Proctoring Analytics**: Violation trends, session durations, risk score distributions
6. **Email/SMS Notifications**: Exam reminders, results, instructor actions
7. **PWA Support**: Offline course materials, push notifications
8. **Multi-Language Code Execution**: Go, Rust, Kotlin support
9. **Voice Biometrics**: Additional identity verification factor
10. **Gaze Tracking**: Detect if a student is looking at another monitor
11. **Learning Path Recommendations**: AI-based course recommendations
12. **White-Label Branding**: Institutional logo and color customization

---

## 20. Project Outcome

The Learning and Assessment Portal successfully delivers:

- ✅ Online course delivery with video, PDF, and text lessons organized into structured modules
- ✅ Automated coding assessments with JDoodle compilation, test case evaluation, and instant scoring
- ✅ AI-powered proctoring detecting phones, multiple persons, face mismatch, looking away, eye closure, and suspicious audio
- ✅ Real-time monitoring dashboard with WebSocket-based violation alerts and instructor intervention
- ✅ Role-based access with Admin creating/assigning, Instructors managing owned content, and Students learning/exams
- ✅ Secure exam environment with fullscreen enforcement, keyboard blocking, tab-switch detection, and copy-paste prevention
- ✅ Docker deployment with four containers starting in a single command
- ✅ Scalable architecture with independent services communicating via REST and WebSocket

The platform serves as a production-ready solution for educational institutions transitioning to online assessment with academic integrity guarantees.

---

## 21. Quick Interview Summary

### Technical Focus (For Developer Role)

> "I built the Learning and Assessment Portal as a full-stack web platform where educational institutions can deliver online courses and conduct coding exams with AI proctoring.
>
> The system has three user roles: Admin creates courses and assessments and assigns them to instructors. Instructors manage their assigned content and monitor exams in real-time. Students learn through structured modules and take coding assessments in a secure, proctored environment.
>
> The frontend is React 19 with Tailwind CSS, and the backend is Spring Boot 3.5 with MySQL. The AI proctoring engine uses YOLOv8 to detect phones and multiple people, MediaPipe to track head movement and eye closure, DeepFace to verify student identity, and a custom audio analyzer for suspicious sounds.
>
> All violations stream to the instructor dashboard via WebSocket for immediate intervention. The entire project runs in Docker containers with a single docker-compose command. I implemented JWT authentication with automatic token refresh, role-based access control, encrypted storage for biometric data, and automated grading using the JDoodle API."

### Problem-Solution Focus (For Product/Manager Role)

> "The Learning and Assessment Portal solves a critical problem in online education — conducting exams fairly without physical invigilation.
>
> The core idea is simple: Admin creates courses and assessments, assigns them to instructors. Instructors manage only what's assigned to them. Students learn the material and take coding exams that are automatically graded.
>
> The key innovation is the AI proctoring system. During an exam, the student's webcam is continuously analyzed by multiple AI models — one detects phones or other people, another tracks whether they're looking away, and a third verifies their identity. If any violation is detected, the instructor sees it instantly on their monitoring dashboard and can take action.
>
> Exam security includes full-screen enforcement, keyboard shortcut blocking, tab-switch monitoring, and copy-paste prevention. The entire platform runs in Docker, making deployment as simple as one command. It's production-ready with proper authentication, authorization, audit logging, and encrypted data storage."

---

*Document generated in July 2026*
