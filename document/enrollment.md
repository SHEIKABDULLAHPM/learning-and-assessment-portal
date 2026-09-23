# Enrollment Management — Complete Documentation

**Project:** Learning & Assessment Portal (LearnStreak)
**Scope:** Complete Admin/Instructor/Student enrollment workflow, data flow, API integration, database relationships, and role-based functionality
**File References:** All paths relative to the project root.

---

## Table of Contents

1. [Overview](#1-overview)
2. [Enrollment Lifecycle](#2-enrollment-lifecycle)
3. [Architecture & Layers](#3-architecture--layers)
4. [Data Model & Database Relationships](#4-data-model--database-relationships)
5. [Role-Based Functionality Matrix](#5-role-based-functionality-matrix)
6. [Admin Enrollment Page (UI Deep-Dive)](#6-admin-enrollment-page-ui-deep-dive)
7. [Backend API Reference](#7-backend-api-reference)
8. [Frontend Service Layer](#8-frontend-service-layer)
9. [Data Flow Diagrams](#9-data-flow-diagrams)
10. [Business Rules & Validation](#10-business-rules--validation)
11. [Integrations & Downstream Consumers](#11-integrations--downstream-consumers)
12. [Security & Authorization](#12-security--authorization)
13. [Cascade & Cleanup Behavior](#13-cascade--cleanup-behavior)
14. [Edge Cases & Known Behaviors](#14-edge-cases--known-behaviors)

---

## 1. Overview

The enrollment system manages which **students** are actively registered in which **courses**. It is the foundational gate for the entire level-wise learning and assessment progression chain:

```
Enrollment  →  Level Progress Initialization  →  Learning  →  Quiz  →  Assessment  →  Course Completion
```

There are **two distinct enrollment paths**:

| Path | Actor | Trigger | Level Progression Initialized? |
|---|---|---|---|
| **Admin/Instructor Enrollment** | ADMIN (via UI) | `POST /api/admin/courses/{courseId}/enroll/{studentId}` | **No** — only creates the CourseEnrollment row |
| **Student Self-Enrollment** | STUDENT (via UI) | `POST /api/courses/{courseId}/enroll` | **Yes** — calls `initializeCourseProgress()` |

> **IMPORTANT behavioral difference:** The **Admin enrollment path does NOT initialize level progress**, whereas the **student self-enrollment path does**. When the Admin enrolls a student who is not yet self-enrolled, the `level_progress` rows are **not created**, and the student sees no level status until they self-enroll. This is a known asymmetry (see [Section 14 — Edge Cases](#14-edge-cases--known-behaviors)).

---

## 2. Enrollment Lifecycle

```
                      ┌──────────────────────────────┐
                      │         User Created         │
                      │      (role = STUDENT)        │
                      └──────────────┬───────────────┘
                                     │
              ┌──────────────────────┴──────────────────────┐
              │                                             │
              ▼                                             ▼
   ┌─────────────────────┐                       ┌──────────────────────┐
   │  Student Self-      │                       │  Admin Enrolls       │
   │  Enroll             │                       │  Student in Course   │
   │  POST /courses/{id} │                       │  POST /admin/...     │
   │  /enroll            │                       │  /enroll/{studentId} │
   └──────────┬──────────┘                       └──────────┬───────────┘
              │                                             │
              │  1. Validates STUDENT role                  │  1. Validates STUDENT role
              │  2. Confirms duplicate (409)                │  2. Confirms duplicate (409)
              │  3. Saves CourseEnrollment                  │  3. Saves CourseEnrollment
              │  4. ⭐ INITIALIZES level_progress           │  4. ❌ Does NOT initialize
              │     (first level AVAILABLE,                │     level_progress
              │      rest LOCKED)                           │
              └──────────┬──────────┴───────────────────────┘
                         │
                         ▼
              ┌──────────────────────────────┐
              │   CourseEnrollment row       │
              │   (course_id, student_id,    │
              │    enrolled_at, completed,   │
              │    completed_at)             │
              └──────────────┬───────────────┘
                             │
          ┌──────────────────┴──────────────────┐
          │                                     │
          ▼                                     ▼
   Level Progression                      Student works through
   (per level):                          levels:
   LOCKED → AVAILABLE                    learning → quiz → assessment
   → IN_PROGRESS → COMPLETED
          │                                     │
          └─────────────────────────────────────┘
                          │
                          ▼
              ┌──────────────────────────────┐
              │  FINAL LEVEL COMPLETED       │
              │  (assessed by evaluateLevel  │
              │  Assessment → final level    │
              │  completed)                  │
              │                              │
              │  sets enrollment.completed   │
              │  = true, completedAt = now   │
              └──────────────┬───────────────┘
                             │
                             ▼
                  ┌───────────────────┐
                  │  ENROLLMENT       │
                  │  COMPLETED        │
                  └───────────────────┘
```

---

## 3. Architecture & Layers

### 3.1 Layer Map

| Layer | Files | Responsibility |
|---|---|---|
| **Frontend Page** | `frontend/src/pages/Admin/StudentManagementPage.jsx` | Admin UI: student list (paginated) → courses → levels drill-down + canonical status override |
| **Frontend Service** | `frontend/src/features/admin/adminService.js` | API functions: `getStudents`, `getStudentDetail`, `getStudentCourses`, `getStudentCourse`, `getStudentCourseLevels`, `setStudentLevelStatus`, `getCourseEnrollments`, `enrollStudent`, `unenrollStudent` |
| **Backend Controller** | `backend/.../controller/AdminController.java` | Admin Student Management + progression endpoints |
| **Backend Controller** | `backend/.../controller/CourseController.java` | Student self-enroll/unenroll/my-enrollments |
| **Backend Service** | `backend/.../service/StudentProgressionService.java` | **Single canonical writer** — validated transitions + immutable audit + unlock + course-completion reconciliation |
| **Backend Service** | `backend/.../service/AdminStudentManagementService.java` | Admin drill-down queries + `setLevelStatus` (delegates all state change) |
| **Backend Service** | `backend/.../service/LevelProgressionService.java` | Level init, operational statuses, BLOCKED access gates |
| **Backend Service** | `backend/.../service/AssessmentService.java` | Writes canonical status on pass/fail/termination/invalidation |
| **Backend Service** | `backend/.../service/ProctoringService.java` | Instructor KEEP_BLOCKED/ALLOW_REATTEMPT review → canonical transitions |
| **Backend Service** | `backend/.../service/CourseService.java` | Cascades enrollment deletion on course deletion |
| **Entity** | `backend/.../model/CourseEnrollment.java` | JPA entity for `course_enrollments` table |
| **Entity** | `backend/.../model/StudentLevelStatusHistory.java` | Immutable audit trail (append-only) |
| **Repository** | `backend/.../repository/CourseEnrollmentRepository.java` | Query methods for enrollment lookups |
| **DTO** | `backend/.../dto/CourseWithLevelsResponse.java` | Student-facing course list with enrollment+progress payload |
| **Security** | `backend/.../config/SecurityConfig.java` (lines 86–96, 175) | Route-level role gating |

### 3.2 Progression Logic Is Centralized (Single Writer)

Progress is now written through **exactly one** service — `StudentProgressionService.transitionStatus` — from four authorized sources: **ASSESSMENT** (AssessmentService finish/termination), **PROCTORING** (instructor KEEP_BLOCKED/ALLOW_REATTEMPT review), **ADMIN** (`setLevelStatus` override), and **SYSTEM** (enrollment init). Controllers remain thin request handlers; no React component writes progression state. Every transition appends an immutable `student_level_status_history` row.

- **Admin drill-down** → `AdminStudentManagementService` (+ `StudentProgressionService` for writes)
- **Student self-service** → `CourseController` (delegates init to `LevelProgressionService`)
- **Assessment pass/fail** → `AssessmentService.finishAssessment` → `markCleared`/`markNotCleared`
- **Proctoring review** → `ProctoringService` KEEP_BLOCKED → `markBlocked`, ALLOW_REATTEMPT → `markNotCleared`
- **Course deletion cascade** → `CourseService.deleteCourse()`

---

## 4. Data Model & Database Relationships

### 4.1 Core Table: `course_enrollments`

| Column | Type | Nullable | Default | Notes |
|---|---|---|---|---|
| `enrollment_id` | BIGINT (PK, IDENTITY) | NO | auto | Auto-increment primary key |
| `course_id` | INT (FK) | NO | — | References `courses(course_id)` |
| `student_id` | INT (FK) | NO | — | References `users(user_id)` |
| `enrolled_at` | DATETIME | — | `CURRENT_TIMESTAMP` | Set via `@Builder.Default = LocalDateTime.now()` |
| `completed` | TINYINT(1) / BOOLEAN | — | `false` | Set to `true` on final level assessment pass |
| `completed_at` | DATETIME | YES | NULL | Timestamp when course was completed |

**Unique Constraint:** `(course_id, student_id)` — prevents duplicate enrollments at the database level.

> **Note:** `course_enrollments` has **no SQL migration file**. The table is purely Hibernate-managed and must pre-exist in the database (`spring.jpa.hibernate.ddl-auto=validate` validates the schema but does not create it). It was created historically when the schema was generated with `ddl-auto=update`.

### 4.2 Entity: `CourseEnrollment.java`

```java
@Entity
@Table(name = "course_enrollments", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"course_id", "student_id"})
})
public class CourseEnrollment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long enrollmentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Builder.Default
    private LocalDateTime enrolledAt = LocalDateTime.now();

    @Builder.Default
    private Boolean completed = false;

    private LocalDateTime completedAt;
}
```

### 4.3 Related Entities

#### Course (`courses` table)
- `courseId` — INTEGER PK
- `title`, `description`, `category`, `thumbnail`
- `instructor` — `@ManyToOne → User` on `instructor_id` (NOT NULL)
- `createdAt`

#### User / Student (`users` table)
- `userId` — INTEGER PK
- `fullName`, `email`, `role` (`STUDENT`/`INSTRUCTOR`/`ADMIN`)
- Academic fields: `rollNumber`, `program`, `year`, `semester`, `department`
- `accountStatus`, `avatarUrl`, etc.

#### CourseLevel (`course_levels` table) — V037 migration
- `levelId` — BIGINT PK
- `courseId` — FK → `courses(course_id)` ON DELETE CASCADE
- `levelNumber` — UNIQUE per course
- `title`, `description`, `status` (`DRAFT`/`PUBLISHED`)
- Config: `passMarks` (default 60), `attemptLimit`, `requiresApproval`, `quizPassPercent`

#### LevelProgress (`level_progress` table) — V037 migration
- `id` — BIGINT PK
- `levelId` — FK → `course_levels(level_id)` ON DELETE CASCADE
- `studentId` — FK → `users(user_id)` ON DELETE CASCADE
- `courseId` — FK → `courses(course_id)` ON DELETE CASCADE
- `learningStatus` — enum: `NOT_STARTED`/`IN_PROGRESS`/`COMPLETED`
- `quizStatus` — enum: `LOCKED`/`AVAILABLE`/`IN_PROGRESS`/`PASSED`/`FAILED`/`ATTEMPTS_EXHAUSTED`
- `assessmentStatus` — enum: `LOCKED`/`ELIGIBLE`/`BOOKING_REQUIRED`/`BOOKED`/`IN_PROGRESS`/`SUBMITTED`/`EVALUATING`/`PASSED`/`FAILED`/`TERMINATED`/`EXPIRED`
- `levelStatus` — enum: `LOCKED`/`AVAILABLE`/`IN_PROGRESS`/`COMPLETED`/`FAILED`/`REATTEMPT_REQUIRED`
- `overallStatus` — enum: `NOT_STARTED`/`IN_PROGRESS`/`COMPLETED`
- `createdAt`, `updatedAt`, `completedAt`

### 4.4 Relationship Diagram

```
┌─────────────────────┐        ┌──────────────────────┐
│       users         │        │       courses        │
│  (user_id PK)       │        │  (course_id PK)      │
│  role='STUDENT'     │        │  instructor_id FK    │
│  full_name, email   │        │  title, category     │
└────────┬────────────┘        └─────┬──────┬─────────┘
         │                           │      │
         │ 1:N (student)             │ 1:N (course)
         │                           │      │
         └─────────┬─────────────┐   │      │
                   │             │   │      │
         ┌─────────▼──────┐      │   │      │
         │ course_        │      │   │      │
         │ enrollments    │      │   │      │
         │ ───────────────│      │   │      │
         │ enrollment_id  │      │   │      │
         │ course_id  FK  │◄─────┘  │      │
         │ student_id FK  │◄────────┘      │
         │ enrolled_at    │               │
         │ completed      │               │
         │ completed_at   │               │
         └────────────────┘               │
                                          │
                             ┌────────────▼──────────┐
                             │    course_levels      │
                             │  (level_id PK)        │
                             │  course_id FK         │
                             │  level_number, title  │
                             │  status, pass_marks   │
                             └────────────┬──────────┘
                                          │ 1:N
                                          │
                             ┌────────────▼──────────┐
                             │    level_progress     │
                             │  (id PK)              │
                             │  level_id FK          │
                             │  student_id FK        │
                             │  course_id FK         │
                             │  learning/quiz/       │
                             │  assessment/level/    │
                             │  overall status       │
                             └───────────────────────┘
```

---

## 5. Role-Based Functionality Matrix

| Capability | ADMIN | INSTRUCTOR | STUDENT |
|---|---|---|---|
| View all enrollments for a course | ✅ | ❌ (no admin endpoint access) | ❌ |
| Enroll any student into any course | ✅ | ❌ | ❌ |
| Unenroll any student from a course | ✅ | ❌ | ❌ |
| View level-wise enrollment summary | ✅ | ❌ | ❌ |
| View per-level student progress | ✅ | ❌ | ❌ |
| Self-enroll into a course | ❌ | ❌ | ✅ |
| Self-unenroll from a course | ❌ | ❌ | ✅ |
| View own enrollments | ❌ | ❌ | ✅ |
| View all published courses with enrollment status | ❌ | ❌ | ✅ |
| View enrolled courses with progress | ❌ | ❌ | ✅ |
| View student progress per owned course | ❌ | ✅ (via `InstructorLevelController` too) | ❌ |
| View dashboard enrollment stats | ✅ | ✅ (per owned courses) | ❌ |
| View personal learning/achievement dashboards | ❌ (non-student returns "not available") | ❌ | ✅ |

---

## 6. Admin Student Management Page (UI Deep-Dive)

**File:** `frontend/src/pages/Admin/StudentManagementPage.jsx` (new, replaces the legacy `EnrollmentManagementPage.jsx`)
**Route:** `/admin/student-management`, plus nested `/admin/student-management/:studentId` and `/admin/student-management/:studentId/courses/:courseId`
**Nav Item:** `AdminLayout.jsx` line 18 — `{ icon: GraduationCap, label: 'Student Management', path: '/admin/student-management' }`
**Legacy redirect:** `/admin/enrollments` → `Navigate` to `/admin/student-management`

### 6.1 State Management & Navigation

Drill-down is **URL-driven** (`useParams` `studentId`/`courseId`), so every view is stable across refresh:

| Param | Drill level | Rendered view |
|---|---|---|
| (none) | 1 — Students | `StudentsList` |
| `:studentId` | 2 — Courses | `StudentCourses` |
| `:studentId + :courseId` | 3 — Levels | `CourseLevels` |

Navigation helpers `toStudent(sid)` / `toLevels(sid, cid)` push the next URL via `useNavigate`. The page entry renders the deepest visible view (List default).

### 6.2 React Query Keys

| Query Key | Service | Enabled When | Purpose |
|---|---|---|---|
| `['admin-students', {page,size,search,courseId,levelId,status}]` | `getStudents` | list view | Server-paginated + filtered student table |
| `['admin-student', studentId]` | `getStudentDetail` | `studentId && !courseId` | Summary + enrollment count |
| `['admin-student-courses', studentId]` | `getStudentCourses` | `studentId && !courseId` | Enrolled courses with cleared/blocked counts |
| `['admin-student-course-levels', studentId, courseId]` | `getStudentCourseLevels` | `courseId && studentId` | Per-level canonical statuses + history |
| `['admin-course-levels', courseId]` | `getCourseLevels` | `courseId` | (inherited helper, course selector) |

### 6.3 Mutations

| Mutation | Service | On-Success Refetches |
|---|---|---|
| `overrideMutation` | `setStudentLevelStatus(studentId, courseId, levelId, status, reason)` | re-query `getStudentCourseLevels` + `getStudentCourses`; calls `progressionService.reconcileCourseCompletion` server-side |
| `enrollMutation` / `unenrollMutation` | `enrollStudent` / `unenrollStudent` | Students list + courses list |

### 6.4 Three Views

#### StudentsList (default)
- **Hero `PageHeader`** — `GraduationCap` icon, "Students" title, "Manage enrolled students and their level progression" subtitle, Refresh action.
- **Filter toolbar** — search (name/email), course `<select>`, status `<select>` (All/CLEARED/NOT_CLEARED/BLOCKED), server-driven pagination footer (`page/size/search/courseId/levelId/status` query params — never `getAllUsers`).
- **Table** — Avatar + name + roll/program, email, department, enrolled/completed course counts, Active/Inactive Badge, "View Courses" button.

#### StudentCourses (`:studentId`)
- **Header** — back link (ArrowLeft "Students"), student name + email, enrolled count.
- **Course cards/rows** — title + Completed/Active Badge, levels / cleared / blocked counts, stacked progress bar, "View Levels" button.

#### CourseLevels (`:studentId + :courseId`)
- **Header** — breadcrumb back (student → course), course title, Student-strip with canonical-override picker.
- **Level table** — Level number + title, **canonical** status Badge (CLEARED emerald / NOT_CLEARED amber / BLOCKED red), operational chip row (learning/quiz/assessment), `locked` accessibility indicator, completedAt.
- **Override dialog** — status `<select>` (CLEARED / NOT_CLEARED / BLOCKED) + required **reason** textarea, confirmed via `ConfirmDialog` (writes `ADMIN` source audit row + full cascade).
- **History card** — `student_level_status_history` table (previous→new status, changeSource Badge, changedBy name, reason, timestamp).

### 6.5 Management Actions

- **Override status:** Open dialog on a level, choose a canonical status + reason → `setStudentLevelStatus` → toast + refetch. Returning `levels` + `history` re-renders the table and history card.
- **Enroll/Unenroll:** inherited from the legacy page's `enrollStudent`/`unenrollStudent` (enrollment membership unchanged).

### 6.6 Student-Facing Pages Using Enrollment

| Page | File | Query Keys | Enrollment API Used |
|---|---|---|---|
| **Available Courses** (grid) | `CourseListPage.jsx` | `['available-courses']` | `POST /courses/{id}/enroll` |
| **Course Overview** | `CourseOverviewPage.jsx` | `['my-enrollments']`, `['course-levels', courseId]` | `POST /courses/{courseId}/enroll`, `GET /courses/my-enrollments` |
| **My Courses** | `StudentMyCoursesPage.jsx` | `['my-courses']` | `GET /student/my-courses` (enrollment-derived) |

---

## 7. Backend API Reference

### 7.1 Admin Enrollment Endpoints

All require `hasRole('ADMIN')` via `@PreAuthorize("hasRole('ADMIN')")` on `AdminController` **and** the `SecurityConfig` `/api/admin/**` rule.

#### GET `/api/admin/courses/{courseId}/enrollments`
Lists all enrollments for a course.

- **Params:** `courseId` (path, INTEGER)
- **Returns:** `List<CourseEnrollment>` — direct entity serialization (includes `course`, `student` lazy objects resolved by Jackson)
- **Errors:** none (empty list if course has no enrollments)
- **Frontend:** `getCourseEnrollments(courseId)`

#### POST `/api/admin/courses/{courseId}/enroll/{studentId}`
Enrolls a specific student into a course.

- **Params:** `courseId` (INTEGER), `studentId` (INTEGER)
- **Validation:**
  1. If `existsByCourse_CourseIdAndStudent_UserId` → **409** "Student already enrolled in this course"
  2. If course not found (`courseRepository.findById`) → **404** "Course not found"
  3. If student not found (`userRepository.findById`) → **404** "Student not found"
  4. If `student.getRole() != User.Role.STUDENT` → **400** "User must be a STUDENT"
- **Returns:** **201** CREATED with the saved `CourseEnrollment`
- **Side effects:** ⚠️ **Does NOT** call `initializeCourseProgress` (unlike the student self-enroll path)
- **Frontend:** `enrollStudent(courseId, studentId)`

#### DELETE `/api/admin/courses/{courseId}/enroll/{studentId}`
Unenrolls a student from a course.

- **Params:** `courseId` (INTEGER), `studentId` (INTEGER)
- **Validation:** If no enrollment → **404** "Enrollment not found"
- **Returns:** **200** `{"message":"Student unenrolled successfully"}`
- **Side effects:** Deletes the `CourseEnrollment` row only. **Does NOT** delete `level_progress` rows.
- **Frontend:** `unenrollStudent(courseId, studentId)`

#### GET `/api/admin/courses/{courseId}/level-summary`
Per-level enrollment counts and status distribution for a course.

- **Params:** `courseId` (INTEGER)
- **Returns:** `List<Map<String,Object>>`, one entry per level:
  ```
  {
    "levelId": 1,
    "levelNumber": 1,
    "title": "Introduction to Java",
    "status": "PUBLISHED",
    "totalStudents": 25,
    "completed": 10,
    "inProgress": 5,
    "locked": 8,
    "failed": 2
  }
  ```
- **Implementation:** For each level (`findByCourse_CourseIdOrderByLevelNumberAsc`), loads all progress rows (`findByLevel_LevelIdOrderByStudent_FullNameAsc`) and counts by `levelStatus`.
- **Frontend:** legacy — no active consumer (`getLevelWiseSummary` removed from `adminService.js`)

#### GET `/api/admin/courses/{courseId}/levels/{levelId}/level-enrollments`
Enrolled students for a specific level with full per-phase progress.

- **Params:** `courseId` (INTEGER), `levelId` (BIGINT)
- **Validation:**
  1. Level not found → **404** "Level not found"
  2. Level `getCourse().getCourseId()` doesn't match `courseId` → **404** "Level not found in this course"
- **Returns:** `List<Map<String,Object>>`:
  ```
  {
    "userId": 46,
    "fullName": "Aarav Sharma",
    "email": "aarav.sharma@example.com",
    "levelStatus": "IN_PROGRESS",
    "learningStatus": "COMPLETED",
    "quizStatus": "PASSED",
    "assessmentStatus": "ELIGIBLE",
    "overallStatus": "IN_PROGRESS",
    "completedAt": null,
    "updatedAt": "2026-08-21T10:30:00"
  }
  ```
- **Frontend:** legacy — no active consumer (`getLevelEnrollments` removed from `adminService.js`)

#### GET `/api/admin/dashboard/stats`
Returns `totalEnrollments` = `courseEnrollmentRepository.count()` alongside other dashboard stats.

### 7.1-A Student Management & Progression Endpoints

Implemented in `AdminController` (before the System Settings block) via `AdminStudentManagementService`, all `hasRole('ADMIN')` (inherited from `/api/admin/**` SecurityConfig rule).

#### GET `/api/admin/students`
Paginated, filtered student list. **Server-side pagination** — never pulls the whole population.

- **Query params:** `page` (default 0), `size` (default 25, max 100), `search` (name/email), `courseId`, `levelId`, `status` (`CLEARED`/`NOT_CLEARED`/`BLOCKED`)
- **Where clause params passed through:** `courseId`, `levelId`, `status` (`addCourseContextFilter`) and `page/size` — even `null` values are passed so the query always uses the optimized single-query path
- **Returns:** Spring `Page<Map<String,Object>>` — `content` rows with `userId`, `fullName`, `email`, `rollNumber`, `program`, `year`, `semester`, `department`, `active`, `enrolledCourseCount`, `completedCourseCount`
- **Implementation:** `UserRepository.findStudentsFiltered` (JPQL with optional course/level/status joins) + `toStudentSummary`

#### GET `/api/admin/students/{studentId}`
Single-student summary: base fields + `enrollments[]` (course title, total/cleared levels, progress %) + `progressHistory[]` (full status-change audit).

#### GET `/api/admin/students/{studentId}/courses`
Enrolled courses drill-down for one student.

- **Returns:** `[{ courseId, courseTitle, enrolledAt, completed, completedAt, totalLevels, clearedLevels, blockedLevels, progressPercent }]`
- **Blocked levels** counted from `progress_status = BLOCKED` progress rows

#### GET `/api/admin/students/{studentId}/courses/{courseId}`
Single course summary (enrolled flag, level counts, progress %). 200 even when not enrolled (levels still viewable).

#### GET `/api/admin/students/{studentId}/courses/{courseId}/levels`
Per-level drill-down.

- **Returns (Map wrapper):**
  ```
  {
    "studentId": 22550, "courseId": 255, "courseTitle": "...",
    "levels": [ { "levelId", "levelNumber", "title", "status",
                  "progressStatus", "learningStatus", "quizStatus",
                  "assessmentStatus", "levelStatus", "locked", "completedAt" } ],
    "history": [ { "historyId", "courseId", "courseTitle", "levelId", "levelNumber",
                   "previousStatus", "newStatus", "changeSource", "changedBy", "reason", "createdAt" } ]
  }
  ```
- `locked` = `!progressionService.isLevelAccessible(...)` — BLOCKED levels report `locked: true` (access gated)

#### PATCH `/api/admin/students/{studentId}/courses/{courseId}/levels/{levelId}/status`
Manual **canonical** status override (ADMIN source).

- **Body:** `{ "status": "CLEARED|NOT_CLEARED|BLOCKED", "reason": "required" }`
- **Validation:** student exists & is STUDENT; level exists & belongs to `courseId`; status valid; reason required
- **Behavior:** ensures a progress row exists → `StudentProgressionService.transitionStatus` (validated transitions, immutable AUDIT row) → `reconcileCourseCompletion` (derive/clear `course_enrollments.completed`)
- **Returns:** `{ studentId, courseId, levelId, status, reason, levels[], history[] }`
- **Note:** `markBlocked` rejects the ASSESSMENT change source — only PROCTORING (instructor KEEP_BLOCKED review) or ADMIN may BLOCK

### 7.2 Student Self-Enrollment Endpoints

#### POST `/api/courses/{courseId}/enroll` — Student Self-Enroll
- **Security:** `hasRole("STUDENT")` (SecurityConfig line 87, must be placed BEFORE generic `/api/courses/**` rules)
- **Validation:**
  1. Student resolved from JWT email → **401** if not found
  2. `getRole() != STUDENT` → **403** "Only students can enroll"
  3. Already enrolled → **409** "Already enrolled"
  4. Course not found → **404** (via `courseService.getCourseById`)
- **Side effects:**
  1. Saves `CourseEnrollment` (201 CREATED)
  2. **If course has levels** (`countByCourse_CourseId > 0`): calls `levelProgressionService.initializeCourseProgress(courseId, studentId)`
- **Returns:** **201** CREATED with saved `CourseEnrollment`

#### DELETE `/api/courses/{courseId}/enroll` — Student Self-Unenroll
- **Security:** `hasRole("STUDENT")`
- **Validation:** Not enrolled → **404** "Not enrolled"
- **Returns:** **200** `"Unenrolled successfully"`

#### GET `/api/courses/my-enrollments`
- **Security:** `hasRole("STUDENT")`
- **Returns:** `List<CourseEnrollment>` for the current student
- **Frontend consumers:** `CourseOverviewPage.jsx` (query key `['my-enrollments']`)

### 7.3 Student Level Endpoints (Enrollment-Aware)

These build on the enrollment record:

#### GET `/api/student/available-courses`
Lists all courses with:
- `enrolled` (boolean) — derived from `courseEnrollmentRepository.findByStudent_UserId()`
- `totalLevels` — count of PUBLISHED levels only
- `enrollmentStatus` — `"REGISTERED"` or `"NOT_REGISTERED"`
- When enrolled: `enrolledAt`, `completedLevels`, `progressPercent`, `currentLevelNumber`, `currentLevelTitle`, `levels[]` (per-level summaries via `toLevelSummary`)

#### GET `/api/student/my-courses`
Lists only enrolled courses (from `courseEnrollmentRepository.findByStudent_UserId`):
- `enrollmentStatus` — `"COMPLETED"` or `"IN_PROGRESS"` based on `enrollment.getCompleted()`
- `enrolledAt`, `totalLevels`, `completedLevels`, `progressPercent`
- `levels[]` — per-level `LevelSummary` (levelId, levelNumber, title, description, levelStatus, learningStatus, quizStatus, assessmentStatus, nextAction, completedAt)

#### GET `/api/student/levels/{levelId}/assessment` (Level Dashboard)
- **Gate:** `existsByCourse_CourseIdAndStudent_UserId` → **403** "You are not enrolled in this course"
- Returns full progress dashboard (statuses, nextAction, passMarks, attemptLimit, assessmentId, lastScore, etc.)

#### GET `/api/student/courses/{courseId}` (Course Dashboard)
- **Gate:** same enrollment check → **403** "You are not enrolled in this course"
- Returns `totalLevels`, `completedLevels`, `progressPercent`, `courseCompleted`, `levels[]`

---

## 8. Frontend Service Layer

**File:** `frontend/src/features/admin/adminService.js`

```js
// ─── Student Management (canonical progression) ─────────────

export const getStudents = async (params) => {
  const response = await api.get('/admin/students', { params });
  return response.data;                                 // Page { content:[...], totalElements, ... }
};

export const getStudentDetail = async (studentId) => {
  const response = await api.get(`/admin/students/${studentId}`);
  return response.data;
};

export const getStudentCourses = async (studentId) => {
  const response = await api.get(`/admin/students/${studentId}/courses`);
  return response.data;
};

export const getStudentCourse = async (studentId, courseId) => {
  const response = await api.get(`/admin/students/${studentId}/courses/${courseId}`);
  return response.data;
};

export const getStudentCourseLevels = async (studentId, courseId) => {
  const response = await api.get(`/admin/students/${studentId}/courses/${courseId}/levels`);
  return response.data;                                 // { courseTitle, levels, history }
};

export const setStudentLevelStatus = async (studentId, courseId, levelId, payload) => {
  const response = await api.patch(`/admin/students/${studentId}/courses/${courseId}/levels/${levelId}/status`, payload);
  return response.data;
};

// ─── Enrollment membership (legacy, unchanged) ──────────────

export const getCourseEnrollments = async (courseId) => {
  const response = await api.get(`/admin/courses/${courseId}/enrollments`);
  return response.data;
};

export const enrollStudent = async (courseId, studentId) => {
  const response = await api.post(`/admin/courses/${courseId}/enroll/${studentId}`);
  return response.data;
};

export const unenrollStudent = async (courseId, studentId) => {
  const response = await api.delete(`/admin/courses/${courseId}/enroll/${studentId}`);
  return response.data;
};
```

**API path convention:** The axios instance uses `baseURL = '/assessment/api'` (nginx rewrites to `/api/*`). Service functions use paths WITHOUT an extra `/api` prefix.

> **Removed:** `getAllUsers` (no more fetch-all-users for enrollment UI), `getLevelWiseSummary`, `getLevelEnrollments` (replaced by the student-management API).

---

## 9. Data Flow Diagrams

### 9.1 Admin Enrollment

```
 Admin clicks "Enroll" button
        │
        ▼
┌─ enrollStudent(courseId, studentId) ──────────────────────────────┐
│  POST /assessment/api/admin/courses/{courseId}/enroll/{studentId} │
└───────────────────────────┬───────────────────────────────────────┘
                            │  (nginx rewrites → /api/...)
                            ▼
                  AdminController.enrollStudent()
                            │
                            ├── existsByCourse_CourseIdAndStudent_UserId? → 409
                            ├── courseRepository.findById → 404 if missing
                            ├── userRepository.findById → 404 if missing
                            ├── student.getRole() != STUDENT → 400
                            │
                            ▼
                     CourseEnrollment.builder() + save
                            │
                            ▼
               201 CREATED + CourseEnrollment JSON
                            │
                            ▼
                refetchCourseEnrollments()
                invalidateQueries(['admin-level-summary'])
                toast.success('Student enrolled')
```

### 9.2 Student Self-Enrollment

```
 Student clicks "Register/Enroll" on course card
        │
        ▼
┌─ api.post('/courses/{id}/enroll') ────────────────────────────────┐
└───────────────────────────┬───────────────────────────────────────┘
                            ▼
                     CourseController.enrollMe()
                            │
                            ├── role != STUDENT → 403
                            ├── exists... → 409 "Already enrolled"
                            ├── courseService.getCourseById → 404
                            │
                            ▼
                     save(CourseEnrollment)
                            │
                            ├── countByCourse_CourseId > 0 ?
                            │       │
                            │       ▼
                            │  initializeCourseProgress(courseId, studentId)
                            │  creates level_progress rows:
                            │    level 1 → AVAILABLE
                            │    levels 2..N → LOCKED
                            │
                            ▼
                   201 CREATED
                            │
                            ▼
          invalidateQueries(['available-courses'])
          invalidateQueries(['my-courses'])
          invalidateQueries(['my-enrollments'])
          toast.success('Enrolled successfully!')
```

### 9.3 Level Drill-Down (Admin Page)

```
 ?courseId=1
        │
        ▼
 load ['admin-enrollments', 1]  →  Enrolled Students table
 load ['admin-level-summary', 1] → Level-wise Progress list
        │
        ▼ (Admin clicks a level row)
 ?courseId=1&levelId=101
        │
        ▼
 load ['admin-course-levels', 1]      → breadcrumb level name
 load ['admin-level-enrollments',1,101] → Students-at-Level table
```

---

## 10. Business Rules & Validation

### 10.1 Enrollment Validation Rules

| Rule | Enforcement Point | HTTP Status | Message |
|---|---|---|---|
| Duplicate enrollment | Repository `existsByCourse_CourseIdAndStudent_UserId` | 409 CONFLICT | "Student already enrolled in this course" (admin) / "Already enrolled" (student) |
| Course must exist | `courseRepository.findById` / `courseService.getCourseById` | 404 NOT_FOUND | "Course not found" |
| Student must exist | `userRepository.findById` | 404 NOT_FOUND | "Student not found" |
| Role must be STUDENT | `student.getRole() != User.Role.STUDENT` | 400 (admin) / 403 (self) | "User must be a STUDENT" / "Only students can enroll" |
| Enrollment must exist for unenroll | `findByCourse_CourseIdAndStudent_UserId` | 404 NOT_FOUND | "Enrollment not found" / "Not enrolled" |

### 10.2 Level Progression Initialization (on self-enrollment)

`LevelProgressionService.initializeCourseProgress(courseId, studentId)`:

1. Loads all levels for the course ordered by `levelNumber` ascending.
2. If no levels → returns early (no-op).
3. For each level at index `i`:
   - If an existing `LevelProgress` row exists for `(levelId, studentId)` → skip (idempotent).
   - Otherwise create a new row:
     - `learningStatus` = `NOT_STARTED`
     - `quizStatus` = `LOCKED`
     - `assessmentStatus` = `LOCKED`
     - `levelStatus` = `AVAILABLE` if `i == 0` (first level), else `LOCKED`
     - `overallStatus` = `NOT_STARTED`

### 10.3 Course Completion Rule

`LevelProgressionService.evaluateLevelAssessment(studentId, levelId, passed)`:

- **When `passed == true`** on the **final level** (no next level exists for the course):
  ```
  enrollment.completed = true
  enrollment.completedAt = now
  ```
- The `AssessmentService.finishAssessment` path also marks completion (lines 3032–3036) for assessments that bypass the level-progression evaluation.

---

## 11. Integrations & Downstream Consumers

The `course_enrollments` table is consumed by **18 production Java classes** (source of truth for authorization and progress):

| Consumer | File | Usage |
|---|---|---|
| **AuthZ** | `AuthorizationPolicyService.java` | `assertCourseAccess(courseId, username)` → gate for lesson/module/quiz reads |
| **Booking** | `BookingEngine.java` (line 401) | `existsByCourse_CourseIdAndStudent_UserId` → student must be enrolled before booking a slot |
| **Linux env** | `LinuxEnvironmentService.java` (line 357) | Enrollment gate before starting a student Linux environment |
| **Assessment** | `AssessmentService.java` (lines 1491, 2465, 2552, 2676, 2793) | Enrollment gate for question access, submission, finish, results |
| **Assessment** | `AssessmentService.java` (lines 3032–3036) | Marks enrollment completed on assessment pass |
| **Level progress** | `LevelProgressionService.java` | Reads/writes enrollment.completed |
| **Course delete** | `CourseService.java` (line 128) | `deleteByCourse_CourseId` cascade cleanup |
| **User delete** | `AdminController.java` (line 149) | `deleteByStudent_UserId` cascade cleanup |
| **Student levels** | `StudentLevelController.java` | `findByStudent_UserId` for available/my-courses |
| **Instructor stats** | `InstructorController.java` | `countByCourse_CourseId` + student distinct counts |
| **Instructor progress** | `InstructorLevelController.java` (line 114) | `findByCourse_CourseId` for student-progress view |
| **Profile** | `ProfileController.java` (lines 384–386, 499–500) | Learning dashboard enrolled/completed counts |
| **Student self-service** | `CourseController.java` | Self-enroll/unenroll/my-enrollments |

### 11.1 Frontend Consumers

| Page | File | Query Keys | Purpose |
|---|---|---|---|
| `StudentManagementPage` | Admin | `['admin-students',…]`, `['admin-student',…]`, `['admin-student-courses',…]`, `['admin-student-course-levels',…]` | Student drill-down + canonical override |
| `CourseListPage` | Student | `['available-courses']` | Course grid + register |
| `CourseOverviewPage` | Student | `['my-enrollments']`, `['course-levels', courseId]` | Course detail + register/go-to-my-courses |
| `StudentMyCoursesPage` | Student | `['my-courses']` | Enrolled courses list with level progress |
| `StudentDashboard` | Student | `['my-enrollments']` | Continue Learning progress bars |

---

## 12. Security & Authorization

### 12.1 SecurityConfig Route Rules

```java
// Student enrollment — must come before generic /api/courses/** rules
.requestMatchers(HttpMethod.POST, "/api/courses/*/enroll").hasRole("STUDENT")
.requestMatchers(HttpMethod.DELETE, "/api/courses/*/enroll").hasRole("STUDENT")
.requestMatchers(HttpMethod.GET, "/api/courses/my-enrollments").hasRole("STUDENT")

// Level-wise student learning & progression APIs — STUDENT only
.requestMatchers("/api/student/**").hasRole("STUDENT")

// Generic course rules
.requestMatchers(HttpMethod.POST, "/api/courses").hasRole("ADMIN")          // create course
.requestMatchers(HttpMethod.POST, "/api/courses/**").hasAnyRole("INSTRUCTOR", "ADMIN")
.requestMatchers(HttpMethod.PUT, "/api/courses/**").hasAnyRole("INSTRUCTOR", "ADMIN")
.requestMatchers(HttpMethod.DELETE, "/api/courses/**").hasAnyRole("INSTRUCTOR", "ADMIN")

// Admin controller
.requestMatchers("/api/admin/**").hasRole("ADMIN")
```

**Critical ordering:** The student-enrollment rules **must** appear before the generic `/api/courses/**` rules, otherwise `POST /api/courses/{id}/enroll` would match the INSTRUCTOR/ADMIN generic rule first and 403 for students.

### 12.2 Authorization Cascade

1. **Route level** — SecurityConfig role check (ADMIN/INSTRUCTOR/STUDENT).
2. **Controller level** — `@PreAuthorize("hasRole('ADMIN')")` on `AdminController`.
3. **Service level** — `AuthorizationPolicyService.assertCourseAccess` / `assertCourseOwner` for instructor-scoped operations.

### 12.3 Owner-Gating (Instructor)

The `InstructorLevelController` `/api/instructor/courses/{courseId}/student-progress` calls:
```java
authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());
```
This ensures an instructor can only see progress for courses they own (or is ADMIN).

---

## 13. Cascade & Cleanup Behavior

### 13.1 User Deletion (`AdminController.deleteUser`)

When an Admin deletes a user, the cascade order (must be FK-safe) is:

```
refresh_tokens → quiz_attempts → lesson_progress → practice_submissions
→ course_enrollments (deleteByStudent_UserId)     ← THIS TABLE
→ assessment_submissions → assessment_results → assessment_slots
→ proctoring_violations → proctoring_sessions → instructor_type_assignments
→ course.instructor → assessment.instructor → userRepository.deleteById
```

`student_level_status_history` cleans itself via FK `ON DELETE CASCADE` from both `users` (student_id, changed_by=SET NULL) and `courses` (course_id), so no manual delete is required.

### 13.2 Course Deletion (`CourseService.deleteCourse`)

```
assessments/quizzes/question bank cleanup → course_enrollments (deleteByCourse_CourseId) → course row
```

### 13.3 Enrollment Row Deletion (Admin unenroll / Student unenroll)

Only the `CourseEnrollment` row itself is deleted:
- `level_progress` rows are **NOT** deleted
- `assessment_slots`, `assessment_submissions`, `assessment_results`, `proctoring_sessions` **are NOT** deleted
- Bookings from other system consumers remain intact

---

## 14. Edge Cases & Known Behaviors

### 14.1 Admin Enrollment ≠ Level Progression Initialization

**Behavior:** The Admin enrollment endpoint (`POST /api/admin/courses/{courseId}/enroll/{studentId}`) creates the `course_enrollments` row but **does not** call `initializeCourseProgress`. The student self-enroll path does.

**Impact:** An admin-enrolled student may have a `CourseEnrollment` row but **no `level_progress` rows**. The new Student Management UI handles this explicitly — `getStudentCourseLevels` renders missing progress rows as canonical `NOT_CLEARED` + operational `LOCKED`, and `ensureProgressRow()` creates a real row when an admin override is applied, so the two enrollment paths converge on override.

### 14.2 Unenroll Does Not Clean Downstream Data

Unenrolling a student (via Admin or self-service) only deletes the `CourseEnrollment` row. All downstream records (level_progress, assessments, results, bookings, proctor sessions) are preserved. This is by design ("Their progress data will be preserved" per the UI confirmation text), but means:
- A re-enrolled student inherits their prior `level_progress` state.
- The student may still appear in the instructor's `student-progress` view until the enrollment is recreated or the course is cleaned.

### 14.3 Unique Constraint Guards Duplicates

The DB-level unique `(course_id, student_id)` plus the service-level `existsByCourse_CourseIdAndStudent_UserId` check provide defense-in-depth against duplicate enrollment (409 on re-enroll).

### 14.4 Level Progress Idempotency

`initializeCourseProgress` skips level rows that already exist (`existsByLevel_LevelIdAndStudent_UserId`), so re-running the initialization (e.g., if a student self-enrolls twice across retries) is safe.

### 14.5 Toast Error Handling

Frontend mutations default to `toast.error(err.response?.data?.message)` for backend error messages. Backend messages (e.g., "Student already enrolled in this course", "reason is required") surface verbatim to the Admin UI.

### 14.6 Canonical Progression Status Model (Option A)

`level_progress.progress_status` is the **single canonical** decision: `CLEARED` / `NOT_CLEARED` / `BLOCKED`. The five operational enums (`learningStatus`, `quizStatus`, `assessmentStatus`, `levelStatus`, `overallStatus`) remain per-phase/dashboard state; `LOCKED`/`AVAILABLE` accessibility is **derived** (`isLevelAccessible`) and never persisted in `progress_status`.

| Writable transitions | From → To | Sources |
|---|---|---|
| Pass assessment | `* → CLEARED` | ASSESSMENT |
| Fail / termination / invalidation (if not already CLEARED) | `* → NOT_CLEARED` | ASSESSMENT |
| Instructor KEEP_BLOCKED review | `* → BLOCKED` | PROCTORING (never auto-blocked by a raw violation) |
| Instructor ALLOW_REATTEMPT | `BLOCKED → NOT_CLEARED` | PROCTORING |
| Manual admin override | any → CLEARED/NOT_CLEARED/BLOCKED | ADMIN (reason required) |
| Enrollment init / default | — → NOT_CLEARED | SYSTEM |

Every transition writes an append-only row in `student_level_status_history` (source + changedBy + reason + prev→new). `BLOCKED` levels are gated in `LevelProgressionService` (`isAssessmentEligible` → false, `getAccessibleProgress` / `assertLevelContentAccessible` → FORBIDDEN) and report `locked: true` in the admin drill-down.

### 14.7 Course Completion Derived From Canonical Status

`StudentProgressionService.reconcileCourseCompletion` derives `course_enrollments.completed`/`completedAt` from **all** levels CLEARED (not from a single final-level pass), so admin overrides and proctoring blocks keep completion consistent in both directions.

---

## Appendix A — File Inventory

| Layer | Absolute Path | Lines |
|---|---|---|
| **Frontend Page** | `frontend/src/pages/Admin/StudentManagementPage.jsx` | new (replaces deleted `EnrollmentManagementPage.jsx`) |
| **Frontend Service** | `frontend/src/features/admin/adminService.js` (student-management block) | new |
| **Frontend Layout Nav** | `frontend/src/features/admin/AdminLayout.jsx` | 18 of 56 |
| **Frontend Routes** | `frontend/src/routes/AppRoutes.jsx` (student-management routes) | ~114–120 of 188 |
| **Frontend Student Page** | `frontend/src/pages/Student/CourseListPage.jsx` | 253 |
| **Frontend Student Page** | `frontend/src/pages/Student/CourseOverviewPage.jsx` | 212 |
| **Frontend Student Page** | `frontend/src/pages/Student/StudentMyCoursesPage.jsx` | 289 |
| **Backend Entity** | `backend/.../model/CourseEnrollment.java` | 36 |
| **Backend Model** | `backend/.../model/LevelProgress.java` (+ `progressStatus`, `ProgressStatus` enum) | ~115 |
| **Backend Model** | `backend/.../model/StudentLevelStatusHistory.java` (new, immutable audit) | new |
| **Backend Repository** | `backend/.../repository/CourseEnrollmentRepository.java` | 16 |
| **Backend Repository** | `backend/.../repository/LevelProgressRepository.java` | ~30 |
| **Backend Repository** | `backend/.../repository/StudentLevelStatusHistoryRepository.java` (new) | new |
| **Backend Repository** | `backend/.../repository/UserRepository.java` (+ `findStudents`/`findStudentsFiltered`) | ~70 |
| **Backend Controller** | `backend/.../controller/AdminController.java` (student-management block) | ~233–330 |
| **Backend Controller** | `backend/.../controller/CourseController.java` (self-enroll) | 256–304 of 305 |
| **Backend Controller** | `backend/.../controller/StudentLevelController.java` (enrollment-aware) | 77–200 of 658 |
| **Backend Controller** | `backend/.../controller/InstructorController.java` (stats) | 74 |
| **Backend Controller** | `backend/.../controller/InstructorLevelController.java` (progress) | 107–139 of 203 |
| **Backend Controller** | `backend/.../controller/ProfileController.java` (dashboards) | 375–402 of 565 |
| **Backend Service** | `backend/.../service/StudentProgressionService.java` (new — canonical writer) | new |
| **Backend Service** | `backend/.../service/AdminStudentManagementService.java` (new — admin drill-down) | new |
| **Backend Service** | `backend/.../service/LevelProgressionService.java` (init/progress + BLOCKED gates) | ~825 |
| **Backend Service** | `backend/.../service/AssessmentService.java` (canonical transitions on pass/fail/termination) | multiple |
| **Backend Service** | `backend/.../service/ProctoringService.java` (KEEP_BLOCKED → markBlocked, ALLOW_REATTEMPT → markNotCleared) | multiple |
| **Backend Security** | `backend/.../security/AuthorizationPolicyService.java` | 81 |
| **Backend Security** | `backend/.../config/SecurityConfig.java` (rules) | 86–96, 175 of 234 |
| **Backend Config** | `backend/.../config/SchemaMigrationConfig.java` (V058 guard) | ~378–410 |
| **Backend DTO** | `backend/.../dto/CourseWithLevelsResponse.java` | 46 |
| **DB Migration** | `sql/migrations/V058__progression_status_and_history.sql` | 55 |
| **DB Migration** | `sql/migrations/V037__create_level_wise_learning.sql` (level_progress + course_levels) | 123 |
