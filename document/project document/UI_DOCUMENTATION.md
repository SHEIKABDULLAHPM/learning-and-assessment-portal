# LearnSphere Portal — Complete UI Documentation

## 1. Application Structure

| Property | Value |
|----------|-------|
| **Base URL** | `http://localhost:3000/assessment` |
| **Framework** | React 18 + React Router v6 |
| **Styling** | Tailwind CSS |
| **State** | React Query (server state), React hooks (local state) |
| **Icons** | Lucide React |
| **Toast** | react-hot-toast |
| **Roles** | ADMIN, INSTRUCTOR, STUDENT |

### Authentication Flow

| Route | Component | Description |
|-------|-----------|-------------|
| `/login` | `LoginPage` | Email/password login with role detection |
| `/register` | `RegisterPage` | Student self-registration |
| `/forgot-password` | `ForgotPasswordPage` | Password reset request |
| `/reset-password` | `ResetPasswordPage` | Password reset form |
| `/` | Redirect → `/login` | Root redirects to login |

**Protected Routes:** Every `/admin/*`, `/student/*`, `/instructor/*` route is wrapped in `ProtectedRoute` which validates JWT + role. Wrong role redirects to their own dashboard.

### Shared Layout

`AppLayout` — Unified sidebar shell used by all three roles:
- **Desktop (≥lg):** Fixed 256px sidebar on left, main content scrolls
- **Mobile (<lg):** Hamburger → off-canvas drawer with backdrop overlay
- **Sidebar contents:** Brand logo, nav items, Account section (Profile + Logout), user card with avatar
- **Active state:** Indigo highlight bar + left accent strip on active nav item

---

## 2. STUDENT ROLE

### 2.1 Sidebar Navigation

| # | Icon | Label | Route |
|---|------|-------|-------|
| 1 | LayoutDashboard | Dashboard | `/student/dashboard` |
| 2 | BookOpen | Courses | `/student/courses` |
| 3 | GraduationCap | My Courses | `/student/my-courses` |
| 4 | Code2 | Practice | `/student/practice` |
| 5 | ShieldCheck | Assessments | `/student/assessments` |
| 6 | BarChart3 | My Results | `/student/my-results` |
| — | User | Profile | `/student/profile` |
| — | LogOut | Logout | — |

### 2.2 Complete Page Inventory

| # | Page | Component | Route | Purpose |
|---|------|-----------|-------|---------|
| 1 | Dashboard | `StudentDashboard` | `/student/dashboard` | Overview: enrolled courses, upcoming assessments, quick stats |
| 2 | Available Courses | `CourseListPage` | `/student/courses` | Browse and enroll in courses |
| 3 | My Courses | `StudentMyCoursesPage` | `/student/my-courses` | Enrolled courses with level progress |
| 4 | Course Overview | `CourseOverviewPage` | `/student/courses/:courseId` | Course structure with all levels |
| 5 | Level Dashboard | `LevelDashboardPage` | `/student/courses/:courseId/levels/:levelId` | Three-step level progression |
| 6 | Level Learning | `LevelLearningPage` | `/student/courses/:courseId/levels/:levelId/learning` | Lesson completion |
| 7 | Level Quiz | `LevelQuizPage` | `/student/courses/:courseId/levels/:levelId/quiz` | Quiz questions and evaluation |
| 8 | Level Assessment | `LevelAssessmentPage` | `/student/courses/:courseId/levels/:levelId/assessment` | Assessment eligibility and reattempt |
| 9 | Practice | `PracticePage` | `/student/practice` | Coding practice |
| 10 | Assessment Slots | `AssessmentSlotsPage` | `/student/assessments` | Book assessment slots |
| 11 | My Results | `MyResultsPage` | `/student/my-results` | Past assessment results |
| 12 | Course Player | `CoursePlayerPage` | `/student/courses/:courseId/learn` | Full-screen lesson player |
| 13 | Student Quiz | `StudentQuizPage` | `/student/courses/:courseId/modules/:moduleId/quiz` | Full-screen quiz (legacy) |
| 14 | Assessment Guidelines | `AssessmentGuidelinesPage` | `/student/assessment/:assessmentId/guidelines` | Pre-exam instructions |
| 15 | Proctoring Setup | `ProctoringSetupPage` | `/student/assessment/:assessmentId/proctoring` | Camera/screen verification |
| 16 | Secure Assessment | `SecureAssessmentPage` | `/student/assessment/:assessmentId/exam` | Full-screen exam with proctoring |
| 17 | Assessment Result | `AssessmentResultPage` | `/student/assessment/:assessmentId/result` | Post-exam result display |
| 18 | Profile | `ProfilePage` | `/student/profile` | User profile management |

