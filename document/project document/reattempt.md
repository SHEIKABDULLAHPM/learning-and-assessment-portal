# Reattempt & Override — Complete Flow Analysis

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [Architecture Overview](#2-architecture-overview)
3. [Two Independent Reattempt Mechanisms](#3-two-independent-reattempt-mechanisms)
4. [Flow 1: Proctoring Override (Instructor → Live Monitoring)](#4-flow-1-proctoring-override)
5. [Flow 2: Student Reattempt Request (Student → Instructor Approval)](#5-flow-2-student-reattempt-request)
6. [Complete Flowchart](#6-complete-flowchart)
7. [Database Schema & State Machines](#7-database-schema--state-machines)
8. [API Reference](#8-api-reference)
9. [Authentication & Authorization](#9-authentication--authorization)
10. [Frontend Components](#10-frontend-components)
11. [Race Conditions & Concurrency](#11-race-conditions--concurrency)
12. [Bugs & Issues Found](#12-bugs--issues-found)
13. [Edge Cases & Failure Scenarios](#13-edge-cases--failure-scenarios)
14. [Cross-Role Synchronization](#14-cross-role-synchronization)

---

## 1. Executive Summary

The Reattempt & Override system has **two independent mechanisms** that serve different purposes:

| Mechanism | Trigger | Scope | Used When |
|-----------|---------|-------|-----------|
| **Proctoring Override** | Instructor terminates/flags a student during live exam | Proctoring session + attempt invalidation | Violation-based: student cheating or session issues |
| **Student Reattempt Request** | Student fails assessment and requests reattempt | Level progression status change | Grade-based: student failed the exam (low score) |

These mechanisms touch **different database tables**, use **different APIs**, and are managed through **different UIs**. They share the concept of "allowing a reattempt" but operate at different layers of the system.

---

## 2. Architecture Overview

```
┌─────────────────────────────────────────────────────────────────┐
│                     REATTEMPT & OVERRIDE SYSTEM                 │
├──────────────────────────────┬──────────────────────────────────┤
│  MECHANISM A                 │  MECHANISM B                     │
│  Proctoring Override         │  Student Reattempt Request       │
│  (Violation-based)           │  (Grade-based)                   │
├──────────────────────────────┼──────────────────────────────────┤
│  UI: Live Monitoring         │  UI: Level Assessment Page       │
│  Service: ProctoringService  │  Service: LevelProgressionService│
│  Tables: proctoring_sessions │  Tables: reattempt_requests      │
│          assessment_attempts │          level_progress           │
│          proctoring_violations│                      Student fails assessment and requests reattempt            │
├──────────────────────────────┼──────────────────────────────────┤
│  Actions:                    │  Actions:                        │
│  • ALLOW_REATTEMPT           │  • Submit request (Student)      │
│  • KEEP_BLOCKED              │  • Approve/Reject (Instructor)   │
│  • MARK_INVALID              │                                  │
├──────────────────────────────┼──────────────────────────────────┤
│  WebSocket:                  │  HTTP-only:                      │
│  /topic/proctoring/.../alerts│  No real-time notification       │
└──────────────────────────────┴──────────────────────────────────┘
```

### Key Distinction

- **Override** operates on **proctoring sessions** and **attempts** — it invalidates a past attempt so the student can book again.
- **Reattempt Request** operates on **level progression** — it resets the student's assessment eligibility so they can book again.

Both ultimately lead to the same outcome: the student can rebook and create a fresh attempt.

---

## 3. Two Independent Reattempt Mechanisms

### Mechanism A: Proctoring Override

**Entry Point:** `POST /api/proctoring/sessions/{sessionId}/override`

**When Used:**
- Student was terminated for violations during live exam
- Student's session was flagged/rejected by instructor
- Instructor wants to invalidate a completed assessment due to misconduct

**Three Override Actions:**

| Action | Effect | Reattempt? |
|--------|--------|-----------|
| `ALLOW_REATTEMPT` | Invalidates attempt, resets slot, student can rebook | ✅ Yes |
| `KEEP_BLOCKED` | Records audit violation, student stays blocked | ❌ No |
| `MARK_INVALID` | Invalidates session + attempt, student blocked | ❌ No |

### Mechanism B: Student Reattempt Request

**Entry Point:** `POST /api/student/levels/{levelId}/reattempt-request`

**When Used:**
- Student failed the assessment (score below pass marks)
- Level requires instructor approval for reattempts (`requiresApproval = true`)
- Student wants to try again after a failed attempt

**Two Actions:**

| Action | Effect |
|--------|--------|
| **Approve** | Sets `level_progress.assessmentStatus = ELIGIBLE`, student can book |
| **Reject** | Request stays REJECTED, student cannot reattempt |

---

## 4. Flow 1: Proctoring Override (Instructor → Live Monitoring)

### 4.1 Initiating the Override

**Frontend:** Instructor navigates to `Instructor → Live Monitoring → Reattempt & Override` sub-page.

The page uses `useMonitorData("blocked")` hook which fetches:
- `assessmentSummary.candidates` → filtered for blocked/terminated/completed sessions
- `assessmentLogs` → violation history

**Candidate Detection Logic** (`useMonitorData.jsx`):
```javascript
blockedCandidates = candidates.filter(candidate => {
  const status = String(candidate?.status || "").toUpperCase();
  const reason = String(candidate?.rejectionReason || "").toUpperCase();
  const explicitBlocked = Boolean(candidate?.blocked);
  const blockedByStatus = status === "TERMINATED" && reason && reason !== "REATTEMPT_ALLOWED";
  const completedForReview = (status === "COMPLETED" || status === "INVALIDATED" || status === "ENDED")
    && reason !== "REATTEMPT_ALLOWED";
  return explicitBlocked || blockedByStatus || completedForReview;
});
```

### 4.2 Instructor Actions

The instructor can perform two actions on a blocked candidate:

#### ALLOW_REATTEMPT
1. Instructor clicks "Allow Reattempt" button
2. `ConfirmDialog` opens with optional "Instructor Note" input
3. On confirm: `overrideMut.mutate({ sessionId, action: "ALLOW_REATTEMPT", reason })`

#### DENY PERMANENTLY (KEEP_BLOCKED)
1. Instructor clicks "Deny Permanently" button
2. `ConfirmDialog` opens with mandatory reason input
3. On confirm: `overrideMut.mutate({ sessionId, action: "KEEP_BLOCKED", reason })`

### 4.3 Backend Processing — `ProctoringService.reviewBlockedSession()`

**Step-by-step for ALLOW_REATTEMPT:**

```
1. Authentication & Authorization
   ├── findFacultyByEmail(facultyEmail) — verify INSTRUCTOR/ADMIN role
   └── assertFacultyAccessToAssessment() — ownership check

2. Validation
   ├── reason must not be blank (400 BAD_REQUEST otherwise)
   └── normalizePolicyReason(action) — defaults to KEEP_BLOCKED if null

3. Two-Person Approval (if enabled)
   └── ensureTwoPersonApproval(session, "OVERRIDE_ALLOW_REATTEMPT", facultyEmail, reason)
       ├── First call: Creates PENDING ProctoringActionApproval record → returns false
       │   → Response: { status: "PENDING_APPROVAL", message: "Second approver required" }
       └── Second call: Different instructor approves → returns true → proceed

4. Unblock all blocked sessions for this student
   ├── Find all sessions for (assessmentId, studentId) with isRejoinBlockedTermination
   └── Set rejectionReason = "REATTEMPT_ALLOWED" on each

5. Invalidate the attempt
   └── assessmentService.allowReattemptInvalidation(assessId, stuId)
       ├── Find latest attempt for (assessment, student)
       ├── COMPLETED → INVALIDATED
       ├── TERMINATED → INVALIDATED
       ├── Other active (CREATED/ELIGIBLE/STARTED/IN_PROGRESS) → ABANDONED
       └── Reset slot → CANCELLED + resync bookedSlots count

6. Reset the booking slot
   └── findTopByAssessmentAndStudent → slot.setStatus(BOOKED)

7. Record audit violation
   └── ProctoringViolation: type=REATTEMPT_ALLOWED, severity=LOW

8. Publish WebSocket notifications
   ├── /topic/proctoring/assessment/{id}/alerts → OVERRIDE_UPDATED event
   └── /topic/proctoring/session/{sessionId}/status → OVERRIDE_UPDATED event
       with: decision="ALLOW_REATTEMPT", status="REATTEMPT_ALLOWED", rejoinAllowed=true

9. Audit log
   └── auditLogService.logEvent("OVERRIDE_ALLOW_REATTEMPT", ...)
```

### 4.4 Student Receives the Override

**WebSocket handler** (`useProctoring.jsx`):
```javascript
// On receiving REATTEMPT_ALLOWED / OVERRIDE_UPDATED with rejoinAllowed=true
const reattemptAllowed = data?.rejoinAllowed === true || data?.decision === 'ALLOW_REATTEMPT';
if (reattemptAllowed) {
    // Student sees "Reattempt Allowed" message
    // Redirects to booking page for fresh attempt
}
```

**Student action flow after ALLOW_REATTEMPT:**
1. Student sees "Reattempt Allowed" notification
2. Navigates to booking page
3. `bookSlot()` succeeds because:
   - `attemptsUsedForLimit()` = 0 (INVALIDATED doesn't count)
   - Old slot was reset to CANCELLED (no active booking blocks rebooking)
   - New slot BOOKED + new attempt CREATED with `parentAttempt` link

---

## 5. Flow 2: Student Reattempt Request (Student → Instructor Approval)

### 5.1 Student Submits Request

**Entry Point:** Student assessment page shows reattempt option after failed assessment.

**Frontend** (`LevelAssessmentPage.jsx`):
```javascript
const submitReattempt = useMutation({
  mutationFn: async () => {
    const res = await api.post(`/student/levels/${levelId}/reattempt-request`, { reason: reattemptReason });
    return res.data;
  },
});
```

**Backend** (`StudentLevelController.submitReattemptRequest()`):

```
1. Authentication: resolveStudent(userDetails) — verify STUDENT role
2. Level access check: levelProgressionService.assertLevelContentAccessible()
3. Validate reason is not blank
4. levelProgressionService.createReattemptRequest(studentId, levelId, reason)
```

**Business Logic** (`LevelProgressionService.createReattemptRequest()`):

```
Validations:
├── Level requires approval? (if not → error: "You can book directly")
├── Assessment status must be FAILED or LOCKED
├── No existing PENDING request for this level
└── Attempt limit not exceeded (countAssessmentAttempts < level.attemptLimit)

On success:
├── Create ReattemptRequest: status=PENDING
└── Update LevelProgress: levelStatus = REATTEMPT_REQUIRED
```

**Database Changes:**
- INSERT into `reattempt_requests` (student_id, course_id, level_id, assessment_id, reason, status=PENDING)
- UPDATE `level_progress` SET level_status = 'REATTEMPT_REQUIRED'

### 5.2 Instructor Reviews Request

**Entry Point:** `Instructor → Level Detail Page → Reattempt Requests` section.

**Frontend** (`InstructorLevelDetailPage.jsx`):
```javascript
const { data: reattemptRequests = [] } = useQuery({
  queryKey: ['instructor-reattempt-requests', courseId],
  queryFn: () => getReattemptRequests(courseId),
});
```

**API:** `GET /api/instructor/levels/courses/{courseId}/reattempt-requests`

**Backend** (`InstructorLevelController`):
```
1. assertCourseOwner(courseId, email) — ownership check
2. levelProgressionService.getPendingReattemptRequests(courseId)
3. Returns ReattemptRequest entities filtered by status=PENDING
```

**Instructor Review:**
```javascript
const reviewMutation = useMutation({
  mutationFn: ({ requestId, approved, comment }) => reviewReattemptRequest(requestId, approved, comment),
});
```

**API:** `POST /api/instructor/levels/reattempt-requests/{requestId}/review`

**Backend** (`LevelProgressionService.reviewReattemptRequest()`):

```
If APPROVED:
├── Update ReattemptRequest: status=APPROVED, reviewedBy, reviewComment, reviewedAt
└── approveReattempt(studentId, levelId)
    └── Update LevelProgress: assessmentStatus=ELIGIBLE, levelStatus=IN_PROGRESS

If REJECTED:
└── Update ReattemptRequest: status=REJECTED, reviewedBy, reviewComment, reviewedAt
```

**Database Changes on Approval:**
- UPDATE `reattempt_requests` SET status='APPROVED', reviewed_by=?, review_comment=?, reviewed_at=?
- UPDATE `level_progress` SET assessment_status='ELIGIBLE', level_status='IN_PROGRESS'

### 5.3 Student Books After Approval

After approval, the student's `level_progress.assessmentStatus = ELIGIBLE`, so:
1. Student navigates to assessment booking
2. `bookSlot()` succeeds (eligibility check passes)
3. New slot BOOKED + new attempt CREATED
4. Student takes the assessment normally

---

## 6. Complete Flowchart

```
╔══════════════════════════════════════════════════════════════════════╗
║                    REATTEMPT & OVERRIDE FLOWCHART                   ║
╚══════════════════════════════════════════════════════════════════════╝

                    ┌─────────────────────┐
                    │   Student takes     │
                    │   assessment        │
                    └──────────┬──────────┘
                               │
                    ┌──────────▼──────────┐
                    │  Exam Result        │
                    │  (Score / Status)   │
                    └──────────┬──────────┘
                               │
              ┌────────────────┼────────────────┐
              │                │                │
     ┌────────▼────────┐ ┌────▼─────┐ ┌────────▼────────┐
     │ Violation/       │ │  PASS   │ │   FAIL          │
     │ Termination      │ │         │ │   (Low Score)   │
     │ During Exam      │ │  DONE   │ └────────┬────────┘
     └────────┬────────┘ └─────────┘          │
              │                    ┌───────────┴───────────┐
              │                    │                       │
              │           ┌───────▼───────┐      ┌────────▼────────┐
              │           │ requiresApproval│     │ !requiresApproval│
              │           │ = true          │     │ = false          │
              │           └───────┬───────┘      └────────┬────────┘
              │                   │                       │
              │           ┌───────▼───────┐      ┌────────▼────────┐
              │           │ Student submits│     │ Student books    │
              │           │ reattempt      │     │ reattempt directly│
              │           │ request        │     │ (no approval)    │
              │           └───────┬───────┘      └────────┬────────┘
              │                   │                       │
              │           ┌───────▼───────┐              │
              │           │ Instructor    │              │
              │           │ reviews       │              │
              │           └───┬───────┬───┘              │
              │               │       │                  │
              │      ┌────────▼┐ ┌────▼────────┐        │
              │      │ APPROVE │ │ REJECT       │        │
              │      └────┬────┘ └────┬────────┘        │
              │           │           │                  │
              │    ┌──────▼──────┐    │                  │
              │    │ ELIGIBLE    │    │ (blocked)        │
              │    │ level_progress│   │                  │
              │    └──────┬──────┘    │                  │
              │           │           │                  │
              │           └─────┬─────┘                  │
              │                 │                        │
              ▼                 ▼                        ▼
    ┌─────────────────────────────────────────────────────────┐
    │              STUDENT BOOKS A SLOT                       │
    │   bookSlot() → AssessmentSlot (BOOKED)                 │
    │            → AssessmentAttempt (CREATED)                │
    │            → parentAttempt = previous attempt           │
    └─────────────────────────┬───────────────────────────────┘
                              │
    ┌─────────────────────────▼───────────────────────────────┐
    │              STUDENT TAKES THE EXAM                     │
    │   bindAttemptAtStart → bindAttemptSessionToken          │
    │   → IN_PROGRESS → SUBMITTED → EVALUATING → COMPLETED   │
    └─────────────────────────────────────────────────────────┘


╔══════════════════════════════════════════════════════════════════════╗
║                 OVERRIDE DECISION POINT (Live Monitoring)           ║
╚══════════════════════════════════════════════════════════════════════╝

                    ┌─────────────────────┐
                    │ Instructor reviews  │
                    │ blocked candidate   │
                    └──────────┬──────────┘
                               │
              ┌────────────────┼────────────────┐
              │                │                │
     ┌────────▼────────┐ ┌────▼─────┐ ┌────────▼────────┐
     │ ALLOW_REATTEMPT │ │  MARK_   │ │  KEEP_BLOCKED   │
     │                 │ │  INVALID │ │                 │
     └────────┬────────┘ └────┬─────┘ └────────┬────────┘
              │                │                │
    ┌─────────▼─────────┐     │      ┌─────────▼─────────┐
    │ Two-Person Approval│    │      │ Audit violation    │
    │ (if enabled)       │    │      │ recorded           │
    └─────────┬─────────┘    │      │ Student stays       │
              │                │      │ blocked forever     │
    ┌─────────▼─────────┐    │      └─────────────────────┘
    │ allowReattempt-   │    │
    │ Invalidation()    │    │
    │                   │    │
    │ • COMPLETED →     │    │
    │   INVALIDATED     │    │
    │ • TERMINATED →    │    │
    │   INVALIDATED     │    │
    │ • Other →         │    │
    │   ABANDONED       │    │
    │ • Slot → CANCELLED│    │
    └─────────┬─────────┘    │
              │                │
    ┌─────────▼─────────┐    │
    │ WebSocket notify   │    │
    │ REATTEMPT_ALLOWED  │    │
    │ rejoinAllowed=true │    │
    └─────────┬─────────┘    │
              │                │
    ┌─────────▼─────────┐    │
    │ Student sees       │    │
    │ "Reattempt Allowed"│   │
    │ → Rebooks slot     │    │
    └────────────────────┘    │
```

---

## 7. Database Schema & State Machines

### 7.1 Tables Involved

| Table | Role in Override | Role in Reattempt Request |
|-------|-----------------|--------------------------|
| `assessment_attempts` | Status changed (→ INVALIDATED/ABANDONED) | No direct change |
| `assessment_slots` | Status reset (→ CANCELLED then → BOOKED) | No direct change |
| `proctoring_sessions` | Status changed, rejectionReason updated | Not involved |
| `proctoring_violations` | Audit records created | Not involved |
| `proctoring_action_approvals` | Two-person approval tracking | Not involved |
| `reattempt_requests` | Not involved | Created, then reviewed |
| `level_progress` | Not directly changed | assessmentStatus → ELIGIBLE |
| `assessment_results` | Preserved (not deleted) | No change |

### 7.2 Attempt Status State Machine

```
                    ┌──────────────────────────┐
                    │         (none)           │
                    └───────────┬──────────────┘
                                │ createAttemptForBooking()
                                ▼
                    ┌──────────────────────────┐
                    │        CREATED           │
                    └───────────┬──────────────┘
                                │ bindAttemptAtStart()
                                ▼
                    ┌──────────────────────────┐
                    │        ELIGIBLE          │
                    └───────────┬──────────────┘
                                │ bindAttemptSessionToken()
                                ▼
                    ┌──────────────────────────┐
                    │        STARTED           │
                    └───────────┬──────────────┘
                                │ heartbeat (exam window live)
                                ▼
                    ┌──────────────────────────┐
                    │      IN_PROGRESS         │◄─── rejoin
                    └─────┬─────────────┬──────┘
                          │             │
              finishAssessment()        │ terminate/VIOLATION
                          │             │
                          ▼             ▼
                    ┌──────────┐  ┌──────────────┐
                    │SUBMITTED │  │  TERMINATED   │───► ALLOW_REATTEMPT
                    └────┬─────┘  └──────────────┘           │
                         │                                   ▼
                         ▼                           ┌──────────────┐
                    ┌──────────┐                     │ INVALIDATED  │
                    │EVALUATING│                     │ (gate reopens)│
                    └────┬─────┘                     └──────────────┘
                         │
                         ▼
                    ┌──────────┐──── ALLOW_REATTEMPT ──┐
                    │COMPLETED │                       ▼
                    └──────────┘              ┌──────────────┐
                                              │ INVALIDATED  │
                                              │ (gate reopens)│
                                              └──────────────┘

    Other terminal states:
    • ABANDONED  — pre-start attempt disclaimed by ALLOW_REATTEMPT
    • EXPIRED    — booking window passed without starting
```

### 7.3 Slot Status State Machine

```
    BOOKED ──→ CONFIRMED ──→ IN_PROGRESS ──→ COMPLETED
       │            │              │
       │            │              └──→ EXPIRED (timeout)
       │            └──→ CANCELLED (instructor/student cancel)
       └──→ CANCELLED (ALLOW_REATTEMPT override resets slot)
                  │
                  └──→ BOOKED (student rebooks after override)
```

### 7.4 Level Progress Assessment Status

```
    NOT_STARTED ──→ ELIGIBLE ──→ BOOKED ──→ IN_PROGRESS ──→ PASSED
                                    │                        │
                                    │                   ──→ FAILED ──→ REATTEMPT_REQUIRED
                                    │                                          │
                                    └──→ LOCKED (prereqs)                      │
                                                                              ▼
                                                                    (after instructor approval)
                                                                       → ELIGIBLE (again)
```

---

## 8. API Reference

### 8.1 Proctoring Override

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `POST` | `/api/proctoring/sessions/{sessionId}/override` | INSTRUCTOR/ADMIN | Allow reattempt / keep blocked / mark invalid |
| `GET` | `/api/proctoring/sessions/{sessionId}/unlock-status` | INSTRUCTOR/ADMIN | Check if student is blocked |

**Override Request Body:**
```json
{
  "action": "ALLOW_REATTEMPT | KEEP_BLOCKED | MARK_INVALID",
  "reason": "string (required)"
}
```

**Override Response (ALLOW_REATTEMPT success):**
```json
{
  "sessionId": "...",
  "assessmentId": 1,
  "studentId": 4,
  "studentName": "Student",
  "action": "ALLOW_REATTEMPT",
  "reviewedBy": "instructor@example.com",
  "reason": "...",
  "timestamp": "2026-08-31T14:30:00",
  "blocked": false,
  "message": "Reattempt has been allowed by instructor review"
}
```

**Override Response (two-person approval pending):**
```json
{
  "sessionId": "...",
  "status": "PENDING_APPROVAL",
  "message": "Second approver required"
}
```

### 8.2 Student Reattempt Request

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `POST` | `/api/student/levels/{levelId}/reattempt-request` | STUDENT | Submit reattempt request |
| `GET` | `/api/student/my-reattempt-requests` | STUDENT | Get request history |
| `GET` | `/api/instructor/levels/courses/{courseId}/reattempt-requests` | INSTRUCTOR | List pending requests |
| `POST` | `/api/instructor/levels/reattempt-requests/{requestId}/review` | INSTRUCTOR | Approve/reject request |

**Reattempt Request Body:**
```json
{
  "reason": "string (required)"
}
```

**Review Request Body:**
```json
{
  "approved": true,
  "comment": "string (optional)"
}
```

---

## 9. Authentication & Authorization

### 9.1 Override Flow

| Step | Check | Method |
|------|-------|--------|
| Faculty access | `findFacultyByEmail()` — role must be INSTRUCTOR or ADMIN | Spring Security + custom |
| Assessment ownership | `assertFacultyAccessToAssessment()` — instructor owns the course | `AuthorizationPolicyService` |
| Two-person approval | Different instructor must approve (if enabled) | `ensureTwoPersonApproval()` |

### 9.2 Reattempt Request Flow

| Step | Check | Method |
|------|-------|--------|
| Student role | `resolveStudent()` — role must be STUDENT | Controller |
| Level access | `assertLevelContentAccessible()` — level is unlocked | `LevelProgressionService` |
| Enrollment | Must be enrolled in the course | `CourseEnrollmentRepository` |
| Approval required | `level.requiresApproval` must be true | Business logic |
| Assessment status | Must be FAILED or LOCKED | Business logic |
| No pending request | No existing PENDING request for this level | Duplicate check |
| Attempt limit | `countAssessmentAttempts() < level.attemptLimit` | Business logic |
| Instructor ownership | `assertCourseOwner()` on review | `AuthorizationPolicyService` |

---

## 10. Frontend Components

### 10.1 Instructor Side — Proctoring Override

| Component | File | Purpose |
|-----------|------|---------|
| `ReattemptOverridePage` | `pages/Instructor/monitoring/ReattemptOverridePage.jsx` | Dedicated sub-page for override decisions |
| `MonitorLayout` | `pages/Instructor/monitoring/MonitorLayout.jsx` | Shared layout with assessment selector + nav |
| `useMonitorData` | `pages/Instructor/monitoring/useMonitorData.jsx` | Shared hook for queries, mutations, WebSocket |
| `ViolationTimelineModal` | Inline in `ReattemptOverridePage.jsx` | Shows per-student violation history |
| `ConfirmDialog` | `components/common/ConfirmDialog.jsx` | Confirm action with optional input |

**Data Flow:**
```
ReattemptOverridePage
  └── useMonitorData("blocked")
       ├── selectedAssessmentId → getAssessmentSummary → blockedCandidates
       ├── assessmentLogs → ViolationLogsTable
       └── overrideMut → POST /proctoring/sessions/{id}/override
```

### 10.2 Instructor Side — Student Reattempt Request

| Component | File | Purpose |
|-----------|------|---------|
| `InstructorLevelDetailPage` | `pages/Instructor/InstructorLevelDetailPage.jsx` | Shows reattempt requests + review dialog |
| `getReattemptRequests` | `features/instructor/instructorService.js` | API call for pending requests |
| `reviewReattemptRequest` | `features/instructor/instructorService.js` | API call for approve/reject |

### 10.3 Student Side

| Component | File | Purpose |
|-----------|------|---------|
| `LevelAssessmentPage` | `pages/Student/LevelAssessmentPage.jsx` | Submit reattempt request + book slot |
| `useProctoring` | `hooks/useProctoring.jsx` | Handle ALLOW_REATTEMPT WebSocket event |
| `SecureAssessmentPage` | `pages/Student/SecureAssessmentPage.jsx` | Handle reattempt during live exam |

**Student-Side WebSocket Handling** (`useProctoring.jsx`):
```javascript
// When receiving ALLOW_REATTEMPT via WebSocket:
const reattemptAllowed = data?.rejoinAllowed === true || data?.decision === 'ALLOW_REATTEMPT';
if (reattemptAllowed) {
  // Redirect student to booking/start flow
  // Do NOT treat as terminal kick-out
}
```

---

## 11. Race Conditions & Concurrency

| Race Condition | Protection | Implementation |
|---------------|------------|----------------|
| Two concurrent bookings (same window) | Pessimistic lock | `SELECT … FOR UPDATE` in `bookSlot()` |
| Submit + auto-submit expiry | 5-second grace period | `FINISH_GRACE_SECONDS` in `enforceSlotTimeOrProctoring()` |
| Submit + violation termination | Synchronized per (assessment, userId) | `synchronized (FINISH_LOCKS)` |
| Two concurrent finish requests | Idempotent check | `alreadyFinished` check + `DataIntegrityViolationException` catch |
| Duplicate booking (same window) | Unique constraint | `uq_slot_student_window` → reactivate existing row |
| Double session start | Synchronized per (assessment, student) | `synchronized (sessionStartLock)` |
| Override approval + auto-submit | Terminal status check | `finishAssessment()` returns null for TERMINATED/INVALIDATED |
| Concurrent reattempt + booking | Pre-checks in `bookSlot()` | `attemptsUsedForLimit()` + active-booking check |

---

## 12. Bugs & Issues Found

### 12.1 Critical Issues

#### Bug 1: Duplicate Slot Reset in `reviewBlockedSession()`
**Location:** `ProctoringService.java` lines 2027–2037

The `ALLOW_REATTEMPT` path in `reviewBlockedSession()` does:
```java
assessmentService.allowReattemptInvalidation(assessId, stuId); // This already resets the slot to CANCELLED
// Then separately:
slotRepository.findTopByAssessmentAndStudent(...).ifPresent(slot -> {
    slot.setStatus(AssessmentSlot.SlotStatus.BOOKED);
    slotRepository.save(slot);
});
```

**Problem:** `allowReattemptInvalidation()` sets the slot to `CANCELLED`. Then immediately after, the code finds that same slot and sets it to `BOOKED`. This means the slot goes `CANCELLED → BOOKED` in one transaction, bypassing the intended "student must rebook" flow. The slot should remain `CANCELLED` so the student must explicitly book again through `bookSlot()`.

**Impact:** Student's old slot is silently reactivated at `BOOKED` status instead of requiring a fresh booking. This could allow a student to start a reattempt without going through the normal booking flow (which includes capacity checks, attempt limit validation, etc.).

**Fix:** Remove the manual slot reset in `reviewBlockedSession()` — let `allowReattemptInvalidation()` handle it by leaving the slot as `CANCELLED`.

#### Bug 2: `level_progress` Not Updated on Proctoring Override
**Location:** `ProctoringService.reviewBlockedSession()` → `allowReattemptInvalidation()`

When an instructor grants `ALLOW_REATTEMPT` via the proctoring override, the system:
1. Invalidates the attempt ✅
2. Resets the slot ✅
3. Publishes WebSocket notification ✅

But does NOT:
- Update `level_progress.assessmentStatus` to `ELIGIBLE`
- Update `level_progress.levelStatus` to `IN_PROGRESS`

**Impact:** If the student's `level_progress.assessmentStatus` is `FAILED` (which it would be after a failed exam), the student may not see the "Book Slot" option on the frontend because the level dashboard still shows `FAILED` status. The student needs `ELIGIBLE` to book.

**However**, the `bookSlot()` method in `AssessmentService` checks `attemptsUsedForLimit()` and active booking status, NOT `level_progress.assessmentStatus`. So the booking may still work at the API level, but the **frontend UI may incorrectly hide the booking option** because it reads `level_progress.assessmentStatus`.

**Fix:** After `allowReattemptInvalidation()`, also call `approveReattempt(studentId, levelId)` to set `level_progress.assessmentStatus = ELIGIBLE`.

#### Bug 3: Two-Person Approval State Not Clear to Frontend
**Location:** `ProctoringService.ensureTwoPersonApproval()` → response handling

When two-person approval is enabled and the first instructor initiates `ALLOW_REATTEMPT`:
- Backend returns `{ status: "PENDING_APPROVAL", message: "Second approver required" }`
- Frontend `overrideMut` handles `onSuccess` → `toast.success("Reattempt allowed")`

**Problem:** The frontend shows "Reattempt allowed" success toast even when the actual status is `PENDING_APPROVAL`. The mutation's `onSuccess` callback doesn't distinguish between actual success and pending-approval state.

**Fix:** Check `result.status === "PENDING_APPROVAL"` in the `onSuccess` handler and show appropriate message.

### 12.2 Medium Issues

#### Issue 4: `getBlockedCandidates` Calculation in Frontend
**Location:** `useMonitorData.jsx`

The blocked candidates are computed from `assessmentSummary.candidates`, not from the proctoring sessions directly. This means:
- If `assessmentSummary` is stale (5s refetch interval), recently unblocked students still appear as blocked
- If a student was overridden via `ALLOW_REATTEMPT` but the summary hasn't refreshed yet, the instructor sees stale data

**Mitigation:** The `invalidateAll()` call after override triggers refetch, but there's a brief window of inconsistency.

#### Issue 5: Missing `blocked` Flag in Override Response
**Location:** `ProctoringService.reviewBlockedSession()` — KEEP_BLOCKED path

The KEEP_BLOCKED response includes `blocked: true` but doesn't include the `blocked` field in the WebSocket notification payload sent to the alerts topic. The student-side handler may not correctly interpret the KEEP_BLOCKED decision.

#### Issue 6: `reviewReattemptRequest` Doesn't Invalidate Query Cache
**Location:** `InstructorLevelDetailPage.jsx`

After reviewing a reattempt request, the mutation invalidates `instructor-reattempt-requests` but doesn't invalidate `level-dashboard` or `level-assessment` queries. The student's level dashboard may not immediately reflect the `ELIGIBLE` status.

#### Issue 7: No Notification to Student on Reattempt Request Review
The student reattempt request flow is entirely HTTP-based with no WebSocket or polling. When the instructor approves/rejects, the student has no way to know except by manually refreshing the page.

### 12.3 Low Issues

#### Issue 8: `UNUSED_ENDPOINTS`
As noted in `student-document.md`:
- `/student/my-reattempt-requests` — endpoint exists but no frontend component uses it
- `/assessments/:id/unlock-status` — endpoint exists but no frontend component uses it

#### Issue 9: `normalizePolicyReason()` Used for Both Action and Reason
In `reviewBlockedSession()`, `normalizePolicyReason()` is called on `request.getAction()` to normalize the action string. This function was originally designed for violation reasons, not action types. If the action contains unexpected characters, it could be silently transformed.

#### Issue 10: `captureViolationScreenshot()` Called During Override
During `ALLOW_REATTEMPT`, the code captures a violation screenshot from the session's cached frames. If the session was terminated long ago and frames have been evicted from the cache, this silently returns null. Not a bug, but the audit record may lack screenshot data.

---

## 13. Edge Cases & Failure Scenarios

### 13.1 Edge Cases

| Scenario | Expected Behavior | Actual Behavior |
|----------|-------------------|-----------------|
| Override session that's already INVALIDATED | Should be idempotent or error | `allowReattemptInvalidation()` is idempotent — INVALIDATED attempts stay INVALIDATED |
| Override after student already rebooked | Should not affect new attempt | New attempt is separate — override only affects the latest attempt |
| Two-person approval: same instructor tries to approve own request | Should be rejected | ✅ `ensureTwoPersonApproval()` checks `requestedBy != approval.getRequestedBy()` |
| Student submits reattempt request while already ELIGIBLE | Should be rejected | ✅ `createReattemptRequest()` requires FAILED/LOCKED status |
| Override during auto-submit (inactivity timeout) | Race condition possible | Protected by `FINISH_GRACE_SECONDS` (5s) and synchronized finish |
| Instructor approves reattempt request for student who was already approved | Should update to APPROVED | ✅ Checks `request.getStatus() != PENDING` → error if already reviewed |
| Student's level is LOCKED (prerequisites not met) | Cannot submit reattempt request | ✅ `createReattemptRequest()` calls `getAccessibleProgress()` which rejects LOCKED levels |
| Attempt limit already reached when override grants reattempt | Override still works (INVALIDATED doesn't count) | ✅ `attemptsUsedForLimit()` only counts COMPLETED + EXPIRED |
| Concurrent override + student finish | Override wins, finish is discarded | Protected by TERMINATED/INVALIDATED check in `finishAssessment()` |

### 13.2 Failure Scenarios

| Scenario | Recovery |
|----------|----------|
| WebSocket fails to deliver REATTEMPT_ALLOWED to student | Student must refresh page; `getAssessmentUnlockStatus` endpoint can check |
| Database transaction fails during override | `@Transactional` rolls back all changes; no partial state |
| Two-person approval record expires (PENDING forever) | No cleanup mechanism — stale PENDING approvals accumulate |
| Student's slot was COMPLETED before override | `allowReattemptInvalidation()` only changes the attempt, not the slot if COMPLETED |
| Override while student is mid-code-run | Code run completes normally; override only takes effect on finish |

---

## 14. Cross-Role Synchronization

### 14.1 Data Flow Between Roles

```
Student                    Instructor                 Admin
  │                           │                        │
  │── Submit reattempt ──────►│                        │
  │   request (HTTP)          │                        │
  │                           │── Review request ─────►│
  │◄── (no notification) ─────│   (HTTP)               │
  │                           │                        │
  │── Book slot ─────────────►│                        │
  │   (after approval)        │                        │
  │                           │                        │
  │◄── LIVE EXAM ────────────►│                        │
  │   (WebSocket events)      │                        │
  │                           │── Terminate session ──►│
  │◄── TERMINATED ────────────│   (WebSocket)          │
  │                           │                        │
  │                           │── Override: ALLOW ─────►│
  │◄── REATTEMPT_ALLOWED ─────│   (WebSocket)          │
  │   (rejoinAllowed=true)    │                        │
  │                           │                        │
  │── Rebook slot ───────────►│                        │
  │── Fresh attempt ─────────►│                        │
```

### 14.2 Notification Gaps

| Event | Student Notified? | Instructor Notified? | Method |
|-------|-------------------|---------------------|--------|
| Reattempt request submitted | N/A | ❌ No real-time notification | HTTP only |
| Reattempt request approved | ❌ No real-time notification | N/A | HTTP only |
| Reattempt request rejected | ❌ No real-time notification | N/A | HTTP only |
| ALLOW_REATTEMPT override | ✅ WebSocket | ✅ WebSocket | `/topic/proctoring/.../alerts` |
| KEEP_BLOCKED override | ❌ (student already blocked) | ✅ WebSocket | `/topic/proctoring/.../alerts` |
| MARK_INVALID override | ✅ WebSocket | ✅ WebSocket | `/topic/proctoring/.../status` |

### 14.3 State Consistency Across Tables

After `ALLOW_REATTEMPT`:

| Table | Column | Before | After |
|-------|--------|--------|-------|
| `assessment_attempts` | status | COMPLETED/TERMINATED | INVALIDATED |
| `assessment_attempts` | parent_attempt_id | null | null (unchanged) |
| `assessment_slots` | status | BOOKED/IN_PROGRESS | CANCELLED |
| `assessments` | booked_slots | N | N-1 (resynced) |
| `proctoring_sessions` | rejection_reason | various | "REATTEMPT_ALLOWED" |
| `proctoring_sessions` | status | TERMINATED | TERMINATED (unchanged) |
| `proctoring_violations` | — | — | New row: REATTEMPT_ALLOWED |
| `level_progress` | assessment_status | FAILED/LOCKED | **NOT CHANGED** ⚠️ |
| `reattempt_requests` | — | — | Not involved |

**⚠️ Inconsistency:** `level_progress.assessmentStatus` is NOT updated by the proctoring override flow. This is a **data consistency gap** between Mechanism A (override) and Mechanism B (reattempt request).

---

## Appendix A: Constants & Enums

### Attempt Statuses
```
CREATED, ELIGIBLE, STARTED, IN_PROGRESS, SUBMITTED, EVALUATING, COMPLETED,
TERMINATED, ABANDONED, INVALIDATED, EXPIRED
```

### Slot Statuses
```
BOOKED, CONFIRMED, CHECKED_IN, IN_PROGRESS, COMPLETED, EXPIRED, CANCELLED
```

### Session Statuses (Proctoring)
```
PENDING_APPROVAL, APPROVED, REJECTED, IN_PROGRESS, RECONNECTED,
TERMINATED, INVALIDATED, ENDED
```

### Override Actions
```
ALLOW_REATTEMPT, KEEP_BLOCKED, MARK_INVALID (alias: INVALIDATE)
```

### Level Assessment Statuses
```
NOT_STARTED, ELIGIBLE, BOOKING_REQUIRED, BOOKED, IN_PROGRESS, PASSED, FAILED, LOCKED
```

### Reattempt Request Statuses
```
PENDING, APPROVED, REJECTED, EXPIRED
```

### Level Overall Statuses
```
LOCKED, AVAILABLE, IN_PROGRESS, COMPLETED, FAILED, REATTEMPT_REQUIRED
```

---

## Appendix B: Key Service Methods

| Method | Class | Purpose |
|--------|-------|---------|
| `reviewBlockedSession()` | ProctoringService | Main override handler |
| `ensureTwoPersonApproval()` | ProctoringService | Two-instructor approval gate |
| `allowReattemptInvalidation()` | AssessmentService | Non-destructive attempt invalidation |
| `markAttemptInvalid()` | AssessmentService | Mark attempt as INVALIDATED |
| `attemptsUsedForLimit()` | AssessmentService | Count attempts against limit (COMPLETED + EXPIRED only) |
| `createReattemptRequest()` | LevelProgressionService | Student submits reattempt request |
| `reviewReattemptRequest()` | LevelProgressionService | Instructor approves/rejects request |
| `approveReattempt()` | LevelProgressionService | Set level_progress to ELIGIBLE |
| `bookSlot()` | AssessmentService | Book a slot + create attempt |
| `isRejoinBlockedTermination()` | ProctoringService | Check if session blocks rejoin |
| `terminateSessionWithReason()` | ProctoringService | Terminate session + cascade |

---

*Document generated August 2026. Covers the complete Reattempt & Override system across Admin, Instructor, and Student roles.*
