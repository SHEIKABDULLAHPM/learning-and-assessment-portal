# Learning and Assessment Portal — Complete Project Documentation

---

## 1. Project Title

**Learning and Assessment Portal (LAP)**  
An AI-powered online learning and examination platform with real-time proctoring.

---

## 2. Project Overview

The Learning and Assessment Portal is a full-stack web application designed for educational institutions to deliver online courses, conduct coding assessments, and monitor exams through AI-based proctoring. The platform supports three user roles — **Admin**, **Instructor**, and **Student** — each with distinct responsibilities and access levels.

Students can enroll in courses, learn through structured modules (videos, PDFs, text lessons), take quizzes, and appear for coding assessments in a secure, proctored environment. Instructors manage course content, create assessments, set proctoring policies, and monitor live exam sessions. The Admin oversees the entire system — managing users, assigning courses/assessments to instructors, and controlling enrollments.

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

There is a need for a single, unified platform that combines course delivery, automated coding assessments, and AI-powered proctoring with real-time monitoring — all in one place.

---

## 4. Proposed Solution

The Learning and Assessment Portal provides an all-in-one solution:

- **Centralized course management** where Admins create courses and assign them to Instructors
- **Interactive learning** with video, PDF, and text-based lessons organized into modules
- **Automated coding assessments** with compilation and test case evaluation via JDoodle API
- **AI-powered proctoring** using computer vision (YOLOv8, MediaPipe, DeepFace/Facenet) to detect cheating in real-time
- **Live monitoring dashboard** where instructors see all active exam sessions, violations, and student activity
- **Role-based access control** ensuring each user type has only the permissions they need
- **Docker-based deployment** for easy setup and scaling

---

## 5. Objectives

1. **Build a secure online examination platform** with real-time AI proctoring
2. **Automate coding assessment evaluation** using cloud compilation and test cases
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

## 7. System Modules

```mermaid
flowchart TB
    subgraph LAP["Learning and Assessment Portal"]
        direction TB
        CM["Course Management<br/>{Create/Edit · Modules · Lessons · Quizzes · Bulk Upload · Enrollments}"]
        AE["Assessment Engine<br/>{Create · Questions · Slots · Booking · Grading · Results}"]
        PE["Proctoring Engine<br/>{Face Verify · Object Det · Head Pose · Audio · Violations · Monitoring}"]
        AP["Admin Panel<br/>{User Mgmt · Course Assignment · Assessment Assignment · Enrollments}"]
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
- Coding assessments with multiple questions per exam
- Slot-based booking system for scheduling
- Code compilation via JDoodle API (supports Java, Python, C++, etc.)
- Hidden test cases for fair evaluation
- Reattempt and code review workflows

### 7.3 Proctoring Engine Module
- **Face Verification**: DeepFace Facenet model — verifies student identity against registered face
- **Object Detection**: YOLOv8 — detects phones, books, unauthorized devices, multiple persons
- **Head Pose Tracking**: MediaPipe FaceMesh — detects looking away and eye closure
- **Audio Analysis**: Detects excessive noise, speech patterns, and multiple speakers
- Real-time violation reporting to backend via HTTP and WebSocket

### 7.4 Admin Panel Module
- User management (create, edit, delete, activate/deactivate)
- Course assignment to instructors
- Assessment assignment to instructors
- Enrollment management (enroll/unenroll students)
- System settings

---

## 8. User Roles and Responsibilities

### Admin
- Create and manage all courses and assessments in the system
- Assign courses and assessments to specific Instructors
- Manage all user accounts (activate, deactivate, edit)
- Enroll and unenroll students in courses
- Access the entire system

### Instructor
- Manage course content (modules, lessons, quizzes) **only for courses assigned to them**
- Manage assessment settings, questions, slots, and proctoring policy **only for assessments assigned to them**
- View student results and review code submissions
- Monitor live proctoring sessions and take actions (warn, terminate, override)
- **Cannot** create new courses or assessments — this is Admin-only

### Student
- Enroll in courses and access learning materials
- Take quizzes and coding assessments
- Book exam slots
- Appear for proctored exams with webcam and microphone
- View results and feedback
- Practice coding problems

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
        SPA["React SPA (Port 3000 → Nginx :80)"]
        SP[Student Pages]
        IP[Instructor Pages]
        AP[Admin Pages]
        AUP[Auth Pages]
        SPA --- SP
        SPA --- IP
        SPA --- AP
        SPA --- AUP
    end
    subgraph PROXY["Nginx Reverse Proxy"]
        R1["/assessment/api/* → backend:8081/api/*"]
        R2["/assessment/ws/* → backend:8081/ws/*"]
        R3["/* → SPA index.html"]
    end
    subgraph DOCKER["Docker Network (lap-network)"]
        BE[("Backend (Java)<br/>Spring Boot<br/>Port 8081")]
        AIE["AI Proctoring<br/>Engine (Python)<br/>Port 5000"]
        DB[("MySQL 8<br/>Database<br/>Port 3307")]
    end
    subgraph BC["Backend Components"]
        RC[REST Controllers]
        SV[Services]
        JP[JPA Repositories]
        WS[WebSocket]
        JT[JWT Auth]
    end
    subgraph AIC["AI Components"]
        YO[YOLOv8]
        MP[MediaPipe]
        DF[DeepFace]
        ND[Noise Detector]
    end
    CLIENT -->|HTTP / STOMP| PROXY
    PROXY -->|proxy_pass| DOCKER
    BE -->|JPA| DB
    BE <-->|HTTP /api/ai/*| AIE
    AIE -->|Violation callbacks| BE
    BE -->|WebSocket topics| CLIENT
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
    RS -->|WebSocket SocketIO| AE
```

---

## 11. Database (ER) Diagram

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

## 12. Application Workflow

### User Login and Authentication

```mermaid
flowchart TD
    A[User opens app] --> B[/login]
    B --> C[Select role]
    C --> D[Enter credentials]
    D --> E{JWT issued}
    E --> F[access_token + refresh_token cookies]
    F --> G{Role-based redirect}
    G --> H[/student/*]
    G --> I[/instructor/*]
    G --> J[/admin/*]
```

