# Booking System — Complete Analysis

> **Document Version:** V040/V041 (current production)
> **Last Updated:** 2026-09-01
> **Scope:** Full-stack booking flow — Admin slot management, Student booking, Instructor monitoring, Assessment lifecycle, Proctoring, Results, Level Progression

---

## Table of Contents

1. [Architecture Overview](#1-architecture-overview)
2. [Database Schema & Entity Relationships](#2-database-schema--entity-relationships)
3. [Role-Based Access Control](#3-role-based-access-control)
4. [Complete Booking Flow (End-to-End)](#4-complete-booking-flow-end-to-end)
5. [Slot Lifecycle — AdminBookingSlot](#5-slot-lifecycle--adminbookingslot)
6. [Per-Student Booking Lifecycle — AssessmentSlot](#6-per-student-booking-lifecycle--assessmentslot)
7. [Assessment Attempt Lifecycle](#7-assessment-attempt-lifecycle)
8. [Assessment Status Lifecycle](#8-assessment-status-lifecycle)
9. [Timezone & Date/Time Handling](#9-timezone--datetime-handling)
10. [API Endpoints Reference](#10-api-endpoints-reference)
11. [Frontend Components & Pages](#11-frontend-components--pages)
12. [Business Logic Deep Dive](#12-business-logic-deep-dive)
13. [Scheduled Jobs & Sweeps](#13-scheduled-jobs--sweeps)
14. [Integrations & Dependencies](#14-integrations--dependencies)
15. [Validations & Edge Cases](#15-validations--edge-cases)
16. [Bugs, Issues & Hidden Problems](#16-bugs-issues--hidden-problems)
17. [Security Concerns](#17-security-concerns)
18. [Complete Flowchart](#18-complete-flowchart)
19. [Summary of Status Transitions](#19-summary-of-status-transitions)

---

## 1. Architecture Overview

The Booking System is a **two-tier** architecture:

```
┌─────────────────────────────────────────────────────────────────────┐
│  TIER 1: Admin-Managed Shared-Capacity Slots (V040/V041)           │
│  ─────────────────────────────────────────────────                 │
│  AdminBookingSlot (booking_slots table)                            │
│  • Admin creates/configures time windows with fixed capacity       │
│  • Scopes: COMMON (all courses) or COURSE (one course)             │
│  • opensAt: controls when students see/book the slot               │
│  • End time = server-computed (start + duration)                   │
├─────────────────────────────────────────────────────────────────────┤
│  TIER 2: Per-Student Assessment Slot (assessment_slots table)      │
│  ──────────────────────────────────────────────────                 │
│  AssessmentSlot — created when a student books                     │
│  • Links student → assessment → time window                        │
│  • Used by proctoring, attempts, results, level progression        │
│  • Unique constraint: (assessment_id, slot_date, slot_index,       │
│    student_id)                                                     │
└─────────────────────────────────────────────────────────────────────┘
```

**Key Design Decisions:**
- `AdminBookingSlot` is the **aggregate** the Admin manages (capacity, schedule)
- `AssessmentSlot` is the **per-student record** consumed by all downstream systems (proctoring, attempts, results)
- When a student books an admin slot, **both** records are created/updated in a single transaction
- Instructors no longer manage booking slots directly (removed in V040)

**Services Involved:**
| Service | Responsibility |
|---------|---------------|
| `BookingSlotService` | Admin slot CRUD, student booking, lifecycle sweep |
| `AssessmentService` | Per-student slot creation, attempts, start/finish, scoring |
| `ProctoringService` | Session management, AI monitoring, violations |
| `LevelProgressionService` | Level-gated booking eligibility, post-result progression |
| `LinuxEnvironmentService` | Container management for Linux assessments |
| `ExecutionSchedulerService` | Code execution pool management |
| `AuditLogService` | Audit trail for all booking/slot/attempt changes |

---

## 2. Database Schema & Entity Relationships

### Entity Relationship Diagram

```
┌──────────────────┐       ┌──────────────────┐       ┌──────────────────┐
│    Course         │       │  Assessment       │       │  AssessmentType  │
│──────────────────│1    N │──────────────────│ N   1 │──────────────────│
│ courseId (PK)     │◄──────│ courseId (FK)     │──────►│ typeId (PK)      │
│ title             │       │ assessmentId(PK)  │       │ name             │
│ instructor_id(FK) │       │ title             │       │ categoryId (FK)  │
│                   │       │ status            │       │ allowedCompilers │
│                   │       │ scheduledAt       │       └──────────────────┘
│                   │       │ durationMinutes   │
│                   │       │ totalSlots        │       ┌──────────────────┐
│                   │       │ capacityPerSlot   │       │AssessmentCategory│
│                   │       │ slotStartDate     │       │──────────────────│
│                   │       │ slotEndDate       │       │ categoryId (PK)  │
│                   │       │ slotStartHour     │       │ name             │
│                   │       │ slotEndHour       │       │ enabled          │
│                   │       │ bookedSlots       │       └──────────────────┘
│                   │       │ passMarks         │
│                   │       │ negativeMarking    │       ┌──────────────────┐
│                   │       │ questionCount     │       │  CourseLevel      │
│                   │       │ attemptLimit      │       │──────────────────│
│                   │       │ level_id (FK)     │◄──────│ levelId (PK)      │
│                   │       │ instructor_id(FK) │       │ courseId (FK)     │
└──────────────────┘       │ category_id (FK)  │       │ levelNumber      │
                           │ type_id (FK)      │       └──────────────────┘
                           └────────┬──────────┘
                                    │
                    ┌───────────────┼───────────────┐
                    │               │               │
                    ▼               ▼               ▼
          ┌──────────────┐ ┌──────────────┐ ┌──────────────┐
          │AssessmentSlot│ │AssessmentAttm│ │AssessmentQstn│
          │──────────────│ │──────────────│ │──────────────│
          │ slotId (PK)  │ │ attemptId(PK)│ │ questionId(PK│
          │ assessmentId │ │ assessmentId │ │ assessmentId │
          │ student_id   │ │ student_id   │ │ title        │
          │ slot_date    │ │ slot_id (FK) │ │ description  │
          │ slot_time    │ │ attemptNumber│ │ difficulty   │
          │ slot_index   │ │ status       │ │ optionsJson  │
          │ status       │ │ questionSetJ │ │ correctAnswer│
          │ bookedAt     │ │ deviceHash   │ │ marks        │
          └──────┬───────┘ │ sessionToken │ │ questionType │
                 │         │ deadlineAt   │ └──────────────┘
                 │         │ effectiveDlne│
                 │         │ result_id(FK)│
                 │         └──────┬───────┘
                 │                │
                 ▼                ▼
          ┌──────────────┐ ┌──────────────┐
          │  AdminBooking│ │AssessmentResu│
          │  Slot        │ │──────────────│
          │──────────────│ │ resultId(PK) │
          │bookingSlotId │ │ assessmentId │
          │ course_id(FK)│ │ student_id   │
          │ scope        │ │ attemptNumber│
          │ startDateTime│ │ totalScore   │
          │ opensAt      │ │ maxScore     │
          │ durationMins │ │ percentage   │
          │ endDateTime  │ │ published    │
          │ capacity     │ └──────────────┘
          │ bookedCount  │
          │ status       │ ┌──────────────┐
          └──────────────┘ │ProctoringSessn│
                           │──────────────│
                           │ sessionId(PK)│
                           │ assessmentId │
                           │ student_id   │
                           │ status       │
                           │ violationCt  │
                           └──────────────┘
```

### Key Tables

| Table | Purpose | Key Columns |
|-------|---------|-------------|
| `booking_slots` | Admin-managed time windows | `booking_slot_id`, `course_id`, `scope`, `start_datetime`, `opens_at`, `end_datetime`, `capacity`, `booked_count`, `status` |
| `assessment_slots` | Per-student booking records | `slot_id`, `assessment_id`, `student_id`, `slot_date`, `slot_time`, `slot_index`, `status`, `booked_at` |
| `assessment_attempts` | Immutable attempt lifecycle | `attempt_id`, `assessment_id`, `student_id`, `slot_id`, `attempt_number`, `status`, `question_set_json`, `device_hash`, `deadline_at`, `effective_deadline_at` |
| `assessments` | Assessment configuration | `assessment_id`, `course_id`, `level_id`, `status`, `scheduled_at`, `duration_minutes`, `slot_start_date`, `slot_end_date`, `slot_start_hour`, `slot_end_hour`, `total_slots`, `capacity_per_slot`, `attempt_limit`, `pass_marks` |
| `assessment_submissions` | Per-question answers | `submission_id`, `assessment_id`, `question_id`, `student_id`, `attempt_id`, `source_code`, `language`, `status`, `score` |
| `assessment_results` | Final scored results | `result_id`, `assessment_id`, `student_id`, `attempt_id`, `total_score`, `max_score`, `percentage`, `published` |
| `proctoring_sessions` | Live proctoring state | `session_id`, `assessment_id`, `student_id`, `status`, `violation_count` |
| `proctoring_violations` | Violation records | `violation_id`, `session_id`, `type`, `severity` |
| `time_extensions` | Deadline extensions | `id`, `attempt_id`, `slot_id`, `extension_minutes`, `original_deadline`, `new_deadline`, `reason`, `granted_by` |
| `level_progress` | Level progression state | `id`, `level_id`, `student_id`, `course_id`, `learning_status`, `quiz_status`, `assessment_status`, `level_status` |

### Unique Constraints

| Table | Constraint | Columns |
|-------|-----------|---------|
| `assessment_slots` | `uq_slot_student_window` | `(assessment_id, slot_date, slot_index, student_id)` |
| `assessment_attempts` | `uq_attempt` | `(assessment_id, student_id, attempt_number)` |
| `assessment_submissions` | (unique per attempt) | `(assessment_id, question_id, student_id, attempt_id)` |
| `level_progress` | `uq_level_progress` | `(level_id, student_id)` |

---

## 3. Role-Based Access Control

### Admin
- **Booking Slot Management:** Full CRUD on `AdminBookingSlot` via `/api/admin/booking-slots`
- **Assessment Management:** Can create/edit/delete assessments, override categories/types
- **Can create assessments on any course** (ownership assigned to course's instructor)
- **Can override instructor assignments** for assessment types

### Instructor
- **Assessment Management:** Full CRUD on assessments they own (`COURSE_CREATE`, `COURSE_EDIT` authorities)
- **Can book slots for students** via `createSlotBookingByInstructor` (same validation as student booking)
- **Can view/manage student allocations** (booked students page)
- **Can grant time extensions** (individual or slot-wide)
- **Cannot change category/type** of an assessment (admin only)

### Student
- **Can book slots** via two paths:
  1. Direct assessment booking: `POST /api/assessments/{id}/book` (legacy)
  2. Admin slot booking: `POST /api/booking-slots/{slotId}/book` (V040 primary path)
- **Can only see bookable slots** for courses they're enrolled in
- **Can only start exams** within their booked slot window
- **Can submit reattempt requests** when applicable

### Authorization Mechanisms
- `@PreAuthorize` annotations on controller methods
- `AuthorizationPolicyService` for runtime checks:
  - `assertCourseOwner(assessmentId, email)` — instructor owns the assessment
  - `assertAssessmentOwner(assessmentId, email)` — instructor owns the assessment
  - `assertCourseAccess(courseId, email)` — user is enrolled or is instructor/admin
  - `assertInstructorOrAdmin(user)` — role check
- Spring Security `UserDetails` from JWT token
- `@AuthenticationPrincipal UserDetails userDetails` on all endpoints

---

## 4. Complete Booking Flow (End-to-End)

### Flow A: Admin Slot → Student Book → Exam (Primary V040 Path)

```
ADMIN                          SYSTEM                         STUDENT
─────                          ──────                         ───────
1. Create booking slot ──► BookingSlotService.create()
   (POST /api/admin/          ├─ validateNew()
    booking-slots)             ├─ applyCourse() [server-computes endDateTime]
                               ├─ opensAt = startDateTime (default)
                               └─ save → AdminBookingSlot [ACTIVE]
                               
2. Slot becomes visible ◄──── BookingSlotService.listBookableForStudent()
   after opensAt               ├─ filters: status=ACTIVE, opensAt <= now
                               ├─ filters: scope=COURSE → enrolled check
                               └─ returns bookable slots list
                               
                                3. Student views assessment page
                                   GET /student/levels/{levelId}/assessment
                                   ├─ Returns: assessmentId, eligible, status
                                   └─ Triggers: getBookableSlots(courseId)
                               
                                4. Student clicks "Book a Slot" ◄─── modal opens
                                   ├── fetches bookable slots (polls every 15s)
                                   └── displays available slots with capacity
                               
                                5. Student clicks "Book Slot" on chosen slot
                                   POST /api/booking-slots/{slotId}/book?assessmentId=X
                                   └─ BookingSlotService.bookStudent()
                                       ├─ getForUpdateElseNotFound() [pessimistic lock]
                                       ├─ Validate: status=ACTIVE, opensAt <= now, endDateTime > now
                                       ├─ Validate: capacity > bookedCount
                                       ├─ Validate: scope matches assessment course
                                       ├─ AssessmentService.bookSlot(assessmentId, userId, request, authoritativeSlotDate=true)
                                       │   ├─ expireStaleBookings() — close previous no-shows
                                       │   ├─ checkAssessmentUnlock() — prerequisites
                                       │   │   ├─ Level-based: learning complete + quiz passed + ELIGIBLE status
                                       │   │   └─ Legacy: module quizzes passed (>=50%)
                                       │   ├─ Attempt limit check
                                       │   ├─ Active booking check (no duplicate active)
                                       │   ├─ Cross-assessment time overlap validation
                                       │   ├─ validateSlotSelection() — date in range, index valid, not past
                                       │   ├─ Window capacity check
                                       │   ├─ Create/update AssessmentSlot [BOOKED]
                                       │   ├─ createAttemptForBooking() → AssessmentAttempt [CREATED]
                                       │   └─ Update assessment.bookedSlots counter
                                       ├─ levelProgressionService.bookAssessment()
                                       │   └─ LevelProgress.assessmentStatus → BOOKED
                                       ├─ slot.bookedCount++
                                       └─ save → AdminBookingSlot
                                   
                                6. Student navigates to assessment guidelines
                                   GET /student/assessment/{id}/guidelines
                                   └─ Shows: duration, rules, proctoring policy, question count
                                   
                                7. Student accepts guidelines, clicks "Begin Setup"
                                   ──► navigates to /student/assessment/{id}/proctoring
                                   
                                8. Proctoring session initialized
                                   POST /api/proctoring/session/{assessmentId}/init
                                   └─ ProctoringService creates session [PENDING_APPROVAL]
                                   
                                9. Proctoring approved, student starts exam
                                   POST /api/assessments/{id}/start
                                   └─ AssessmentService.startExam()
                                       ├─ enforceSlotTimeOrProctoring() — must be in slot window
                                       ├─ bindAttemptAtStart() — CREATED → ELIGIBLE → STARTED
                                       │   ├─ Sets deviceHash, sessionTokenHash
                                       │   ├─ Freezes question set (first time only)
                                       │   └─ Sets startedAt timestamp
                                       └─ Returns: questions, deadline, proctoring policy
                                   
                                10. Student takes exam (runs code, saves MCQs, etc.)
                                    POST /api/assessments/run (code run)
                                    POST /api/assessments/submit (code submit)
                                    POST /api/assessments/{id}/questions/{qid}/mcq-answer (MCQ save)
                                    POST /api/assessments/{id}/questions/{qid}/script-answer (Linux)
                                    └─ All enforce slot window + startable attempt check
                                   
                                11. Student submits / timer expires / auto-submit
                                    POST /api/assessments/{id}/finish
                                    └─ AssessmentService.finishAssessment()
                                        ├─ enforceSlotTimeOrProctoring(+300s grace)
                                        ├─ Resolve current attempt
                                        ├─ Phase A (outside transaction):
                                        │   ├─ evaluateLinuxMarkedSheet() — docker exec (up to 120s)
                                        │   └─ scoreLatestSubmissions() — MCQ + coding scoring
                                        ├─ Phase B (atomic commit):
                                        │   ├─ slot → COMPLETED
                                        │   ├─ attempt → COMPLETED
                                        │   ├─ Create AssessmentResult
                                        │   ├─ Update LevelProgress (PASSED/FAILED)
                                        │   └─ If passed: mark course enrollment complete
                                        ├─ Cancel execution jobs
                                        └─ Stop Linux environment (best-effort)
                                   
                                12. Student views result
                                    GET /student/assessment/{id}/result
                                    └─ Shows: score, percentage, pass/fail, question details
```

### Flow B: Instructor Books for Student

```
INSTRUCTOR                     SYSTEM                         STUDENT
──────────                     ──────                         ───────
1. Navigate to booked students page
   GET /api/assessments/{id}/slots
   └─ Shows all student bookings with attempt counts
   
2. Book a slot for a student
   POST /api/assessments/{id}/slots
   ├─ createSlotBookingByInstructor()
   ├─ assertAssessmentOwner() check
   └─ Calls bookSlot() with same validations
```

### Flow C: Reattempt (After Failure)

```
STUDENT                        SYSTEM
──────                        ──────
1. Failed assessment → LevelAssessmentPage shows "Failed" state
   └─ If requiresApproval: show "Request Reattempt" form
   └─ If !requiresApproval: show "Book Reattempt Slot" button
   
2a. (Approval required) Submit reattempt request
    POST /student/levels/{levelId}/reattempt-request
    └─ Creates ReattemptRequest for instructor approval
    
2b. (No approval required) Book reattempt slot directly
    └─ Same booking flow as Flow A
    
3. (Instructor approves) ALLOW_REATTEMPT override
    └─ AssessmentService.allowReattemptInvalidation()
        ├─ Mark previous attempt: COMPLETED→INVALIDATED, or CREATED/ELIGIBLE/STARTED/IN_PROGRESS→ABANDONED
        ├─ Cancel old slot: → CANCELLED
        └─ Update bookedSlots counter
    └─ Student can now rebook (old attempt no longer counts against limit)
```

---

## 5. Slot Lifecycle — AdminBookingSlot

```
                    ┌──────────┐
         create()   │          │   generate()
        ──────────► │  ACTIVE  │ ◄────────────
                    │          │
                    └────┬─────┘
                         │
            ┌────────────┼────────────┐
            │            │            │
    expireClosedSlots()  │    delete()│ [bookedCount > 0]
    (hourly sweep)       │            │
            │            │     ┌──────▼──────┐
            ▼            │     │  ARCHIVED   │
     ┌──────────┐        │     └─────────────┘
     │ EXPIRED  │        │
     └──────────┘        │
                         │ delete() [bookedCount = 0]
                         ▼
                  Hard deleted
```

**Status Meanings:**

| Status | Meaning | Bookable? |
|--------|---------|-----------|
| `ACTIVE` | Slot window is open or future | ✅ Yes (if opensAt <= now and endDateTime > now) |
| `CLOSED` | Window ended (legacy) | ❌ No |
| `EXPIRED` | Hourly sweep marked as ended | ❌ No |
| `ARCHIVED` | Had bookings, archived instead of deleted | ❌ No |

---

## 6. Per-Student Booking Lifecycle — AssessmentSlot

```
                          ┌──────────┐
           bookSlot()     │          │
          ──────────►     │  BOOKED  │ ◄── reactivate (same window rebooking)
                          │          │
                          └────┬─────┘
                               │
               ┌───────────────┼───────────────┐
               │               │               │
    proctoring approved    instructor      student cancel
               │          manually        or sweep
               ▼          confirms            │
        ┌─────────────┐        │              │
        │ CONFIRMED   │        │              │
        └──────┬──────┘        │              │
               │               │              │
    student arrives            ▼              │
    (check-in)         ┌─────────────┐       │
               │       │  COMPLETED  │       │
               ▼       └─────────────┘       │
        ┌─────────────┐                      │
        │ CHECKED_IN  │                      │
        └──────┬──────┘                      │
               │                             │
    exam starts                              │
               ▼                             │
        ┌─────────────┐                      │
        │ IN_PROGRESS │                      │
        └──────┬──────┘                      │
               │                             │
    ┌──────────┼──────────┐                  │
    │          │          │                  │
    ▼          ▼          ▼                  ▼
┌────────┐ ┌────────┐ ┌──────────┐    ┌──────────┐
│COMPLETED│ │EXPIRED │ │CANCELLED │    │ REJECTED │
│(passed/ │ │(no-show)│ │          │    │          │
│ finished)│ │        │ │          │    │          │
└────────┘ └────────┘ └──────────┘    └──────────┘
```

**Status Meanings:**

| Status | Meaning | Counts Against Limit? |
|--------|---------|----------------------|
| `BOOKED` | Student has a reservation | Active (blocks new booking) |
| `CONFIRMED` | Proctoring session confirmed | Active |
| `CHECKED_IN` | Student arrived at exam | Active |
| `IN_PROGRESS` | Exam is live | Active |
| `COMPLETED` | Exam finished (with or without result) | Yes (attempt consumed) |
| `EXPIRED` | No-show (window ended without attendance) | Yes (attempt consumed) |
| `CANCELLED` | Cancelled by instructor/system | No (gate reopened) |
| `REJECTED` | Rejected by instructor | No |

**ACTIVE_SLOT_STATUSES** = `[BOOKED, CONFIRMED, CHECKED_IN, IN_PROGRESS]` — these block new bookings and count toward capacity.

---

## 7. Assessment Attempt Lifecycle

```
    ┌──────────┐
    │ CREATED  │  ← row created at booking time
    └────┬─────┘
         │ bindAttemptAtStart() / exam start
         ▼
    ┌──────────┐
    │ ELIGIBLE │  ← device hash captured, question set frozen
    └────┬─────┘
         │ bindAttemptSessionToken() / proctoring session started
         ▼
    ┌──────────┐
    │ STARTED  │  ← session token bound, exam officially live
    └────┬─────┘
         │ first code/MCQ save
         ▼
    ┌──────────────┐
    │  IN_PROGRESS │  ← student is actively working
    └────┬─────────┘
         │ finishAssessment() called
         ▼
    ┌──────────┐
    │ SUBMITTED│  ← all submissions received, scoring begins
    └────┬─────┘
         │ scoring complete
         ▼
    ┌────────────┐
    │ EVALUATING │  ← marked sheet running (up to 120s)
    └────┬───────┘
         │ result saved
         ▼
    ┌──────────┐
    │ COMPLETED│  ← terminal: result linked, level progression updated
    └──────────┘

    Terminal Branches (from any active state):
    ┌───────────┐     ┌────────────┐     ┌────────────┐
    │ ABANDONED │     │ TERMINATED │     │ INVALIDATED│
    └───────────┘     └────────────┘     └────────────┘
         ▲                  ▲                   ▲
         │                  │                   │
    instructor         proctoring          instructor
    override           auto-terminate      ALLOW_REATTEMPT
    (pre-start)        (violation limit)   override
    
    ┌──────────┐
    │ EXPIRED  │  ← no-show: window ended without attendance
    └──────────┘
```

**Status Meanings:**

| Status | Meaning | Can Submit Work? | Counts Against Limit? |
|--------|---------|-------------------|----------------------|
| `CREATED` | Row created at booking | No (not started) | No |
| `ELIGIBLE` | Ready to start | No (not started) | No |
| `STARTED` | Exam officially live | Yes (via enforceSlotTime) | No (until completed) |
| `IN_PROGRESS` | Student working | Yes | No |
| `SUBMITTED` | Finish called, scoring begins | **No** (submissions rejected) | Counted at finish |
| `EVALUATING` | Marked sheet running | **No** | Counted at finish |
| `COMPLETED` | Result finalized | No | **Yes** |
| `ABANDONED` | Pre-start invalidation | No | **No** (reopens gate) |
| `TERMINATED` | Proctoring termination | No | No |
| `INVALIDATED` | Post-completion invalidation | No | **No** (reopens gate) |
| `EXPIRED` | No-show | No | **Yes** |

---

## 8. Assessment Status Lifecycle

```
    ┌───────┐
    │ DRAFT │  ← incomplete (missing required fields)
    └───┬───┘
        │ all required fields present
        ▼
    ┌──────────┐
    │VALIDATED │  ← configured but not yet announced
    └────┬─────┘
         │ instructor/admin publishes
         ▼
    ┌───────────┐
    │ PUBLISHED │  ← announced, bookable
    └─────┬─────┘
          │ (legacy path)
          ▼
    ┌───────────┐
    │ SCHEDULED │  ← bookable (legacy gate still active)
    └─────┬─────┘
          │ exam window live
          ▼
    ┌──────┐
    │ OPEN │  ← exam window currently live
    └──┬───┘
       │ all windows ended, no active bookings
       ▼
    ┌────────┐
    │ CLOSED │  ← terminal: no longer bookable or startable
    └────────┘

    Legacy: IN_PROGRESS, COMPLETED, CANCELLED, ARCHIVED
    (kept for historical rows; treated per isOpenForBooking())
```

**`isOpenForBooking()` returns true for:** `PUBLISHED`, `SCHEDULED`, `OPEN`, `IN_PROGRESS`

---

## 9. Timezone & Date/Time Handling

### Central Utility: `AssessmentSlotTimeUtil`

```java
// All slot time comparisons use Asia/Kolkata (IST, UTC+05:30)
public final class AssessmentSlotTimeUtil {
    public static final ZoneId SLOT_ZONE = ZoneId.of("Asia/Kolkata");
    
    public static LocalTime now()     { return LocalTime.now(SLOT_ZONE); }
    public static LocalDate today()   { return LocalDate.now(SLOT_ZONE); }
    public static LocalDateTime nowDateTime() { return LocalDateTime.now(SLOT_ZONE); }
}
```

### Where IST Is Used
- **All slot date/time comparisons** (book, expire, sweep, enforce)
- **Slot window calculation** (startHour → endHour grid)
- **Admin slot creation** (startDateTime, endDateTime, opensAt)
- **Attempt deadline calculation** (slotDate.atTime(slotTime) + duration)
- **Frontend display** via `formatISTDateTime()` utility

### Display Format
- **Backend:** `LocalTime.toString()` → `HH:MM` (24-hour), `LocalDate.toString()` → `YYYY-MM-DD`
- **Frontend:** `formatISTDateTime()` → `DD/MM/YYYY HH:MM` (24-hour), with AM/PM conversion in some UIs

### Potential Timezone Issues

1. **`Assessment.createdAt` uses `LocalDateTime.now()` (JVM default) instead of `AssessmentSlotTimeUtil.nowDateTime()`** — if the JVM runs in UTC (Docker default), creation timestamps will be in UTC while everything else is IST. This is a minor inconsistency but doesn't affect booking logic.

2. **`LevelProgress.createdAt` and `updatedAt` also use `LocalDateTime.now()`** — same JVM-default issue.

3. **Midnight-wrapping slots** (e.g., 23:00 + 60min = 00:00) are correctly handled with guards in:
   - `validateSlotSelection()` — rejects them ("crosses midnight")
   - `expireStaleBookings()` — skips them until next day
   - `cleanupExpiredSlotBookings()` — skips them
   - `enforceSlotTimeOrProctoring()` — correctly handles via `wrapsMidnight` guard

---

## 10. API Endpoints Reference

### Admin Booking Slot Management

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `GET` | `/api/admin/booking-slots` | ADMIN | List all active booking slots |
| `POST` | `/api/admin/booking-slots` | ADMIN | Create a single booking slot |
| `POST` | `/api/admin/booking-slots/generate` | ADMIN | Bulk-generate slots from template |
| `PUT` | `/api/admin/booking-slots/{id}` | ADMIN | Update a booking slot |
| `DELETE` | `/api/admin/booking-slots/{id}` | ADMIN | Delete or archive a booking slot |

### Student Booking

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `GET` | `/api/booking-slots?courseId=X` | STUDENT | List bookable slots for student |
| `POST` | `/api/booking-slots/{slotId}/book?assessmentId=X` | STUDENT | Book an admin slot |
| `POST` | `/api/assessments/{id}/book` | STUDENT | Direct assessment booking (legacy) |

### Assessment Lifecycle

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `GET` | `/api/assessments/{id}/unlock-status` | Any | Check booking eligibility |
| `GET` | `/api/assessments/{id}/slot-schedule` | Any | Get slot schedule grid |
| `GET` | `/api/assessments/my-slots` | STUDENT | Student's own slots |
| `GET` | `/api/assessments/{id}/slots` | INSTRUCTOR | All bookings for assessment |
| `POST` | `/api/assessments/{id}/slots` | INSTRUCTOR | Book slot for student |
| `PUT` | `/api/assessments/slots/{slotId}` | INSTRUCTOR | Update slot (status, date) |
| `DELETE` | `/api/assessments/slots/{slotId}` | INSTRUCTOR | Delete a booking |
| `DELETE` | `/api/assessments/{id}/slots` | INSTRUCTOR | Delete all bookings |
| `POST` | `/api/assessments/{id}/start` | STUDENT | Start exam |
| `POST` | `/api/assessments/{id}/finish` | STUDENT | Submit/finish exam |
| `POST` | `/api/assessments/run` | STUDENT | Run code (test) |
| `POST` | `/api/assessments/submit` | STUDENT | Submit code (graded) |
| `POST` | `/api/assessments/{id}/questions/{qid}/mcq-answer` | STUDENT | Save MCQ answer |
| `POST` | `/api/assessments/{id}/questions/{qid}/script-answer` | STUDENT | Save Linux script answer |
| `POST` | `/api/assessments/{id}/time-extension` | INSTRUCTOR | Grant time extension |

### Level Progression

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `GET` | `/api/student/levels/{levelId}/assessment` | STUDENT | Get assessment status for level |
| `POST` | `/api/student/levels/{levelId}/reattempt-request` | STUDENT | Request reattempt |

---

## 11. Frontend Components & Pages

### Admin Pages
| File | Purpose |
|------|---------|
| `AdminBookingSlotsPage.jsx` | CRUD for admin booking slots, bulk generation modal |
| `AdminLevelAssessmentPage.jsx` | Admin view of level assessment configuration |
| `AssessmentCategoriesPage.jsx` | Manage assessment categories and types |

### Instructor Pages
| File | Purpose |
|------|---------|
| `CreateAssessmentPage.jsx` | Create new assessment with questions |
| `ManageAssessmentsPage.jsx` | List/edit/delete assessments |
| `AssessmentSettingsPage.jsx` | Configure scoring, attempts, scheduling |
| `AssessmentConfigurationPage.jsx` | Configure assessment parameters |
| `BookedStudentsPage.jsx` | View student bookings per assessment |
| `AssessmentResultsPage.jsx` | View/manage student results |
| `AssessmentReportPage.jsx` | Detailed per-student report |
| `ExamSecuritySettingsPage.jsx` | Proctoring policy configuration |
| `ManageAssessmentQuestionsPage.jsx` | Add/edit/delete questions |

### Student Pages
| File | Purpose |
|------|---------|
| `LevelAssessmentPage.jsx` | Level assessment status + booking modal |
| `AssessmentGuidelinesPage.jsx` | Pre-exam guidelines acceptance |
| `SecureAssessmentPage.jsx` | Main exam interface |
| `AssessmentResultPage.jsx` | Post-exam result display |

### Shared Components
| File | Purpose |
|------|---------|
| `assessmentService.js` | All API calls for assessment/booking operations |
| `adminService.js` | Admin booking slot CRUD API calls |
| `ExamTimer.jsx` | Countdown timer with auto-submit |
| `AssessmentQuestionPanel.jsx` | Question display + answer input |
| `AssessmentOutputPanel.jsx` | Code execution output display |

### Frontend Data Flow

```
LevelAssessmentPage
├── GET /student/levels/{levelId}/assessment  →  assessmentData
├── GET /booking-slots?courseId=X             →  bookableSlots (polls every 15s)
├── POST /booking-slots/{id}/book             →  bookMutation
├── Link → /student/assessment/{id}/guidelines
│
AssessmentGuidelinesPage
├── GET /assessments/{id}                     →  assessment details
├── GET /assessments/{id}/proctoring-policy   →  proctoring rules
├── Build guidelines dynamically
├── Link → /student/assessment/{id}/proctoring
│
SecureAssessmentPage (proctoring init → exam start → take exam → finish)
├── POST /proctoring/session/{id}/init        →  session
├── POST /proctoring/session/{id}/start       →  exam start
├── GET /assessments/{id}/my-questions        →  questions
├── POST /assessments/run                     →  code test
├── POST /assessments/submit                  →  code submit
├── POST /assessments/{id}/questions/{qid}/mcq-answer  →  MCQ save
├── POST /assessments/{id}/finish             →  result
└── Link → /student/assessment/{id}/result
```

---

## 12. Business Logic Deep Dive

### 12.1 Slot Time Resolution

```java
// resolveSlotTime: slot index → actual time
// Slot 1 = slotStartHour:00, Slot 2 = slotStartHour+1:00, etc.
private LocalTime resolveSlotTime(Assessment assessment, Integer slotIndex) {
    int startHour = assessment.getSlotStartHour() != null ? assessment.getSlotStartHour() : 9;
    return LocalTime.of(startHour, 0).plusHours((long) slotIndex - 1L);
}

// effectiveSlotCount: total number of hourly windows
private int effectiveSlotCount(Assessment assessment) {
    int start = assessment.getSlotStartHour() != null ? assessment.getSlotStartHour() : 9;
    int end = assessment.getSlotEndHour() != null ? assessment.getSlotEndHour() : 18;
    return Math.max(1, end - start);  // e.g., 9-18 = 9 slots
}

// effectiveSlotMinutes: duration of each window
private int effectiveSlotMinutes(Assessment assessment) {
    return assessment.getDurationMinutes() != null && assessment.getDurationMinutes() > 0
        ? assessment.getDurationMinutes() : 60;
}
```

### 12.2 Booking Capacity Enforcement

Two capacity models exist:

1. **Legacy Global Mode** (`capacityPerSlot = null`):
   - `totalSlots` is the global cap across ALL time windows
   - `countByAssessmentAndStatusIn(ACTIVE)` must be < `totalSlots`

2. **Per-Window Mode** (`capacityPerSlot` set):
   - Each individual `(slotDate, slotIndex)` window is capped independently
   - `countByAssessmentAndSlotDateAndSlotIndex(ACTIVE)` must be < `capacityPerSlot`

### 12.3 Concurrency Control

- **Pessimistic row lock** on the assessment row (`findByIdForUpdate`) serializes concurrent bookers
- Lock conflicts are caught and converted to `409 CONFLICT` ("slot temporarily busy")
- The unique constraint `uq_slot_student_window` prevents duplicate bookings per window
- `DataIntegrityViolationException` on INSERT is caught and the existing row is reactivated
- `FINISH_LOCKS` and `SUBMIT_LOCKS` use in-memory `ConcurrentHashMap` for per-assessment/per-question serialization

### 12.4 Attempt Limit Logic

```java
// attemptsUsedForLimit: counts COMPLETED attempts + EXPIRED no-shows
// INVALIDATED, ABANDONED, TERMINATED do NOT count (reattempt opens the gate)
public long attemptsUsedForLimit(Long assessmentId, Integer userId) {
    long finished = attemptRepository.countByStatus(assessmentId, userId, COMPLETED);
    long noShows = slotRepository.countByStatus(assessmentId, userId, EXPIRED);
    return finished + noShows;
}
```

### 12.5 Cross-Assessment Time Overlap

```java
// validateNoTimeOverlap: prevents booking two assessments at the same time
// Overlap rule: existingStart < newEnd AND existingEnd > newStart
// Only checks same-date bookings across DIFFERENT assessments
// Same-assessment duplicates are blocked by the active-booking check
```

### 12.6 Question Set Freezing

- On first exam open, questions are randomly drawn (seeded per attempt) and frozen as JSON in `attempt.questionSetJson`
- Every subsequent access (refresh, reconnect, scoring, report) uses the frozen set
- A reattempt gets a fresh draw (new attempt → new seed → different question set)

### 12.7 Finish Grace Period

```java
private static final long FINISH_GRACE_SECONDS = 300L; // 5 minutes

// The timer-based auto-submit fires exactly at the window end.
// The 300s grace allows the final submission to land even with clock skew.
// Questions/run/submit still enforce the strict window.
```

### 12.8 Level Progression Integration

```
Level Progression States:
┌──────────────────┬────────────────────────────────────────┐
│ assessmentStatus │ Meaning                                │
├──────────────────┼────────────────────────────────────────┤
│ LOCKED           │ Learning/quiz not complete             │
│ ELIGIBLE         │ Prerequisites met, can book            │
│ BOOKING_REQUIRED │ Same as ELIGIBLE (display variant)     │
│ BOOKED           │ Slot booked, waiting to start          │
│ IN_PROGRESS      │ Exam is live                           │
│ SUBMITTED        │ Finish called, awaiting result         │
│ EVALUATING       │ Scoring in progress                    │
│ PASSED           │ Assessment passed                      │
│ FAILED           │ Assessment failed                      │
│ TERMINATED       │ Proctoring terminated                  │
│ EXPIRED          │ No-show                                │
└──────────────────┴────────────────────────────────────────┘

Progression Flow:
LOCKED → (learning complete + quiz passed) → ELIGIBLE
ELIGIBLE → (book slot) → BOOKED → (start exam) → IN_PROGRESS → (finish) → SUBMITTED/EVALUATING
SUBMITTED/EVALUATING → (result) → PASSED or FAILED
PASSED → level completed → next level unlocked
FAILED → reattempt available (if allowed)
```

---

## 13. Scheduled Jobs & Sweeps

### Hourly: `cleanupExpiredSlotBookings()` (runs at `:00`)

```
For each active assessment_slot:
├── If slotDate < today → EXPIRED (unconditionally)
├── If slotDate = today and slotTime + duration + grace < now:
│   ├── If attempt has time extension → skip (still valid)
│   ├── If result exists → COMPLETED
│   └── Otherwise → EXPIRED (no-show)
├── Cancel execution jobs for expired attempts
└── Delete stale CANCELLED slots (past dates)
Update assessment.bookedSlots counter for affected assessments
```

### Hourly: `expireClosedSlots()` (runs at `:00`) — BookingSlotService

```
For each ACTIVE AdminBookingSlot where endDateTime < now:
└── Mark as EXPIRED
```

### Hourly (+15min): `closeExpiredAssessments()` (runs at `:15`)

```
For each assessment with isOpenForBooking() = true:
├── If slotEndDate < today (or last window fully past) AND no active bookings:
│   └── Mark as CLOSED
```

### On-Demand: `expireStaleBookings()` (called before every booking)

```
Lazy expire: before capacity/eligibility checks, close this student's
stale bookings so a missed slot never blocks rebooking.
Same rules as the hourly sweep.
```

---

## 14. Integrations & Dependencies

### Proctoring Integration
- `ProctoringService.syncActiveSessionToSlotStatus()` — called when slot status changes
- Proctoring sessions have states: `PENDING_APPROVAL → APPROVED → IN_PROGRESS → RECONNECTED / TERMINATED`
- On slot COMPLETED: proctoring session is synced
- On slot CANCELLED: proctoring session is torn down (AI engine sessions, tokens, cached frames)
- `FINISH_GRACE_SECONDS` ensures final submission isn't blocked by clock skew

### Level Progression Integration
- `LevelProgressionService.isAssessmentEligible()` — checks learning + quiz + assessment status
- `LevelProgressionService.bookAssessment()` — transitions assessmentStatus to BOOKED
- `LevelProgressionService.evaluateLevelAssessment()` — called on finish with pass/fail result
- Passed: level → COMPLETED, next level unlocked, course enrollment marked complete
- Failed: level stays IN_PROGRESS, reattempt policy evaluated

### Code Execution Integration
- `ExecutionSchedulerService` manages a pool of Docker containers for code execution
- `ExecutionJob` tracks per-question execution status (QUEUED → ASSIGNED → RUNNING → COMPLETED/FAILED)
- On finish: `cancelJobsForStudentOnAssessment()` cleans up remaining jobs
- On expiry: `cancelJobsForAttempt()` cleans up

### Linux Environment Integration
- `LinuxEnvironmentService` manages per-student Docker containers
- `runMarkedSheet()` executes evaluation scripts in the student's container (up to 120s)
- On finish: container is stopped (best-effort, never blocks result flow)
- Assessment kind determines evaluation path: `coding` → Judge0, `mcq` → direct scoring, `linux` → container evaluation

### Course Enrollment Integration
- On assessment pass: `courseEnrollment.completed = true` + `completedAt` timestamp
- If final level in course: course enrollment is also marked complete
- Enrollment status gates course access throughout

### Audit Trail
- All booking/slot/attempt changes are logged via `AuditLogService.logEvent()`
- Events: `SLOT_STATUS_CHANGED`, `SLOT_DELETED`, `ALL_SLOTS_DELETED`, `TIME_EXTENSION_GRANTED`, `SLOT_TIME_EXTENSION_GRANTED`, `ALL_QUESTIONS_DELETED`

---

## 15. Validations & Edge Cases

### Booking Validations (in order of execution)

1. **Slot date and index required** — `slotDate != null && slotIndex != null`
2. **Prerequisites check** — level-based (learning + quiz) or legacy module quizzes
3. **Attempt limit** — `attemptsUsed < attemptLimit`
4. **No active booking** — no existing slot in ACTIVE_SLOT_STATUSES for same assessment+student
5. **No time overlap** — no active booking for different assessment at same time on same date
6. **Slot selection valid** — date in [slotStartDate, slotEndDate], index in [1, effectiveSlotCount]
7. **Slot not in past** — date >= today, and if today: slotEnd > now
8. **Window capacity** — booked count < capacity for the specific (date, index) window
9. **Concurrent lock** — pessimistic write lock on assessment row

### Edge Cases Handled

| Edge Case | Handling |
|-----------|----------|
| **Midnight-wrapping slots** (23:00 + 60min = 00:00) | Rejected during validation; skipped during sweeps until next day |
| **Same-window rebooking** | Existing terminal slot row is reactivated instead of INSERT |
| **Concurrent same-window booking** | `DataIntegrityViolationException` caught, existing row reactivated |
| **Time extension past slot window** | `effectiveDeadlineAt` respected in all enforcement checks |
| **Question deleted during exam** | Submissions detached, snapshot preserved for scoring |
| **Reattempt with instructor override** | Old attempt INVALIDATED/ABANDONED, slot CANCELLED, new attempt created |
| **Container unavailable at finish** | Script submissions stay PENDING, manual review fallback |
| **Double finish** | `FINISH_LOCKS` ConcurrentHashMap + DB unique constraint |
| **Auto-submit race with manual submit** | Grace period (300s) + finish lock + idempotent result creation |
| **Stale booking blocking rebook** | `expireStaleBookings()` lazy expires before every booking |
| **Instructor deletes slot with bookings** | Archived instead of deleted (noRollbackFor) |
| **Instructor deletes all bookings** | Proctoring sessions torn down, execution jobs cancelled |

---

## 16. Bugs, Issues & Hidden Problems

### 🔴 Critical Issues

#### 1. `bookedSlots` Counter Drift
The `assessment.bookedSlots` counter is updated by counting `ACTIVE_SLOT_STATUSES` after each booking/unbooking, but it's not atomically updated in all code paths. If any save fails after the count update, or if the sweep runs concurrently, the counter can drift from the actual count. **Mitigation:** The hourly sweep recalculates for affected assessments, but during the drift window the display is inaccurate.

#### 2. `validateNoTimeOverlap` Only Checks Same-Date Bookings
The overlap validation only fetches active slots for the **same date** (`slotDate`). If a student has a booking on 2026-09-01 at 23:00-00:00 (midnight-wrapping) and tries to book on 2026-09-02 at 00:00-01:00, the overlap check won't catch it because they're different dates. However, since midnight-wrapping slots are rejected during validation, this is mitigated in practice.

#### 3. `enforceSlotTimeOrProctoring` Only Checks Today's Slots
The enforcement method only looks for active slots on `AssessmentSlotTimeUtil.today()`. If a student somehow has a slot for a different day that should be active (timezone edge case, clock skew), it won't be found. This is by design (slots are date-scoped) but means a slot for tomorrow can't be started early.

### 🟡 Medium Issues

#### 4. `createdAt` Timestamps Use JVM Default Timezone
`Assessment.createdAt` and `LevelProgress.createdAt`/`updatedAt` use `LocalDateTime.now()` instead of `AssessmentSlotTimeUtil.nowDateTime()`. If the JVM runs in UTC (Docker default), these timestamps will be 5:30 hours behind IST slot times. This creates inconsistency in audit logs and display.

#### 5. Legacy Slot Path Still Active
The direct `POST /api/assessments/{id}/book` endpoint is still functional alongside the V040 admin slot path. Both create `AssessmentSlot` rows, but the direct path uses the assessment's own `slotStartDate/slotEndDate/slotStartHour/slotEndHour` grid, while the admin path maps the admin slot onto this grid. If an admin's slot doesn't align with the assessment's grid (e.g., assessment has 9-18 grid but admin slot starts at 14:30), the `resolveSlotIndexForAssessment` clamps to the nearest valid index.

#### 6. `deleteAssessmentSlot` Cascade Deletes Everything
When an instructor deletes a student's booking, it cascades to delete: time extensions, execution jobs, proctoring violations, proctoring sessions, submissions, and results. This is destructive and irreversible. There is no soft-delete or undo mechanism.

#### 7. `getAssessmentSlots` Filtering Is In-Memory
The instructor's student allocations page fetches ALL slots and then filters in Java memory by search/status/date. For assessments with many bookings, this could be slow. No database-level filtering is applied.

### 🟢 Low Issues

#### 8. Empty `capacity` Guard Missing in `bookStudent`
The `bookStudent` method checks `slot.getBookedCount() >= slot.getCapacity()` but doesn't check for `slot.getCapacity() == null` (though it should never be null due to DB constraints).

#### 9. `expireClosedSlots` Doesn't Update `assessment.bookedSlots`
The `BookingSlotService.expireClosedSlots()` only updates the admin slot status but doesn't touch the per-student `assessment_slots` or `assessment.bookedSlots`. These are cleaned by the separate `cleanupExpiredSlotBookings()` sweep.

#### 10. Frontend Polling Interval
The `LevelAssessmentPage` polls `getBookableSlots` every 15 seconds. This is reasonable but means a newly opened slot takes up to 15 seconds to appear, and a just-filled slot still shows as available briefly.

---

## 17. Security Concerns

### ✅ Well-Handled

1. **Concurrent booking protection** — pessimistic locks + unique constraints
2. **Attempt limit enforcement** — checked at both booking and finish time (double-checked)
3. **Slot window enforcement** — `enforceSlotTimeOrProctoring()` called on every student action
4. **Role-based access** — `@PreAuthorize` + `AuthorizationPolicyService` runtime checks
5. **Hidden test cases** — stripped from all student-facing responses
6. **Correct answers** — never returned to students
7. **Single-device lock** — device hash + session token hash on attempt
8. **Cross-assessment overlap** — prevents conflicting time slots

### ⚠️ Concerns

1. **`resolveStudentId` trusts `userId` parameter** — The `AssessmentController` uses `resolveStudentId(userDetails, userId)` which falls back to the `userId` query parameter when the user is not a STUDENT. An instructor calling a student endpoint could potentially impersonate a student by passing a different `userId`. The `@PreAuthorize` annotations don't always restrict to STUDENT role.

2. **Rate limiting absent** — No rate limiting on booking endpoints. A script could attempt to book all slots rapidly.

3. **CSRF protection unclear** — The application uses JWT (stateless), which typically doesn't need CSRF, but this depends on how the JWT is stored and transmitted.

4. **Time extension has no upper bound** — An instructor can grant arbitrarily large extensions with no maximum. There's no system-level cap.

5. **`allowReattemptInvalidation` no additional auth check** — The method is public and only validates via the caller's email in the controller layer. No additional guard prevents abuse.

---

## 18. Complete Flowchart

```
┌─────────────────────────────────────────────────────────────────────┐
│                         BOOKING SYSTEM FLOWCHART                    │
└─────────────────────────────────────────────────────────────────────┘

┌──────────────┐
│    ADMIN     │
│ Creates Slot │
└──────┬───────┘
       │
       ▼
┌──────────────────┐     ┌──────────────────────┐
│ AdminBookingSlot │────►│ opensAt reached?      │
│ [ACTIVE]         │     │                      │
└──────────────────┘     └──────┬───────────────┘
                                │
                    ┌───────────┴───────────┐
                    │                       │
                    ▼                       ▼
               NO: hidden            YES: visible to
               from students         student list
                                        │
                                        ▼
                           ┌────────────────────────┐
                           │  STUDENT navigates to  │
                           │  LevelAssessmentPage   │
                           └───────────┬────────────┘
                                       │
                                       ▼
                           ┌────────────────────────┐
                           │ checkAssessmentUnlock() │
                           │ • Level prerequisites  │
                           │ • Enrollment check     │
                           └───────────┬────────────┘
                                       │
                        ┌──────────────┴──────────────┐
                        │                             │
                        ▼                             ▼
                   LOCKED:                      UNLOCKED:
                   "Complete                   Show booking
                    prerequisites"              modal
                                                  │
                                                  ▼
                                   ┌──────────────────────┐
                                   │ Student picks slot   │
                                   │ from bookable list   │
                                   └──────────┬───────────┘
                                              │
                                              ▼
                                   ┌──────────────────────┐
                                   │ bookStudent()        │
                                   │ ┌──────────────────┐ │
                                   │ │ 1. Pessimistic   │ │
                                   │ │    lock on slot  │ │
                                   │ │ 2. Validate      │ │
                                   │ │    ACTIVE+opened │ │
                                   │ │ 3. Validate      │ │
                                   │ │    capacity      │ │
                                   │ └──────────────────┘ │
                                   └──────────┬───────────┘
                                              │
                                              ▼
                                   ┌──────────────────────┐
                                   │ bookSlot()           │
                                   │ ┌──────────────────┐ │
                                   │ │ expireStale()    │ │
                                   │ │ checkUnlock()    │ │
                                   │ │ attemptLimit()   │ │
                                   │ │ noActiveBooking()│ │
                                   │ │ noTimeOverlap()  │ │
                                   │ │ validateSlot()   │ │
                                   │ │ windowCapacity() │ │
                                   │ │ INSERT slot      │ │
                                   │ │ CREATE attempt   │ │
                                   │ │ update counter   │ │
                                   │ └──────────────────┘ │
                                   └──────────┬───────────┘
                                              │
                                   ┌──────────┴───────────┐
                                   │  AssessmentSlot       │
                                   │  [BOOKED]             │
                                   │  AssessmentAttempt    │
                                   │  [CREATED]            │
                                   │  LevelProgress        │
                                   │  [BOOKED]             │
                                   └──────────┬───────────┘
                                              │
                                              ▼
                                   ┌──────────────────────┐
                                   │ Student navigates to │
                                   │ guidelines page      │
                                   └──────────┬───────────┘
                                              │
                                              ▼
                                   ┌──────────────────────┐
                                   │ Accept guidelines →  │
                                   │ Begin Setup          │
                                   └──────────┬───────────┘
                                              │
                                              ▼
                                   ┌──────────────────────┐
                                   │ Proctoring session   │
                                   │ init + start         │
                                   │ attempt: CREATED→    │
                                   │ ELIGIBLE→STARTED     │
                                   └──────────┬───────────┘
                                              │
                                              ▼
                                   ┌──────────────────────┐
                                   │     TAKING EXAM      │
                                   │ ┌──────────────────┐ │
                                   │ │ enforceSlotTime()│ │
                                   │ │ for every action │ │
                                   │ │ • run code       │ │
                                   │ │ • submit code    │ │
                                   │ │ • save MCQ       │ │
                                   │ │ • save script    │ │
                                   │ └──────────────────┘ │
                                   └──────────┬───────────┘
                                              │
                         ┌────────────────────┼────────────────────┐
                         │                    │                    │
                         ▼                    ▼                    ▼
                ┌──────────────┐    ┌──────────────┐    ┌──────────────┐
                │ Student      │    │ Timer hits   │    │ Proctoring   │
                │ clicks       │    │ zero         │    │ terminates   │
                │ Submit       │    │ (auto-submit)│    │ (violation)  │
                └──────┬───────┘    └──────┬───────┘    └──────┬───────┘
                       │                   │                    │
                       ▼                   ▼                    ▼
                ┌──────────────────────────────────┐   ┌──────────────┐
                │     finishAssessment()           │   │ TERMINATED   │
                │ ┌──────────────────────────────┐ │   └──────────────┘
                │ │ Phase A (no transaction):     │ │
                │ │  • evaluateLinuxMarkedSheet() │ │
                │ │  • scoreLatestSubmissions()   │ │
                │ ├──────────────────────────────┤ │
                │ │ Phase B (atomic commit):      │ │
                │ │  • slot → COMPLETED           │ │
                │ │  • attempt → COMPLETED        │ │
                │ │  • Create AssessmentResult    │ │
                │ │  • Update LevelProgress       │ │
                │ │  • Update course enrollment   │ │
                │ └──────────────────────────────┘ │
                └────────────────┬─────────────────┘
                                 │
                                 ▼
                ┌──────────────────────────────────┐
                │  AssessmentSlot [COMPLETED]       │
                │  AssessmentAttempt [COMPLETED]    │
                │  AssessmentResult created         │
                │  LevelProgress [PASSED or FAILED] │
                └────────────────┬─────────────────┘
                                 │
                    ┌────────────┴────────────┐
                    │                         │
                    ▼                         ▼
              ┌──────────┐            ┌──────────┐
              │  PASSED  │            │  FAILED  │
              └────┬─────┘            └────┬─────┘
                   │                       │
                   ▼                       ▼
           Level COMPLETED         Reattempt available
           Next level unlocked     (if allowed)
           Course enrollment done
```

---

## 19. Summary of Status Transitions

### AdminBookingSlot Status
| From | To | Trigger |
|------|-----|---------|
| (new) | ACTIVE | `create()` or `generate()` |
| ACTIVE | EXPIRED | `expireClosedSlots()` hourly sweep |
| ACTIVE | ARCHIVED | `delete()` with bookedCount > 0 |
| ACTIVE | (deleted) | `delete()` with bookedCount = 0 |

### AssessmentSlot Status
| From | To | Trigger |
|------|-----|---------|
| (new) | BOOKED | `bookSlot()` |
| BOOKED | CONFIRMED | Proctoring approval |
| CONFIRMED | CHECKED_IN | Student arrival |
| CHECKED_IN | IN_PROGRESS | Exam start |
| BOOKED/CONFIRMED/CHECKED_IN/IN_PROGRESS | COMPLETED | `finishAssessment()` or sweep (has result) |
| BOOKED/CONFIRMED/CHECKED_IN/IN_PROGRESS | EXPIRED | `cleanupExpiredSlotBookings()` sweep (no-show) |
| BOOKED/CONFIRMED/CHECKED_IN/IN_PROGRESS | CANCELLED | `allowReattemptInvalidation()` or instructor delete |
| (terminal) | BOOKED | `bookSlot()` reactivate (same window rebooking) |

### AssessmentAttempt Status
| From | To | Trigger |
|------|-----|---------|
| (new) | CREATED | `createAttemptForBooking()` |
| CREATED | ELIGIBLE | `bindAttemptAtStart()` |
| ELIGIBLE | STARTED | `bindAttemptSessionToken()` |
| STARTED | IN_PROGRESS | First code/MCQ save |
| IN_PROGRESS | SUBMITTED | `finishAssessment()` Phase A |
| SUBMITTED | EVALUATING | `finishAssessment()` Phase B entry |
| EVALUATING | COMPLETED | `finishAssessment()` Phase B commit |
| CREATED/ELIGIBLE/STARTED/IN_PROGRESS | ABANDONED | `allowReattemptInvalidation()` (pre-start) |
| COMPLETED | INVALIDATED | `allowReattemptInvalidation()` or `markAttemptInvalid()` |
| CREATED/ELIGIBLE/STARTED/IN_PROGRESS | TERMINATED | Proctoring auto-terminate |
| CREATED/ELIGIBLE/STARTED/IN_PROGRESS/SUBMITTED/EVALUATING | EXPIRED | `cleanupExpiredSlotBookings()` sweep |

### Assessment Status
| From | To | Trigger |
|------|-----|---------|
| DRAFT | SCHEDULED | All required fields present (on update) |
| SCHEDULED/OPEN/PUBLISHED/IN_PROGRESS | CLOSED | `closeExpiredAssessments()` sweep |