### 2.3 Primary Student Flow (Level-Wise)

```
AVAILABLE COURSES (/student/courses)
        │
        ▼
SELECT COURSE → VIEW DETAILS
        │
        ▼
VIEW ALL LEVELS (/student/courses/:courseId)
        │
        ▼
REGISTER (POST /api/courses/:courseId/enroll)
        │
        ▼
MY COURSES (/student/my-courses)
        │
        ▼
CURRENT LEVEL (/student/courses/:courseId/levels/:levelId)
        │
        ├─── 1. LEARNING (/learning)
        │         │
        │         ▼
        │    COMPLETE ALL LESSONS
        │         │
        │         ▼
        │    MARK LEARNING COMPLETE
        │         │
        ├─── 2. QUIZ (/quiz)
        │         │
        │         ▼
        │    ANSWER QUESTIONS → SUBMIT
        │         │
        │         ▼
        │    EVALUATE (server-authoritative)
        │         │
        │    ┌────┴────┐
        │    │         │
        │  PASS      FAIL → RETRY QUIZ
        │    │
        ├─── 3. ASSESSMENT (/assessment)
        │         │
        │         ▼
        │    BOOK SLOT (/student/assessments)
        │         │
        │         ▼
        │    VALID BOOKED SLOT
        │         │
        │         ▼
        │    GUIDELINES → PROCTORING → EXAM
        │         │
        │         ▼
        │    SUBMIT → RESULT
        │         │
        │    ┌────┴────┐
        │    │         │
        │  PASS      FAIL
        │    │         │
        │    ▼         ▼
        │  LEVEL    ATTEMPT COUNT +1
        │  COMPLETED   │
        │    │         ├── RETRY (auto-eligible)
        │    │         └── REQUEST REATTEMPT (instructor approval)
        │    ▼
        │  NEXT LEVEL UNLOCKED
        │    │
        └────┘
              │
              ▼
        CONTINUE TO NEXT LEVEL
```

### 2.4 Dashboard Page (`StudentDashboard`)

**Layout:**
- Hero banner with welcome message
- 3 stat cards (Enrolled Courses, Assessments Completed, Assessments Scheduled)
- Continue Learning section (enrolled courses list with progress bars)
- Upcoming Assessment sidebar
- Browse Courses button

**Data sources:**
- `GET /api/courses/my-enrollments`
- `GET /api/student/my-courses`
- `GET /api/assessments/my-slots`

### 2.5 Available Courses Page (`CourseListPage`)

**Layout:**
- Page header with "Explore Courses" title
- "My Courses →" link in header actions
- Grid of course cards (1-3 columns responsive)
- Each card shows: title, description, instructor name, level count, enrollment status
- Actions: "Enroll Now" (if not enrolled) or "Continue" + Unenroll button (if enrolled)
- Empty state when no courses available

**Data source:** `GET /api/student/available-courses`

### 2.6 My Courses Page (`StudentMyCoursesPage`)

**Layout:**
- Hero banner "My Courses"
- List of enrolled course cards
- Each card shows:
  - Course title and description
  - Progress percentage with progress bar
  - Completed/Total levels
  - Current level indicator
  - Level progression list (each level with status icons)
- Level statuses: ✓ Completed, ● Current, 🔒 Locked
- Each level shows Learning/Quiz/Assessment mini-status
- Action button per level: Continue, Take Quiz, Book, View, Request, Reattempt

**Data source:** `GET /api/student/my-courses`

### 2.7 Course Overview Page (`CourseOverviewPage`)

**Layout:**
- Back navigation to My Courses
- Overall progress bar
- List of all levels with:
  - Level number and title
  - Status (Completed/Available/In Progress/Locked)
  - Learning/Quiz/Assessment mini-status
  - Action button for non-locked levels
- "Continue Learning" button for current level

**Data source:** `GET /api/student/courses/:courseId/levels`

### 2.8 Level Dashboard Page (`LevelDashboardPage`)

**Layout:**
- Back navigation to Course
- Level title: "Level N — Title"
- Description
- Locked overlay (if locked)
- Completed banner (if completed)
- 3-column progress overview (Learning/Quiz/Assessment status)
- Three-step progression cards:

| Step | Card Title | Status States |
|------|-----------|---------------|
| 1 | Learning Content | NOT_STARTED, IN_PROGRESS, COMPLETED |
| 2 | Level Quiz | LOCKED, AVAILABLE, PASSED, FAILED, ATTEMPTS_EXHAUSTED |
| 3 | Level Assessment | LOCKED, ELIGIBLE, BOOKED, IN_PROGRESS, PASSED, FAILED |

- Each card shows: icon, title, status badge, description, next action button
- Reattempt request pending banner (if applicable)

**Data source:** `GET /api/student/levels/:levelId/dashboard`

### 2.9 Level Learning Page (`LevelLearningPage`)

**Layout:**
- Back navigation to Level Dashboard
- Progress bar (completed/total lessons)
- Lesson list with toggle checkboxes
- Each lesson: title, content type icon (Video/PDF/Text), completion toggle
- "Mark Learning Complete" button (enabled when all lessons complete)
- "Learning Completed" banner with "Take Quiz" action (if already complete)

**Data sources:**
- `GET /api/student/levels/:levelId/learning`
- `PUT /api/lessons/:lessonId/progress` (toggle)
- `POST /api/student/levels/:levelId/learning/complete`

### 2.10 Level Quiz Page (`LevelQuizPage`)

**Layout:**
- Back navigation to Level Dashboard
- Quiz title and progress bar
- Question card with:
  - Question text
  - Code block (if applicable)
  - 4 radio options (A/B/C/D)
- Navigation: Previous / Next buttons
- Submit button (last question)
- Result screen:
  - Pass/Fail icon and message
  - Score, Percentage, Pass Mark
  - "Retake Quiz" (if failed) or "Continue to Assessment" (if passed)

**Data sources:**
- `GET /api/student/levels/:levelId/quiz`
- `POST /api/modules/:moduleId/quizzes/:quizId/submit`
- `POST /api/student/levels/:levelId/quiz/evaluate`

### 2.11 Level Assessment Page (`LevelAssessmentPage`)

**Layout:**
- Back navigation to Level Dashboard
- Prerequisites checklist (Learning ✓/✕, Quiz ✓/✕)
- Assessment details (Duration, Scheduled date, Attempts used/limit)
- State-specific displays:
  - **Locked:** Lock icon + prerequisite message
  - **Eligible:** "Ready to Book" → "Book Assessment Slot" button
  - **Booked:** Booking date/time + "View in Assessments" link
  - **Failed:** Attempt count + Request Reattempt form or Book Reattempt link
  - **Attempts Exhausted:** "Maximum attempts reached" message

**Data sources:**
- `GET /api/student/levels/:levelId/assessment`
- `POST /api/student/levels/:levelId/reattempt-request`

### 2.12 Assessment Slots Page (`AssessmentSlotsPage`)

**Layout:**
- Tabbed interface: "Available Assessments" | "My Bookings"
- **Available Assessments tab:**
  - Assessment cards with title, course, instructor, duration
  - Slot calendar + time slot selector
  - "Book Slot" button with confirmation dialog
  - Lock/unlock indicator with prerequisite reason
- **My Bookings tab:**
  - Booking cards with status badges
  - Active bookings show "Start Assessment" button
  - Completed bookings show "View Result" link
  - Expired bookings show lock state

**Data sources:**
- `GET /api/assessments/available`
- `GET /api/assessments/my-slots`
- `GET /api/assessments/:id/slot-schedule`
- `POST /api/assessments/:id/book`

### 2.13 Assessment Flow Pages

| Step | Page | Route | Description |
|------|------|-------|-------------|
| 1 | Guidelines | `/student/assessment/:id/guidelines` | Exam rules and instructions |
| 2 | Proctoring Setup | `/student/assessment/:id/proctoring` | Camera, screen, face verification |
| 3 | Secure Assessment | `/student/assessment/:id/exam` | Full-screen exam with proctoring |
| 4 | Result | `/student/assessment/:id/result` | Score, pass/fail, details |

---

## 3. INSTRUCTOR ROLE

### 3.1 Sidebar Navigation

| # | Icon | Label | Route |
|---|------|-------|-------|
| 1 | LayoutDashboard | Dashboard | `/instructor/dashboard` |
| 2 | BookOpen | My Courses | `/instructor/courses` |
| 3 | Code2 | Practice Problems | `/instructor/practice` |
| 4 | ShieldCheck | Assessments | `/instructor/assessments` |
| 5 | MessageSquareText | Code Reviews | `/instructor/assessments/reviews` |
| 6 | Monitor | Live Monitoring | `/instructor/monitoring` |
| — | User | Profile | `/instructor/profile` |
| — | LogOut | Logout | — |