### Course Creation and Learning Flow

```mermaid
flowchart LR
    A[Admin creates course] --> B[Admin assigns course to Instructor]
    B --> C[Instructor adds modules, lessons, quizzes]
    C --> D[Student enrolls in course]
    D --> E[Learns via video/PDF/text]
    E --> F[Student takes module quiz]
    F --> G[Auto-graded, results shown]
```

### Assessment Flow

```mermaid
flowchart TD
    A[Admin creates assessment] --> B[Admin assigns to Instructor]
    B --> C[Instructor manages questions, slots, proctoring policy]
    C --> D[Student books a slot]
    D --> E[Attends proctored exam]
    E --> F[Code compiled via JDoodle]
    F --> G[Test cases evaluated]
    G --> H[Result generated]
    H --> I{Code review eligible?}
    I -->|Yes| J[Instructor reviews results and provides feedback]
    I -->|No| K[Process complete]
```

---

## 13. Role-Based Workflow

### Admin Workflow

```mermaid
flowchart TD
    A[Login as ADMIN] --> B[Admin Dashboard]
    B --> C[User Management]
    C --> C1[View/Edit/Create/Delete users]
    C --> C2[Activate/Deactivate accounts]
    B --> D[Course Assignment]
    D --> D1[View all courses]
    D1 --> D2[Assign each course to an Instructor]
    B --> E[Assessment Assignment]
    E --> E1[View all assessments]
    E1 --> E2[Assign each assessment to an Instructor]
    B --> F[Enrollment Management]
    F --> F1[View courses]
    F1 --> F2[Enroll/Unenroll students]
    B --> G[System Settings]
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
    D --> D1[Manage questions - CSV upload]
    D --> D2[Manage exam slots / bookings]
    D --> D3[Configure proctoring policy - 30+ settings]
    D --> D4[View student allocations]
    D --> D5[View results and submissions]
    D --> D6[Code review - provide feedback]
    B --> E[Live Monitoring]
    E --> E1[See violations in real-time via WebSocket]
    E --> E2[Approve / Reject session requests]
    E --> E3[Send warnings to students]
    E --> E4[Terminate sessions]
    E --> E5[Override proctoring decisions]
    B --> F[Practice Problems]
    F --> F1[Manage coding practice questions]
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
    D --> D1[Available assessments]
    D1 --> D2[Book a slot - date/time]
    D1 --> D3[View guidelines]
    D1 --> D4[Proctoring setup - camera/mic check]
    D1 --> D5[Take exam - full-screen proctored]
    D5 --> D5a[Code in Monaco editor]
    D5 --> D5b[Compile and run code]
    D5 --> D5c[Submit answers]
    D5 --> D5d[View results]
    B --> E[Practice]
    E --> E1[Coding practice problems]
    B --> F[Results]
    F --> F1[Assessment results and feedback]
```

---

## 14. Module Explanation

### 14.1 User Module
The User entity stores all authentication and profile data. It supports three roles (`ADMIN`, `INSTRUCTOR`, `STUDENT`) and two account statuses (`ACTIVE`, `INACTIVE`). Registration can be done via email/password or Google OAuth. The `authId` field is a unique short identifier used for role-specific login (e.g., ADMIN001, INSTRUCTOR001).

### 14.2 Course Module
Courses are the top-level content container. Each course has:
- An **Instructor** assigned by Admin
- **Modules** (ordered sections)
- **Lessons** within each module (video/PDF/text)
- **Quizzes** within each module (auto-graded MCQs)
- **Enrollments** linking students to courses

Course content can be uploaded via CSV for bulk module/lesson creation.

### 14.3 Assessment Module
Assessments are coding exams tied to a course. Key components:
- **Questions**: Coding problems with descriptions, starter code, difficulty level, and test cases (public + hidden)
- **Slots**: Date/time slots that students can book
- **Submissions**: Student code submissions per question with compile/test results
- **Results**: Aggregated scores, percentages, attempt tracking
- **Code Review**: Instructors can review and provide feedback on submissions

### 14.4 Proctoring Module
The proctoring system ensures exam integrity:
- **Sessions**: Each exam attempt creates a proctoring session with status tracking
- **Policy**: Configurable per-assessment settings (30+ flags for face detection, tab switch, audio monitoring, etc.)
- **Violations**: Real-time violation detection from AI engine
- **Action Approvals**: Instructors can approve, reject, warn, terminate, or override sessions
- **WebSocket**: Real-time streaming of violation events to the monitoring dashboard

### 14.5 Quiz Module
Quizzes are within course modules:
- Multiple choice questions with 4 options
- Randomized question order
- Auto-graded with percentage score
- Passing percentage threshold
- Attempt tracking per student

### 14.6 Practice Module
Coding practice problems:
- Supports multiple difficulty levels (Easy, Medium, Hard)
- Can link to external platforms (LeetCode, HackerRank) or custom problems
- CSV upload for bulk problem management

---

## 15. AI Proctoring Workflow

