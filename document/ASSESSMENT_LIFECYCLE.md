# Assessment Lifecycle — Complete Documentation

**Project:** Learning & Assessment Portal  
**Date:** 2026-08-21  
**Scope:** Full student journey from booking through evaluation and reattempt

---

## Table of Contents

1. [Overview](#1-overview)
2. [Lifecycle State Diagram](#2-lifecycle-state-diagram)
3. [Phase 1: Booking](#3-phase-1-booking)
4. [Phase 2: Assessment Start](#4-phase-2-assessment-start)
5. [Phase 3: Attempt](#5-phase-3-attempt)
6. [Phase 4: In-Progress (Run / Submit / Violation / Expiry)](#6-phase-4-in-progress)
7. [Phase 5: Submission & Evaluation](#7-phase-5-submission--evaluation)
8. [Phase 6: Result](#8-phase-6-result)
9. [Phase 7: Reattempt](#9-phase-7-reattempt)
10. [Complete End-to-End Flowchart](#10-complete-end-to-end-flowchart)
11. [State Transition Reference](#11-state-transition-reference)
12. [Race Condition Handling](#12-race-condition-handling)
13. [Database Entities & Relationships](#13-database-entities--relationships)

---

## 1. Overview

The assessment lifecycle is a **unified, type-agnostic** pipeline. Whether the assessment is **Coding** (Java/Python/C/C++/JS), **MCQ**, **Linux** (command-line tasks), or any future type, the student always follows the same path:

```
Booking → Assessment Start → Attempt → Submission → Evaluation → Result → [Reattempt]
```

Only the **execution strategy** differs per type:
- **Coding** → Judge0 code execution (compile + run against test cases)
- **MCQ** → Server-side answer comparison with optional negative marking
- **Linux** → Per-question state-based verifiers against the student's Docker container

The backend is **authoritative** for all lifecycle decisions. The frontend displays state but never independently determines permissions.

---

## 2. Lifecycle State Diagram

### Assessment Status Lifecycle
```
DRAFT → PUBLISHED → SCHEDULED → OPEN → CLOSED → ARCHIVED
                    ↓                         ↑
              (booking window)          (auto-close sweep)
```

### Slot (Booking) Status Lifecycle
```
       ┌─────────────────────────────────────────────────┐
       │                                                 │
       ▼                                                 │
    BOOKED ──→ CONFIRMED ──→ CHECKED_IN ──→ IN_PROGRESS │
       │           │              │              │       │
       │           │              │              ▼       │
       │           │              │          COMPLETED   │
       │           │              │              │       │
       ▼           ▼              ▼              │       │
     EXPIRED    CANCELLED     CANCELLED         │       │
       │           │                             │       │
       └───────────┴─────────────────────────────┘       │
                    (ALLOW_REATTEMPT)                    │
                         ▼                               │
                    CANCELLED ──→ rebook ──→ BOOKED ─────┘
```

### Attempt Status Lifecycle
```
    ┌──────────────────────────────────────────────────────────────┐
    │                                                              │
    ▼                                                              │
  CREATED ──→ ELIGIBLE ──→ STARTED ──→ IN_PROGRESS ──→ SUBMITTED  │
    │              │            │            │             │       │
    │              │            │            │             ▼       │
    │              │            │            │         EVALUATING  │
    │              │            │            │             │       │
    │              │            │            │             ▼       │
    │              │            │            │         COMPLETED   │
    │              │            │            │             │       │
    │              │            │            │             │       │
    ▼              ▼            ▼            ▼             │       │
  ABANDONED    ABANDONED   TERMINATED   TERMINATED       │       │
    │              │            │            │             │       │
    │              │            │            │             │       │
    └──────────────┴────────────┴────────────┘             │       │
                    (ALLOW_REATTEMPT)                      │       │
                         ▼                                 │       │
                    INVALIDATED ◄──────────────────────────┘       │
                         │                                        │
                         └──→ new booking → new CREATED ──────────┘
```

---

## 3. Phase 1: Booking

### 3.1 What Happens

The student selects a time slot (date + hour window) for the assessment and books it. This creates:
1. An **AssessmentSlot** row (the booking record)
2. An **AssessmentAttempt** row (the attempt lifecycle record)

### 3.2 Flow

```
Student selects date + slot hour
        │
        ▼
┌─ bookSlot(assessmentId, userId, request) ──────────────────────┐
│                                                                 │
│  1. expireStaleBookings() ── auto-expire missed previous slots  │
│  2. checkAssessmentUnlock() ── verify module prerequisites met  │
│  3. Pessimistic lock on assessment row (serialize concurrency)  │
│  4. Check global/per-window capacity                            │
│  5. attemptsUsedForLimit() ── verify attempt limit not exceeded  │
│  6. No active booking exists for this assessment                │
│  7. validateSlotSelection() ── date/index within window          │
│  8. Window not full (per-slot capacity)                         │
│  9. INSERT slot (BOOKED) + create attempt (CREATED)             │
│ 10. Resync booked_slots count                                   │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

### 3.3 Key Validations

| Check | Failure Response |
|-------|-----------------|
| Assessment locked (prerequisites not met) | 403 "Assessment is locked" |
| Attempt limit reached | 409 "Attempt limit reached" |
| Already has active booking | 409 "You already have an active booking" |
| Slot window full | 409 "This time slot is full" |
| Global capacity full (legacy mode) | 409 "All slots are full" |
| Slot date/index out of range | 400 "Slot date and index are invalid" |
| Lock conflict (concurrent booking) | 409 "This slot is temporarily busy" |

### 3.4 Concurrency Control

Two concurrent bookings for the same window are serialized by a **pessimistic write lock** on the assessment row (`SELECT … FOR UPDATE`). The lock is held only during the capacity check + INSERT, minimizing contention. Residual deadlocks are caught and converted to clean 409 responses.

### 3.5 Attempt Creation

Every booking creates exactly one attempt row:
- `attemptNumber` = total existing attempts + 1
- `status` = CREATED
- `slot` = reference to the booking
- `parentAttempt` = the previous attempt (for reattempt chaining)
- `deadlineAt` = slot end time (slot start + duration minutes)
- `effectiveDeadlineAt` = same as deadlineAt (extended by time extensions)

---

## 4. Phase 2: Assessment Start

### 4.1 What Happens

The student navigates to the exam and starts the proctoring session. The system:
1. Validates the slot window is live (current time within the booked hour)
2. Creates or resumes a proctoring session
3. Binds the attempt to the exam start
4. Freezes the per-attempt question draw

### 4.2 Flow

```
Student clicks "Start Exam"
        │
        ▼
┌─ ProctoringService.startSession() ─────────────────────────────┐
│                                                                 │
│  1. Verify active BOOKED/CONFIRMED/CHECKED_IN slot for today   │
│  2. Check slot window: now must be within [slotStart, slotEnd]  │
│  3. enforceNoRejoinAfterViolationTermination()                  │
│     └─ Check for any rejoin-blocked TERMINATED session          │
│  4. Single-device lock: reject if active session exists         │
│  5. bindAttemptAtStart() ── CREATED → ELIGIBLE                  │
│     └─ Freezes question draw (questionSetJson)                  │
│  6. Create ProctoringSession (PENDING_APPROVAL or IN_PROGRESS)  │
│  7. For AI proctoring: register face → start AI session         │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
        │
        ▼
┌─ bindAttemptAtStart() ─────────────────────────────────────────┐
│                                                                 │
│  1. Find startable attempt (CREATED/ELIGIBLE/STARTED/IN_PROGRESS)│
│  2. If none exists, create fresh attempt on active booking      │
│  3. If booking is terminal (EXPIRED/COMPLETED), return null     │
│  4. CREATED → ELIGIBLE                                         │
│  5. Record device hash                                          │
│  6. Set startedAt timestamp                                     │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
        │
        ▼
┌─ assignedQuestionsForAttempt() ─────────────────────────────────┐
│                                                                 │
│  1. Check if attempt has frozen questionSetJson                 │
│     YES → load and return (idempotent across refresh)           │
│     NO → compute draw:                                         │
│       - Coding: 1 EASY + 1 MEDIUM (or questionCount draw)      │
│       - MCQ/Linux: all questions (or questionCount draw)        │
│       - Seeded random (attemptId-based, deterministic)          │
│  2. Freeze into questionSetJson on the attempt                  │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

### 4.3 Attempt Lifecycle During Start

```
CREATED ──bindAttemptAtStart──→ ELIGIBLE ──bindAttemptSessionToken──→ STARTED
                                                         │
                                                         ▼
                                                    IN_PROGRESS
                                                 (exam is live)
```

### 4.4 Key Design Decision: Frozen Question Set

The question draw is **computed once and frozen** into `questionSetJson` on the attempt row. This guarantees:
- The student sees the same questions on every page load/refresh
- The scoring denominator matches exactly
- The instructor report shows the same questions
- Each reattempt gets a genuinely different set (different seed)

---

## 5. Phase 3: Attempt

### 5.1 What Is an Attempt

An attempt is the **immutable lifecycle record** of one exam try. It captures:
- Which questions were drawn (frozen)
- When the exam started and ended
- Device and session-token binding (single-device lock)
- Parent attempt link (reattempt chain)
- Time extensions
- The final result reference

### 5.2 Attempt States Explained

| State | Meaning | Counts Toward Limit |
|-------|---------|---------------------|
| **CREATED** | Attempt row exists (from booking), exam not yet started | No |
| **ELIGIBLE** | Bound at exam start, questions frozen, ready for IN_PROGRESS | No |
| **STARTED** | Session token bound, proctoring session active | No |
| **IN_PROGRESS** | Exam is live — student can run/submit code | No |
| **SUBMITTED** | finishAssessment called, submissions collected | No |
| **EVALUATING** | Scoring in progress (MCQ re-score, Linux evaluate) | No |
| **COMPLETED** | Result persisted, attempt is final | **Yes** |
| **TERMINATED** | Session ended by proctoring system (violation/instructor) | No |
| **ABANDONED** | Pre-start attempt abandoned by ALLOW_REATTEMPT | No |
| **INVALIDATED** | Post-finish attempt disclaimed by ALLOW_REATTEMPT | No |
| **EXPIRED** | Booking window passed without starting (no-show) | **Yes** |

### 5.3 Attempt Limit Enforcement

```java
attemptsUsedForLimit(assessmentId, userId) =
    count(COMPLETED attempts) + count(EXPIRED slots)
```

Only COMPLETED and EXPIRED count. TERMINATED, INVALIDATED, and ABANDONED do **not** count — this is what makes ALLOW_REATTEMPT work (it converts COMPLETED→INVALIDATED or TERMINATED→INVALIDATED, reopening the gate).

---

## 6. Phase 4: In-Progress

### 6.1 During the Exam

Once IN_PROGRESS, the student can:
- **Run code** (coding assessments) → `POST /assessments/run`
- **Submit code** (coding) → `POST /assessments/submit`
- **Save MCQ answer** → `POST /assessments/{id}/questions/{qid}/mcq-answer`
- **Save Linux script** → `POST /assessments/{id}/questions/{qid}/script-answer`
- **Start/verify Linux environment** → `POST /linux-env/{id}/start`, `POST /linux-env/{id}/exec`

### 6.2 Slot Time Enforcement

Every action calls `enforceSlotTimeOrProctoring()`:

```
Is slotStartHour null (non-slot assessment)?
    YES → no window enforcement, proceed
    NO  → find active slot for today
           └─ No active slot? → 403 "No active slot booking for today"
           └─ Check effectiveDeadline (slot end + extensions)
              └─ Now > deadline + grace? → 403 "Exam time has ended"
```

### 6.3 Concurrency Safety: run + submit

Both `runCode()` and `submitCode()` are synchronized per (assessment, userId):

```java
synchronized (RUN_SUBMIT_LOCKS.computeIfAbsent(assessmentId + ":" + userId, k -> new Object())) {
    // validate → execute → save
}
```

This prevents:
- Two concurrent submits creating duplicate submissions
- A run racing with a submit for the same question
- Duplicate submission records

### 6.4 Violation Handling

```
Violation detected (AI / client / instructor)
        │
        ▼
┌─ ProctoringService ──────────────────────────────────────────┐
│                                                               │
│  1. Record ProctoringViolation (severity, type, screenshot)  │
│  2. Update session counters (totalViolations, riskScore)     │
│  3. enforceImmediateTerminationOnDetectedViolations()         │
│     ├─ CRITICAL severity? → TERMINATE IMMEDIATELY            │
│     ├─ HIGH severity + count >= maxViolationLimit? → TERMINATE│
│     └─ Otherwise → no termination (counter only)              │
│                                                               │
└───────────────────────────────────────────────────────────────┘
        │ (if terminated)
        ▼
┌─ terminateSessionWithReason() ───────────────────────────────┐
│                                                               │
│  1. Session → TERMINATED                                      │
│  2. Attempt → TERMINATED (locked, cannot restart)             │
│  3. Release AI session + lease                                │
│  4. autoSubmitIfConfigured() → finishAssessmentAsync()        │
│     └─ Result created with current score (best-effort)        │
│  5. Cancel active execution jobs (free pool resources)        │
│  6. WebSocket: SESSION_TERMINATED to student                  │
│  7. If rejoin-blocking reason: SESSION_BLOCKED +              │
│     REATTEMPT_REQUESTED to instructor                         │
│                                                               │
└───────────────────────────────────────────────────────────────┘
```

### 6.5 Expiry Handling

Two paths ensure stale bookings are cleaned up:

**Path A — On-demand (lazy):**
```
bookSlot() calls expireStaleBookings()
  └─ For each active slot whose window has ended:
       └─ Has result? → COMPLETED
       └─ No result?  → EXPIRED (counts toward attempt limit)
```

**Path B — Hourly sweep:**
```
cleanupExpiredSlotBookings() @Scheduled(cron="0 0 * * * *")
  └─ Finds all active slots with slotTime before now
       └─ Respects time extensions (effectiveDeadlineAt)
       └─ Respects midnight-wrapping windows
       └─ Marks slot + attempt as COMPLETED or EXPIRED
       └─ Cancels active execution jobs
```

---

## 7. Phase 5: Submission & Evaluation

### 7.1 finishAssessment Flow

```
Student clicks "Submit" / Timer expires / Auto-submit
        │
        ▼
┌─ finishAssessment(assessmentId, userId) ───────────────────────┐
│                                                                 │
│  SYNCHRONIZED on (assessment:userId) lock                       │
│                                                                 │
│  1. Check TERMINATED/INVALIDATED attempt → skip (return null)   │
│  2. Check alreadyFinished (existing result + COMPLETED slot)    │
│  3. enforceSlotTimeOrProctoring(assessment, userId, GRACE)      │
│  4. resolveStartableAttempt() → find active attempt             │
│  5. Collect latest submissions per question                     │
│  6. Attempt → SUBMITTED (set submittedAt)                       │
│                                                                 │
│  ── Phase A: Linux evaluation (OUTSIDE transaction, up to 120s)│
│  7. evaluateLinuxMarkedSheet() ── per-question verifiers        │
│     └─ For each Linux question:                                 │
│        a. Check for custom verificationScript                   │
│        b. Fall back to bundled verifier (classpath:linux/verifiers/qN.sh)│
│        c. Run against student's Docker container                │
│        d. Parse output: CHECK|id|PASS|FAIL|message              │
│        e. Store structured result in submission.output          │
│                                                                 │
│  ── Phase B: MCQ re-scoring + totals                            │
│  8. scoreLatestSubmissions()                                    │
│     ├─ MCQ: re-score from stored option text                   │
│     │   └─ Correct → +100% of marks                            │
│     │   └─ Wrong → -negativeMarking% of marks (clamped ≥ 0)    │
│     ├─ Coding: use existing Judge0 test-case scores             │
│     ├─ Linux: use PASSED/FAILED from step 7                     │
│     └─ Unanswered questions → 0 marks in denominator            │
│                                                                 │
│  ── Phase C: Atomic commit (inside transaction)                 │
│  9. ATOMIC TRANSACTION:                                         │
│     a. Re-check attempt limit (race-safe)                       │
│     b. Slot → COMPLETED                                         │
│     c. Sync proctoring session to COMPLETED                     │
│     d. Attempt → EVALUATING                                     │
│     e. Create AssessmentResult (totalScore, maxScore, %)        │
│     f. Link result to attempt                                   │
│     g. Attempt → COMPLETED (set completedAt)                    │
│     h. If passed: mark course enrollment as completed           │
│                                                                 │
│  10. Cancel remaining execution jobs (free pool resources)      │
│  11. Return AssessmentResultResponse                            │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

### 7.2 Scoring Rules

| Type | Scoring Method | Partial Credit |
|------|---------------|----------------|
| **Coding** | Judge0 test-case pass rate × question marks | Yes (by test cases) |
| **MCQ** | Correct = full marks; Wrong = -negativeMarking% of marks | No |
| **Linux** | Per-question verifier: PASSED = full, PARTIAL = proportional, FAILED = 0 | Yes (partial checks) |
| **Unanswered** | 0 marks, counts in denominator | N/A |

### 7.3 Percentage Calculation

```
percentage = (totalScore / maxScore) × 100
           = max(0, (totalScore / maxScore) × 100)   // clamped at 0

passed = percentage ≥ passMarks (instructor-configured)
```

Negative marking can push `totalScore` below zero — the percentage is clamped at 0%.

### 7.4 Result Visibility

```
ResultVisibility.IMMEDIATE → result is published automatically
ResultVisibility.MANUAL   → instructor must manually publish
```

---

## 8. Phase 6: Result

### 8.1 Result Structure

```
AssessmentResult
├── resultId
├── assessment → Assessment
├── student → User
├── attempt → AssessmentAttempt (the finalized attempt)
├── attemptNumber (1, 2, 3, ...)
├── totalScore (raw marks earned)
├── maxScore (maximum possible marks)
├── percentage (totalScore / maxScore × 100)
├── published (boolean)
├── codeReviewEligible (90 ≤ percentage < 99)
├── reviewStatus (NONE / REQUESTED / IN_REVIEW / COMPLETED)
├── instructorFeedback
├── completedAt
└── bookmarkedCount
```

### 8.2 Result Response (API)

```json
{
  "resultId": 1,
  "assessmentId": 5,
  "assessmentTitle": "Java Midterm",
  "totalScore": 85.0,
  "maxScore": 100.0,
  "percentage": 85.0,
  "passed": true,
  "passMarks": 60,
  "attemptNumber": 1,
  "attemptLimit": 3,
  "resultVisibility": "IMMEDIATE",
  "published": true,
  "codeReviewEligible": false,
  "reviewStatus": "NONE",
  "completedAt": "2026-08-21T14:30:00",
  "bookmarkedCount": 2,
  "executionSummary": {
    "totalQuestions": 10,
    "fullyPassed": 8,
    "partiallyPassed": 1,
    "failed": 1,
    "totalTestCases": 50,
    "passedTestCases": 42,
    "accuracy": 84.0,
    "totalMarks": 100.0,
    "obtainedMarks": 85.0,
    "maxMarks": 100.0
  },
  "questionDetails": [...]
}
```

### 8.3 Result Display Rules

- Result is shown **only after** the attempt reaches COMPLETED status
- TERMINATED attempts do **not** get results unless auto-submit succeeds before termination
- The frontend fetches `GET /assessments/{id}/result?userId=X` which requires a COMPLETED result
- If no result exists → "Evaluation in progress" message

---

## 9. Phase 7: Reattempt

### 9.1 When Reattempts Are Allowed

Reattempts are possible when:
1. `attemptLimit` is null (unlimited) OR `attemptsUsedForLimit() < attemptLimit`
2. No active booking exists for the assessment
3. The instructor has granted an ALLOW_REATTEMPT override (for violation-terminated attempts)

### 9.2 Reattempt Flow

```
Instructor grants ALLOW_REATTEMPT (from Live Monitoring dashboard)
        │
        ▼
┌─ ProctoringService.overrideSession() ─────────────────────────┐
│                                                                 │
│  1. Two-person approval check                                  │
│  2. assessmentService.allowReattemptInvalidation()              │
│     ├─ COMPLETED attempt → INVALIDATED                         │
│     ├─ TERMINATED attempt → INVALIDATED                        │
│     ├─ Other active → ABANDONED                                │
│     └─ Reset slot → CANCELLED (reopen booking gate)            │
│  3. Session → INVALIDATED                                      │
│  4. Publish REATTEMPT_ALLOWED + rejoinAllowed=true              │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
        │
        ▼
Student sees "Reattempt Allowed" → navigates to booking
        │
        ▼
┌─ bookSlot() [same as initial booking] ────────────────────────┐
│                                                                 │
│  - attemptsUsedForLimit() = 0 (INVALIDATED doesn't count)       │
│  - Slot was reset to CANCELLED (no active booking)              │
│  - New slot BOOKED + new attempt CREATED                        │
│  - parentAttempt = the old INVALIDATED attempt                  │
│  - New frozen question draw (different seed)                    │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

### 9.3 Key Reattempt Properties

| Property | Behavior |
|----------|----------|
| **History preserved** | Old attempt, submissions, results, violations all kept |
| **Attempt count** | INVALIDATED attempts don't count toward limit |
| **Slot reset** | Old slot → CANCELLED, student can rebook |
| **Question draw** | Fresh draw with new seed (different questions) |
| **Parent link** | `parentAttempt` chains to old attempt for audit trail |
| **Audit log** | OVERRIDE_ALLOW_REATTEMPT event recorded |

---

## 10. Complete End-to-End Flowchart

```
┌──────────────────────────────────────────────────────────────────────┐
│                     COMPLETE ASSESSMENT LIFECYCLE                    │
└──────────────────────────────────────────────────────────────────────┘

    STUDENT                                    BACKEND
    ══════                                     ══════

    1. Browse available assessments
       ──────────────────────────→    GET /assessments/available
       ←──────────────────────────    Returns open assessments with
                                      slot schedule + availability

    2. Select date + time slot
       ──────────────────────────→    POST /assessments/{id}/book
                                      │
                                      ├─ expireStaleBookings()
                                      ├─ checkAssessmentUnlock()
                                      ├─ Pessimistic lock on assessment
                                      ├─ Check capacity + attempt limit
                                      ├─ INSERT slot (BOOKED)
                                      ├─ INSERT attempt (CREATED)
                                      └─ Resync booked_slots count
       ←──────────────────────────    Slot + attempt created

    3. Proctoring setup
       ──────────────────────────→    POST /proctoring/sessions/start
                                      │
                                      ├─ Validate slot window (today's hour)
                                      ├─ enforceNoRejoinAfterViolationTermination()
                                      ├─ Single-device lock check
                                      ├─ bindAttemptAtStart()
                                      │   └─ CREATED → ELIGIBLE
                                      │   └─ Freeze question draw
                                      ├─ Create ProctoringSession
                                      └─ Start AI session (if AI proctoring)
       ←──────────────────────────    Session ID + status

    4. Instructor approves session (if AI proctoring)
       ←──────────────────────────    POST /proctoring/sessions/{id}/approve

    5. Start exam
       ──────────────────────────→    POST /proctoring/sessions/{id}/start-exam
                                      │
                                      ├─ bindAttemptSessionToken()
                                      │   └─ ELIGIBLE → STARTED
                                      └─ Session → IN_PROGRESS
       ←──────────────────────────    Session token + frozen questions

    6. Exam is live (IN_PROGRESS)
       ┌─────────────────────────────────────────────────────┐
       │  FOR EACH QUESTION:                                 │
       │                                                     │
       │  Coding:                                            │
       │    Run code → POST /assessments/run                 │
       │    Submit  → POST /assessments/submit               │
       │    → Judge0 execution (async)                       │
       │    → Test cases evaluated                           │
       │    → Submission saved with score                    │
       │                                                     │
       │  MCQ:                                               │
       │    Save answer → POST .../mcq-answer                │
       │    → Submission saved (PENDING, score=0)            │
       │    → Re-scored at finish time                       │
       │                                                     │
       │  Linux:                                             │
       │    Start environment → POST /linux-env/{id}/start   │
       │    Execute commands  → POST /linux-env/{id}/exec    │
       │    Save script      → POST .../script-answer        │
       │    Verify tasks     → POST .../linux-progress/eval  │
       │    → Per-question verifiers against container state  │
       │                                                     │
       │  DURING EXAM:                                       │
       │    • heartbeat (keep session alive)                 │
       │    • analyze-frame (AI webcam/screen analysis)      │
       │    • enforceSlotTimeOrProctoring() on every action  │
       │    • Violations recorded and escalated              │
       └─────────────────────────────────────────────────────┘

    7. Submit exam (manual or auto-submit)
       ──────────────────────────→    POST /assessments/{id}/finish
                                      │
                                      ├─ Check TERMINATED/INVALIDATED → skip
                                      ├─ enforceSlotTimeOrProctoring(+grace)
                                      ├─ Collect latest submissions per question
                                      ├─ Attempt → SUBMITTED
                                      │
                                      │  PHASE A (outside transaction):
                                      ├─ evaluateLinuxMarkedSheet()
                                      │   └─ Per-question verifiers in container
                                      │
                                      │  PHASE B:
                                      ├─ scoreLatestSubmissions()
                                      │   ├─ MCQ: re-score from stored option
                                      │   ├─ Coding: use Judge0 scores
                                      │   ├─ Linux: use verifier results
                                      │   └─ Unanswered → 0 marks in denominator
                                      │
                                      │  PHASE C (atomic transaction):
                                      ├─ Slot → COMPLETED
                                      ├─ Attempt → EVALUATING
                                      ├─ CREATE AssessmentResult
                                      ├─ Link result to attempt
                                      ├─ Attempt → COMPLETED
                                      └─ Cancel execution jobs
       ←──────────────────────────    Result response

    8. View result
       ──────────────────────────→    GET /assessments/{id}/result?userId=X
       ←──────────────────────────    Full result with question details,
                                      execution summary, pass/fail status

    9. [Optional] Request code review
       ──────────────────────────→    POST /assessments/review/request
                                      └─ Eligible if 90 ≤ percentage < 99


═══════════════════════════════════════════════════════════════
                     VIOLATION PATH (parallel to step 6-7)
═══════════════════════════════════════════════════════════════

    VIOLATION DETECTED
         │
         ├─ CRITICAL severity → IMMEDIATE TERMINATION
         ├─ HIGH + count >= limit → TERMINATION
         └─ Other → counter incremented, no termination
              │
              ▼ (if terminated)
         terminateSessionWithReason()
              ├─ Session → TERMINATED
              ├─ Attempt → TERMINATED (locked)
              ├─ autoSubmit → finishAssessment → Result (best-effort)
              ├─ Release AI session
              └─ WebSocket: SESSION_TERMINATED

    INSTRUCTOR DECIDES:
         │
         ├─ ALLOW_REATTEMPT
         │    ├─ Attempt → INVALIDATED
         │    ├─ Slot → CANCELLED
         │    ├─ Student can rebook (Phase 1 repeats)
         │    └─ Fresh question draw on new attempt
         │
         ├─ MARK_INVALID
         │    └─ Attempt → INVALIDATED (no reattempt offered)
         │
         └─ KEEP_BLOCKED
              └─ Student cannot reattempt


═══════════════════════════════════════════════════════════════
                     EXPIRY PATH (parallel to step 6-7)
═══════════════════════════════════════════════════════════════

    TIMER EXPIRES / SLOT WINDOW ENDS
         │
         ├─ Auto-submit: finishAssessmentAsync()
         │    └─ Same flow as step 7 (best-effort)
         │
         └─ Hourly sweep: cleanupExpiredSlotBookings()
              ├─ Slot → EXPIRED (if no result) or COMPLETED
              ├─ Attempt → EXPIRED or COMPLETED
              └─ EXPIRED counts toward attempt limit
```

---

## 11. State Transition Reference

### Slot Status Transitions

| From | To | Trigger | Method |
|------|----|---------|--------|
| — | BOOKED | Student books | `bookSlot()` |
| BOOKED | CONFIRMED | Instructor confirms | `updateAssessmentSlot()` |
| BOOKED/CONFIRMED | CHECKED_IN | Student arrives | Proctoring start |
| CHECKED/CONFIRMED | IN_PROGRESS | Exam started | `startSession()` |
| IN_PROGRESS | COMPLETED | Exam finished | `finishAssessment()` |
| BOOKED/CONFIRMED/IN_PROGRESS | EXPIRED | Window passed, no result | `cleanupExpiredSlotBookings()` |
| BOOKED/CONFIRMED/IN_PROGRESS | CANCELLED | Instructor deletes slot | `deleteAssessmentSlot()` |
| BOOKED/CONFIRMED/IN_PROGRESS | CANCELLED | ALLOW_REATTEMPT override | `allowReattemptInvalidation()` |
| COMPLETED/EXPIRED/CANCELLED | BOOKED | Rebooking (same window) | `bookSlot()` (reactivate) |

### Attempt Status Transitions

| From | To | Trigger | Method |
|------|----|---------|--------|
| — | CREATED | Booking created | `createAttemptForBooking()` |
| CREATED | ELIGIBLE | Exam start binding | `bindAttemptAtStart()` |
| ELIGIBLE | STARTED | Session token bound | `bindAttemptSessionToken()` |
| STARTED | IN_PROGRESS | Exam window live | Proctoring heartbeat |
| IN_PROGRESS | SUBMITTED | Student submits | `finishAssessment()` |
| SUBMITTED | EVALUATING | Scoring begins | `finishAssessment()` |
| EVALUATING | COMPLETED | Result persisted | `finishAssessment()` |
| CREATED/ELIGIBLE/STARTED/IN_PROGRESS | TERMINATED | Violation/instructor | `terminateSessionWithReason()` |
| CREATED/ELIGIBLE | ABANDONED | ALLOW_REATTEMPT (pre-start) | `allowReattemptInvalidation()` |
| COMPLETED | INVALIDATED | ALLOW_REATTEMPT (post-finish) | `allowReattemptInvalidation()` |
| TERMINATED | INVALIDATED | ALLOW_REATTEMPT (post-termination) | `allowReattemptInvalidation()` |
| CREATED/ELIGIBLE/STARTED/IN_PROGRESS | EXPIRED | Window passed, no finish | `cleanupExpiredSlotBookings()` |

---

## 12. Race Condition Handling

| Race Condition | Protection | Mechanism |
|----------------|------------|-----------|
| **Two concurrent bookings (same window)** | Pessimistic lock on assessment row | `SELECT … FOR UPDATE` in `bookSlot()` |
| **Submit + expiry** | `FINISH_GRACE_SECONDS` (5s grace) | `enforceSlotTimeOrProctoring(+grace)` |
| **Submit + violation** | Synchronized per (assessment, userId) | `synchronized (FINISH_LOCKS)` |
| **Two concurrent finish requests** | Synchronized + idempotent check | `alreadyFinished` check + `DataIntegrityViolationException` catch |
| **Run + submit (same question)** | Synchronized per (assessment, userId) | `synchronized (RUN_SUBMIT_LOCKS)` |
| **Duplicate result creation** | Unique constraint + catch | `resultRepository.saveAndFlush()` + `DataIntegrityViolationException` handler |
| **Duplicate booking (same window)** | Unique constraint + catch | `uq_slot_student_window` + `DataIntegrityViolationException` handler → reactivate existing row |
| **Double session start** | Synchronized per (assessment, student) | `synchronized (sessionStartLock)` |
| **Reattempt approval + auto-submit** | TERMINATED check at finish | `finishAssessment()` returns null for TERMINATED/INVALIDATED |
| **Concurrent reattempt + booking** | `attemptsUsedForLimit()` + active-booking check | Both in `bookSlot()` pre-checks |

---

## 13. Database Entities & Relationships

```
Assessment
├── AssessmentCategory (ManyToOne)
├── AssessmentType (ManyToOne)
├── Course (ManyToOne)
├── User (instructor) (ManyToOne)
├── ProctoringPolicy (OneToOne)
├── AssessmentQuestion[] (OneToMany)
│   └── AssessmentTestCase[] (OneToMany)
├── AssessmentSlot[] (OneToMany)
│   └── User (student) (ManyToOne)
│   └── TimeExtension[] (OneToMany)
├── AssessmentAttempt[] (OneToMany)
│   ├── User (student) (ManyToOne)
│   ├── AssessmentSlot (ManyToOne)
│   ├── AssessmentResult (OneToOne)
│   ├── AssessmentSubmission[] (OneToMany)
│   │   ├── AssessmentQuestion (ManyToOne)
│   │   └── User (student) (ManyToOne)
│   ├── ProctoringSession[] (OneToMany)
│   │   ├── ProctoringViolation[] (OneToMany)
│   │   └── ProctoringActionApproval[] (OneToMany)
│   ├── ExecutionJob[] (OneToMany)
│   ├── TimeExtension[] (OneToMany)
│   └── parentAttempt → AssessmentAttempt (self-ref)
└── AssessmentResult[] (OneToMany)
    └── User (student) (ManyToOne)
```

### Cascade Rules

| Parent | Child | On Delete |
|--------|-------|-----------|
| Assessment | Questions | CASCADE |
| Assessment | Slots | CASCADE |
| Assessment | ProctoringPolicy | CASCADE |
| Slot | TimeExtensions | CASCADE |
| Session | Violations | CASCADE |
| Attempt | Submissions | CASCADE |
| Assessment | Results | CASCADE |

### Key Unique Constraints

| Table | Columns | Purpose |
|-------|---------|---------|
| `assessment_slots` | (assessment_id, slot_date, slot_index, student_id) | One booking per window per student |
| `assessment_attempts` | (assessment_id, student_id, attempt_number) | Unique attempt numbering |
| `assessment_results` | (assessment_id, student_id, attempt_number) | One result per attempt |
| `assessment_submissions` | (assessment_id, student_id, question_id, attempt_id) | Idempotent submission per question per attempt |