### 3.2 Complete Page Inventory

| # | Page | Component | Route | Purpose |
|---|------|-----------|-------|---------|
| 1 | Dashboard | `InstructorDashboard` | `/instructor/dashboard` | Overview stats and recent activity |
| 2 | My Courses | `MyCoursesPage` | `/instructor/courses` | Assigned courses list |
| 3 | Course Manager | `CourseManagerPage` | `/instructor/courses/:courseId` | Course modules, lessons, quizzes |
| 4 | Edit Course | `EditCoursePage` | `/instructor/edit-course/:courseId` | Edit course details |
| 5 | Practice Problems | `PracticeProblemsPage` | `/instructor/practice` | Manage coding practice |
| 6 | Assessments | `ManageAssessmentsPage` | `/instructor/assessments` | Assessment list |
| 7 | Create Assessment | `CreateAssessmentPage` | `/instructor/assessments/create` | New assessment form |
| 8 | Assessment Settings | `AssessmentSettingsPage` | `/instructor/assessments/:id/settings` | Basic assessment config |
| 9 | Assessment Config | `AssessmentConfigurationPage` | `/instructor/assessments/:id/configure` | Detailed configuration |
| 10 | Exam Security | `ExamSecuritySettingsPage` | `/instructor/assessments/:id/security` | Proctoring policy |
| 11 | Manage Questions | `ManageAssessmentQuestionsPage` | `/instructor/assessments/:id/questions` | Question bank management |
| 12 | Student Allocations | `StudentAllocationsPage` | `/instructor/assessments/:id/students` | Assign students to assessment |
| 13 | Assessment Results | `AssessmentResultsPage` | `/instructor/assessments/:id/results` | Student results overview |
| 14 | Student Report | `AssessmentReportPage` | `/instructor/assessments/:id/report/:userId` | Individual student report |
| 15 | Code Reviews | `ReviewSubmissionsPage` | `/instructor/assessments/reviews` | Pending code reviews |
| 16 | Live Monitoring | `InstructorMonitorDashboard` | `/instructor/monitoring` | Real-time proctoring dashboard |
| 17 | Monitor Assessment | `InstructorMonitorDashboard` | `/instructor/monitoring/:assessmentId` | Assessment-specific monitoring |
| 18 | Profile | `ProfilePage` | `/instructor/profile` | User profile |

### 3.3 Instructor Assessment Management Flow

```
ASSESSMENTS (/instructor/assessments)
        │
        ▼
CREATE ASSESSMENT (/assessments/create)
        │
        ▼
ASSESSMENT SETTINGS (/assessments/:id/settings)
        │
        ├── Configure basic settings
        │
        ▼
ASSESSMENT CONFIG (/assessments/:id/configure)
        │
        ├── Configure slots, capacity, timing
        │
        ▼
EXAM SECURITY (/assessments/:id/security)
        │
        ├── Configure proctoring policy
        │
        ▼
MANAGE QUESTIONS (/assessments/:id/questions)
        │
        ├── Add/upload questions
        │
        ▼
STUDENT ALLOCATIONS (/assessments/:id/students)
        │
        ├── Assign students
        │
        ▼
ASSESSMENT RESULTS (/assessments/:id/results)
        │
        ├── View student results
        └── Individual reports (/assessments/:id/report/:userId)
```

### 3.4 Instructor Level Management

Instructor manages levels through the existing course management flow:
- `InstructorLevelController` provides REST APIs for level CRUD
- Levels are managed within assigned courses only
- Authorization: `assertCourseOwner` validates instructor owns the course

**API Endpoints:**

| Method | Endpoint | Purpose |
|--------|----------|---------|
| POST | `/api/instructor/levels/courses/:courseId` | Create level |
| GET | `/api/instructor/levels/courses/:courseId` | List levels |
| PUT | `/api/instructor/levels/:levelId` | Update level |
| PUT | `/api/instructor/levels/:levelId/status` | Publish/unpublish |
| DELETE | `/api/instructor/levels/:levelId` | Delete level |
| GET | `/api/instructor/levels/courses/:courseId/student-progress` | Student progress |
| GET | `/api/instructor/levels/courses/:courseId/reattempt-requests` | Pending requests |
| POST | `/api/instructor/levels/reattempt-requests/:requestId/review` | Approve/reject |

---

## 4. ADMIN ROLE