```mermaid
flowchart TD
    A[Student clicks Start Exam] --> B[ProctoringSetup Page]
    B --> C[Camera and Microphone access granted]
    C --> D[StartProctoringSession]
    D --> E[Backend creates session - PENDING_APPROVAL]
    E --> F[Instructor approves session]
    F --> G[AI Engine starts analysis loop]

    subgraph FRAME["Every N Frames"]
        F1[Capture webcam frame - base64] --> F2[POST /api/ai/analyze_frame]
        F2 --> F3[YOLOv8]
        F2 --> F4[MediaPipe]
        F2 --> F5[DeepFace]
        F3 --> F6[Detect phones, books, persons]
        F4 --> F7[Head pose tracking - looking away, eyes]
        F5 --> F8[Face verification against registered face]
        F6 --> F9{Any violation?}
        F7 --> F9
        F8 --> F9
        F9 -->|Yes| F10[POST /api/proctoring/violations/ingest]
        F10 --> F11[Backend stores violation]
        F11 --> F12[WebSocket notification to monitor]
    end

    subgraph AUDIO["Every N Seconds"]
        A1[Capture audio chunk - base64] --> A2[POST /api/ai/analyze_audio]
        A2 --> A3[Noise detection]
        A2 --> A4[Speech detection]
        A2 --> A5[Multi-speaker detection]
        A3 --> A6{Any violation?}
        A4 --> A6
        A5 --> A6
        A6 -->|Yes| A7[Same violation pipeline as above]
    end

    subgraph CONT["Continuous Monitoring"]
        C1[STOMP heartbeat every 10s to backend]
        C2[Tab switch detection - browser API]
        C3[Fullscreen enforcement]
        C4[Keyboard shortcut blocking - Ctrl+S, Ctrl+P, etc.]
        C5[Copy-paste prevention]
    end

    G --> FRAME
    G --> AUDIO
    G --> CONT
    FRAME --> H{Student submits exam?}
    AUDIO --> H
    CONT --> H
    H -->|No, violation threshold| I[Instructor terminates session]
    H -->|Yes| J[Student submits exam]
    I --> K[Session marked TERMINATED]
    J --> L[Session marked COMPLETED]
    K --> M[Violations summary saved]
    L --> M
```

### AI Models Used in the Pipeline

| Model | Purpose | Input | Output |
|---|---|---|---|
| **YOLOv8n** | Object detection | Webcam frame (640×640) | Bounding boxes for person, cell phone, book, remote |
| **MediaPipe FaceMesh** | Head pose + eye tracking | Webcam frame (RGB) | 468 facial landmarks, head rotation (yaw/pitch), eye aspect ratio |
| **DeepFace (Facenet)** | Face verification | Cropped face region | 128-dim embedding, similarity score |
| **Noise Detector** (custom) | Audio analysis | 16kHz PCM audio | RMS energy, voice band ratio, spectral entropy |

---

## 16. Assessment Workflow

```mermaid
flowchart TD
    A[Admin creates Assessment] --> B[Admin assigns to Instructor]
    B --> C[Instructor adds questions - manual or CSV]
    C --> D[Instructor adds test cases - public + hidden]
    D --> E[Instructor creates exam slots]
    E --> F[Instructor configures proctoring policy]
    F --> G[Student books a slot - date + time]
    G --> H[Student attends exam]

    subgraph EXAM["Exam Session"]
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

    H --> EXAM
    H4 --> I[Backend evaluates]
    I --> I1[Each test case runs against submitted code]
    I --> I2[Score = passed test cases / total test cases × 100]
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
    participant JD as JDoodle API

    S->>F: Click Run / Submit
    F->>B: POST /api/assessments/run or /api/assessments/submit
    Note over F,B: Sends code + language + test cases + assessmentId in body
    B->>JD: Compile + Execute request
    JD-->>B: stdout, stderr, exit code, execution time, memory
    B->>B: Evaluate output against expected test case output
    B-->>F: Return results
    F-->>S: Display output and test results
```

---

## 17. Monitoring Workflow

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
        A1[Approve session - POST /api/proctoring/sessions/{sessionId}/approve]
        A2[Reject session - POST /api/proctoring/sessions/{sessionId}/reject]
        A3[Send warning - POST /api/proctoring/sessions/{sessionId}/warn]
        A4[Terminate session - POST /api/proctoring/sessions/{sessionId}/terminate]
        A5[Flag session - POST /api/proctoring/sessions/{sessionId}/flag]
        A6[Mark invalid - POST /api/proctoring/sessions/{sessionId}/mark-invalid]
        A7[Override - POST /api/proctoring/session/override]
        A8[Allow rejoin - POST /api/proctoring/sessions/{sessionId}/allow-rejoin]
    end

    EVENTS --> ACTIONS
    ACTIONS --> F[Action persisted in database]
    F --> G[Student receives real-time notification via WebSocket]
```

---

## 18. Frontend Architecture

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
    AL --> UM["UserManagementPage CRUD table"]
    AL --> CA["CourseAssignmentPage assign instructors"]
    AL --> AA["AssessmentAssignmentPage"]
    AL --> EM["EnrollmentManagementPage"]
    AL --> SS["SystemSettingsPage"]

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
    MAP --> ESP["ExamSecuritySettingsPage"]
    MAP --> SAP["StudentAllocationsPage"]
    MAP --> ARP["AssessmentResultsPage"]
    IL --> RSP["ReviewSubmissionsPage"]
    IL --> FMD["FacultyMonitorDashboard live monitoring"]

    STD --> SL["StudentLayout<br/>{sidebar + header}"]
    SL --> SD["StudentDashboard"]
    SL --> CL["CourseListPage → CoursePlayerPage"]
    CL --> CR["ContentRenderer"]
    CL --> CS["CourseSidebar"]
    CL --> QIP["QuizInProgress / QuizResults"]
    SL --> PP["PracticePage"]
    PP --> PS["ProblemSidebar"]
    PP --> PD["ProblemDescription"]
    PP --> PE["PracticeEditor Monaco"]
    PP --> OP["OutputPanel"]
    SL --> ASL["AssessmentSlotsPage SlotCalendar"]
    SL --> AGL["AssessmentGuidelinesPage"]
    SL --> PSP["ProctoringSetupPage WebcamPreview"]
    SL --> SAPG["SecureAssessmentPage"]
    SAPG --> ET["ExamTimer"]
    SAPG --> AQP["AssessmentQuestionPanel"]
    SAPG --> CE["CodeEditor Monaco"]
    SAPG --> VA["ViolationAlert"]
    SAPG --> OP2["Output panel"]
    SL --> ARPG["AssessmentResultPage"]
```

### State Management

| State Type | Mechanism | Used For |
|---|---|---|
| Server state | TanStack React Query | Courses, assessments, users, results |
| Auth state | React Context (useAuth) | Current user, role, login/logout |
| Proctoring state | Custom hook (useProctoring) | Camera stream, analysis, violations |
| Exam security | Custom hook (useSecureExam) | Fullscreen, keyboard blocking, tab switch |
| Real-time | STOMP WebSocket (useWebSocket) | Proctoring events, violation alerts |

