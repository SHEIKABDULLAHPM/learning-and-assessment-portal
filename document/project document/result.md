# Result System — Complete Analysis

> **Document Version:** Current production
> **Last Updated:** 2026-09-01
> **Scope:** Full-stack result flow — Scoring, Evaluation, Results, Reporting, Code Review, Level Progression, Visibility, CSV Export

---

## Table of Contents

1. [Architecture Overview](#1-architecture-overview)
2. [Database Schema & Entity Relationships](#2-database-schema--entity-relationships)
3. [Scoring Model](#3-scoring-model)
4. [Complete Result Flow (End-to-End)](#4-complete-result-flow-end-to-end)
5. [Result Visibility System](#5-result-visibility-system)
6. [Code Review Flow](#6-code-review-flow)
7. [Result Settings Configuration](#7-result-settings-configuration)
8. [API Endpoints Reference](#8-api-endpoints-reference)
9. [Frontend Components & Pages](#9-frontend-components--pages)
10. [Business Logic Deep Dive](#10-business-logic-deep-dive)
11. [Integrations & Dependencies](#11-integrations--dependencies)
12. [Validations & Edge Cases](#12-validations--edge-cases)
13. [Bugs, Issues & Hidden Problems](#13-bugs-issues--hidden-problems)
14. [Security Concerns](#14-security-concerns)
15. [Complete Flowchart](#15-complete-flowchart)
16. [Status Transitions Summary](#16-status-transitions-summary)

---

## 1. Architecture Overview

The Result System sits at the terminal end of the assessment lifecycle. It is responsible for:

1. **Scoring** — evaluating all submissions (MCQ, coding, Linux script) and producing a total score
2. **Result creation** — persisting the final `AssessmentResult` record
3. **Visibility control** — gating student access via IMMEDIATE/MANUAL publish modes
4. **Reporting** — providing instructor-facing per-student reports with proctoring details
5. **Code review** — enabling a 90–99% score review workflow
6. **Level progression** — advancing the student's level status on pass/fail
7. **CSV export** — bulk download of results for offline analysis

**Key Design Decisions:**
- **Two-phase finish** — Phase A (scoring, including up-to-120s Linux docker evaluation) runs outside a DB transaction; Phase B (result commit) runs inside `TransactionTemplate` for atomicity
- **Raw-marks model** — per-question scores are percentage-like values (100.0 = full marks, negative = penalty); converted to raw marks via `(score / 100) × question.marks`
- **Unanswered questions count in denominator** — prevents students from inflating scores by skipping hard questions
- **Detached question handling** — submissions whose questions were deleted by the instructor are snapshotted and excluded from scoring, not cascade-deleted

**Services Involved:**

| Service | Responsibility |
|---------|---------------|
| `AssessmentService` | Scoring, finish, result creation, report building, code review, CSV export |
| `ProctoringService` | Proctoring details for reports (duration, violations, evidence) |
| `LevelProgressionService` | Post-result level advancement (PASSED → next level, FAILED → reattempt) |
| `LinuxEnvironmentService` | Container evaluation during finish (marked sheet execution) |
| `AuditLogService` | Audit trail for result publication and review actions |

---

## 2. Database Schema & Entity Relationships

### Core Entities

```
┌──────────────────┐       ┌──────────────────┐       ┌──────────────────┐
│  Assessment       │       │  AssessmentResult │       │  Assessment      │
│──────────────────│1    1 │──────────────────│ N   1 │  Attempt         │
│ assessmentId(PK) │◄──────│ resultId (PK)     │──────►│ attemptId(PK)    │
│ passMarks        │       │ assessmentId (FK) │       │ assessmentId(FK) │
│ negativeMarking  │       │ student_id (FK)   │       │ student_id (FK)  │
│ resultVisibility │       │ attempt_id (FK)   │       │ slot_id (FK)     │
│ showDetailedReslt│       │ attemptNumber     │       │ attemptNumber    │
│ showProctoringInf│       │ totalScore        │       │ status           │
│ marksPerQuestion │       │ maxScore          │       │ questionSetJson  │
│ questionCount    │       │ percentage        │       │ deadlineAt       │
│ partialCredit    │       │ codeReviewEligible│       │ effectiveDeadline│
│                  │       │ studentComment    │       └──────────────────┘
│                  │       │ instructorFeedback│
│                  │       │ reviewStatus      │       ┌──────────────────┐
│                  │       │ published         │       │  Assessment      │
│                  │       │ completedAt       │       │  Submission      │
│                  │       │ bookmarkedCount   │       │──────────────────│
│                  │       └──────────────────┘       │ submissionId(PK) │
│                  │                                   │ assessment_id(FK)│
│                  │                                   │ question_id (FK) │ ← nullable (detached)
│                  │                                   │ student_id (FK)  │
│                  │                                   │ attempt_id (FK)  │ ← nullable (legacy)
│                  │                                   │ questionSnapshot │ ← JSON (detached data)
│                  │                                   │ sourceCode       │
│                  │                                   │ language         │
│                  │                                   │ score            │
│                  │                                   │ visibleTestsPssd │
│                  │                                   │ hiddenTestsPssd  │
│                  │                                   │ totalTestCases   │
│                  │                                   │ totalPassed      │
│                  │                                   │ status           │
│                  │                                   │ output / error   │
│                  │                                   │ submittedAt      │
└──────────────────┘                                   └──────────────────┘
```

### Key Tables

| Table | Purpose | Key Columns |
|-------|---------|-------------|
| `assessment_results` | Final scored result per attempt | `result_id`, `assessment_id`, `student_id`, `attempt_id`, `attempt_number`, `total_score`, `max_score`, `percentage`, `code_review_eligible`, `student_comment`, `instructor_feedback`, `review_status`, `published`, `completed_at`, `bookmarked_count` |
| `assessment_submissions` | Per-question answer records | `submission_id`, `assessment_id`, `question_id` (nullable), `student_id`, `attempt_id` (nullable), `question_snapshot` (LONGTEXT), `source_code`, `language`, `score`, `visible_tests_passed`, `hidden_tests_passed`, `total_test_cases`, `total_passed`, `status`, `output`, `error`, `submitted_at` |
| `assessment_attempts` | Immutable attempt lifecycle | `attempt_id`, `assessment_id`, `student_id`, `slot_id`, `attempt_number`, `status`, `question_set_json`, `device_hash`, `session_token_hash`, `result_id` (FK → assessment_results), `booked_at`, `started_at`, `deadline_at`, `submitted_at`, `evaluated_at`, `completed_at`, `effective_deadline_at`, `total_extension_minutes` |

### Unique Constraints

| Table | Constraint | Columns |
|-------|-----------|---------|
| `assessment_results` | `uq_result_attempt` (implied) | `(assessment_id, student_id, attempt_number)` |
| `assessment_submissions` | (unique per attempt) | `(assessment_id, question_id, student_id, attempt_id)` |

### Submission Status Enum

```java
public enum SubmissionStatus {
    PENDING,    // Saved but not yet evaluated (MCQ default, Linux script pre-eval)
    RUNNING,    // Code execution in progress (coding submit)
    PASSED,     // All test cases passed / correct MCQ answer
    PARTIAL,    // Some test cases passed (coding) / partial Linux tasks
    FAILED,     // Wrong answer / all test cases failed
    ERROR       // Execution error (compile error, runtime error, timeout)
}
```

### Review Status Enum

```java
public enum ReviewStatus {
    PENDING,            // Initial state (no review requested)
    REVIEW_REQUESTED,   // Student has requested code review
    REVIEWED            // Instructor has submitted feedback
}
```

### Result Visibility Enum

```java
// On Assessment entity
public enum ResultVisibility {
    IMMEDIATE,  // Result visible as soon as finish completes
    MANUAL      // Instructor must explicitly publish each result
}
```

---

## 3. Scoring Model

### Raw-Marks Model

The scoring system uses a **raw-marks model** where each question has a configurable mark weight, and the student's score is converted from a percentage-like value to raw marks:

```
Question Score = (submission.score / 100) × question.marks
  • PASSED (score=100.0)  → +question.marks
  • WRONG MCQ (score=-N)  → -(N/100) × question.marks  (negative marking)
  • PARTIAL (score=P)     → (P/100) × question.marks   (partial credit)
  • FAILED (score=0)      → 0
  • PENDING script        → excluded from denominator
```

### Per-Assessment-Kind Scoring

| Kind | Scoring Method | Negative Marking |
|------|---------------|-----------------|
| **MCQ** (SINGLE_ANSWER, MULTIPLE_ANSWER) | Re-scored at finish from stored option text vs `correctAnswer` | ✅ Applied if `negativeMarking > 0` |
| **MCQ** (FILL_BLANK) | Case-insensitive match; JSON array = any match | ✅ Applied if `negativeMarking > 0` |
| **Coding** | Test case pass rate from `submitCode()` | ❌ Never (score is 0 for wrong) |
| **Linux** (script) | Per-question verifier scripts run against container | ❌ Never; uses `partialCredit` for PARTIAL |

### Negative Marking

```java
// Applied during scoreLatestSubmissions()
double negativeMarking = assessment.getNegativeMarking(); // 0-100 (percentage)
sub.setScore(isCorrect ? 100.0 : -negativeMarking);
// A wrong MCQ answer deducts negativeMarking% of the question's marks
```

### Partial Credit (Linux)

```java
// partialCredit is a fixed marks value for PARTIAL outcomes
// Converted to percentage: (partialCredit / question.marks) × 100, clamped to [0, 100]
double pct = partialCredit.doubleValue() / marks * 100.0;
```

### Percentage Calculation

```java
double percentage = maxScore > 0.0
    ? Math.max(0.0, totalScore / maxScore * 100.0)  // clamped at 0 (negative marking can push below)
    : 0.0;

boolean passed = percentage >= assessment.getPassMarks(); // passMarks is a percentage (0-100)
```

### Marks Configuration

| Setting | Description | Default |
|---------|-------------|---------|
| `marksPerQuestion` | Uniform marks per question (MCQ/Linux) | null (use per-question `marks` field) |
| `partialCredit` | Fixed marks for PARTIAL Linux outcome | null (0 = no partial credit) |
| `negativeMarking` | Percentage deduction for wrong MCQ (0-100) | 0.0 |
| `passMarks` | Minimum percentage to pass | 100 |
| `questionCount` | Questions drawn per attempt (random subset) | null (all questions) |

### `updateResultSettings` Push-Down Behavior

When the instructor updates result settings:
1. **Coding assessments**: Marks per question is auto-derived as `ceil(totalMarks / effectiveQuestionCount)` — the instructor sets total marks and questions per attempt, and marks per question is computed
2. **MCQ/Linux assessments**: The instructor's `marksPerQuestion` value is pushed down to every question's `marks` field
3. This ensures `Total Marks = Marks per Question × Questions per Attempt` is always consistent

---

## 4. Complete Result Flow (End-to-End)

### Flow A: Student Finishes Assessment

```
STUDENT                           SYSTEM
──────                           ──────
1. Timer expires / clicks Submit
   POST /api/assessments/{id}/finish
   Body: { bookmarkedQuestionIds: [...] }
   │
   ▼
2. AssessmentService.finishAssessment()
   ├─ getAssessmentById() / get student
   ├─ SYNCHRONIZED on FINISH_LOCKS[assessmentId:userId]
   │
   ├─ CHECK: Already finished? (existing result + COMPLETED slot)
   │   └─ YES → return existing result (idempotent)
   │
   ├─ CHECK: TERMINATED/INVALIDATED attempt?
   │   └─ YES → update level progression (FAILED) → return null
   │
   ├─ enforceSlotTimeOrProctoring(+300s grace)
   │   └─ Throws 403 if window truly expired
   │
   ├─ resolveCurrentAttempt() → attempt
   │
   ├─ submissionsForAttempt() → latestPerQuestion map
   │
   ├─ attempt → SUBMITTED, set submittedAt
   │
   ├─ ═══ PHASE A (OUTSIDE TRANSACTION) ═══
   │   ├─ evaluateLinuxMarkedSheet() — docker exec (up to 120s)
   │   │   ├─ For each question: run verifier script in container
   │   │   ├─ Parse CHECK|id|PASS|FAIL lines
   │   │   └─ Upsert submission with PASSED/FAILED/PARTIAL
   │   │
   │   └─ scoreLatestSubmissions()
   │       ├─ Re-score MCQ answers against correctAnswer
   │       ├─ Apply negative marking
   │       ├─ Sum raw marks across all questions
   │       ├─ Count unanswered questions in denominator
   │       └─ Return (totalScore, maxScore)
   │
   ├─ Compute: percentage, codeReviewEligible, attemptNumber
   │   ├─ percentage = max(0, totalScore / maxScore × 100)
   │   ├─ codeReviewEligible = (percentage >= 90 && percentage < 99)
   │   └─ Check attempt limit (double-check inside Phase B)
   │
   ├─ attempt → EVALUATING
   │
   ├─ ═══ PHASE B (ATOMIC COMMIT via TransactionTemplate) ═══
   │   ├─ Attempt limit check (again, cross-instance backstop)
   │   ├─ slot → COMPLETED
   │   ├─ bookedSlots counter update
   │   ├─ Proctoring session sync → COMPLETED
   │   ├─ Create AssessmentResult (saveAndFlush)
   │   │   └─ On DataIntegrityViolation → load existing (double-finish safety)
   │   ├─ Link: attempt.result = result, attempt → COMPLETED
   │   ├─ If passed: courseEnrollment.completed = true
   │   ├─ If level-linked: levelProgressionService.evaluateLevelAssessment()
   │   └─ Return AssessmentResultResponse
   │
   ├─ Cancel execution jobs (best-effort)
   └─ Stop Linux environment (best-effort)
```

### Flow B: Instructor Views Results

```
INSTRUCTOR                        SYSTEM
──────────                        ──────
1. GET /api/assessments/{id}/results
   ├─ assertAssessmentOwner()
   └─ Returns all results sorted by percentage DESC

2. GET /api/assessments/{id}/report?userId=X
   ├─ assertAssessmentOwner()
   ├─ Load result, submissions, questions
   ├─ Build ReportQuestionDetail (includes expected test cases)
   ├─ Render detached submissions from questionSnapshot
   ├─ Load proctoring details (violations, evidence, duration)
   ├─ Compute slot timeline (slotStartAt, slotEndAt)
   └─ Return AssessmentReportResponse

3. Download CSV: GET /api/assessments/{id}/results/download
   └─ exportResultsCsv() → CSV with all result fields
```

### Flow C: Student Views Result

```
STUDENT                           SYSTEM
──────                           ──────
1. GET /api/assessments/{id}/result
   ├─ resolveStudentId() — STUDENT role required
   ├─ findTop result by attempt number DESC
   │
   ├─ CHECK: MANUAL visibility + not published?
   │   └─ YES → throw 403 "Result not published yet"
   │
   ├─ submissionsForAttempt() → latest per question
   ├─ Build question details (source + per-question score always included)
   ├─ Load proctoring details (always included)
   ├─ buildResultResponse()
   │   ├─ buildExecutionSummary() — breakdown stats
   │   └─ compute passed/passMarks
   └─ Return AssessmentResultResponse

2. Frontend renders:
   ├─ Pass/fail badge
   ├─ Score ring (finalScore / totalMarks)
   ├─ Execution summary (correct/wrong/not attempted/negative marks)
   ├─ Per-question details (status, score, code always included)
   ├─ Time extensions history
   ├─ Proctoring duration
   └─ Code review request button (if eligible)
```

---

## 5. Result Visibility System

### Two Modes

| Mode | Behavior |
|------|----------|
| **IMMEDIATE** | Result is visible to student as soon as `finishAssessment()` completes (`published = true` by default) |
| **MANUAL** | Result is created with `published = false`; instructor must explicitly publish via `POST /publish` |

### Student Access Gate

```java
// In getResult():
if (assessment.getResultVisibility() == MANUAL && !result.getPublished()) {
    throw 403 "Your result has not been published yet";
}
```

### Frontend Handling

```jsx
// AssessmentResultPage.jsx
const isPendingResult = isError && error?.response?.status === 403;
if (isPendingResult) {
    // Shows "Result Awaited" page with Hourglass icon
    // "The instructor will review and publish your result shortly."
}
```

### Instructor Publish/Unpublish

```
POST /api/assessments/{id}/result/publish?userId=X&published=true
├─ assertAssessmentOwner()
├─ Find latest result for student
├─ result.published = true/false
└─ Save
```

---

## 6. Code Review Flow

### Eligibility Rule

```java
// 90% ≤ score < 99% — near-perfect scores have no room for meaningful review
private static boolean isCodeReviewEligible(double percentage) {
    return percentage >= 90.0 && percentage < 99.0;
}
```

**Note:** The stored `codeReviewEligible` flag on `AssessmentResult` is recomputed at review-request time using the live percentage — the stored flag is not trusted alone.

### Complete Review Workflow

```
STUDENT                           SYSTEM                         INSTRUCTOR
──────                           ──────                         ──────────
1. Score is 90-98.99%
   Result page shows "Request Code Review"
   │
2. POST /api/assessments/review/request
   Body: { resultId, studentComment }
   ├─ Verify student owns the result
   ├─ Recompute eligibility (90 ≤ pct < 99)
   ├─ result.studentComment = comment
   ├─ result.reviewStatus = REVIEW_REQUESTED
   └─ Save
                                   │
                                   3. GET /api/assessments/review/submissions
                                      ├─ Fetch all results for instructor's assessments
                                      ├─ Filter: 90 ≤ percentage < 99
                                      ├─ Filter: reviewStatus ≠ PENDING
                                      └─ Return ReviewableSubmissionResponse list
                                              │
                                   4. Instructor expands a submission
                                      ├─ Views student comment
                                      ├─ Views per-question source code
                                      └─ Writes feedback in textarea
                                              │
                                   5. POST /api/assessments/review/feedback
                                      Body: { resultId, feedback }
                                      ├─ assertAssessmentOwner()
                                      ├─ result.instructorFeedback = feedback
                                      ├─ result.reviewStatus = REVIEWED
                                      └─ Save
6. Student sees feedback on result page
   └─ Green box with instructor feedback
```

### Review Status Lifecycle

```
    ┌─────────┐    student requests    ┌──────────────────┐
    │ PENDING │ ────────────────────►  │ REVIEW_REQUESTED │
    └─────────┘                        └────────┬─────────┘
                                                │ instructor submits feedback
                                                ▼
                                         ┌──────────┐
                                         │ REVIEWED │
                                         └──────────┘
```

---

## 7. Result Settings Configuration

### Settings Fields

| Field | Type | Range | Description |
|-------|------|-------|-------------|
| `passMarks` | Integer | 0–100 | Minimum percentage to pass |
| `negativeMarking` | Double | 0–100 | Percentage deducted for wrong MCQ |
| `totalMarks` | Integer | ≥1 | Total marks for full attempt (coding only, marks per Q auto-derived) |
| `questionCount` | Integer | ≥1 | Questions drawn per attempt |
| `marksPerQuestion` | Integer | ≥1 | Uniform marks per question (MCQ/Linux) |
| `partialCredit` | Integer | ≥0 | Fixed marks for PARTIAL Linux outcome |
| `attemptLimit` | Integer | ≥1 | Maximum allowed attempts |
| `resultVisibility` | String | IMMEDIATE/MANUAL | When students can see results |

### Edit Guard: `assertPolicyEditable()`

Settings that affect grading (`passMarks`, `negativeMarking`, `questionCount`, `attemptLimit`, `resultVisibility`) **cannot be changed while active sessions exist** for the assessment. This prevents retroactive grading changes on live attempts.

```java
private void assertPolicyEditable(Long assessmentId) {
    if (hasPolicyLockingSession(assessmentId)) {
        throw 409 "Policy updates are locked while sessions are active";
    }
}
```

### Total Marks Calculation

**Coding:**
```
effectiveQuestions = min(questionCount, bankSize)
marksPerQuestion = ceil(totalMarks / effectiveQuestions)
Total Marks = effectiveQuestions × marksPerQuestion
```

**MCQ/Linux:**
```
Total Marks = effectiveQuestions × marksPerQuestion
  OR (if marksPerQuestion not set):
  Total Marks = sum of all questions' own marks
```

---

## 8. API Endpoints Reference

### Student Result Endpoints

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `POST` | `/api/assessments/{id}/finish` | STUDENT | Submit/finish exam, create result |
| `GET` | `/api/assessments/{id}/result` | STUDENT | Get own result (visibility-gated) |
| `GET` | `/assessments/my-results` | STUDENT | List all own results |
| `GET` | `/api/assessments/{id}/results/download` | STUDENT | Download own result as CSV |
| `POST` | `/api/assessments/review/request` | STUDENT | Request code review |

### Instructor Result Endpoints

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `GET` | `/api/assessments/{id}/results` | INSTRUCTOR | All results for assessment |
| `GET` | `/api/assessments/{id}/report?userId=X` | INSTRUCTOR | Detailed per-student report |
| `GET` | `/api/assessments/{id}/results/download` | INSTRUCTOR | Download all results as CSV |
| `GET` | `/api/assessments/{id}/result-settings` | INSTRUCTOR | Get scoring configuration |
| `PUT` | `/api/assessments/{id}/result-settings` | INSTRUCTOR | Update scoring configuration |
| `POST` | `/api/assessments/{id}/result/publish` | INSTRUCTOR | Publish/unpublish result |
| `POST` | `/api/assessments/review/feedback` | INSTRUCTOR | Submit review feedback |
| `GET` | `/api/assessments/review/submissions` | INSTRUCTOR | List reviewable submissions |

---

## 9. Frontend Components & Pages

### Student Pages

| File | Purpose |
|------|---------|
| `AssessmentResultPage.jsx` | Main result display: score ring, execution summary, per-question details, code review request, time extensions |
| `StudentReviewPage.jsx` | All-results table: assessment name, type, date, score, percentage, pass/fail, review status |

### Instructor Pages

| File | Purpose |
|------|---------|
| `AssessmentResultsPage.jsx` | Results table with stats (submissions, avg score, highest, code review eligible), publish toggle, CSV download |
| `AssessmentReportPage.jsx` | Per-student report: assessment info, student info, result summary, per-question details with expected test cases, proctoring violations with evidence screenshots |
| `ReviewSubmissionsPage.jsx` | Code review queue: expandable cards showing student comment, source code per question, feedback textarea |

### Key Frontend Data Flows

```
AssessmentResultPage
├── GET /assessments/{id}/result           →  result (score, percentage, questions)
├── GET /assessments/{id}                  →  assessment (category, type metadata)
├── GET /assessments/{id}/time-extensions  →  timeExtensions (extension history)
├── POST /assessments/review/request       →  requestCodeReview()
└── Renders:
    ├── Score ring (finalScore / totalMarks)
    ├── Execution summary (correct/wrong/not attempted/negative marks)
    ├── Per-question status cards
    ├── Time extension badge (if any)
    └── Code review request button (if 90-99%)

AssessmentResultsPage (Instructor)
├── GET /assessments/{id}                  →  assessment metadata
├── GET /assessments/{id}/result-settings  →  resultSettings (passMarks, visibility)
├── GET /assessments/{id}/results          →  results[] (all students)
├── POST /assessments/{id}/result/publish  →  publishMutation
├── GET /assessments/{id}/results/download →  CSV export
└── Renders:
    ├── Summary cards (submissions, avg, highest, review eligible)
    ├── Results table with publish toggle (MANUAL mode only)
    └── Link to per-student report

AssessmentReportPage (Instructor)
├── GET /assessments/{id}/report?userId=X  →  report (full detail)
└── Renders:
    ├── Assessment info card (course, status, duration, venue, pass marks)
    ├── Student info card (name, email, roll, department, avatar)
    ├── Result summary (score, percentage, pass/fail, attempt, duration)
    ├── Per-question cards with:
    │   ├── Question description, I/O format, constraints
    │   ├── Expected test cases (input → expected output, hidden flag)
    │   ├── Student's submission (code, language, score, status, output/error)
    │   └── Test case pass breakdown (visible + hidden)
    └── Proctoring section:
        ├── Session details (duration, status)
        └── Violations list with severity badges and evidence screenshots

ReviewSubmissionsPage (Instructor)
├── GET /assessments/review/submissions    →  reviewableSubmissions[]
├── POST /assessments/review/feedback      →  feedbackMutation
└── Renders:
    ├── Stats (awaiting, reviewed, total eligible)
    ├── Expandable cards per submission:
    │   ├── Student name, assessment title, score
    │   ├── Student comment (indigo box)
    │   ├── Source code per question (dark code blocks)
    │   ├── Existing feedback (green box, if REVIEWED)
    │   └── Feedback textarea + submit button
    └── Review status badge (PENDING/REVIEW_REQUESTED/REVIEWED)

StudentReviewPage
├── GET /assessments/my-results            →  allResults[]
└── Renders:
    ├── Desktop table: assessment, type, date, score, percentage, status, review, link
    └── Mobile cards: same data in card layout
```

---

## 10. Business Logic Deep Dive

### 10.1 Submission Scoring (`scoreLatestSubmissions`)

```java
// Per-submission scoring loop:
for (submission : latestPerQuestion) {
    if (language == "mcq") {
        // Re-evaluate from stored option text vs question.correctAnswer
        boolean isCorrect = isMcqAnswerCorrect(question, studentAnswer);
        sub.score = isCorrect ? 100.0 : -negativeMarking;
        sub.status = isCorrect ? PASSED : FAILED;
    }
    // Coding submissions already have their score from submitCode()
    // Linux script submissions already have their score from evaluateLinuxMarkedSheet()
}

// Aggregation loop:
for (submission : latestPerQuestion) {
    if (language == "script" && status == PENDING) continue;  // exclude unevaluated
    if (question == null) continue;  // exclude detached

    double marks = question.marks;
    totalScore += (subScore / 100.0) * marks;
    scorable += marks;
}

// Unanswered questions (MCQ/coding only):
for (question : assignedQuestions) {
    if (!latestPerQuestion.containsKey(q.questionId)) {
        scorable += question.marks;  // counts as 0 marks in denominator
    }
}
```

### 10.2 `buildExecutionSummary` Breakdown

The `ExecutionSummary` provides a detailed breakdown for the student result page:

| Field | Computation |
|-------|-------------|
| `totalQuestions` | Size of assigned question set |
| `attempted` | Questions with any non-PENDING submission |
| `notAttempted` | `totalQuestions - attempted` |
| `correct` | Questions with score ≥ 99.999 |
| `wrong` | `attempted - correct` |
| `bookmarked` | Student-bookmarked question count (from finish request) |
| `totalMarks` | Sum of all assigned questions' marks |
| `correctMarks` | Sum of earned marks from correct/partial answers |
| `negativeMarks` | Sum of deductions from wrong MCQ answers |
| `finalScore` | `correctMarks - negativeMarks` |
| `totalTestCases` | Sum of test case counts across all submissions |
| `passedTestCases` | Sum of passed test cases |
| `accuracyPercent` | `(passedTestCases / totalTestCases) × 100` |
| `fullyPassed` | Questions with status PASSED |
| `partiallyPassed` | Questions with status PARTIAL |
| `failed` | Questions with status FAILED (not including not attempted) |

### 10.3 Detached Question Handling

When an instructor deletes questions from an assessment that has submissions:

1. Submissions referencing deleted questions are **detached** (question FK set to null)
2. A JSON **snapshot** of the question's display data is stored in `questionSnapshot`
3. During scoring, detached submissions are **excluded** from the score denominator
4. During reporting, detached submissions are rendered from the snapshot
5. `resolveQuestionId()`, `resolveQuestionTitle()`, `resolveDifficultyName()` fall back to the snapshot

### 10.4 Double-Finish Safety

```java
// Three layers of protection:
// 1. Synchronized block on FINISH_LOCKS[assessmentId:userId]
// 2. Idempotent check: existingResult + COMPLETED slot → return existing
// 3. DB attempt limit check inside Phase B transaction
// 4. DataIntegrityViolationException catch on result save → load existing
```

### 10.5 Pass/Fail Determination

```java
boolean passed = percentage >= (assessment.getPassMarks() != null ? assessment.getPassMarks() : 100);
```

- `passMarks` is a **percentage** (0–100), not raw marks
- Default is 100 (must get 100% to pass)
- Negative marking can push percentage below 0; it is clamped to 0 for display

### 10.6 Course Enrollment on Pass

```java
if (passed) {
    courseEnrollmentRepository.findByCourseAndStudent().ifPresent(enrollment -> {
        if (!enrollment.completed) {
            enrollment.completed = true;
            enrollment.completedAt = now();
            save(enrollment);
        }
    });
}
```

### 10.7 CSV Export

```csv
Assessment, Student Name, Student Email, Attempt, Total Score, Max Score, Percentage (%), Passed, Code Review Eligible, Review Status, Published, Completed At
```

- **Students** can only download their own result (validated against JWT)
- **Instructors/Admins** get all results (owner-gated)

---

## 11. Integrations & Dependencies

### Level Progression

```java
// On finish (inside Phase B transaction):
if (assessment.getLevel() != null && levelProgressionService != null) {
    levelProgressionService.evaluateLevelAssessment(userId, levelId, passed);
}

// On terminated/invalidated attempt:
levelProgressionService.evaluateLevelAssessment(userId, levelId, false); // always FAILED
```

**Level Progression Impact:**

| Result | LevelProgress Changes |
|--------|----------------------|
| PASSED | `assessmentStatus → PASSED`, `levelStatus → COMPLETED`, `overallStatus → COMPLETED`, `completedAt` set |
| PASSED (final level) | `courseEnrollment.completed = true` |
| FAILED | `assessmentStatus → FAILED`, reattempt policy evaluated |
| TERMINATED | `assessmentStatus → TERMINATED` |
| EXPIRED (no-show) | Handled by sweep, not by finish |

### Proctoring Integration

```java
// During finish:
proctoringService.syncActiveSessionToSlotStatus(assessmentId, userId, COMPLETED);

// In result response:
ProctoringDetailsDto proctoring = proctoringService.getStudentProctoringDetails(assessmentId, userId);
// Includes: duration, violations, evidence screenshots, session status
```

### Linux Environment

```java
// During finish (Phase A):
evaluateLinuxMarkedSheet(assessment, student, latestPerQuestion);
// Runs docker exec in student's container (up to 120s)

// After finish (best-effort):
linuxEnvironmentService.stopEnvironment(assessmentId, userId);
```

### Execution Jobs

```java
// After finish:
executionSchedulerService.cancelJobsForStudentOnAssessment(assessmentId, userId);
// Frees pool resources
```

### Audit Trail

Result-related audit events:
- `ASSESSMENT_SLOT` → `SLOT_STATUS_CHANGED` (on slot COMPLETED)
- `TIME_EXTENSION` → `TIME_EXTENSION_GRANTED` (when extensions affect results)
- Instructor publish/unpublish is not explicitly audited (potential gap)

---

## 12. Validations & Edge Cases

### Finish Validations (in order)

1. **Slot window + grace period** — must be within `effectiveDeadline + 300s`
2. **Attempt status** — only CREATED/ELIGIBLE/STARTED/IN_PROGRESS can finish
3. **TERMINATED/INVALIDATED attempts** — return null (no result created)
4. **Double finish** — synchronized + idempotent check
5. **Attempt limit** — checked at both Phase A and Phase B entry

### Result Retrieval Validations

1. **MANUAL visibility + unpublished** → 403 "Result not published yet"
2. **showDetailedResult / showProctoringInfo removed (V061)** — proctoring details and per-question source/score are always included, no masking

### Code Review Validations

1. **Score eligibility** — 90% ≤ percentage < 99% (recomputed live)
2. **Ownership** — student can only review own result
3. **Stored flag + live check** — both must agree

### Edge Cases

| Edge Case | Handling |
|-----------|----------|
| **All questions deleted after finish** | Submissions detached, snapshot preserved; score denominator excludes detached |
| **No submissions at all** | totalScore = 0, maxScore = sum of all question marks, percentage = 0 |
| **All script answers PENDING** | Excluded from denominator; percentage based only on MCQ/coding |
| **Negative marking pushes score below 0** | Percentage clamped to 0 for display |
| **Concurrent double finish** | Synchronized lock + DB unique constraint + DVI catch |
| **Result settings changed mid-exam** | Blocked by `assertPolicyEditable()` when sessions are active |
| **Student views result before publish (MANUAL)** | 403 → frontend shows "Result Awaited" page |
| **Finish after slot window + grace** | 403 "Exam time has ended" |
| **Linux container unavailable at finish** | Script submissions stay PENDING, excluded from scoring |
| **Reattempt creates new result** | `attemptNumber` increments, old result preserved |

---

## 13. Bugs, Issues & Hidden Problems

### 🔴 Critical Issues

#### 1. `completedAt` Uses JVM Default Timezone
`AssessmentResult.completedAt` is set via `LocalDateTime.now()` in the builder default, but the actual set happens in `finishAssessment()` via `attempt.setCompletedAt(AssessmentSlotTimeUtil.nowDateTime())`. However, the result's own `completedAt` is set by the builder default `LocalDateTime.now()` at construction time — which uses the JVM default timezone (UTC in Docker), not IST. This creates a **5:30 hour discrepancy** between the result's `completedAt` and the attempt's `completedAt`.

**Impact:** Student sees potentially wrong submission time on the result page.

#### 2. `codeReviewEligible` Flag Can Be Stale
The `codeReviewEligible` flag is set at finish time based on the percentage at that moment. If settings are later changed (e.g., `negativeMarking` updated), the percentage could theoretically change. However, the `submitCodeReviewRequest` method **recomputes eligibility live** from the stored percentage, so this is mitigated at request time. But the **stored flag** displayed on the result page could be stale if the result was created before the 90-99 rule was implemented.

**Mitigation:** The live recomputation at review request time catches stale flags.

### 🟡 Medium Issues

#### 3. `getAssessmentResults` Returns ALL Results Without Pagination
The instructor results page fetches all results for an assessment in a single query with no pagination. For assessments with hundreds of students, this could be slow and consume significant memory.

#### 4. `getReviewableSubmissions` Fetches All Instructor Assessments
The code review page loads ALL results for ALL of the instructor's assessments, then filters in Java memory for 90-99% + non-PENDING review status. For instructors with many assessments, this is an N+1-style problem (though the query itself is a single fetch).

#### 5. `exportResultsCsv` No Pagination
The CSV export loads all results into memory. For large assessments, this could cause memory issues.

#### 6. `buildExecutionSummary` Calls `getAssignedQuestions`
The execution summary builder calls `getAssignedQuestions()` which may trigger question set freezing (first call). This is a side effect inside a read-only result retrieval path. If the attempt has no frozen set yet (legacy data), it will compute and freeze one.

#### 7. `getResult` Loads All Submissions for Every Question
The method loads all submissions and builds the detail list; since V061 (showDetailedResult/showProctoringInfo removed), `sourceCode`, `score`, and proctoring are always returned unfiltered.

### 🟢 Low Issues

#### 8. `bookmarkCount` Is Client-Provided
The `bookmarkedCount` in the result comes from the student's finish request body. It's not independently verified. A malicious client could submit any value.

#### 9. No Audit Trail for Result Publication
The `publishStudentResult` method does not log an audit event. There's no record of when/who published or unpublished a result.

#### 10. `StudentReviewPage` Fetches All Results Without Course Filter
The student review page fetches ALL results via `/assessments/my-results` and displays them in a flat table, even across different courses. No course-level filtering or grouping.

---

## 14. Security Concerns

### ✅ Well-Handled

1. **Result visibility gating** — MANUAL mode properly blocks unpublished results
2. **Code review ownership** — students can only request review on their own result
3. **Report owner gating** — instructor must be assessment owner
4. **Hidden test cases** — never exposed to students in any response
5. **Correct answers** — never returned to students
6. **Double-finish protection** — synchronized + DB constraint + idempotent check
7. **Detached question snapshots** — preserve historical data without exposing internal structure

### ⚠️ Concerns

1. **`resolveStudentId` accepts optional `userId` parameter** — In some endpoints (like `getResult`), the `userId` is resolved from the JWT. However, the `GET /{assessmentId}/result` endpoint passes through `resolveStudentId(userDetails, userId)` which throws if the caller is not a STUDENT. This is correct. But the `GET /{assessmentId}/report?userId=X` endpoint takes `userId` as a query parameter from the instructor — this is by design (instructor views any student's report), but there's no validation that the student actually took this assessment.

2. **`bookmarkedCount` not validated** — The client-provided bookmarked count is stored directly. While not a security issue per se, it could be used to manipulate the execution summary display.

3. **CSV export has no rate limiting** — Multiple rapid CSV downloads could cause memory pressure.

4. **No CSRF on review request/feedback endpoints** — Depends on JWT storage mechanism.

---

## 15. Complete Flowchart

```
┌─────────────────────────────────────────────────────────────────────┐
│                       RESULT SYSTEM FLOWCHART                       │
└─────────────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────────┐
│                    ASSESSMENT IN PROGRESS                       │
│  Student answering questions (MCQ save / code submit / script) │
└────────────────────────┬────────────────────────────────────────┘
                         │
         ┌───────────────┼───────────────┐
         │               │               │
         ▼               ▼               ▼
   ┌──────────┐   ┌──────────┐   ┌──────────────┐
   │ Timer    │   │ Student  │   │ Proctoring   │
   │ expires  │   │ clicks   │   │ auto-submit  │
   │ (0:00)   │   │ Submit   │   │ (disconnect) │
   └────┬─────┘   └────┬─────┘   └──────┬───────┘
        │              │                 │
        └──────────────┼─────────────────┘
                       │
                       ▼
        ┌──────────────────────────────┐
        │   finishAssessment()         │
        │                              │
        │  SYNCHRONIZED on finish lock │
        │                              │
        │  ┌─ Already finished? ───YES─┼──► Return existing result
        │  │                           │
        │  ├─ TERMINATED? ─────────YES─┼──► Update level (FAILED) → null
        │  │                           │
        │  ├─ Slot window + grace ──FAIL┼──► 403 "Exam time ended"
        │  │                           │
        │  ├─ SUBMITTED to SUBMITTED   │
        │  │                           │
        │  ╔═══════════════════════════╗│
        │  ║  PHASE A (no transaction) ║│
        │  ║                           ║│
        │  ║  evaluateLinuxMarkedSheet ║│
        │  ║  ├─ docker exec (120s)    ║│
        │  ║  ├─ parse CHECK lines     ║│
        │  ║  └─ upsert submissions    ║│
        │  ║                           ║│
        │  ║  scoreLatestSubmissions   ║│
        │  ║  ├─ MCQ re-score          ║│
        │  ║  ├─ negative marking      ║│
        │  ║  ├─ sum raw marks         ║│
        │  ║  ├─ unanswered = 0 marks  ║│
        │  ║  └─ return (total, max)   ║│
        │  ╚═══════════════════════════╝│
        │                              │
        │  Compute:                    │
        │  ├─ percentage = total/max×100│
        │  ├─ passed = pct ≥ passMarks │
        │  ├─ codeReviewEligible       │
        │  │   (90 ≤ pct < 99)        │
        │  │                           │
        │  ╔═══════════════════════════╗│
        │  ║  PHASE B (Transaction)    ║│
        │  ║                           ║│
        │  ║  ├─ attempt limit check   ║│
        │  ║  ├─ slot → COMPLETED      ║│
        │  ║  ├─ bookedSlots counter   ║│
        │  ║  ├─ proctoring sync       ║│
        │  ║  ├─ CREATE result         ║│
        │  ║  ├─ attempt → COMPLETED   ║│
        │  ║  ├─ If passed:            ║│
        │  ║  │   enrollment.complete  ║│
        │  ║  ├─ If level-linked:      ║│
        │  ║  │   levelProgression()   ║│
        │  ║  └─ Return result         ║│
        │  ╚═══════════════════════════╝│
        │                              │
        │  Post-commit (best-effort):  │
        │  ├─ Cancel execution jobs    │
        │  └─ Stop Linux environment   │
        └──────────────┬───────────────┘
                       │
          ┌────────────┴────────────┐
          │                         │
          ▼                         ▼
   ┌────────────┐           ┌────────────┐
   │  PASSED    │           │  FAILED    │
   └─────┬──────┘           └─────┬──────┘
         │                        │
         ▼                        ▼
   Level COMPLETED          Level stays
   Next level unlocked      IN_PROGRESS
   Course enrollment done   Reattempt available
                            (if allowed)


┌─────────────────────────────────────────────────────────────────────┐
│                    STUDENT RESULT VIEWING                           │
└─────────────────────────────────────────────────────────────────────┘

   Student navigates to result page
   │
   ▼
   GET /assessments/{id}/result
   │
   ├─ MANUAL + not published? ──YES──► "Result Awaited" page
   │
   ▼
   Build response:
   ├─ load submissions (latest per question)
   ├─ buildExecutionSummary()
   │   ├─ attempted/notAttempted/correct/wrong
   │   ├─ totalMarks/correctMarks/negativeMarks/finalScore
   │   └─ accuracyPercent/fullyPassed/partiallyPassed/failed
   ├─ load proctoring details
   └─ return AssessmentResultResponse
   │
   ▼
   Frontend renders:
   ├─ Pass/Fail badge
   ├─ Score ring (finalScore / totalMarks)
   ├─ Metadata (submitted at, duration, attempt, pass marks, time extension)
   ├─ Execution summary breakdown
   ├─ Per-question detail cards
   ├─ Proctoring info (if enabled)
   └─ Code review button (if 90-99%)


┌─────────────────────────────────────────────────────────────────────┐
│                    CODE REVIEW FLOW                                 │
└─────────────────────────────────────────────────────────────────────┘

   ┌────────────┐    ┌──────────────┐    ┌──────────────┐
   │  PENDING   │───►│  REVIEW_     │───►│  REVIEWED    │
   │            │    │  REQUESTED   │    │              │
   └────────────┘    └──────────────┘    └──────────────┘
        ▲                  │                    │
        │                  │                    │
   (default)         student clicks      instructor submits
   at creation       "Request Review"    feedback
   
   Eligibility: 90% ≤ percentage < 99%
   Checked at: request time (live recomputation)
   Displayed:  result page + instructor review queue
```

---

## 16. Status Transitions Summary

### AssessmentResult Fields

| Field | Initial Value | Changes To | Trigger |
|-------|--------------|------------|---------|
| `published` | `true` (IMMEDIATE) / `false` (MANUAL) | `true`/`false` | `publishStudentResult()` |
| `reviewStatus` | `PENDING` | `REVIEW_REQUESTED` | `submitCodeReviewRequest()` |
| `reviewStatus` | `REVIEW_REQUESTED` | `REVIEWED` | `submitInstructorFeedback()` |
| `codeReviewEligible` | Computed at finish | Static after creation | `isCodeReviewEligible(percentage)` |
| `completedAt` | `LocalDateTime.now()` | Never changes | Set at creation |

### AssessmentSubmission Status (during finish)

| Question Kind | Pre-Finish Status | Post-Finish Status |
|--------------|-------------------|-------------------|
| MCQ | `PENDING` (score=0) | `PASSED` or `FAILED` (re-scored) |
| Coding | `PASSED`/`FAILED`/`ERROR` | Unchanged (scored at submit time) |
| Linux script | `PENDING` | `PASSED`/`FAILED`/`PARTIAL` (verifier) |

### AssessmentAttempt Status (during finish)

| From | To | Trigger |
|------|-----|---------|
| CREATED | ELIGIBLE | `finishAssessment()` defensive path |
| ELIGIBLE/STARTED/IN_PROGRESS | SUBMITTED | Phase A entry |
| SUBMITTED | EVALUATING | Phase B entry |
| EVALUATING | COMPLETED | Phase B commit |

### AssessmentSlot Status (during finish)

| From | To | Trigger |
|------|-----|---------|
| BOOKED/CONFIRMED/CHECKED_IN/IN_PROGRESS | COMPLETED | Phase B slot finalization |

### LevelProgress.assessmentStatus (post-finish)

| From | To | Condition |
|------|-----|-----------|
| BOOKED/IN_PROGRESS | PASSED | `percentage ≥ passMarks` |
| BOOKED/IN_PROGRESS | FAILED | `percentage < passMarks` |
| BOOKED/IN_PROGRESS | TERMINATED | Attempt was TERMINATED |
| Any active | COMPLETED | Level fully completed (PASSED + last level) |

### ReviewStatus Lifecycle

| From | To | Trigger |
|------|-----|---------|
| PENDING | REVIEW_REQUESTED | Student calls `requestCodeReview` |
| REVIEW_REQUESTED | REVIEWED | Instructor calls `submitInstructorFeedback` |

---

# Cross-Role Result-Flow Verification Report — Instructor & Student Structural Redesign

> **Date:** 2026-09-10 · **Mode:** Live E2E via `/assessment/api` (admin / instructor / non-owner instructor / student cookies) against the seeded catalog (course 1001, levels 11001-11005, assessments 6001-6005) with throwaway fixtures, fully cleaned afterwards.
> **Verdict: PASS.** One live result-flow bug was found and fixed during verification (re-attempt returned the stale previous result); all other assertions passed as-designed. No architecture gap, role boundary, duplicate logic, or obsolete frontend dependency remains.

## A. Data Model & Schema (assessments/attempts/results/progression)

- `assessment_results` carries `attempt_number`, `final_status` enum (PENDING/CLEARED/NOT_CLEARED/BLOCKED), `verdict_reason`, `review_status`, `published`, `percentage`, `total_score`, `max_score`, `completed_at`, `attempt_id`, `assessment_id`, `student_id`. No `result_visibility`/`passed` column (derived). One row per (student, assessment, attempt) — no duplicates observed after three attempts across two assessments.
- `assessment_attempts` has a self-FK `parent_attempt_id` and a `result_id` FK; `attempts.result_id` ↔ `results.attempt_id` is a **circular pair** (must NULL the attempt side before deleting a result — handled in cleanup; noted for cascade maintainers).
- `level_progress` is the single progression row per (student, level); `student_level_status_history` is append-only audit.
- **Single-writer discipline confirmed** (`StudentProgressionService`): every `progress_status` change funnels through `transitionStatus(...)` (`StudentProgressionService.java:72`) — INSTRUCTOR verdicts are force-audited even on a no-op transition (`NOT_CLEARED→NOT_CLEARED`, line 86-90); ASSESSMENT-to-ASSESSMENT no-ops are not audited (by design). `markBlocked` rejects an ASSESSMENT source (line 149) — raw failures can never auto-block; BLOCKED requires a confirmed decision.

## B. Booking → Attempt Mapping & Attempt Lifecycle

- Booking (`POST /api/student/bookings {slotId, assessmentId}`) creates the booking + the assessment attempt row (status CREATED, attempt_number 1) atomically; duplicate active booking → 409. Slot eligibility requires the three tables (`allocation_eligibilities`, `booking_slot_allocations`, `booking_slot_eligibilities`).
- On submit (`POST /api/assessments/submit`, body `{assessmentId, questionId, sourceCode, language}`), the attempt moves to SUBMITTED; finish (`POST /api/assessments/{id}/finish`) grades, sets attempt COMPLETED + writes the result, and completes the booking (gate closed → no duplicate result from an active window). Verified: attempt 10 → result 8, booking 6 → COMPLETED.
- Re-attempt after NOT_CLEARED reopens the level to ELIGIBLE / level IN_PROGRESS (assessment_status) and a fresh booking creates attempt_number 2 + a distinct attempt id (verified on both MANUAL and IMMEDIATE paths).

## C. Result Visibility & Gate Semantics (IMMEDIATE vs MANUAL)

- **IMMEDIATE** (default seed for assessments 6001-6020, pass_marks 100): finish derives the verdict from the score → `final_status` CLEARED/NOT_CLEARED immediately, `published=true`, `getResult` 200. Verified fail→NOT_CLEARED, re-attempt→second NOT_CLEARED result (attempt 2), level auto-reopened ELIGIBLE.
- **MANUAL** (set via `PUT /api/assessments/{id}/result-settings {passMarks, resultVisibility}`): finish → `final_status=PENDING`, `published=false`; `GET /result` → **403** "Your result has not been published yet."; `GET /result-status` → 200 (hasResult, finalStatus PENDING). After verdict → `published=true` → `getResult` 200 with marks and question details.
- One-shot verdict: `POST /api/assessments/{assessmentId}/results/{resultId}/verdict {decision, reason}` — second verdict on a decided result → **409** (decision + reason persisted; CLEARED/NOT_CLEARED/BLOCKED all verified).

## D. Verdict Outcomes → Progression + Level Locking (verified live)

| Verdict | Result final_status | level_progress after | Next level | Student level access |
|---|---|---|---|---|
| CLEARED (6003) | CLEARED, published | assessment_status PASSED, level_status COMPLETED, overall COMPLETED, progress CLEARED, completed_at set | 11004 AVAILABLE (unlocked) | OK |
| NOT_CLEARED (6002 interim) | NOT_CLEARED, published | assessment_status ELIGIBLE (reopened), level_status IN_PROGRESS, progress NOT_CLEARED | stays locked | re-booking allowed → new attempt |
| BLOCKED (6002 final) | BLOCKED, published | progress_status BLOCKED (assessment still SUBMITTED) | **not** unlocked | `GET /student/levels/11002/assessment` → **403** "This level is blocked by a confirmed decision." |
| PENDING (MANUAL, pre-verdict) | PENDING, unpublished | assessment_status SUBMITTED, level_status IN_PROGRESS | locked | re-booking blocked (gate closed) |

- Audit trail: history rows for ASSESSMENT (11001 PASSED, changed_by NULL) and INSTRUCTOR decisions (NOT_CLEARED→CLEARED reason, NOT_CLEARED→NOT_CLEARED forced, NOT_CLEARED→BLOCKED reason) — all with correct `change_source`/`changed_by` (instructor id 2).
- `getStudentReport` exposes `result.finalStatus`, `verdictReason`, `resultVisibility:"MANUAL"` to the owner instructor/admin.

## E. Cross-Role Authorization Matrix (verified live)

| Caller | verdict | result-settings | report | publish | result-status (own) | get-result (own) |
|---|---|---|---|---|---|---|
| Student | 403 | 403 | 403 | 403 | 200 | 200 (published) / 403 (unpublished MANUAL) |
| Owner instructor | 200 (one-shot → 409) | 200 | 200 | — | — | — |
| Non-owner instructor (`instructor2`, id 10) | **403** "You do not own this assessment" | **403** | **403** | — | — | — |
| Admin | 200 (bypass) | 200 | 200 | 200 | — | — |

- SecurityConfig + `@PreAuthorize(INSTRUCTOR/ADMIN)` + `assertAssessmentOwner` all enforced; no student reachable surface was found on any instructor endpoint.

## F. Bugs Found & Fixed (this verification)

### F1 — Re-attempt returned the stale previous result (`AssessmentService.finishAssessment`, ~2916)
- **Observed:** After a genuine re-attempt (NOT_CLEARED → rebook → attempt 2 → re-submit), `POST /{id}/finish` returned the OLD result (attempt-1 NOT_CLEARED) instead of grading attempt 2, on BOTH the MANUAL and IMMEDIATE re-attempt paths.
- **Root cause:** The already-finished guard `existingResult != null && !activeBookings.isEmpty()` tripped for a legitimately re-booked re-attempt (prior result exists + a new active booking exists), short-circuiting the finish and replaying the historical result. This broke the entire MANUAL reattempt flow (and the IMMEDIATE auto-eligible reattempt).
- **Fix:** The guard now keys on the **current attempt id**: `alreadyFinished = existingResult != null && pendingAttempt != null && existingResult.getAttempt() != null && existingResult.getAttempt().getAttemptId().equals(pendingAttempt.getAttemptId())` — a new booking/attempt is never mistaken for the already-graded attempt; double-finish of the SAME attempt still short-circuits.
- **Verified post-fix:** MANUAL re-attempt finish → new result (attempt 2, PENDING); IMMEDIATE re-attempt finish → new result (attempt 2, NOT_CLEARED). Backend tests **44/44 BUILD SUCCESS**; frontend `corepack pnpm build` EXIT 0. A raw client POSTing `/finish` after completion was verified to never fabricate a duplicate row via the DB uniqueness backstop + COMPLETED-attempt semantics.
- **Minor (pre-existing, out of scope, noted not introduced):** `attemptLimit` counts result rows; cleaning the circular attempt↔result FK requires NULLing the attempt side first (relevant to any future cascade code).

## Fixture hygiene
Throwaway student (`e2e.verify@bitsathy.ac.in`, id 9) + instructor2 (id 10), questions 2-5, test cases, attempts, results, bookings, eligibilities, level_progress, status-history, enrollment, booking slot 3, and refresh tokens all removed. Residual counts across all fixture tables = 0; assessments 6001-6020 all restored to `result_visibility=IMMEDIATE`; live catalog intact (users: admin 1, instructor 2).

**Retrospective note:** the ~30-minute subsequence explored two "suspected" failure modes that on inspection were correctly-rejected by the one-shot verdict guard (attempt-1 result change attempt → 409) and the MANUAL gate (get-result → 403 until published) — i.e., no additional defects beyond F1.

---

## G. V062 Per-Cycle Reattempt + Override Redesign — Live E2E (feature/levellearningassessment, uncommitted)

- **Scope verified live (7 scenarios, throwaway student `e2e.cycle@bitsathy.ac.in` id 11, course 1001 / level 11001 / assessment 6001, booking slot 4, allocation 1, venue 1 — all cleaned to 0 residue afterward).** Migration `V062__reattempt_redesign.sql` applied to `lap-mysql` **before** backend restart (`docker exec -i env MYSQL_PWD=rootpass123 mysql -uroot learning_and_assessment_portal < sql/migrations/V062...` — note plain `docker exec` WITHOUT `-i` silently ignores stdin redirection, exit 0, runs nothing). Applied: `reattempt_requests` table dropped, `course_levels.requires_approval` dropped, `level_progress.current_attempt_cycle / current_cycle_attempt_count / total_attempt_count` added, `assessment_attempts.attempt_cycle` added (all verified in information_schema). Redeployed `docker compose up -d --build backend frontend` — both containers healthy, backend `Started LearnandassessportalApplication in 8.692 seconds`.
- **Scenario 1 — Booking consumes a cycle seat:** instructor `PUT /instructor/levels/11001 {attemptLimit:2}` → 200; student self-enroll `POST /courses/1001/enroll` → 201 (initializes `level_progress`; then set prereq state directly `UPDATE level_progress SET learning_status='COMPLETED', quiz_status='PASSED', assessment_status='ELIGIBLE'`). `GET /student/levels/11001/assessment` → `assessmentStatus=ELIGIBLE`, cycle fields `attemptCycle:1, cycleAttemptLimit:2, cycleAttemptsUsed:0, totalAttemptsUsed:0, attemptsRemaining:2`, `requiresApproval` key ABSENT. `POST /student/bookings {slotId:4, assessmentId:6001}` → 201; DB: `assessment_attempts` row (`attempt_cycle=1, attempt_number=1`), `level_progress` `current_cycle_attempt_count=1, total_attempt_count=1`, assessment BOOKED.
- **Scenario 2 — Fail below cap → auto-reopen (no approval):** `PUT /assessments/6001/result-settings {resultVisibility:"MANUAL"}` → 200. Inserted result row (NOT NULL columns `percentage/max_score/total_score/code_review_eligible` required) attached to attempt via `attempt_id`; `POST /assessments/6001/results/{id}/verdict {decision:"NOT_CLEARED", reason:"... "}` → 200. Result finalStatus NOT_CLEARED + published, verdict_reason persisted; level → `assessment_status=ELIGIBLE` (auto re-book, **no** instructor-approval step), `cycleAttemptsUsed=1, attemptsRemaining=1`.
- **Scenario 3 — Fail at cap → full cycle reset:** marked booking COMPLETED in DB, re-booked (booking 2) → attempt 2 (`attempt_cycle=1`), counters `2/2`, BOOKED. Inserted result 2 + verdict NOT_CLEARED → 200 → `resetLevelForRedo`: `current_attempt_cycle=2, current_cycle_attempt_count=0, total_attempt_count=2`; `learning_status=NOT_STARTED, quiz_status=LOCKED, assessment_status=LOCKED, level_status=IN_PROGRESS, overall_status=IN_PROGRESS, completed_at=NULL`; `student_level_status_history` gets INSTRUCTOR (verdict) + SYSTEM (reset) rows; ALL attempts/results/submissions/proctoring preserved (counts unchanged).
- **Scenario 4 — Gate after reset:** third booking try → **403** "You are not eligible to book this assessment. Complete the required prerequisites first." (assessment LOCKED). Legacy `POST /student/levels/11001/reattempt-request` → **404** (table + endpoint removed). Post-reset `GET /student/levels/11001/dashboard` → `levelStatus=IN_PROGRESS, learningStatus=NOT_STARTED, quizStatus=LOCKED, assessmentStatus=LOCKED, overallStatus=IN_PROGRESS, nextAction=CONTINUE_LEARNING, attemptCycle:2, cycleAttemptLimit:2, cycleAttemptsUsed:0, assessmentAttemptsUsed:2, assessmentAttemptsRemaining:2`.
- **Scenario 5 — Override single RESUME (window-gated, one-shot):** inserted `proctoring_sessions` row (`e2e-override-sess-001`, rejected/TERMINATED with null reason → rejoin-blocked via `isRejoinBlockedTermination`). `POST /proctoring/sessions/{sessionId}/override`:
  - `{}` (no reason) → **400** "reason is required for override actions";
  - reason, no active booking → **400** "The resume window for this booking has closed. Use the per-cycle reattempt flow to book a fresh attempt.";
  - inserted active `student_bookings` row → **200** `{action:"RESUME", status:"INSTRUCTOR_REJOIN_ALLOWED", rejoinAllowed:true, blocked:false, resumedSessions:1, reviewedBy, reason}`; DB: session `rejection_reason=INSTRUCTOR_REJOIN_ALLOWED`, `proctoring_violations` INSTRUCTOR_RESUME (LOW, encrypted details);
  - second override after block cleared → **400** "Session is not overridable: it is not a blocked/rejected session. A fresh attempt goes through the automatic per-cycle reattempt flow.";
  - Student role on the endpoint → **403**. No attempt/session/booking created, no counters bumped, learning/quiz/result untouched.
- **Scenario 6 — Verdict is binary:** `{decision:"BLOCKED"}` → **400** "BLOCKED is not a valid correction verdict. Use CLEARED or NOT_CLEARED (blocking is Admin-only)." — `ProgressStatus.BLOCKED` write is now Admin-only (`PATCH .../levels/{levelId}/status`).
- **Scenario 7 — Payload surface:** level-assessment payload carries cycle keys (no `requiresApproval`); `course_levels.requires_approval` and `reattempt_requests` absent from DB (0 columns / 0 rows in information_schema).
- **Fixture hygiene (0 residue):** delete order = proctoring_violations → proctoring_sessions → `NULL assessment_attempts.result_id` → assessment_results → assessment_attempts (ORDER BY attempt_id DESC — self-FK `parent_attempt_id`) → student_bookings → booking_slot_allocations / booking_slot_eligibilities / booking_slots → student_level_status_history → level_progress → course_enrollments → refresh_tokens → users. Restored `assessments 6001 result_visibility='IMMEDIATE'` and `course_levels 11001 attempt_limit=NULL`. Residual checks across all fixture tables = 0.
- **Gotchas documented for future E2E:** `docker exec` needs `-i` for stdin; `users` NOT NULL bit flags `email_notifications/assessment_reminders/course_updates`; `bcrypt(Testpass1)=$2b$10$xQHuQuQkvOAt6977j.4MDuRWkETVO5/l4m9dmBnE.y5/YECHgFVYK`; `GET /student/levels/{levelId}/dashboard` (the bare `/{levelId}` GET 404s); override endpoint is under `/proctoring/sessions/...` NOT `/assessments/...`.
- **Docs:** full design now in `reattempt.md` (rewritten for V062); legacy 3-action/2-person/reattempt-request surfaces fully removed (code + DB + API).