### 4.1 Sidebar Navigation

| # | Icon | Label | Route |
|---|------|-------|-------|
| 1 | LayoutDashboard | Dashboard | `/admin/dashboard` |
| 2 | Users | User Management | `/admin/users` |
| 3 | BookOpen | Assign Courses & Assessments | `/admin/courses-assessments` |
| 4 | Layers | Assessment Categories | `/admin/assessment-categories` |
| 5 | GraduationCap | Enrollments | `/admin/enrollments` |
| 6 | Settings | System Settings | `/admin/settings` |
| — | User | Profile | `/admin/profile` |
| — | LogOut | Logout | — (with confirmation dialog) |

### 4.2 Complete Page Inventory

| # | Page | Component | Route | Purpose |
|---|------|-----------|-------|---------|
| 1 | Dashboard | `AdminDashboard` | `/admin/dashboard` | System stats (users, courses, assessments, enrollments) |
| 2 | User Management | `UserManagementPage` | `/admin/users` | Create/edit/delete users, role assignment |
| 3 | Assign Courses & Assessments | `CourseAndAssessmentPage` | `/admin/courses-assessments` | Assign instructors to courses/assessments |
| 4 | Assessment Categories | `AssessmentCategoriesPage` | `/admin/assessment-categories` | Manage assessment categories and types |
| 5 | Enrollments | `EnrollmentManagementPage` | `/admin/enrollments` | Enroll/unenroll students in courses |
| 6 | System Settings | `SystemSettingsPage` | `/admin/settings` | Self-registration, Google auth toggles |
| 7 | Profile | `ProfilePage` | `/admin/profile` | User profile |

### 4.3 Admin Level Management

Admin manages levels through `AdminController` REST APIs:

**API Endpoints:**

| Method | Endpoint | Purpose |
|--------|----------|---------|
| GET | `/api/admin/courses/:courseId/levels` | List levels for course |
| POST | `/api/admin/courses/:courseId/levels` | Create level |
| PUT | `/api/admin/levels/:levelId` | Update level |
| PUT | `/api/admin/levels/:levelId/status` | Publish/unpublish |
| DELETE | `/api/admin/levels/:levelId` | Delete level |

---

## 5. ROUTE MAP (Complete)

### Authentication Routes (Public)

| Route | Component | Auth Required |
|-------|-----------|---------------|
| `/login` | LoginPage | No |
| `/register` | RegisterPage | No |
| `/forgot-password` | ForgotPasswordPage | No |
| `/reset-password` | ResetPasswordPage | No |

### Student Routes (STUDENT role)

| Route | Component | Layout |
|-------|-----------|--------|
| `/student` | Redirect → `/student/dashboard` | StudentLayout |
| `/student/dashboard` | StudentDashboard | StudentLayout |
| `/student/courses` | CourseListPage | StudentLayout |
| `/student/my-courses` | StudentMyCoursesPage | StudentLayout |
| `/student/assessments` | AssessmentSlotsPage | StudentLayout |
| `/student/my-results` | MyResultsPage | StudentLayout |
| `/student/profile` | ProfilePage | StudentLayout |
| `/student/courses/:courseId` | CourseOverviewPage | Standalone |
| `/student/courses/:courseId/levels/:levelId` | LevelDashboardPage | Standalone |
| `/student/courses/:courseId/levels/:levelId/learning` | LevelLearningPage | Standalone |
| `/student/courses/:courseId/levels/:levelId/quiz` | LevelQuizPage | Standalone |
| `/student/courses/:courseId/levels/:levelId/assessment` | LevelAssessmentPage | Standalone |
| `/student/courses/:courseId/learn` | CoursePlayerPage | Full-screen |
| `/student/courses/:courseId/modules/:moduleId/quiz` | StudentQuizPage | Full-screen |
| `/student/practice` | PracticePage | Full-screen |
| `/student/assessment/:id/guidelines` | AssessmentGuidelinesPage | Standalone |
| `/student/assessment/:id/proctoring` | ProctoringSetupPage | Standalone |
| `/student/assessment/:id/exam` | SecureAssessmentPage | Full-screen |
| `/student/assessment/:id/result` | AssessmentResultPage | Standalone |

### Instructor Routes (INSTRUCTOR role)