### Routing

React Router 7 with nested layouts:
- `/student/*` — StudentLayout (sidebar with Courses, Assessments, Practice, Results)
- `/instructor/*` — InstructorLayout (sidebar with Dashboard, Courses, Assessments, Monitoring, Practice)
- `/admin/*` — AdminLayout (sidebar with Dashboard, Users, Courses, Assessments, Enrollments, Settings)
- Auth routes are standalone (LoginPage, RegisterPage)

---

## 19. Backend Architecture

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
            SMC["SchemaMigrationConfig.java<br/>{DB schema migration on startup}"]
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
            HAI["HttpAiProctoringGateway.java<br/>{HTTP implementation}"]
            SVC_CLASSES["* 22+ service classes"]
            UTILS["utils/"]
            JWTU["JwtUtils.java<br/>{JWT generation/validation}"]
            AI --> AIG
            AI --> HAI
            UTILS --> JWTU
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
| **Strategy** | `AiProctoringGateway` interface with HTTP implementation |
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
    UD --> R1[ROLE_{role}]
    UD --> R2[COURSE_CREATE - if ADMIN only]
    UD --> R3[COURSE_EDIT]
    UD --> R4[COURSE_DELETE]
    UD --> R5[MODULE_EDIT]
    UD --> R6[ASSESSMENT_REVIEW]
    UD --> R7[PROCTOR_OVERRIDE, PROCTOR_TERMINATE]
    R7 --> SCTX[Set SecurityContext]
    SCTX --> SCF[SecurityConfig filter chain checks]
    SCF --> CHK1[URL patterns - /api/admin/** → ADMIN only]
    SCF --> CHK2[@PreAuthorize annotations on service methods]
    SCF --> CHK3[AuthorizationPolicyService ownership checks]
```

---

## 20. Database Design

### Database: MySQL 8.0

### Key Tables

| Table | Records Concept | Purpose |
|---|---|---|
| `users` | All system users | Authentication, roles, profiles |
| `courses` | Learning courses | Course metadata and instructor assignment |
| `modules` | Course sections | Ordered content sections within courses |
| `lessons` | Individual lessons | Video/PDF/text content with ordering |
| `quizzes` | Module quizzes | MCQ assessments within modules |
| `questions` | Quiz questions | MCQ options and correct answer |
| `quiz_attempts` | Student quiz results | Scores and attempt tracking |
| `course_enrollments` | Student-course links | Enrollment records with completion status |
| `assessments` | Coding exams | Exam metadata, scheduling, and instructor assignment |
| `assessment_questions` | Coding problems | Problem descriptions and starter code |
| `assessment_test_cases` | Test cases | Input/output pairs for code evaluation |
| `assessment_slots` | Exam time slots | Bookable date/time slots per assessment |
| `assessment_submissions` | Student code submissions | Submitted code and test results per question |
| `assessment_results` | Exam results | Aggregated scores per student per assessment |
| `proctoring_policies` | Exam security settings | 30+ proctoring configuration flags |
| `proctoring_sessions` | Active exam sessions | Session lifecycle and status tracking |
| `proctoring_violations` | Detected violations | Type, severity, timestamp, confidence |
| `proctoring_action_approvals` | Instructor actions | Approve/reject/warn/terminate logs |
| `practice_problems` | Coding practice | Practice problem definitions |
| `refresh_tokens` | Auth tokens | JWT refresh token storage and rotation |
| `audit_events` | Audit log | Before/after snapshots for sensitive operations |
| `code_executions` | Code compilation history | JDoodle execution results, stdout, stderr |

### Key Relationships

- **Users → Courses**: One instructor has many courses (assigned by Admin)
- **Users → Assessments**: One instructor has many assessments (assigned by Admin)
- **Courses → Modules → Lessons/Quizzes**: Cascade delete when course is removed
- **Courses → Assessments**: One course can have many assessments
- **Users → CourseEnrollments**: Many-to-many through enrollment table
- **Assessments → ProctoringPolicy**: One-to-one
- **Assessments → ProctoringSessions**: One assessment has many sessions
- **ProctoringSessions → ProctoringViolations**: One session has many violations

### Indexing

- Unique constraints on `course_enrollments(course_id, student_id)`
- Unique constraints on `users(email)` and `users(authId)`
- Foreign key indexes on all join columns

---

## 21. API Communication Flow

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

## 22. Project Folder Structure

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
│       ├── controller/             # REST API endpoints (10 controllers)
│       ├── service/                # Business logic (22 services)
│       ├── model/                  # JPA entities (23 entities)
│       ├── repository/             # Data access (23 repositories)
│       ├── dto/                    # Request/Response DTOs (35 files)
│       ├── config/                 # Security, WebSocket, CORS config
│       ├── security/               # Permissions, auth policies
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

## 23. Security Features

### Authentication

| Feature | Implementation |
|---|---|
| **JWT-based auth** | HMAC-SHA512 signed tokens with configurable expiration |
| **Two-token system** | Short-lived access_token (15 min) + long-lived refresh_token (14 days) |
| **Cookie-based** | HttpOnly, SameSite cookies for token storage |
| **Google OAuth** | Server-side token verification with Google API client |
| **Role-specific login** | `/login/admin`, `/login/instructor` endpoints enforce role match |
| **Password hashing** | BCrypt with configurable strength |

### Authorization

| Feature | Implementation |
|---|---|
| **URL-based rules** | Spring Security `requestMatchers` with role checks |
| **Method-level** | `@PreAuthorize` with granular permissions (COURSE_CREATE, etc.) |
| **Ownership checks** | `AuthorizationPolicyService` validates entity ownership |
| **Permission matrix** | `PermissionService` maps roles to granted authorities |

### Data Security

| Feature | Implementation |
|---|---|
| **Encrypted storage** | Face embeddings encrypted with AES/GCM via JPA AttributeConverter |
| **HMAC signing** | AI-to-backend callbacks validated with HMAC-SHA256 + nonce replay protection |
| **Rate limiting** | Sliding window rate limiter for API endpoints |
| **CORS** | Configurable allowed origins with pattern matching |
| **Input validation** | Request DTOs validated with `@Valid` annotations |
| **SQL injection prevention** | JPA parameterized queries |

### Exam Security

| Feature | Implementation |
|---|---|
| **Fullscreen enforcement** | Browser Fullscreen API, exit triggers violation |
| **Tab switch detection** | `visibilitychange` event, limits configurable in policy |
| **Keyboard blocking** | Ctrl+S, Ctrl+P, Ctrl+U, F12, right-click blocked |
| **Copy-paste prevention** | Clipboard events intercepted |
| **DevTools detection** | Multiple methods to detect DevTools opening |
| **Single device login** | Concurrent session invalidation |

---

## 24. AI Models and Algorithms Used

### 24.1 YOLOv8n — Object Detection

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

### 24.2 MediaPipe FaceMesh — Head Pose Tracking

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

### 24.3 DeepFace (Facenet) — Face Verification

- **Model**: Google FaceNet with Inception ResNet v1 (88MB weights)
- **Purpose**: Verify student identity throughout the exam
- **Input**: Cropped face region (aligned)
- **Output**: 128-dimensional embedding vector
- **Algorithm**: Cosine similarity between registered embedding and live frame embedding
- **Violations detected**:
  - `FACE_MISMATCH` — Similarity below threshold (HIGH)
  - `NO_FACE_DETECTED` — Face not visible (MEDIUM)
- **Configurable**: Match threshold (default 0.55), verification interval

### 24.4 Noise Detector — Audio Analysis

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

### 24.5 Behavior Pattern Analysis

- **Algorithm**: Custom state-machine in `ProctoringAnalyzer.analyze_frame()`
- **Tracks**:
  - `no_person_streak` — Student absent from frame
  - `looking_away_events` — Repeated gaze deviation
  - `yolo_person_miss_streak` — YOLO doesn't detect a person
- **Derived violations**: `SUSPICIOUS_ABSENCE`, `PROLONGED_GAZE_DEVIATION`

---

## 25. Docker Deployment Architecture

### Service Topology

```mermaid
flowchart TB
    subgraph DC["Docker Compose"]
        direction TB
        DB[("mysql<br/>:3307")]
        BE["backend<br/>:8081"]
        AI["ai-proctoring<br/>:5000 (internal)"]
        FE["frontend<br/>:3000 (nginx)"]

        DB <--> BE
        BE <--> AI
        BE --> FE

        subgraph OPT["Optional Profiles"]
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
| `mysql` | Official image | `mysql:8.0` | mysqladmin ping | 3307:3306 |
| `backend` | Custom | `eclipse-temurin:21-jdk-alpine` | netcat TCP check | 8081:8081 |
| `frontend` | Custom | `nginx:stable-alpine` | wget to localhost | 3000:80 |
| `ai-proctoring-engine` | Custom | `nvidia/cuda:12.1.1-cudnn8-devel-ubuntu22.04` | curl health endpoint | (internal only) |
| `nginx-proxy` (profile) | Official | `nginx:1.27-alpine` | — | 80, 443 |
| `certbot` (profile) | Official | `certbot/certbot` | — | — |

### Network and Volumes

- All services share `lap-network` bridge network
- `mysql_data` volume for database persistence
- `uploads_data` volume for file storage
- `ultralytics_config` volume for YOLO cache
- Environment variables managed through `.env` file

---

## 26. Challenges Faced

### 26.1 AI Model GPU Compatibility
**Challenge**: The AI Proctoring Engine uses TensorFlow (for FaceNet), PyTorch (for YOLOv8), and OpenCV simultaneously. On systems without NVIDIA GPU, TensorFlow would error or PyTorch would fail to initialize CUDA. The Docker image was based on `nvidia/cuda` image, which is 3GB+ and requires GPU drivers.

**Impact**: Container wouldn't start on laptops without NVIDIA GPU. The `docker-compose.yml` GPU `deploy` block blocked startup on non-GPU machines.

**Solution**: 
- Set `YOLO_DEVICE` to `cpu` as the default
- Made the GPU `deploy` block optional (commented out with instructions)
- Added `CUDA_MODULE_LOADING=LAZY` to prevent TensorFlow from crashing if CUDA is absent
- Configured the engine to gracefully fall back to CPU for all models

### 26.2 FaceNet Weight Download Failures
**Challenge**: DeepFace downloads `facenet_weights.h5` (~88MB) on first run. The download often fails (especially from within Docker build) or results in a truncated/corrupt file. A corrupted weight file causes silent model loading failure later.

**Solution**:
- Pre-downloaded the weights into the image at `/app/models/.deepface/weights/facenet_weights.h5`
- Added `DEEPFACE_MIN_WEIGHT_BYTES` check to validate file size (minimum 10MB)
- Set `DEEPFACE_HOME` to `/app/models` in the container so it uses the pre-downloaded weights

### 26.3 Real-Time Frame Processing Performance
**Challenge**: Analyzing every webcam frame with YOLOv8 + MediaPipe + DeepFace is computationally expensive. On CPU, this would cause significant lag between frame capture and violation detection.

**Solution**:
- Frame skip counter (process every Nth frame, default every 2nd)
- Async processing: frames accepted immediately (HTTP 202), analyzed in background thread pool
- Frame resize before processing (max 640px width)
- Configurable analysis interval for face verification (every 20 frames) and head pose (every 2 frames)
- GPU batch processing with FP16 inference when available
- In-flight frame deduplication to prevent queue buildup

### 26.4 JPA Serialization with Hibernate Proxies
**Challenge**: When fetching `CourseEnrollment`, the lazy-loaded `course` and `student` fields are Hibernate proxies. Jackson failed to serialize these proxies with `InvalidDefinitionException: No serializer found for class ByteBuddyInterceptor`.

**Solution**:
- Added `@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})` to `Course` and `User` entities
- This tells Jackson to ignore the Hibernate-specific proxy fields

### 26.5 Role Transition (FACULTY → INSTRUCTOR)
**Challenge**: The application originally had a `FACULTY` role, which was removed during development. Existing database rows had `FACULTY` values, and the schema migration had to handle this transition.

**Solution**:
- Created `SchemaMigrationConfig` to convert `FACULTY` → `INSTRUCTOR` in the database on startup
- Updated all constants, method names, and frontend routes that referenced FACULTY

### 26.6 Concurrent Session Management
**Challenge**: Students could log in from multiple devices, creating security and fairness concerns. Proctoring sessions needed to be unique per student per assessment.

**Solution**:
- Concurrent login detection: when a user logs in, any existing refresh tokens for that user are revoked
- The login response includes `concurrentLoginDetected: true` and `revokedSessions: count`
- Proctoring sessions enforce one active session per student per assessment
- Session token hashing and validation for secure session identification

### 26.7 Large File Upload Handling
**Challenge**: Bulk CSV uploads for course content, assessment questions, and practice problems could be large (50MB maximum). The system needed to handle file parsing efficiently.

**Solution**:
- Configured `spring.servlet.multipart.max-file-size=50MB` and `max-request-size=50MB`
- Dedicated upload services (`BulkUploadService`, `AssessmentQuestionUploadService`, `QuizUploadService`) with CSV parsing using `commons-csv`
- Validation of each row before processing to provide detailed error messages

### 26.8 WebSocket Authentication
**Challenge**: STOMP WebSocket connections need authentication, but WebSocket handshake doesn't support custom headers. The JWT token needed to be extracted from cookies during the handshake.

**Solution**:
- Created `WebSocketHandshakeInterceptor` to extract `access_token` and `jwt` cookies from the HTTP upgrade request
- Created `WebSocketAuthInterceptor` (ChannelInterceptor) to validate JWT on CONNECT messages and check session ownership for subscribed topics
- Added role-based topic access control

### 26.9 Cross-Origin and HTTPS Requirements
**Challenge**: Browser camera and microphone APIs require a secure context (HTTPS or localhost). When accessing from LAN IP addresses, the browser blocked media access. CORS configuration also needed careful handling.

**Solution**:
- Provided Nginx and Caddy HTTPS proxy configurations with Let's Encrypt
- Added `infra/proxy/` directory with HTTP/HTTPS template configurations
- CORS configuration supports pattern-based origin matching in Spring Security
- Added Windows firewall script for LAN access
- Configurable `SameSite=None; Secure` cookie settings for cross-origin auth

---

## 27. Solutions Implemented

| Challenge | Solution | File(s) |
|---|---|---|
| GPU not available | CPU fallback, commented GPU block | `docker-compose.yml`, `config.py` |
| Frame processing speed | Async thread pool, frame skip, resize | `analysis.py`, `analyzer.py` |
| FaceNet weights missing | Pre-downloaded in Docker image | `Dockerfile` (AI engine) |
| Hibernate proxy serialization | `@JsonIgnoreProperties` annotation | `Course.java`, `User.java` |
| FACULTY→INSTRUCTOR migration | `SchemaMigrationConfig` startup runner | `SchemaMigrationConfig.java` |
| Concurrent login | Token revocation on new login | `RefreshTokenService.java` |
| Large uploads | 50MB multipart config | `application.properties` |
| WebSocket auth | Cookie extraction + JWT validation | `WebSocketHandshakeInterceptor.java` |
| HTTPS requirement | Nginx/Caddy + Let's Encrypt | `infra/proxy/` |
| LAN access | Firewall script, CORS patterns | README.md |

---

## 28. Project Novelty

1. **Multi-modal AI Proctoring**: Combines YOLOv8 (object detection), DeepFace (face verification), MediaPipe (head pose), and audio analysis (speech detection) in a single pipeline — most proctoring systems use only one or two modalities.

2. **Real-time WebSocket Monitoring**: Violations are streamed to the instructor dashboard in real-time via STOMP WebSocket, enabling immediate intervention (warn, terminate, approve) — unlike batch-processing systems that only provide post-exam reports.

3. **All-in-One Platform**: Courses, assessments, practice, and proctoring in one system with shared authentication and role management — eliminates the need for multiple separate tools.

4. **Hidden Test Cases**: Assessment evaluation uses both visible and hidden test cases, ensuring fair grading even if students see the visible test outputs during the exam.

5. **Configurable Proctoring Policy Per Assessment**: Each assessment has 30+ independently configurable proctoring flags (face detection, tab switch, audio monitoring, etc.), allowing instructors to tailor security to each exam's requirements.

6. **Code Review with Reattempt Workflow**: Students can request code reviews, instructors provide feedback, and reattempts can be granted — supporting an iterative learning process within the assessment system.

7. **Docker-first Deployment**: All four services (frontend, backend, database, AI engine) run in containers with health checks, dependency ordering, and zero-configuration networking.

---

## 29. Advantages

| Advantage | Description |
|---|---|
| **Comprehensive** | Single platform for learning, assessment, and proctoring |
| **AI-Powered** | Real-time detection of 12+ violation types using multiple ML models |
| **Scalable** | Docker-based microservices architecture with independent scaling |
| **Configurable** | Per-assessment proctoring policies with 30+ settings |
| **Automated** | Auto-graded coding assessments with hidden test cases |
| **Real-Time** | WebSocket-based live monitoring and instant violation alerts |
| **Secure** | JWT auth, encrypted storage, HMAC verification, role-based access |
| **User-Friendly** | Modern React UI with Tailwind CSS, intuitive navigation |
| **Portable** | Works on any OS with Docker Desktop; GPU support optional |
| **Audit Trail** | Complete logging of all sensitive operations with before/after snapshots |

---

## 30. Limitations

| Limitation | Description | Potential Fix |
|---|---|---|
| **CPU-bound AI** | Without GPU, frame processing is slow (2-3 FPS) | Cloud inference or GPU-equipped server |
| **No screen recording analysis** | Only webcam is analyzed, not screen content | Add OCR/screen analysis module |
| **Single AI engine instance** | Not horizontally scalable for large exams | Add load balancer + multiple AI workers |
| **No plagiarism detection** | Code submissions not compared against peers | Integrate MOSS or similar tool |
| **No MCQ assessment type** | Only coding assessments supported | Extend assessment module for MCQs |
| **No video streaming** | Monitoring shows text data only, not live video | Add WebRTC-based video streaming |
| **Basic notification system** | Only toast notifications, no email/SMS | Add email notification service |
| **No offline support** | Requires continuous internet connection | PWA offline capabilities |
| **Language-limited code execution** | JDoodle supports limited languages | Add more compiler APIs |
| **No learning analytics** | Student progress tracking is basic | Add analytics dashboard with charts |

---

## 31. Future Enhancements

1. **Video Streaming for Monitoring**: Add WebRTC-based live video feed from student webcam to instructor dashboard using LiveKit/SFU infrastructure (already present in `infra/media/`)

2. **Plagiarism Detection**: Integrate MOSS (Measure of Software Similarity) or JPlag to compare code submissions

3. **MCQ/Fill-in-the-blank Assessments**: Extend the assessment engine beyond coding to support multiple question types

4. **AI-Based Auto-Scheduling**: Automatically assign assessment slots based on student preferences and availability

5. **Proctoring Dashboard Analytics**: Charts showing violation trends, session durations, and risk score distributions

6. **Email/SMS Notifications**: Notify students about upcoming exams, results, and instructor actions

7. **PWA Support**: Offline access to course materials, push notifications

8. **Multi-language Code Execution**: Add support for more programming languages (Go, Rust, Kotlin)

9. **Voice Biometrics**: Use voice recognition as an additional identity verification factor

10. **Gaze Tracking**: Detect if student is looking at another monitor or reading from a book using finer-grained eye tracking

11. **Learning Path Recommendations**: AI-based course recommendations based on student performance

12. **White-Label Branding**: Allow institutions to customize the platform with their logos and colors

---

## 32. Project Outcome

The Learning and Assessment Portal successfully delivers:

- ✅ **Working online course delivery** with video, PDF, and text lessons organized into structured modules
- ✅ **Automated coding assessments** with JDoodle compilation, test case evaluation, and instant scoring
- ✅ **AI-powered proctoring** detecting phones, multiple persons, face mismatch, looking away, eye closure, and suspicious audio
- ✅ **Real-time monitoring dashboard** with WebSocket-based violation alerts and instructor intervention capabilities
- ✅ **Role-based access** with Admin creating/assigning, Instructors managing owned content, and Students learning/exams
- ✅ **Secure exam environment** with fullscreen enforcement, keyboard blocking, tab-switch detection, and copy-paste prevention
- ✅ **Docker deployment** with four containers (frontend, backend, database, AI engine) that start in a single command
- ✅ **Scalable architecture** with independent services communicating via REST and WebSocket

The platform serves as a production-ready solution for educational institutions transitioning to online assessment with academic integrity guarantees.

---

## 33. 2–3 Minute Interview Explanation

### Version 1 — Technical Focus (For Developer Role)

> "I built the Learning and Assessment Portal as part of my full-stack development portfolio. It's a web-based platform where educational institutions can deliver online courses and conduct coding exams with AI proctoring.
>
> The system has three user roles: Admin creates courses and assessments and assigns them to instructors. Instructors manage their assigned content and can monitor exams in real-time. Students learn through structured modules and take coding assessments in a secure, proctored environment.
>
> The frontend is React 19 with Tailwind CSS, and the backend is Spring Boot 3.5 with MySQL. What makes this project unique is the AI proctoring engine — it uses YOLOv8 to detect phones and multiple people in the camera frame, MediaPipe to track head movement and eye closure, DeepFace to verify the student's identity throughout the exam, and a custom audio analyzer to detect suspicious sounds.
>
> All violations are streamed to the instructor's dashboard in real-time via WebSocket, so they can immediately warn or terminate a student's exam.
>
> The entire project runs in Docker containers — frontend, backend, database, and AI engine start with a single docker-compose command. I also implemented JWT authentication with automatic token refresh, role-based access control at both the URL and method level, encrypted storage for sensitive biometric data, and automated grading of coding assessments using the JDoodle API."

### Version 2 — Problem-Solution Focus (For Product/Manager Role)

> "The Learning and Assessment Portal solves a critical problem in online education — how to conduct exams fairly when you can't physically invigilate students.
>
> The core idea is simple: Admin creates courses and assessments, then assigns them to instructors. Instructors are responsible only for what's assigned to them. Students learn the material and then take coding exams that are automatically graded.
>
> The key innovation is the AI proctoring system. During an exam, the student's webcam is continuously analyzed by multiple AI models — one detects if they pick up a phone or if another person enters the room, another tracks whether they're looking away from the screen, and a third verifies their identity against a registered face. If any violation is detected, the instructor sees it instantly on their monitoring dashboard and can take action.
>
> We also made exam security very tight — the browser goes full-screen, keyboard shortcuts are blocked, tab switching is monitored, and copy-paste is disabled.
>
> The entire platform runs in Docker, making deployment as simple as running one command. It's been designed to be production-ready with proper authentication, authorization, audit logging, and encrypted data storage."

---

## 34. Common Interview Questions and Answers

### Q1: What is the architecture of your project?
**A**: It's a microservices-style architecture with four main services:
1. **Frontend** — React SPA served by Nginx
2. **Backend** — Spring Boot REST API with WebSocket
3. **AI Proctoring Engine** — Python Flask service with ML models
4. **MySQL** — Database

All services communicate over HTTP/REST and WebSocket, running in Docker containers on a shared network.

### Q2: How does the AI proctoring work?
**A**: The AI proctoring uses four detection systems running in parallel:
1. **YOLOv8** detects unauthorized objects (phones, books) and counts people
2. **MediaPipe FaceMesh** tracks head pose — detects if the student looks away or closes their eyes for too long
3. **DeepFace (FaceNet)** verifies the student's identity by comparing their registered face with the live webcam feed
4. **Audio analyzer** detects loud noises, speech, and multiple voices

Each detection runs asynchronously in a thread pool, processing every Nth frame to maintain performance. Violations are reported back to the backend via HTTP and broadcast to the monitoring dashboard via WebSocket.

### Q3: How do you ensure exam security?
**A**: We implement multiple layers:
- **Browser-level**: Fullscreen API enforcement, keyboard shortcut blocking (Ctrl+S, Ctrl+P, F12), tab switch detection via Page Visibility API, copy-paste prevention
- **AI-level**: Face verification ensures the same person throughout the exam, object detection prevents phone/book use, head pose tracking catches looking away
- **Session-level**: Single active session per student, session token hashing, heartbeat monitoring with timeout
- **Instructor-level**: Real-time monitoring dashboard with intervention capabilities (warn, terminate)

### Q4: How did you handle role-based access control?
**A**: We implemented it at three levels:
1. **URL level**: Spring Security `requestMatchers` define which roles can access which API endpoints
2. **Method level**: `@PreAuthorize` annotations on service methods with granular permissions like `COURSE_CREATE`, `COURSE_EDIT`
3. **Ownership level**: `AuthorizationPolicyService` validates that a user can only modify resources they own (e.g., instructor can only edit courses assigned to them)

The permissions are resolved from the user's role in `PermissionService` and injected into the JWT during authentication.

### Q5: How did you handle real-time communication?
**A**: We use WebSocket with STOMP protocol. The backend has a WebSocket broker configured for two types of channels:
- **`/topic/proctoring/{assessmentId}`** — Broadcast channel for all instructors monitoring a specific assessment
- **`/queue/proctoring/{sessionId}`** — Private channel for individual session events

The frontend connects via SockJS with STOMP over WebSocket. The JWT token is extracted from cookies during the WebSocket handshake, and the `WebSocketAuthInterceptor` validates the token and checks authorizations on every CONNECT and SUBSCRIBE message.

### Q6: What is the assessment workflow?
**A**: Admin creates an assessment and assigns it to an instructor. The instructor adds coding questions with test cases, creates exam slots, and configures proctoring policies. Students book a slot, go through a proctoring setup (camera check, face registration), and then take the exam full-screen. They write code in the Monaco editor, compile and run against test cases via JDoodle API, and submit. The backend evaluates all test cases (including hidden ones) and generates a score. Instructors can review submissions and provide feedback.

### Q7: How do you handle concurrent logins and session management?
**A**: When a user logs in, we check for existing active refresh tokens. If found, they are revoked, and the user receives a `concurrentLoginDetected: true` notification with the count of revoked sessions. The refresh token is stored as a SHA-256 hash (with legacy MD5 support for migration). The access token is short-lived (15 min) and stored in an HttpOnly cookie, while the refresh token lasts 14 days and is used for silent token refresh via an Axios interceptor.

### Q8: How did you structure the frontend?
**A**: The frontend follows a feature-based folder structure:
- `pages/` — Route-level page components
- `components/` — Reusable UI components like modals, cards, and editor
- `features/` — Feature modules with layouts and services
- `hooks/` — Custom React hooks for auth, proctoring, and WebSocket
- `lib/` — Axios configuration and utilities

We use TanStack React Query for server state management, which handles caching, background refetching, and optimistic updates. The routing is done with React Router 7 with nested layouts for each role.

### Q9: What databases are you using and why?
**A**: We use MySQL 8.0 as the primary database. It was chosen because:
- The project requires ACID compliance for financial-grade data (exam results, user data)
- JPA/Hibernate integration is mature with MySQL
- Relational model fits the structured data (courses → modules → lessons → quizzes)
- MySQL is widely available and Docker-friendly

We avoided NoSQL because the data is highly relational with many foreign key relationships.

### Q10: How would you scale this application?
**A**: Several strategies:
1. **Backend**: Stateless Spring Boot instances behind a load balancer (JWT handles distributed auth)
2. **Database**: MySQL read replicas for queries, write master for transactions
3. **AI Engine**: Multiple instances behind a queue (each handles a subset of sessions)
4. **Frontend**: CDN caching for static assets, lazy loading for route-based code splitting
5. **WebSocket**: Use a message broker like RabbitMQ or Redis for distributed WebSocket communication
6. **Monitoring**: The Docker Compose includes optional PostgreSQL and Redis for production scaling

---

## 35. Conclusion

The Learning and Assessment Portal is a comprehensive, production-ready online education platform that successfully addresses the challenges of remote learning and examination integrity. By combining structured course delivery with AI-powered proctoring, real-time monitoring, and automated coding assessments, it provides a unified solution that traditional fragmented tools cannot match.

The system's three-tier role architecture (Admin → Instructor → Student) with granular permissions and ownership checks ensures clear separation of responsibilities. The multi-modal AI proctoring pipeline (YOLOv8, MediaPipe, DeepFace, audio analysis) detects 12+ types of violations in real-time, while the Docker-based deployment makes setup trivial.

Key achievements include:
- Seamless integration of four independent services (frontend, backend, database, AI engine)
- Real-time violation detection and streaming via WebSocket
- Automated coding assessment with hidden test cases and code review workflow
- Comprehensive exam security (fullscreen, keyboard blocking, tab-switch detection)
- JWT-based authentication with automatic token refresh and concurrent session management
- Role-based access at URL, method, and ownership levels
- Encrypted storage for sensitive biometric data

The platform is well-positioned for future enhancements like video streaming, plagiarism detection, and learning analytics. It stands as a testament to modern full-stack development practices — combining React's rich UI capabilities, Spring Boot's robust backend architecture, Python's ML ecosystem, and Docker's deployment simplicity into a cohesive, functional product.

---

*Document generated in July 2026*
