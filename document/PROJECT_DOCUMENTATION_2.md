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

```
┌─────────────────────────────────────────────────────────────────────┐
│                    LEARNING AND ASSESSMENT PORTAL                    │
├─────────────────┬─────────────────┬────────────────┬────────────────┤
│   Course        │   Assessment    │   Proctoring   │   Admin        │
│   Management    │   Engine        │   Engine       │   Panel        │
├─────────────────┼─────────────────┼────────────────┼────────────────┤
│ • Create/Edit   │ • Create        │ • Face Verify  │ • User Mgmt    │
│ • Modules       │ • Questions     │ • Object Det   │ • Course       │
│ • Lessons       │ • Slots         │ • Head Pose    │   Assignment   │
│ • Quizzes       │ • Booking       │ • Audio        │ • Assessment   │
│ • Bulk Upload   │ • Grading       │ • Violations   │   Assignment   │
│ • Enrollments   │ • Results       │ • Monitoring   │ • Enrollments  │
└─────────────────┴─────────────────┴────────────────┴────────────────┘
┌─────────────────────────────────────────────────────────────────────┐
│                         AI Proctoring Engine                         │
│          (YOLOv8 + MediaPipe + DeepFace + Audio Analysis)            │
└─────────────────────────────────────────────────────────────────────┘
┌─────────────────────────────────────────────────────────────────────┐
│                         Authentication & Security                    │
│               (JWT + Google OAuth + Role-Based Access)               │
└─────────────────────────────────────────────────────────────────────┘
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
| JWT (jjwt 0.12) | Token-based authentication |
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

```
┌─────────────────────────────────────────────────────────────────────────┐
│                         CLIENT (Browser)                                │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │             React SPA (Port 3000 → Nginx :80)                    │  │
│  │  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────────────┐    │  │
│  │  │ Student  │ │Instructor│ │  Admin   │ │  Auth Pages     │    │  │
│  │  │  Pages   │ │  Pages   │ │  Pages   │ │  (Login/Register│    │  │
│  │  └──────────┘ └──────────┘ └──────────┘ │   Google OAuth)  │    │  │
│  │                                        └──────────────────┘    │  │
│  └───────────────────────────────────────────────────────────────────┘  │
└──────────────────────────┬──────────────────────────────────────────────┘
                           │
              ┌────────────┴────────────┐
              │  Nginx Reverse Proxy    │
              │  /assessment/api/* →    │
              │  http://backend:8081/api/│
              │  /assessment/ws/* →     │
              │  http://backend:8081/ws/ │
              │  /* → SPA index.html    │
              └────────────┬────────────┘
                           │
              ┌────────────┴──────────────────────────────────────┐
              │              DOCKER NETWORK (lap-network)          │
              │                                                    │
    ┌─────────┴──────────┐    ┌─────────────────┐    ┌───────────┴───┐
    │   BACKEND (Java)   │    │ AI Proctoring   │    │   MySQL 8     │
    │   Spring Boot      │◄──►│ Engine (Python)  │    │   Database    │
    │   Port 8081        │    │ Port 5000        │    │   Port 3307   │
    │                    │    │                  │    │               │
    │ ┌──────────────┐   │    │ ┌──────────────┐ │    │               │
    │ │ REST Controllers│  │    │ │ YOLOv8       │ │    │               │
    │ │ Services      │   │    │ │ MediaPipe    │ │    │               │
    │ │ JPA Repos    │   │    │ │ DeepFace     │ │    │               │
    │ │ WebSocket    │   │    │ │ Noise Detector│ │    │               │
    │ │ JWT Auth     │   │    │ └──────────────┘ │    │               │
    │ └──────────────┘   │    └─────────────────┘    └───────────────┘
    └────────────────────┘
```

### Communication Flow

```
React SPA ───HTTP/HTTPS──→ Nginx ───proxy_pass──→ Spring Boot Backend
React SPA ───STOMP/WS────→ Nginx ───proxy_pass──→ Spring Boot Backend (WebSocket)
Spring Boot ───HTTP──────→ AI Engine (/api/ai/*)
AI Engine  ───HTTP POST──→ Spring Boot (/api/proctoring/violations/ingest)
React SPA (Proctoring) ──WebSocket──→ AI Engine (SocketIO)
```

---

## 11. Database (ER) Diagram

```
┌─────────────────────────────────────────────────────────────────────┐
│                         DATABASE SCHEMA                              │
│                    learning_and_assessment_portal                    │
├─────────────────────────────────────────────────────────────────────┤

  ┌──────────────────────────┐       ┌──────────────────────────────┐
  │         USERS            │       │         COURSES              │
  ├──────────────────────────┤       ├──────────────────────────────┤
  │ userId (PK, INT)         │       │ courseId (PK, INT)           │
  │ email (UNIQUE)           │◄──────│ instructor_id (FK → Users)  │
  │ authId (UNIQUE)          │       │ title, description           │
  │ passwordHash             │       │ category, thumbnail          │
  │ fullName                 │       │ createdAt                    │
  │ role (ADMIN/INSTRUCTOR/  │       └──────────────┬───────────────┘
  │        STUDENT)          │                      │
  │ accountStatus            │                      │
  │ createdAt                │                      │
  └──────────────────────────┘                      │
        │       │       │                            │
        │       │       │         ┌──────────────────┘
        │       │       │         │
        │       │       │  ┌──────┴──────────────────┐
        │       │       │  │   COURSE_ENROLLMENTS    │
        │       │       │  ├─────────────────────────┤
        │       │       │  │ enrollmentId (PK, BIGINT)│
        │       │       │  │ course_id (FK → Courses) │
        │       │       │  │ student_id (FK → Users)  │
        │       │       │  │ enrolledAt               │
        │       │       │  │ completed                │
        │       │       │  │ completedAt              │
        │       │       │  └─────────────────────────┘
        │       │       │
        │       │       │         ┌──────────────────────────────┐
        │       │       │         │          MODULES              │
        │       │       │         ├──────────────────────────────┤
        │       │       └─────────│ course_id (FK → Courses)     │
        │       │                 │ moduleId (PK, INT)           │
        │       │                 │ title, description            │
        │       │                 │ moduleOrder                   │
        │       │                 └──────────────┬───────────────┘
        │       │                                │
        │       │         ┌──────────────────────┴──────────────┐
        │       │         │         LESSONS                     │
        │       │         ├─────────────────────────────────────┤
        │       │         │ lessonId (PK, BIGINT)               │
        │       │         │ module_id (FK → Modules)            │
        │       │         │ title, description                   │
        │       │         │ contentType (VIDEO/PDF/TEXT)        │
        │       │         │ videoPath/pdfPath/textContent       │
        │       │         │ lessonOrder, duration               │
        │       │         └─────────────────────────────────────┘
        │       │
        │       │         ┌──────────────────────────────┐
        │       │         │          QUIZZES              │
        │       │         ├──────────────────────────────┤
        │       │         │ quizId (PK, BIGINT)           │
        │       │         │ module_id (FK → Modules)      │
        │       │         │ title, passingPercentage      │
        │       │         └──────────────┬───────────────┘
        │       │                        │
        │       │         ┌──────────────┴───────────────┐
        │       │         │          QUESTIONS            │
        │       │         ├──────────────────────────────┤
        │       │         │ questionId (PK, BIGINT)       │
        │       │         │ quiz_id (FK → Quizzes)        │
        │       │         │ questionText, options A-D    │
        │       │         │ correctOption                 │
        │       │         └──────────────────────────────┘
        │       │
        │       │         ┌──────────────────────────────┐
        │       │         │      ASSESSMENTS              │
        │       │         ├──────────────────────────────┤
        │       └─────────│ instructor_id (FK → Users)   │
        │                 │ course_id (FK → Courses)      │
        │                 │ assessmentId (PK, BIGINT)     │
        │                 │ title, description, duration  │
        │                 │ scheduledAt, status           │
        │                 │ assessmentType, venue         │
        │                 │ totalSlots, slotStart/EndDate │
        │                 │ bookedSlots, slotStartHour   │
        │                 └───────────┬──────────────────┘
        │                             │
        │         ┌───────────────────┴───────────────────┐
        │         │         ASSESSMENT_QUESTIONS          │
        │         ├───────────────────────────────────────┤
        │         │ questionId (PK, BIGINT)               │
        │         │ assessment_id (FK → Assessments)      │
        │         │ title, description, difficulty        │
        │         │ starterCode, language                 │
        │         └───────────┬───────────────────────────┘
        │                     │
        │         ┌───────────┴───────────────────────────┐
        │         │     ASSESSMENT_TEST_CASES              │
        │         ├───────────────────────────────────────┤
        │         │ testCaseId (PK, BIGINT)               │
        │         │ question_id (FK → AssessmentQuestions)│
        │         │ input, expectedOutput, isHidden       │
        │         │ testCaseOrder                         │
        │         └───────────────────────────────────────┘
        │
        │         ┌──────────────────────────────┐
        │         │   PROCTORING_POLICY           │
        │         ├──────────────────────────────┤
        │         │ policyId (PK, BIGINT)         │
        │         │ assessment_id (FK, UNIQUE)    │
        │         │ 30+ boolean flags per feature │
        │         │ policyVersion                 │
        │         └───────────┬──────────────────┘
        │                     │
        │         ┌───────────┴──────────────────┐
        │         │   PROCTORING_SESSIONS         │
        │         ├──────────────────────────────┤
        │         │ sessionId (PK, UUID)          │
        │         │ assessment_id (FK)            │
        │         │ student_id (FK → Users)       │
        │         │ status, approvalStatus        │
        │         │ riskScore, faceMatched        │
        │         │ webcamReady, screenReady      │
        │         │ referenceEmbedding (encrypted)│
        │         │ sessionToken, deviceHash      │
        │         └───────────┬──────────────────┘
        │                     │
        │         ┌───────────┴──────────────────┐
        │         │  PROCTORING_VIOLATIONS        │
        │         ├──────────────────────────────┤
        │         │ violationId (PK, BIGINT)      │
        │         │ session_id (FK)              │
        │         │ violationType, severity       │
        │         │ confidence, details           │
        │         │ detectedAt                    │
        │         └──────────────────────────────┘
```

---

## 12. Application Workflow

### User Login and Authentication

```
User opens app ──→ /login ──→ Select role ──→ Enter credentials
       │                                              │
       │                                              ▼
       │                                      JWT issued (access_token
       │                                       + refresh_token cookies)
       │                                              │
       │                                              ▼
       └────────────────────────── Role-based redirect
               │               │               │
               ▼               ▼               ▼
          /student/*      /instructor/*      /admin/*
```

### Course Creation and Learning Flow

```
Admin creates course ──→ Admin assigns course to Instructor
                              │
                              ▼
Instructor adds modules, lessons, quizzes
                              │
                              ▼
Student enrolls in course ──→ Learns via video/PDF/text
                              │
                              ▼
Student takes module quiz ──→ Auto-graded, results shown
```

### Assessment Flow

```
Admin creates assessment ──→ Admin assigns to Instructor
                                  │
                                  ▼
         Instructor manages questions, slots, proctoring policy
                                  │
                                  ▼
         Student books a slot ──→ Attends proctored exam
                                  │
                                  ▼
         Code compiled via JDoodle ──→ Test cases evaluated
                                  │
                                  ▼
         Result generated ──→ Code review (if eligible)
                                  │
                                  ▼
         Instructor reviews results and provides feedback
```

---

## 13. Role-Based Workflow

### Admin Workflow

```
Login as ADMIN ──→ Admin Dashboard
     │
     ├── User Management ──→ View/Edit/Create/Delete users
     │                           │
     │                           └── Activate/Deactivate accounts
     │
     ├── Course Assignment ──→ View all courses
     │                           │
     │                           └── Assign each course to an Instructor
     │
     ├── Assessment Assignment ──→ View all assessments
     │                              │
     │                              └── Assign each assessment to an Instructor
     │
     ├── Enrollment Management ──→ View courses
     │                              │
     │                              └── Enroll/Unenroll students
     │
     └── System Settings
```

### Instructor Workflow

```
Login as INSTRUCTOR ──→ Instructor Dashboard
     │
     ├── My Courses ──→ View assigned courses
     │                     │
     │                     ├── Manage modules (add/edit/reorder)
     │                     ├── Manage lessons (add/edit video/PDF/text)
     │                     ├── Manage quizzes (add questions, CSV upload)
     │                     └── Edit course details
     │
     ├── My Assessments ──→ View assigned assessments
     │                        │
     │                        ├── Manage questions (add/edit/CSV upload)
     │                        ├── Manage exam slots/create bookings
     │                        ├── Configure proctoring policy (30+ settings)
     │                        ├── View student allocations
     │                        ├── View results and submissions
     │                        └── Code review (provide feedback)
     │
     ├── Live Monitoring ──→ View active proctoring sessions
     │                         │
     │                         ├── See violations in real-time via WebSocket
     │                         ├── Approve/Reject session requests
     │                         ├── Send warnings to students
     │                         ├── Terminate sessions
     │                         └── Override proctoring decisions
     │
     └── Practice Problems ──→ Manage coding practice questions
```

### Student Workflow

```
Login as STUDENT ──→ Student Dashboard
     │
     ├── My Courses ──→ Enrolled courses list
     │                    │
     │                    └── Open course player
     │                          ├── Watch videos (YouTube embedded)
     │                          ├── Read PDF/text lessons
     │                          ├── Take module quizzes
     │                          └── Track progress
     │
     ├── My Assessments ──→ Available assessments
     │                        │
     │                        ├── Book a slot (date/time)
     │                        ├── View guidelines
     │                        ├── Proctoring setup (camera/mic check)
     │                        └── Take exam (full-screen, proctored)
     │                              ├── Code in Monaco editor
     │                              ├── Compile and run code
     │                              ├── Submit answers
     │                              └── View results
     │
     ├── Practice ──→ Coding practice problems
     │
     └── Results ──→ Assessment results and feedback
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

```
┌─────────────────────────────────────────────────────────────────────────┐
│                     AI PROCTORING WORKFLOW                               │
├─────────────────────────────────────────────────────────────────────────┤

   Student clicks "Start Exam"
          │
          ▼
   ProctoringSetup Page ──→ Camera & Microphone access granted
          │
          ▼
   StartProctoringSession ──→ Backend creates session (PENDING_APPROVAL)
          │
          ▼
   Instructor approves session (or auto if policy allows)
          │
          ▼
   AI Engine starts analysis loop:
   ┌─────────────────────────────────────────────────────────────────┐
   │  Every N frames:                                                │
   │  1. Capture webcam frame (base64)                                │
   │  2. POST /api/ai/analyze_frame ──→ AI Engine                    │
   │       ├── YOLOv8: Detect phones, books, persons                 │
   │       ├── MediaPipe: Head pose tracking (looking away, eyes)    │
   │       └── DeepFace: Face verification against registered face   │
   │  3. Any violation? ──→ POST /api/proctoring/violations/ingest   │
   │                          ──→ Backend stores violation           │
   │                          ──→ WebSocket notification to monitor  │
   │                                                                 │
   │  Every N seconds:                                               │
   │  1. Capture audio chunk (base64)                                 │
   │  2. POST /api/ai/analyze_audio ──→ AI Engine                    │
   │       └── Noise detection, speech detection, multi-speaker      │
   │  3. Any violation? ──→ Same violation pipeline as above         │
   │                                                                 │
   │  Continuous:                                                    │
   │  - STOMP heartbeat every 10 seconds to backend                  │
   │  - Tab switch detection (browser API)                            │
   │  - Fullscreen enforcement                                        │
   │  - Keyboard shortcut blocking (Ctrl+S, Ctrl+P, etc.)            │
   │  - Copy-paste prevention                                         │
   └─────────────────────────────────────────────────────────────────┘
          │
          ▼
   Student submits exam OR Instructor terminates session
          │
          ▼
   Session marked COMPLETED/TERMINATED
   Violations summary saved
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

```
┌─────────────────────────────────────────────────────────────────────────┐
│                     CODING ASSESSMENT WORKFLOW                           │
├─────────────────────────────────────────────────────────────────────────┤

   Admin creates Assessment ──→ Admin assigns to Instructor
                                        │
                                        ▼
                     Instructor adds questions (manual or CSV)
                     Instructor adds test cases (public + hidden)
                     Instructor creates exam slots
                     Instructor configures proctoring policy
                                        │
                                        ▼
                     Student books a slot (date + time)
                                        │
                                        ▼
   ┌──────────────── Student attends exam ────────────────────┐
   │  1. Guidelines page ──→ Read instructions                │
   │  2. Proctoring setup ──→ Camera/mic check, face register │
   │  3. Full-screen exam starts ──→ Proctoring begins        │
   │     ├── Read question description                        │
   │     ├── Write code in Monaco Editor                      │
   │     ├── Compile & Run (via JDoodle API)                  │
   │     ├── View output and test case results                │
   │     └── Submit answer                                    │
   │  4. Finish exam ──→ Exam submitted                       │
   └──────────────────────────────────────────────────────────┘
                                        │
                                        ▼
   Backend evaluates:
   ├── Each test case runs against submitted code
   ├── Score = (passed test cases / total test cases) × 100
   ├── Hidden test cases not shown to student during exam
   └── Result stored with attempt number
                                        │
                                        ▼
   Student views result ──→ Instructor reviews code (optional)
                                        │
                                        ▼
   Instructor provides feedback ──→ Reattempt granted (optional)
```

### Code Execution Flow

```
Student clicks "Run" or "Submit"
        │
        ▼
Frontend sends code + language + test cases
        │
        ▼
Backend receives POST /api/assessments/{id}/run or /submit
        │
        ▼
Backend sends to JDoodle API (compile + execute)
        │
        ▼
JDoodle returns output (stdout, stderr, exit code, execution time, memory)
        │
        ▼
Backend evaluates output against expected test case output
        │
        ▼
Results returned to frontend
```

---

## 17. Monitoring Workflow

```
┌─────────────────────────────────────────────────────────────────────────┐
│                     LIVE MONITORING WORKFLOW                             │
├─────────────────────────────────────────────────────────────────────────┤

   Instructor opens Monitoring Dashboard
        │
        ▼
   HTTP GET /api/proctoring/assessments/{id}/summary
        │
        ▼
   Dashboard shows:
   ├── Active sessions count
   ├── Pending approval sessions
   ├── Violation statistics by type
   └── Session list with status, risk score, duration
        │
        ▼
   WebSocket connection established via STOMP
   Subscribe to /topic/proctoring/{assessmentId}
        │
        ▼
   Real-time events received:
   ├── violation.created ──→ New violation card appears
   ├── session.status_changed ──→ Session list updates
   └── session.heartbeat ──→ "Last seen" timer updates
        │
        ▼
   Instructor actions (click buttons):
   ├── Approve session ──→ POST /api/proctoring/sessions/{id}/approve
   ├── Reject session ──→ POST /api/proctoring/sessions/{id}/reject
   ├── Send warning ──→ POST /api/proctoring/sessions/{id}/warn
   ├── Terminate session ──→ POST /api/proctoring/sessions/{id}/terminate
   ├── Flag session ──→ POST /api/proctoring/sessions/{id}/flag
   └── Override device ──→ POST /api/proctoring/session/override
        │
        ▼
   Action logged in ProctoringActionApproval table
   Student receives real-time notification via WebSocket
```

---

## 18. Frontend Architecture

### Component Tree

```
App.jsx
 └── AuthProvider (user context, login/logout/refresh)
      └── QueryClientProvider (TanStack Query)
           └── AppRoutes.jsx
                ├── /login → LoginPage (role selection + credentials)
                ├── /register → RegisterPage
                ├── Admin routes (ProtectedRoute: ADMIN)
                │    └── AdminLayout (sidebar + header)
                │         ├── AdminDashboard (stats, charts)
                │         ├── UserManagementPage (CRUD table)
                │         ├── CourseAssignmentPage (assign instructors)
                │         ├── AssessmentAssignmentPage
                │         ├── EnrollmentManagementPage
                │         └── SystemSettingsPage
                ├── Instructor routes (ProtectedRoute: INSTRUCTOR)
                │    └── InstructorLayout (sidebar + header)
                │         ├── InstructorDashboard
                │         ├── MyCoursesPage → CourseManagerPage
                │         │    ├── ModuleAccordion → LessonSection
                │         │    ├── AddModuleModal / EditModuleModal
                │         │    ├── AddLessonModal / EditLessonModal
                │         │    └── QuizModal
                │         ├── ManageAssessmentsPage
                │         │    └── CreateAssessmentPage
                │         │    └── AssessmentSettingsPage
                │         │    └── ManageAssessmentQuestionsPage
                │         │    └── ExamSecuritySettingsPage
                │         │    └── StudentAllocationsPage
                │         │    └── AssessmentResultsPage
                │         ├── ReviewSubmissionsPage
                │         └── FacultyMonitorDashboard (live monitoring)
                └── Student routes (ProtectedRoute: STUDENT)
                     └── StudentLayout (sidebar + header)
                          ├── StudentDashboard
                          ├── CourseListPage → CoursePlayerPage
                          │    ├── ContentRenderer
                          │    ├── CourseSidebar
                          │    └── QuizInProgress / QuizResults
                          ├── PracticePage
                          │    ├── ProblemSidebar
                          │    ├── ProblemDescription
                          │    ├── PracticeEditor (Monaco)
                          │    └── OutputPanel
                          ├── AssessmentSlotsPage (SlotCalendar)
                          ├── AssessmentGuidelinesPage
                          ├── ProctoringSetupPage (WebcamPreview)
                          ├── SecureAssessmentPage
                          │    ├── ExamTimer
                          │    ├── AssessmentQuestionPanel
                          │    ├── CodeEditor (Monaco)
                          │    ├── ViolationAlert
                          │    └── Output panel
                          └── AssessmentResultPage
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

```
com.miniprojects.learnandassessportal
├── LearnandassessportalApplication.java   (entry point)
├── config/
│   ├── SecurityConfig.java                 (Spring Security filter chain)
│   ├── JwtAuthenticationFilter.java        (JWT extraction from cookie/header)
│   ├── WebConfig.java                      (CORS configuration)
│   ├── WebSocketConfig.java                (STOMP broker configuration)
│   ├── WebSocketAuthInterceptor.java       (WebSocket JWT validation)
│   ├── WebSocketHandshakeInterceptor.java  (Cookie extraction for WS)
│   ├── SchemaMigrationConfig.java          (DB schema migration on startup)
│   └── DataInitializer.java                (Seed admin/instructor accounts)
├── controller/                             (REST endpoints)
├── dto/                                    (Request/Response objects)
├── model/                                  (JPA entities)
├── repository/                             (Spring Data JPA interfaces)
├── security/
│   ├── AuthorizationPolicyService.java     (Ownership checks)
│   ├── Permission.java                     (Enum of granular permissions)
│   ├── PermissionService.java              (Role→Permission mapping)
│   ├── AiIngestSecurityService.java        (HMAC validation for AI callbacks)
│   ├── EvidenceEncryptionKeyProvider.java  (AES key for encrypted storage)
│   └── EncryptedStringConverter.java       (JPA AES/GCM attribute converter)
├── service/
│   ├── ai/
│   │   ├── AiProctoringGateway.java        (Interface)
│   │   └── HttpAiProctoringGateway.java    (HTTP implementation)
│   ├── *(22+ service classes)
│   └── utils/
│       └── JwtUtils.java                   (JWT generation/validation)
└── exception/
    ├── GlobalExceptionHandler.java         (@ControllerAdvice)
    └── ApiErrorResponse.java, ForbiddenException.java, UnauthorizedException.java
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

```
Request ──→ JwtAuthenticationFilter
               │
               ├── No token? ──→ Continue (permitAll or 401)
               │
               ├── Has token? ──→ jwtUtils.validateToken(token)
               │                       │
               │                       ├── Invalid ──→ Continue (401)
               │                       │
               │                       └── Valid ──→ Extract email, role
               │                                      │
               │                                      ▼
               │                              Create UserDetails with:
               │                              ├── ROLE_{role}
               │                              ├── COURSE_CREATE (if INSTRUCTOR/ADMIN)
               │                              ├── COURSE_EDIT
               │                              ├── COURSE_DELETE
               │                              ├── MODULE_EDIT
               │                              ├── ASSESSMENT_REVIEW
               │                              └── PROCTOR_OVERRIDE, PROCTOR_TERMINATE
               │                                      │
               │                                      ▼
               │                              Set SecurityContext
               │
               ▼
         SecurityConfig filter chain checks:
         ├── URL patterns (e.g., /api/admin/** → ADMIN only)
         ├── @PreAuthorize annotations on service methods
         └── AuthorizationPolicyService ownership checks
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
| `proctoring_policy` | Exam security settings | 30+ proctoring configuration flags |
| `proctoring_sessions` | Active exam sessions | Session lifecycle and status tracking |
| `proctoring_violations` | Detected violations | Type, severity, timestamp, confidence |
| `proctoring_action_approvals` | Instructor actions | Approve/reject/warn/terminate logs |
| `practice_problems` | Coding practice | Practice problem definitions |
| `refresh_tokens` | Auth tokens | JWT refresh token storage and rotation |
| `audit_events` | Audit log | Before/after snapshots for sensitive operations |

### Key Relationships

- **Users → Courses**: One instructor has many courses (assigned by Admin)
- **Users → Assessments**: One instructor has many assessments (assigned by Admin)
- **Courses → Modules → Lessons/Quizzes**: Cascade delete when course is removed
- **Courses → Assessments**: One course can have one assessment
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

```
1. Browser: GET /instructor/courses
        │
        ▼
2. React Router: renders MyCoursesPage
        │
        ▼
3. MyCoursesPage: calls api.get('/courses/mine')
        │
        ▼
4. Axios instance (baseURL=/assessment/api):
   GET /assessment/api/courses/mine
   Cookie: access_token=eyJ...
        │
        ▼
5. Nginx (frontend:80):
   location /assessment/api/ { proxy_pass http://backend:8081/api/; }
   → Forwarded to: http://backend:8081/api/courses/mine
        │
        ▼
6. JwtAuthenticationFilter:
   - Extracts access_token from Cookie
   - Validates JWT signature
   - Creates SecurityContext with ROLE_INSTRUCTOR + permissions
        │
        ▼
7. SecurityConfig:
   - Matches GET /api/courses/mine → hasAnyRole("INSTRUCTOR", "ADMIN") ✅
        │
        ▼
8. CourseController.getMyCourses():
   - Calls courseService.getCoursesByInstructor(email)
        │
        ▼
9. CourseService:
   - courseRepository.findByInstructor_Email(email)
        │
        ▼
10. Response: JSON array of courses
    → Nginx → Browser → React renders the course list
```

### WebSocket Flow (Real-time violation notification)

```
1. Instructor opens Monitoring Dashboard
        │
        ▼
2. Frontend: STOMP client connects to /assessment/ws
   Cookie: access_token=eyJ...
        │
        ▼
3. Nginx: proxy_pass to http://backend:8081/ws/
        │
        ▼
4. WebSocketAuthInterceptor: validates JWT, checks role
        │
        ▼
5. Frontend subscribes: /topic/proctoring/{assessmentId}
        │
        ▼
6. AI Engine detects a violation:
   POST /api/proctoring/violations/ingest (with HMAC auth)
        │
        ▼
7. Backend stores violation in DB
        │
        ▼
8. Backend: messagingTemplate.convertAndSend(
     "/topic/proctoring/" + assessmentId, violationEvent)
        │
        ▼
9. Frontend receives violation event via STOMP
   → Updates dashboard UI (new violation card, sound alert)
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

```
┌─────────────────────────────────────────────────────────────┐
│                   DOCKER COMPOSE                             │
├─────────────────────────────────────────────────────────────┤
│                                                              │
│  ┌──────────┐    ┌──────────┐    ┌──────────────────┐       │
│  │  mysql   │◄───│ backend  │◄───│  ai-proctoring   │       │
│  │  :3307   │    │  :8081   │    │  :5000 (no host) │       │
│  └──────────┘    └────┬─────┘    └──────────────────┘       │
│                       │                                      │
│                       ▼                                      │
│                ┌──────────┐                                   │
│                │ frontend │                                   │
│                │  :3000   │                                   │
│                │ (nginx)  │                                   │
│                └──────────┘                                   │
│                                                              │
│  ┌──────────┐ (optional, profile: prod)                     │
│  │  caddy   │                                                │
│  │  :80/443 │                                                │
│  └──────────┘                                                │
│                                                              │
│  ┌──────────┐ (optional, profile: https)                    │
│  │ nginx    │                                                │
│  │ :80/443  │                                                │
│  └──────────┘                                                │
│                                                              │
└─────────────────────────────────────────────────────────────┘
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

*Document generated on July 2026*