| Route | Component | Layout |
|-------|-----------|--------|
| `/instructor` | Redirect → `/instructor/dashboard` | InstructorLayout |
| `/instructor/dashboard` | InstructorDashboard | InstructorLayout |
| `/instructor/courses` | MyCoursesPage | InstructorLayout |
| `/instructor/courses/:courseId` | CourseManagerPage | InstructorLayout |
| `/instructor/edit-course/:courseId` | EditCoursePage | InstructorLayout |
| `/instructor/practice` | PracticeProblemsPage | InstructorLayout |
| `/instructor/assessments` | ManageAssessmentsPage | InstructorLayout |
| `/instructor/assessments/create` | CreateAssessmentPage | InstructorLayout |
| `/instructor/assessments/:id/settings` | AssessmentSettingsPage | InstructorLayout |
| `/instructor/assessments/:id/configure` | AssessmentConfigurationPage | InstructorLayout |
| `/instructor/assessments/:id/security` | ExamSecuritySettingsPage | InstructorLayout |
| `/instructor/assessments/:id/questions` | ManageAssessmentQuestionsPage | InstructorLayout |
| `/instructor/assessments/:id/students` | StudentAllocationsPage | InstructorLayout |
| `/instructor/assessments/:id/results` | AssessmentResultsPage | InstructorLayout |
| `/instructor/assessments/:id/report/:userId` | AssessmentReportPage | InstructorLayout |
| `/instructor/assessments/reviews` | ReviewSubmissionsPage | InstructorLayout |
| `/instructor/monitoring` | InstructorMonitorDashboard | InstructorLayout |
| `/instructor/monitoring/:assessmentId` | InstructorMonitorDashboard | InstructorLayout |
| `/instructor/profile` | ProfilePage | InstructorLayout |

### Admin Routes (ADMIN role)

| Route | Component | Layout |
|-------|-----------|--------|
| `/admin` | Redirect → `/admin/dashboard` | AdminLayout |
| `/admin/dashboard` | AdminDashboard | AdminLayout |
| `/admin/users` | UserManagementPage | AdminLayout |
| `/admin/courses-assessments` | CourseAndAssessmentPage | AdminLayout |
| `/admin/assessment-categories` | AssessmentCategoriesPage | AdminLayout |
| `/admin/enrollments` | EnrollmentManagementPage | AdminLayout |
| `/admin/settings` | SystemSettingsPage | AdminLayout |
| `/admin/profile` | ProfilePage | AdminLayout |

---

## 6. API ENDPOINT MAP

### Student Level-Wise APIs

| Method | Endpoint | Purpose |
|--------|----------|---------|
| GET | `/api/student/available-courses` | Browse all courses |
| GET | `/api/student/my-courses` | Enrolled courses with progress |
| GET | `/api/student/courses/:courseId/levels` | Course level dashboard |
| GET | `/api/student/levels/:levelId/dashboard` | Level state + next action |
| GET | `/api/student/levels/:levelId/learning` | Learning content |
| POST | `/api/student/levels/:levelId/learning/complete` | Mark learning done |
| GET | `/api/student/levels/:levelId/quiz` | Quiz questions |
| POST | `/api/student/levels/:levelId/quiz/evaluate` | Evaluate quiz result |
| GET | `/api/student/levels/:levelId/assessment` | Assessment eligibility + info |
| POST | `/api/student/levels/:levelId/reattempt-request` | Submit reattempt request |
| GET | `/api/student/my-reattempt-requests` | Request history |

### Instructor Level APIs

| Method | Endpoint | Purpose |
|--------|----------|---------|
| POST | `/api/instructor/levels/courses/:courseId` | Create level |
| GET | `/api/instructor/levels/courses/:courseId` | List levels |
| PUT | `/api/instructor/levels/:levelId` | Update level |
| PUT | `/api/instructor/levels/:levelId/status` | Publish/unpublish |
| DELETE | `/api/instructor/levels/:levelId` | Delete level |
| GET | `/api/instructor/levels/courses/:courseId/student-progress` | Student progress |
| GET | `/api/instructor/levels/courses/:courseId/reattempt-requests` | Pending requests |
| POST | `/api/instructor/levels/reattempt-requests/:id/review` | Approve/reject |

### Admin Level APIs

| Method | Endpoint | Purpose |
|--------|----------|---------|
| GET | `/api/admin/courses/:courseId/levels` | List levels |
| POST | `/api/admin/courses/:courseId/levels` | Create level |
| PUT | `/api/admin/levels/:levelId` | Update level |
| PUT | `/api/admin/levels/:levelId/status` | Status update |
| DELETE | `/api/admin/levels/:levelId` | Delete level |

### Existing APIs (Reused)

| Method | Endpoint | Purpose |
|--------|----------|---------|
| POST | `/api/courses/:courseId/enroll` | Student enrollment |
| DELETE | `/api/courses/:courseId/enroll` | Unenrollment |
| GET | `/api/courses/my-enrollments` | Student enrollments |
| GET | `/api/courses/:courseId/modules` | Course modules |
| PUT | `/api/lessons/:lessonId/progress` | Lesson completion |
| POST | `/api/modules/:moduleId/quizzes/:quizId/submit` | Quiz submission |
| GET | `/api/assessments/available` | Available assessments |
| GET | `/api/assessments/my-slots` | Student bookings |
| POST | `/api/assessments/:id/book` | Book slot |
| GET | `/api/assessments/:id/slot-schedule` | Slot calendar |
| POST | `/api/assessments/:id/finish` | Submit assessment |

---

## 7. DATA FLOW DIAGRAMS

### Student Course Registration Flow

```
UI: CourseListPage
  │
  ├─ GET /api/student/available-courses → list of courses with levels
  │
  ├─ User clicks "Enroll Now"
  │   │
  │   └─ POST /api/courses/:courseId/enroll
  │       │
  │       ├─ Backend: Create CourseEnrollment
  │       ├─ Backend: Initialize LevelProgress (Level 1 = AVAILABLE, rest = LOCKED)
  │       └─ Response: enrollment record
  │
  ├─ Query invalidates → re-fetches available courses
  └─ Toast: "Enrolled successfully!"
```

### Level Progression Flow

```
UI: LevelDashboardPage
  │
  ├─ GET /api/student/levels/:levelId/dashboard
  │   │
  │   ├─ Backend: Verify enrollment
  │   ├─ Backend: Get level progress
  │   ├─ Backend: Determine next action
  │   └─ Response: { levelStatus, learningStatus, quizStatus, assessmentStatus, nextAction }
  │
  ├─ Render three-step cards based on status
  │
  ├─ Step 1: Learning
  │   ├─ NOT_STARTED → "Start Learning" → navigate to /learning
  │   ├─ IN_PROGRESS → "Continue Learning" → navigate to /learning
  │   └─ COMPLETED → ✓ badge
  │
  ├─ Step 2: Quiz
  │   ├─ LOCKED → 🔒 "Complete learning to unlock"
  │   ├─ AVAILABLE → "Take Quiz" → navigate to /quiz
  │   ├─ FAILED → "Retake Quiz" → navigate to /quiz
  │   └─ PASSED → ✓ badge
  │
  └─ Step 3: Assessment
      ├─ LOCKED → 🔒 "Pass quiz to unlock"
      ├─ ELIGIBLE → "Book Assessment" → navigate to /assessment
      ├─ BOOKED → "View Booking" → navigate to /assessment
      ├─ FAILED → "Request Reattempt" or "Book Reattempt"
      └─ PASSED → ✓ badge → "Level Completed!"
```

### Assessment Booking Flow

```
UI: LevelAssessmentPage
  │
  ├─ GET /api/student/levels/:levelId/assessment
  │   │
  │   ├─ Backend: Check level progress
  │   ├─ Backend: Check assessment eligibility
  │   ├─ Backend: Get attempt count
  │   └─ Response: { eligible, assessmentId, attemptsUsed, attemptLimit, ... }
  │
  ├─ User clicks "Book Assessment Slot"
  │   │
  │   └─ Navigate to /student/assessments (AssessmentSlotsPage)
  │       │
  │       ├─ GET /api/assessments/available → list with unlock status
  │       ├─ GET /api/assessments/:id/slot-schedule → calendar + slots
  │       │
  │       ├─ User selects date + time slot
  │       │
  │       └─ POST /api/assessments/:id/book
  │           │
  │           ├─ Backend: Validate eligibility (level progress)
  │           ├─ Backend: Validate slot capacity
  │           ├─ Backend: Create booking + attempt record
  │           └─ Response: booking confirmation
```

### Assessment Execution Flow

```
UI: AssessmentSlotsPage (My Bookings tab)
  │
  ├─ User clicks "Start Assessment"
  │   │
  │   └─ Navigate to /student/assessment/:id/guidelines
  │       │
  │       └─ User clicks "Start"
  │           │
  │           └─ Navigate to /student/assessment/:id/proctoring
  │               │
  │               ├─ Camera setup
  │               ├─ Screen sharing
  │               ├─ Face verification
  │               │
  │               └─ Navigate to /student/assessment/:id/exam
  │                   │
  │                   ├─ Full-screen exam with proctoring
  │                   ├─ Auto-submit on timer expiry
  │                   │
  │                   └─ POST /api/assessments/:id/finish
  │                       │
  │                       ├─ Backend: Score submissions
  │                       ├─ Backend: Create result
  │                       ├─ Backend: Update level progression
  │                       │   ├─ PASS → Level COMPLETED → Next level UNLOCKED
  │                       │   └─ FAIL → Reattempt policy evaluated
  │                       └─ Response: result
  │                           │
  │                           └─ Navigate to /student/assessment/:id/result
```

---

## 8. UI COMPONENT LIBRARY

### Shared Components

| Component | Location | Purpose |
|-----------|----------|---------|
| `AppLayout` | `components/layout/` | Sidebar + main content shell |
| `ProtectedRoute` | `components/common/` | Role-based route guard |
| `PageHeader` | `components/common/` | Page title + subtitle + back link + actions |
| `LoadingSpinner` | `components/common/` | Loading state |
| `EmptyState` | `components/ui/` | Empty list/message state |
| `StatCard` | `components/common/` | Dashboard stat card |
| `CourseCard` | `components/common/` | Course listing card |
| `ConfirmDialog` | `components/common/` | Modal confirmation dialog |
| `Button` | `components/ui/` | Styled button with variants |
| `Badge` | `components/ui/` | Status badge |
| `SlotCalendar` | `components/student/` | Date picker for slot booking |

### Button Variants

| Variant | Usage |
|---------|-------|
| `primary` | Main actions (Continue, Submit, Book) |
| `secondary` | Secondary actions (Back, Cancel) |
| `success` | Positive actions (Enroll, Complete) |
| `warning` | Caution actions (Request Reattempt) |
| `danger` | Destructive actions (Unenroll, Delete) |
| `ghost` | Minimal actions (Logout) |

### Status Indicators

| Symbol | State | Color |
|--------|-------|-------|
| ✓ | Completed/Passed | Emerald green |
| ● | Current/In Progress | Indigo blue |
| → | Available/Ready | Blue |
| 🔒 | Locked | Gray |
| ✕ | Failed | Red |
| ⏳ | Pending | Amber |
| ⚠ | Warning/Exhausted | Orange/Red |

---

## 9. RESPONSIVE BEHAVIOR

| Breakpoint | Sidebar | Content | Navigation |
|-----------|---------|---------|------------|
| **Desktop (≥lg)** | Fixed 256px left sidebar | Full width | Sidebar nav items |
| **Tablet (<lg)** | Off-canvas drawer | Full width | Hamburger → drawer |
| **Mobile (<sm)** | Off-canvas drawer | Full width | Hamburger → drawer |

---

## 10. STATE MANAGEMENT

| Type | Mechanism | Scope |
|------|-----------|-------|
| **Auth state** | `useAuth()` hook + JWT cookie | Global |
| **Server state** | `@tanstack/react-query` | Per-query cache |
| **Form state** | React `useState` | Per-component |
| **URL state** | React Router params/search | Per-route |
| **Toast notifications** | `react-hot-toast` | Global |

### Key Query Keys

| Query Key | Endpoint | Purpose |
|-----------|----------|---------|
| `['available-courses']` | `/api/student/available-courses` | Course catalog |
| `['my-courses']` | `/api/student/my-courses` | Enrolled courses |
| `['course-levels', courseId]` | `/api/student/courses/:id/levels` | Level progression |
| `['level-dashboard', levelId]` | `/api/student/levels/:id/dashboard` | Level state |
| `['level-learning', levelId]` | `/api/student/levels/:id/learning` | Learning content |
| `['level-quiz', levelId]` | `/api/student/levels/:id/quiz` | Quiz data |
| `['level-assessment', levelId]` | `/api/student/levels/:id/assessment` | Assessment info |
| `['my-slots']` | `/api/assessments/my-slots` | Bookings |
| `['available-assessments']` | `/api/assessments/available` | Assessment catalog |

### Query Invalidation Points

| Action | Invalidated Queries |
|--------|-------------------|
| Enroll in course | `available-courses`, `my-courses`, `my-enrollments` |
| Complete lesson | `level-learning` |
| Complete learning | `level-learning`, `level-dashboard` |
| Submit quiz | `level-quiz`, `level-dashboard` |
| Book assessment slot | `available-assessments`, `my-slots` |
| Submit reattempt request | `level-assessment`, `level-dashboard` |
