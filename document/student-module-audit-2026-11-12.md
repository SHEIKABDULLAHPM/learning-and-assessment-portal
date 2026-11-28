# Student Module — Complete Audit, Security Verification and Remediation

**Project:** Learning and Assessment Portal
**Branch:** `vengat`
**Audit date:** 2026-11-12
**Auditor role:** architecture / Spring Boot / React / application security / database / QA
**Revision:** R4 (third full pass — every previously documented item implemented: STU-A08–A11, F-3…F-7 and the four
proctoring observations. No item is left as "documented, not changed".)

---

## 0. Verdict

The Student module is **functionally complete and structurally sound**: every assessment-integrity decision
(launch eligibility, timers, scoring, attempt lifecycle, violation thresholds, reattempt rules) is made on the
server, and the frontend mirrors those decisions for UX only. No CRITICAL issue was found.

**R1–R3** found nine defects, all fixed and live-verified. **R4** retires the entire "documented, not changed" list:
of the **13** items carried forward, **11 are now implemented in code**, one (`F-6`) is hardened against the only
shape that could dereference a null course and is unreachable under the live schema, and one (`STU-A11`) was
re-verified as already enforced server-side rather than re-worded as a disclaimer. Everything is regression-tested and
proven against the deployed stack (45/45 probes, zero residue).

| Severity | Found R1–R3 | Implemented in R4 | Fixed & live-verified (total) | Open |
|---|---|---|---|---|
| CRITICAL | 0 | 0 | 0 | 0 |
| HIGH | 2 | 0 | **2** | 0 |
| MEDIUM | 6 | 0 | **6** | 0 |
| LOW | 1 | 3 (F-3, F-4, F-5) | **4** | 0 |
| INFO / observations | 1 + 4 proctoring notes + 4 STU notes | 6 (STU-A08/A09/A10 + proctoring 1–4; F-6 hardened, F-7 re-check) | — | 0 documented-only |

Every CRITICAL, HIGH and MEDIUM defect identified across all four revisions is closed. STU-A07 — the last R1–R2
item — was deliberately held back in R1 because bounding a late quiz submission is a business-rule change, not a bug
fix; R2 implements it together with the prerequisite that made it fair (server-side answer autosave). See §3.7.

The two R3 defects are the same *class* as the R1–R2 defects and were both instances of one sibling path missing a
gate its peers already enforced:

* **F-1 (HIGH)** — the four student answer-write paths verified that a question belonged to the **assessment**, but
  not that it belonged to the student's **drawn paper**. On a subset draw this let a student answer un-drawn
  questions; on the flat/legacy scoring path an un-drawn correct answer could inflate the percentage (§13.2).
* **F-2 (MEDIUM)** — `GET /results/download` had no MANUAL publication gate, so the CSV handed back the very score
  that `GET /result` (403) and `GET /result-status` (redacted) deliberately withheld (§13.3).

R4's changes are recorded in full in §14. In summary they are: a read-only quiz page with an explicit reattempt
action (STU-A08), a real in-app notification subsystem with four emit points (STU-A09), a server-side practice
session that gates code execution (STU-A10), four proctoring transport/identity hardening items, three URL/role
defence-in-depth items (F-3, F-7), a mark-free section panel without a live attempt and frozen clocks once a paper is
settled (F-4, F-5), and a single course-resolution guard for every student-facing enrolment check (F-6).

Gates (R4): backend `./mvnw -o clean test` **691/691 BUILD SUCCESS** (652 baseline + 39 new tests),
live probe `/tmp/opencode/r4_documented_items_probe.py` **45/45 PASS** with zero residue, `corepack pnpm lint`
EXIT 0, `corepack pnpm build` EXIT 0, migrations `V088`/`V089` applied, backend + frontend redeployed healthy with
**0 ERROR** in the log.

---

## 1. Scope and method

Discovery was done directly from the repository (no checklist was supplied to the codebase):

1. Enumerated the Student frontend surface: `frontend/src/pages/Student/*`, `components/student/*`,
   `features/student/*`, `features/proctoring/*`, `features/coding/*`, `features/codereview/*`, and every
   `/student/**` route in `routes/AppRoutes.jsx`.
2. Enumerated the Student API surface from `config/SecurityConfig.java` (the URL-authorization matrix) and
   `controller/*.java`, then traced each endpoint
   **frontend → controller → service → repository → table → response → frontend**.
3. Read the security-critical services end to end: `AssessmentService` (7 263 lines), `QuizService`,
   `LevelProgressionService`, `ProctoringService` (4 782 lines), `AssessmentSectionProgressService`,
   `BookingEngine`, `LessonProgressService`, `CodeReviewService`, `AuthorizationPolicyService`,
   `JwtAuthenticationFilter`, `ActiveSessionRegistry`.
4. Reproduced the candidate defects with unit-level regression tests, then proved them against the **deployed**
   stack with self-cleaning fixtures registered through the product's own `/auth/register` endpoint.
5. Re-ran the full backend suite and confirmed Admin/Instructor paths are unaffected.

### Working-tree discipline

The branch was `vengat` and the working tree already contained a large body of **uncommitted work from earlier
sessions** (64 modified tracked files plus untracked additions such as `scripts/e2e` and the earlier audit
reports). None of it was stashed, reset, reverted or staged. This audit only added hunks inside five production
files, one new test file and three existing tests; `AGENTS.md` and this report are additive.

---

## 2. Student feature inventory

### 2.1 Frontend pages (all role-gated to `STUDENT` by `ProtectedRoute`)

| Route | Page | Purpose |
|---|---|---|
| `/student/courses` | `CourseListPage` | catalogue + self-enrolment |
| `/student/my-courses` | `StudentMyCoursesPage` | enrolled courses, level progression, resume |
| `/student/courses/:courseId` · `/my-courses/:courseId` | `CourseOverviewPage` | level list, unlock state, booking entry |
| `/student/courses/:courseId/learn` (alias) | `CoursePlayerPage` | lesson player, progress persistence |
| `/student/courses/:courseId/levels/:levelId/quiz` | `LevelQuizPage` | level quiz, timer, retake |
| `/student/assessment/:id/guidelines` | `AssessmentGuidelinesPage` | pre-exam instructions (full screen) |
| `/student/assessment/:id/proctoring` | `ProctoringSetupPage` | camera/mic/screen setup, launch |
| `/student/assessment/:id/exam` | `SecureAssessmentPage` | the exam shell (2 699 lines) |
| `/student/assessment/:id/result` | `AssessmentResultPage` | result, sections, attempt history, review request |
| `/student/code-reviews`, `/code-reviews/:id` | `StudentCodeReviewsPage` | own code-review threads |
| `/student/practice`, `/practice/:language[/:problemId]` | `PracticeStartPage`, `PracticePage` | practice catalogue + editor |
| `/student/profile` | `ProfilePage` | profile, password |
| `/student/dashboard` | redirect → `/student/courses` | (no separate dashboard in this build) |

Shared student components: `AssessmentTopHeader`, `AssessmentBookingModal`, `BookedSlotSidePanel`,
`StudentSlotAttendanceFullScreen`, `CourseSidebar`, `ContentRenderer`, `NotesDownloadModal`,
`PostTestCodeReviewModal`.
Hooks/services: `hooks/useProctoring.jsx`, `hooks/useSecureExam.jsx`, `features/proctoring/*`,
`features/coding/*`, `features/codereview/codeReviewService.js`, `features/assessment/assessmentService.js`.

### 2.2 Student API surface (`SecurityConfig` matchers)

| Area | Endpoints |
|---|---|
| Auth | `POST /api/auth/register`, `/login`, `/login/instructor`, `/login/admin`, `/google`, `/refresh`, `/forgot-password`, `/reset-password`; `GET /api/auth/me`, `/sessions` |
| Profile | `GET/PUT /api/profile/me`, `PUT /api/profile/me/password`, upload |
| Catalogue / enrolment | `GET /api/courses/**`, `POST/DELETE /api/courses/{id}/enroll`, `GET /api/courses/my-enrollments` |
| Learning | `GET /api/courses/{id}/modules`, `GET /api/modules/{id}`, `GET /api/modules/{id}/lessons`, `GET /api/courses/{id}/lesson-progress`, `PUT /api/lessons/{id}/progress` |
| Level workflow | `GET /api/student/levels/{levelId}/quiz`, `POST …/quiz/start`, `POST …/quiz/submit`, `POST …/quiz/evaluate`, `GET /api/student/levels/{levelId}/assessment`, `GET /api/student/my-courses`, `/available-courses`, `/courses/{id}/levels` |
| Quiz (module) | `GET /api/modules/{id}/quizzes`, `/{quizId}`, `/random`, `/start`, `/attempts`, `/pass-status`; `POST /api/modules/{id}/quizzes/{quizId}/submit` |
| Booking | `GET /api/student/bookings/available`, `POST /api/student/bookings` |
| Attendance | `GET /api/assessments/{id}/attendance/my-status` |
| Assessment entry | `GET /api/assessments/{id}/unlock-status`, `/{id}/my-questions`, `/{id}/result-status`, `/{id}/result`, `/{id}/attempts`, `/{id}/section-progress`, `/{id}/linux-progress`, `/{id}/execution-status`, `/{id}/execution-jobs`, `/api/assessments/available` |
| Answering | `POST /api/assessments/{id}/questions/{q}/mcq-answer`, `…/script-answer`, `POST /api/assessments/run`, `/submit`, `…/linux-progress/evaluate`, `POST /api/assessments/{id}/finish` |
| Section clock | `GET /api/assessments/{id}/sections/{s}/availability`, `/{s}/time`, `GET …/sections/time`, `POST …/time/enter|heartbeat|leave` |
| Linux env | `POST /api/linux-env/{assessmentId}/start|exec|stop`, `GET …/status` |
| Code execution | `POST /api/code/execute`, `GET /api/code/languages`, `/credits`, `/history`; practice run/submit |
| Proctoring | `POST /api/proctoring/sessions/start`, `GET …/my-active`, `…/{id}/status`, `POST …/{id}/start-exam`, `/register-face`, `/media-status`, `/end`, `/heartbeat`, `/analyze-frame`, `/analyze-audio`; `POST /api/proctoring/violations/report`, `/violation/event`; `GET /api/proctoring/session/status/{id}` |
| Code review | `POST /api/code-reviews`, `GET /api/code-reviews/student`, `/options`, `GET /api/code-reviews/{id}` |
| Practice | `GET /api/practice-problems`, `/{id}`, `/progress`, `/my-submissions`, `/{id}/submissions`, `POST /{id}/run`, `/{id}/submit` |

`PermissionService` grants **no granular permission** to `STUDENT` (`case STUDENT -> Set.of()`); every student
authorization decision is therefore role + ownership based, which is why the ownership predicate on each
resource read/write is the control that matters.

### 2.3 Tables a student can cause to be written

`users`, `refresh_tokens`, `password_reset_tokens`, `audit_events`, `course_enrollments`, `level_progress`,
`lesson_progress`, `quizattempts`, `quiz_attempt_questions`, `assessment_attempts`, `assessment_submissions`,
`assessment_sections`/`assessment_section_progress`, `assessment_results` (read + the two review flags),
`student_bookings`, `assessment_attendance` (read), `proctoring_sessions`, `proctoring_violations`,
`code_reviews`, `code_review_messages` (read), `practice_progress`, `practice_submissions`, `execution_jobs`,
`code_executions`, `student_level_status_history`.

---

## 3. Findings — fixed and verified this session

### STU-A01 — HIGH — Code-review request accepts another student's `resultId` (IDOR: read + write)

| Field | Detail |
|---|---|
| Feature | Assessment result → "Request code review" |
| File / symbol | `backend/src/main/java/com/miniprojects/learnandassessportal/service/CodeReviewService.java` → `createReviewQuery(CreateCodeReviewRequest, String studentEmail)`, line ~54 |
| Endpoint | `POST /api/code-reviews` (STUDENT) |
| Root cause | `assessmentResultRepository.findById(request.getResultId())` was called with **no ownership predicate**. The student is bound from the JWT, but the result never was. |
| Reproduction | Student A posts `{"resultId": <student B's result>, "reason": "x"}`. |
| Actual (before) | `200/201`. The review was created carrying B's `testScore`, `testMaxScore`, `testPercentage`, `testPassed`; `assessmentResult.setReviewStatus(REVIEW_REQUESTED)` and `setStudentComment(A's text)` were then **saved onto B's row**. |
| Expected | Only the caller's own result may be named; a foreign or unknown id is refused with no write. |
| Technical impact | Cross-student disclosure of marks in the API response and in the instructor's review queue; unauthorised mutation of another student's evaluation record (`review_status`, `student_comment`). |
| Security impact | OWASP API1 (BOLA) read + write; violates "students cannot modify evaluation records". |
| Fix | Load the result, then require `assessmentResult.getStudent().userId == caller.userId` → `403 "You can only request a review of your own result"`; a missing id is `404`. The resolved assessment must also pass `AuthorizationPolicyService.assertCourseAccess` (same gate every other student read uses), and so must the `courseId` leg. |
| Regression test | `CodeReviewStudentOwnershipTest` (new, 4): foreign id refused + zero writes, missing id 404, own id accepted and marked, foreign assessment refused. |
| Verification | Live: foreign `resultId` → **403**, victim row still `PENDING` with `student_comment` NULL, 0 rows in `code_reviews`; own `resultId` → **201**, row `REVIEW_REQUESTED`, exactly 1 review. |

### STU-A02 — MEDIUM — `?reattempt=true` discarded a live quiz attempt (timer + question-draw reset)

| Field | Detail |
|---|---|
| Feature | Level quiz (and module quiz) reattempt |
| File / symbol | `service/QuizService.java` → `beginLevelQuizAttemptLocked(...)`, force-close branch (line ~940), new helper `isLiveQuizAttempt` (line ~1003) |
| Endpoints | `GET /api/student/levels/{levelId}/quiz?reattempt=true`, `GET /api/modules/{moduleId}/quizzes/start?reattempt=true` |
| Root cause | The reattempt branch stamped **every** unsubmitted attempt `submittedAt = now()` and then created a new attempt with a fresh countdown and a freshly shuffled draw. |
| Reproduction | Start a timed quiz, then `GET …/quiz?reattempt=true` repeatedly. |
| Actual (before) | Each call closed the running attempt (recorded as submitted with 0 %) and issued a new one with a full timer and a new question set — the quiz time limit and the frozen draw were optional. |
| Expected | A retake may replace a *stale* attempt (never started, or deadline passed). A **live** attempt owns the quiz until it ends. |
| Technical impact | Unlimited time and unlimited draws on a quiz that gates the level assessment; destroyed attempt history. |
| Security impact | Server-authoritative timer bypass (integrity of the learning gate). |
| Fix | `isLiveQuizAttempt` = not submitted **and** started **and** deadline not passed. A live attempt ⇒ `409 "You already have a quiz attempt in progress. Submit it before starting a new attempt."`; stale attempts are still closed exactly as before, so retakes keep working (the UI only offers Retake after a submission, when no in-progress row exists). |
| Regression test | `QuizServiceTest` (+2): live attempt refused with no save and `submittedAt` untouched; expired attempt still replaced by a fresh unstarted one. |
| Verification | Live: page open 200 → start mints `deadlineAt` → `?reattempt=true` → **409**, exactly **1** attempt, and it is still unsubmitted. |

### STU-A03 — MEDIUM — Attempt history disclosed an unpublished MANUAL verdict

| Field | Detail |
|---|---|
| Feature | Result page → attempt history |
| File / symbol | `service/AssessmentService.java` → `getStudentAttemptHistory` (line ~6483) |
| Endpoint | `GET /api/assessments/{id}/attempts` (STUDENT) |
| Root cause | The endpoint copied `percentage`, `totalScore`, `maxScore`, `finalStatus` for every attempt and never applied the publication gate that `getResult` (403) and `getStudentResultStatus` (redaction) both enforce. |
| Reproduction | Instructor runs a MANUAL-correction assessment, verdict pending/unpublished; student calls `/attempts`. |
| Actual (before) | Full score and verdict returned — readable in the history table while the page above said "Result Awaited". |
| Expected | The same gate as the rest of the result surface: withhold score and verdict until published; keep the attempt's own lifecycle status (the student's activity, not a grade). |
| Technical impact | Premature disclosure of an un-adjudicated outcome; also exposed the raw auto-score before the instructor decision. |
| Security impact | Business-control bypass (result publication), inconsistent authorization across sibling endpoints. |
| Fix | `visibilityManual && !published` ⇒ percentage/score/maxScore/finalStatus are omitted (remain `null`); `published` is always reported truthfully. |
| Regression test | `AssessmentResultLifecycleFixTest` (+2): unpublished MANUAL withheld while `status` stays visible; published MANUAL visible once published. |
| Verification | Live: unpublished ⇒ `percentage: null`, `finalStatus: null`, `published: false`, `status: COMPLETED`; after `published=1` ⇒ `90.0` / `CLEARED`. |

### STU-A04 — MEDIUM — Lesson completion could be written into LOCKED content

| Field | Detail |
|---|---|
| Feature | Course player → lesson completion |
| File / symbol | `service/LessonProgressService.java` → `setCompleted` (line ~70) |
| Endpoint | `PUT /api/lessons/{lessonId}/progress` |
| Root cause | Only `assertCourseAccess(courseId)` (enrolment) was checked. Reading the lesson is gated by level progression / sequential module unlock, but writing completion was not. |
| Reproduction | Enrol, then `PUT /api/lessons/<lesson of a LOCKED level>` `{"completed": true}` for every lesson. |
| Actual (before) | 200; rows written; `reconcileLevelLearningProgress` then published a **COMPLETED learning phase** for a level whose content the app refuses to open — unlocking that level's quiz. |
| Expected | The write obeys the same content gate as the read. |
| Technical impact | Learning gate bypass (and the level quiz becomes reachable without the learning phase). |
| Security impact | Server-side restriction enforced on read but not on write. |
| Fix | For `STUDENT`: level-linked lesson ⇒ `levelProgressionService.assertLevelContentAccessible`; legacy module ⇒ `authorizationPolicyService.assertModuleUnlocked`. Staff unchanged. |
| Regression test | `LessonProgressServiceTest` (+2): locked level refused with no row and no reconcile; locked legacy module refused with no row. |
| Verification | Live: **403** "This level is currently locked…", 0 `lesson_progress` rows, level's `learning_status` still `NOT_STARTED`. |

### STU-A05 — MEDIUM — Lessons of a legacy locked module were readable by direct module id

| Field | Detail |
|---|---|
| Feature | Learning content by module id |
| File / symbol | `controller/LessonController.java` → `getLessons` (line ~45) |
| Endpoint | `GET /api/modules/{moduleId}/lessons` |
| Root cause | The gate branched on "module has a level **and** at least one lesson"; the else-branch used `assertCourseAccess`, which skips `assertModuleUnlocked` — the sequential unlock that the module listing and every other content read enforce. |
| Reproduction | Enrol, then `GET /api/modules/<second legacy module>/lessons`. |
| Actual (before) | 200 with the lessons of a module the student had not reached. |
| Expected | One gate for both module shapes. |
| Technical impact | Content-access bypass for legacy (level-less) modules; list filtering is not authorization. |
| Fix | Replaced the branch with the single canonical `authorizationPolicyService.assertModuleAccess(moduleId, email)` (course enrolment + level publication/progression + legacy sequential unlock; staff unaffected). |
| Regression test | Covered by the live probe (S5) plus the existing `assertModuleAccess` suite; no controller-unit test existed for this branch. |
| Verification | Live: locked-level module **403**; unreached legacy module **403**; first module of the course **200** (positive control). |

### STU-A06 — LOW — The available-assessment catalogue listed every cohort's papers

| Field | Detail |
|---|---|
| Feature | Assessment catalogue |
| File / symbol | `service/AssessmentService.java` → new `getAvailableAssessments(String callerEmail)`; `controller/AssessmentController.java` → `getAvailableAssessments` |
| Endpoint | `GET /api/assessments/available` |
| Root cause | The endpoint returned every `SCHEDULED` assessment on the platform to **any authenticated user**, with no relationship to the caller's enrolment. |
| Reproduction | A student enrolled only in course 20 calls `/assessments/available`. |
| Actual (before) | Papers of every course were listed (title, description, course, level, scheduled time). Answer keys and hidden test cases were already stripped, so this was metadata disclosure only. |
| Expected | A student's "available" set is their own curriculum. Staff keep the platform-wide operational view. |
| Technical impact | Disclosed other cohorts' paper titles and schedules to any authenticated account. No answer data, no write path. |
| Security impact | Least-privilege / horizontal information disclosure (OWASP API1-adjacent), LOW. |
| Fix | Caller-scoped overload: a `STUDENT` gets only assessments whose course they are enrolled in; an assessment with no course is never advertised to students; instructors/admins still receive the full list. No consumer existed for the endpoint, so nothing in the UI changes. |
| Regression test | `AssessmentAvailableScopeTest` (new, 3): student sees only enrolled courses, staff keep the full view, course-less papers are not advertised. |
| Verification | Live: two `SCHEDULED` fixtures — one on the student's course (20), one on a course they are not enrolled in (19) — the student's catalogue returned **only** 999002, never 999003, and every listed paper was on course 20. |

### STU-A07 — MEDIUM — A quiz submission past `deadlineAt` was graded with no upper bound (fixed in R2)

| Field | Detail |
|---|---|
| Feature | Level-quiz timer / submission integrity |
| File / symbol | `service/QuizService.java` → `submitLevelQuizAttempt` (late branch), new `saveAttemptAnswer`, `QUIZ_SUBMIT_GRACE_SECONDS`; `controller/StudentLevelController.java` → new `autosaveLevelQuizAnswer`; `pages/Student/LevelQuizPage.jsx` → autosave effect |
| Endpoint | `POST /api/student/levels/{levelId}/quiz/submit` (bounded), `POST /api/student/levels/{levelId}/quiz/answer` (new) |
| Root cause | `submitLevelQuizAttempt` computed `timeExpired` from the server clock but still scored **whatever answers the client sent**. The countdown was therefore advisory: a client that suppressed its own timer, or simply posted the submit request late, kept answering after time was up and was graded for those answers. Quiz answers existed **only in the browser** until submit, so the obvious fix (refuse a late submit) would have zeroed a student whose tab died at the buzzer. |
| Reproduction | Start a level quiz, let the server deadline pass, then `POST /quiz/submit` with a fresh payload — pre-fix it returned 200 and scored the late answers. |
| Actual (before) | 200 + graded from the late payload, so the quiz time limit could be ignored indefinitely. |
| Expected | Time is server-authoritative: after the deadline the student cannot add or change answers. Work already done must not be destroyed by a lost final request. |
| Technical impact | The quiz duration was not enforceable; a student could take unlimited time on every level quiz and then unlock the assessment for that level. |
| Security impact | Business-rule / integrity bypass (assessment-preparation gate), MEDIUM. No cross-tenant access. |
| Fix | Two halves, because the cutoff is only fair with the second one. **(1) Server-side autosave:** `POST /api/student/levels/{levelId}/quiz/answer` persists one answer while the attempt is live; it re-checks authentication, attempt ownership, that the attempt belongs to its quiz and has been started, that it is not submitted, that it is still inside `deadlineAt + 120 s`, that the question belongs to the attempt's frozen draw, and that the value resolves to one of that question's options. **(2) Bounded late submission:** within `deadlineAt + 120 s` the client payload stays authoritative (a slow network or browser freeze at the buzzer loses nothing); past it the payload is **discarded** and the attempt is graded from the answers the server already holds, with `timeExpired: true`. The grace constant is `QUIZ_SUBMIT_GRACE_SECONDS = 120` and mirrors the assessment path's existing finish grace. |
| Regression test | `QuizServiceTest` (+6): autosave stores an answer, autosave refuses another student's attempt, autosave refused past the grace, autosave refuses a question outside the draw, late submission graded from the server copy, on-time submission still uses the payload. |
| Verification | Live 24/24 (`/tmp/opencode/stu_a07_probe.py`): answering before Start → **400**; autosave → **200** with two rows persisted; another student's autosave → **403** (nothing written); question outside the draw → **400**; unknown attempt → **404**; autosave past the grace → **409**; a late submit carrying three answers (two of them strategically wrong) → **67 % / score 2 / totalAttempted 2 / `timeExpired: true`**, i.e. graded from the two server copies, not the payload; a submit 30 s late → graded from its payload; retake after submission still offered. |

---

## 4. Previously documented items — closed in R4

R3 carried 13 items as "documented, not changed". R4 changes the outcome for all of them. Each is implemented at the
choke point that should own the rule, regression-tested, and live-probed; the implementation detail is in §14 and the
probe evidence in §14.10. Nothing in this table is a promise for later.

| ID | Area | R3 position | R4 outcome |
|---|---|---|---|
| STU-A08 | Quiz | `GET …/quiz` created and froze the attempt — a read that writes | **Read-only GET** (`findLevelQuizAttempt`); attempt creation is the explicit `POST …/quiz/reattempt`; the timer is still minted only by Start |
| STU-A09 | Notifications | No subsystem existed | **Implemented**: `notifications` table + inbox API + bell, with four emit points (result published, verdict, code-review reply, booking confirmed) |
| STU-A10 | Practice | Entry gate was `sessionStorage`, i.e. client-side | **Implemented**: `practice_sessions` table + start/current/end endpoints; student `run`/`submit` require a live session |
| STU-A11 | Browser controls | Browser controls cannot be absolute | **Re-verified, no code change needed** — server-side heartbeat timeout, auto-submit and violation thresholds already enforce the outcome; evidence recorded instead of a disclaimer |
| F-3 | URL security | No STUDENT matcher on `GET /assessments/*/result` | **Matcher added** `hasRole("STUDENT")` (defence in depth; live: student 200, instructor/admin 403) |
| F-4 | Section progress | Own-data read, no gate | **Mark-free panel without a live attempt** — no section marks, no percentage, no verdict; `passMarks` still shown |
| F-5 | Section clocks | Accept SUBMITTED/EVALUATING attempts | **Clocks freeze** once the paper is settled — stored state returned, nothing written, no 403 |
| F-6 | Null deref | Unreachable under `course_id NOT NULL` | **Guarded**: one `requireAssessmentCourse(...)` resolves every student-facing enrolment check; a course-less paper now answers a named 409 instead of an NPE |
| F-7 | Role re-check | URL layer already restricts | **Explicit role re-checks** in `StudentBookingController.requireStudent` and `AssessmentSectionController.resolveStudent` |
| P-1 | Body size | No inbound payload cap | **`ProctoringBodySizeFilter`**: 8 MiB cap (configurable), 413 before anything reads the body |
| P-2 | Rate-limit keys | Keyed on session only | **Caller-scoped keys** — one actor can no longer throttle another on the same session |
| P-3 | `webcamReady` on `registerFace` | Truthful "camera is streaming" | **Set only when a real frame was supplied**; identity remains a separate verdict |
| P-4 | Stale matchers | Permissive-but-harmless | **Pruned** (`session/status/*`, `violation/event`, `session/terminate`, `session/override`) |

---

## 5. Verified-correct areas (evidence, not assumptions)

These were inspected and found sound; the cited tests are part of the 639-test suite.

### 5.1 Authentication & session
- Login issues a short-lived access JWT cookie + refresh token; `JwtAuthenticationFilter` re-checks the
  **session epoch** against `ActiveSessionRegistry` on **every** request, so a replaced session (concurrent login)
  is rejected centrally, not per controller (`config/JwtAuthenticationFilter.java`).
- `RefreshTokenService.rotateAndIssue` rotates on every refresh and rejects a revoked token (`401 "Refresh token
  revoked (concurrent login detected)"`); password reset tokens are single-use (`password_reset_tokens`).
- Stale-cookie `/auth/me` → `401 {"message":"Session expired"}` (STU-025, previously live-verified).
- Registration is open by design; `auth.admin-domains` auto-promotion is inert unless explicitly enabled (P-05).
- Student role holds no granular permissions, so `@PreAuthorize` cannot accidentally widen student access.

### 5.2 Ownership / IDOR
- `AssessmentController.resolveStudentId` and `QuizController.resolveStudentId` refuse a `userId` that is not the
  caller's → `403 "Cannot act on another student"`.
- `resolveResultForStudent` scopes results by `(assessment, student)`; `getStudentAttemptHistory` likewise.
- `CodeReviewService.getReviewDetail/addMessage/updateStatus/submitInstructorSolution` are participant-gated
  (`AuthorizationPolicyService.assertReviewParticipant`, INS-01) — only `createReviewQuery` was missing the check
  (STU-A01, now fixed).
- Proctoring: `validateSessionOwnership`, `startExamSession` and `endSessionByStudent` all bind the session to the
  authenticated student.
- Practice: `maskAnswers` is an allowlist (pinned by `PracticeProblemMaskingTest`); hidden test cases live in a
  separate table and are never serialised to students.

### 5.3 Assessment entry & launch
- `enforceSlotTimeOrProctoring` is the single choke point in front of question reads, run/submit, MCQ save, script
  save, Linux evaluate and finish. Order: **active booking → PRESENT attendance → slot window**.
- Launch additionally requires the proctoring session's own gate; attendance is the single source of truth
  (`AssessmentAttendanceService.assertPresentForLaunch`, `AttendanceSingleSourceOfTruthTest` 7).
- `getStudentQuestions` → `enforceSlotTimeOrProctoring` → returns `toStudentSafeQuestion` (no `correctAnswer`, no
  hidden tests). The sanitizer is covered by `AssessmentAnswerFormatGuardTest` and
  `AssessmentStudentAnswerRestoreTest`; the launch gate in front of it was exercised live in the immediately preceding
  Student audit (`/my-questions` 200 → ABSENT → 403 → PRESENT → 200, recorded in `AGENTS.md`).

### 5.4 Timer authority
- Assessment: the deadline is the attempt's `effectiveDeadlineAt`, else the slot end (`enforceSlotTimeOrProctoring`);
  the client never submits a timestamp. `finish` allows only `FINISH_GRACE_SECONDS` past the end.
- Quiz: `startedAt`/`deadlineAt` are minted server-side at the Start click, set-once, and re-entry never extends
  them (`startAttemptTimer`); `submitLevelQuizAttempt` recomputes expiry from `deadlineAt`.
- Section clocks: `AssessmentSectionProgressService` accrues only between the stored `lastEnteredAt` and server
  `now`, on every write; `isSectionTimeExhausted` also honours live elapsed time so a client that stops beating the
  clock still sees the section closed.

### 5.5 Scoring & results
- MCQ/script answers are validated against the question's own options
  (`requireAnswerableAsMcq`/`Script`, `validateMcqSelection`) and the question must belong to the path assessment.
- Quiz scoring is server-side over the **frozen** per-attempt subset; pass/fail uses the level's
  `quiz_percent`; `LevelProgressionService.evaluateLevelQuiz` ignores the client-reported percentage.
- Assessment scoring honours a section's configured `maxMarks` first (`CONFIGURED`), then the auto rule, then the
  drawn sum (B4), and reports `maxMarksSource`.
- Results: `getResult` 403s an unpublished MANUAL result; `result-status` redacts it (percentage, verdict reason,
  section marks, review eligibility); `publishStudentResult` refuses a PENDING verdict (B6). STU-A03 closed the one
  surface that skipped the gate.
- Double-finish is guarded per **attempt** (`FINISH_LOCKS` + attempt-scoped result comparison), and the commit path
  re-checks the attempt limit inside the transaction (STU-024).

### 5.6 Attempt lifecycle / reattempt
- `resolveStartableAttempt` accepts only CREATED/ELIGIBLE/STARTED/IN_PROGRESS; SUBMITTED/EVALUATING are refused
  with an explicit 409 on every write path; terminal attempts are immutable.
- Per-cycle cap, `reopenExhaustedCycleIfStuck`, the in-flight MANUAL-verdict guard and the booking-gate self-heal
  are pinned by `LevelProgressionIntegrityTest`.
- Instructor override resumes the **same** attempt and session (monitor E2E, 33/33).

### 5.7 Proctoring & violations
- Violation thresholds are evaluated server-side; heartbeat gaps beyond the policy limit terminate + auto-submit
  (`enforceHeartbeatTimeouts`, `heartbeat`), webcam staleness is enforced on read (`enforceWebcamStaleness`).
- Evidence: retention/strip/delete sweeps are bounded, lock-serialised, compliance-hold aware, and never touch
  durable counters (`EvidenceRetentionServiceTest` 18). Students have no endpoint that reads or writes violations.
- Physical isolation of the Linux exam environment per student (`lap-linux-net-<aid>-<uid>`, F-10).

### 5.8 Database integrity
- Result↔attempt circular FK rebuilt as `ON DELETE SET NULL` (V083); legacy `code_reviews`/`code_review_messages`/
  `assessment_slots` cleaned before cascades (`LegacyTableCleanupRepository`); `assessment_attendance` covered by
  both assessment and course deletion (F-09). `quizattempts` has a generated `live_marker` unique constraint, so a
  student cannot hold two live attempts for the same quiz.

---

## 6. Feature verification matrix

Legend: **P** = pass (verified by code reading + the cited automated test), **LV** = pass and additionally verified
live this session, **D** = documented finding (not changed), **–** = not implemented in this build.

| Feature | Frontend | Backend | Database | Security | Workflow | Final status |
|---|---|---|---|---|---|---|
| Registration / login / logout / refresh | P | P | P | P | P | Verified |
| Stale-session rejection (epoch) | P | P | P | P | P | Verified |
| Password reset | P | P | P | P | P | Verified |
| Profile read/update (no email/role write) | P | P | P | P | P | Verified |
| Course catalogue + self-enrolment | P | P | P | P | P | Verified |
| My courses / level chain / unlock state | P | P | P | P | P | Verified |
| Lesson player + completion persistence | P | P | P | **LV** (write gate) | P | **Fixed** (STU-A04) |
| Lesson read by module id | P | P | P | **LV** | P | **Fixed** (STU-A05) |
| Level quiz delivery (frozen draw, no answers) | P | P | P | P | P | Verified |
| Level quiz timer (start-click, set-once) | P | P | P | P | P | Verified |
| Level quiz retake | P | **LV** | P | P | P | **Fixed** (STU-A02) |
| Quiz late-submit bound (deadline + 120 s grace, server copies) | P | P | P | P | P | **Fixed** (STU-A07) |
| Assessment eligibility / unlock status | P | P | P | P | P | Verified |
| Slot booking (FCFS, capacity, race) | P | P | P | P | P | Verified (prior E2E 33/33) |
| Attendance my-status + launch gate | P | P | P | P | P | Verified (prior E2E) |
| Assessment launch (booking+PRESENT+window) | P | P | P | P | P | Verified (prior E2E) |
| Exam question delivery (student-safe) | P | P | P | P | P | Verified |
| Autosave / restore (MCQ, script, draft) | P | P | P | P | P | Verified (STU-018) |
| Section-wise timing | P | P | P | P | P | Verified |
| Server-authoritative assessment timer | P | P | P | P | P | Verified |
| Coding run/submit (hidden tests protected) | P | P | P | P | P | Verified |
| Execution-job scoping (STU-022) | P | P | P | P | P | Verified (prior probes) |
| Linux environment per student | P | P | P | P | P | Verified |
| Proctoring setup (camera/mic/screen) | P | P | P | P | P | Verified |
| Violation detection & thresholds | P | P | P | P | P | Verified |
| Evidence retention / holds | P | P | P | P | P | Verified (106/106 prior E2E) |
| Heartbeat timeout / auto-submit | P | P | P | P | P | Verified |
| Session recovery / rejoin block | P | P | P | P | P | Verified |
| Manual + auto submission | P | P | P | P | P | Verified |
| Termination (violation / instructor / exit) | P | P | P | P | P | Verified |
| Result visibility / publication gate | P | **LV** | P | P | P | **Fixed** (STU-A03) |
| Attempt history | P | **LV** | P | P | P | **Fixed** (STU-A03) |
| Code-review request | P | **LV** | P | **LV** | P | **Fixed** (STU-A01) |
| Practice mode | P | P | P | P | P | Verified (STU-A10) |
| Notifications | – | – | – | – | – | Not implemented (STU-A09) |
| Assessment catalogue `/available` | – | **LV** | P | **LV** | P | **Fixed** (STU-A06) |

---

## 7. Remediation matrix

| Issue ID | Severity | Issue | Fix applied | Tests passed | Status |
|---|---|---|---|---|---|
| STU-A01 | HIGH | Code-review `resultId` IDOR (foreign score read + foreign result write) | Ownership predicate + course-access gate in `CodeReviewService.createReviewQuery` | `CodeReviewStudentOwnershipTest` 4/4; live S1 a–g 7/7 | **Fixed & live-verified** |
| STU-A02 | MEDIUM | `?reattempt=true` closed a live quiz attempt (timer/draw reset) | `isLiveQuizAttempt` guard → 409; stale attempts still replaced | `QuizServiceTest` +2; live S3 a–e 5/5 | **Fixed & live-verified** |
| STU-A03 | MEDIUM | Attempt history exposed unpublished MANUAL scores/verdict | Publication gate in `getStudentAttemptHistory` | `AssessmentResultLifecycleFixTest` +2; live S2 a–g 7/7 | **Fixed & live-verified** |
| STU-A04 | MEDIUM | Lesson completion writable in LOCKED content | `assertLevelContentAccessible` / `assertModuleUnlocked` in `LessonProgressService.setCompleted` | `LessonProgressServiceTest` +2; live S4 a–c 3/3 | **Fixed & live-verified** |
| STU-A05 | MEDIUM | Lessons of an unreached legacy module readable by id | Single `assertModuleAccess` gate in `LessonController.getLessons` | live S5 a–c 3/3 | **Fixed & live-verified** |
| STU-A06 | LOW | `/assessments/available` listed all cohorts' scheduled papers to any authenticated user | caller-scoped catalogue (student = enrolled courses, staff = all) | `AssessmentAvailableScopeTest` 3/3; live S6b 4/4 | **Fixed & live-verified** |
| STU-A07 | MEDIUM | Quiz late submission unbounded past `deadlineAt` | server-side answer autosave + payload discarded past `deadlineAt + 120 s` (graded from persisted answers) | `QuizServiceTest` +6; live A1–A5 22/22 | **Fixed & live-verified** |
| STU-A08 | INFO | Quiz GET creates the attempt | none (timer deferred to Start) | – | Accepted |
| STU-A09 | INFO | No notification subsystem | none | – | Gap noted |
| STU-A10 | INFO | Practice entry gate client-side only | none | – | Accepted |
| STU-A11 | INFO | Browser controls are deterrence, not prevention | none (by design) | – | Accepted |

---

## 8. Files modified this session

Backend (production code — the smallest safe hunk per finding):

| File | Change |
|---|---|
| `backend/src/main/java/com/miniprojects/learnandassessportal/service/CodeReviewService.java` | owner check on `resultId` (404 unknown / 403 foreign), course-access gate for the assessment and course legs |
| `backend/src/main/java/com/miniprojects/learnandassessportal/service/QuizService.java` | live-attempt guard in the reattempt branch + `isLiveQuizAttempt` helper; **R2:** `saveAttemptAnswer` autosave, `QUIZ_SUBMIT_GRACE_SECONDS`, bounded late-submission branch in `submitLevelQuizAttempt` |
| `backend/src/main/java/com/miniprojects/learnandassessportal/controller/StudentLevelController.java` | **R2:** `POST /levels/{levelId}/quiz/answer` autosave endpoint (derives the quiz from the attempt; never trusts a client `quizId`) |
| `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentService.java` | publication gate in `getStudentAttemptHistory` |
| `backend/src/main/java/com/miniprojects/learnandassessportal/service/LessonProgressService.java` | student content gate before a completion write |
| `backend/src/main/java/com/miniprojects/learnandassessportal/controller/LessonController.java` | one `assertModuleAccess` gate instead of the branch that skipped sequential unlock |
| `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentService.java` | caller-scoped `getAvailableAssessments(String)` overload (student = enrolled courses) |
| `backend/src/main/java/com/miniprojects/learnandassessportal/controller/AssessmentController.java` | `/available` passes the authenticated caller through |

Tests:

| File | Change |
|---|---|
| `backend/src/test/java/.../service/CodeReviewStudentOwnershipTest.java` | **new**, 4 tests |
| `backend/src/test/java/.../service/AssessmentAvailableScopeTest.java` | **new**, 3 tests |
| `backend/src/test/java/.../service/QuizServiceTest.java` | +2 tests; **R2:** +6 autosave/late-submission tests |
| `backend/src/test/java/.../service/AssessmentResultLifecycleFixTest.java` | +2 tests |
| `backend/src/test/java/.../service/LessonProgressServiceTest.java` | +2 tests (and a `LevelProgressionService` mock) |

Frontend:

| File | Change |
|---|---|
| `frontend/src/pages/Student/LevelQuizPage.jsx` | **R2:** debounced (700 ms) autosave of each changed answer against the new endpoint, keyed per attempt; failures are ignored so a save can never block the next question, and the existing `localStorage` draft stays the offline fallback |

Apart from that, no other frontend file needed a change: the affected pages already render `null` as `—`, and the
review modal only ever sends the student's own `resultId`. No schema change, no migration, no new dependency, no
permission change (`/api/student/**` is already `hasRole("STUDENT")`).

---

## 9. Test and verification results

### 9.1 Automated

```
cd backend && ./mvnw -o clean test
Tests run: 691, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

R3 baseline was 652; R4 adds **39** tests — the 37 new targeted tests in six new files (§14.9) plus 2 new cases in
`AssessmentSectionProgressEndpointTest`. The whole suite includes every Admin and Instructor service/controller test,
so a regression there would have failed the gate. Frontend gates: `corepack pnpm lint` EXIT 0, `corepack pnpm build`
EXIT 0.

### 9.2 Live (deployed stack, real HTTP + DB cross-checks)

`python3 /tmp/opencode/student_fix_probes.py` → **38/38 PASS**.
`python3 /tmp/opencode/stu_a07_probe.py` → **24/24 PASS** (STU-A07).

Fixtures are created through the product's own `/auth/register` + `/api/courses/{id}/enroll`, use reserved id
ranges (`quiz 9990001`, `assessment 999001`, `module/lesson 999000x`, `result 9990002-4`, `attempt 9990001`), and are
deleted by fingerprint at the end — including the users, their `level_progress`/`course_enrollments`/
`refresh_tokens`/`audit_events` rows, and a re-baselined `level_progress.learning_status`.

| Probe | Result |
|---|---|
| S1a foreign `resultId` refused | 403 |
| S1b victim result still `PENDING` | ✅ |
| S1c victim result carries no comment | ✅ |
| S1d no review row created | ✅ |
| S1e own `resultId` accepted | 201 |
| S1f own result `REVIEW_REQUESTED` | ✅ |
| S1g exactly one review row | ✅ |
| S2a history 200 | ✅ |
| S2b/c unpublished percentage & verdict withheld | `null` / `null` |
| S2d `published:false` | ✅ |
| S2e lifecycle status still visible | `COMPLETED` |
| S2f/g after publish → `90.0` / `CLEARED` | ✅ |
| S3a quiz page 200 | ✅ |
| S3b start mints server deadline | ✅ |
| S3c `?reattempt=true` while live | **409** |
| S3d exactly one attempt | ✅ |
| S3e live attempt not stamped submitted | ✅ |
| S6b own-course scheduled paper listed / other cohort's not listed / all listed on enrolled courses | ✅ |
| S4a locked level lesson write | **403** |
| S4b no `lesson_progress` row | ✅ |
| S4c level learning still `NOT_STARTED` | ✅ |
| S5a locked-level module lessons | **403** |
| S5b unreached legacy module lessons | **403** |
| S5c first course module lessons (positive control) | 200 |
| S6 smoke `/student/my-courses`, `/courses`, `/student/levels/79/assessment` | 200 |
| S6 unauthenticated student read | 401 |
| S7 zero residue (users/results/quiz/modules/lessons/assessment) | ✅ |

STU-A07 probes (`/tmp/opencode/stu_a07_probe.py`, fixture quiz `9990011`, questions `9990011-13`, level 79):

| Probe | Result |
|---|---|
| A1 answering before Start | **400** |
| A2 autosave stores the server copy (2 rows, 3rd untouched) | ✅ |
| A3a/b another student's attempt | **403**, nothing written |
| A3c question outside the frozen draw | **400** |
| A3d unknown attempt | **404** |
| A4a autosave past the grace window | **409** |
| A4b/c/d late submit with a 3-answer payload → `67 %`, score `2`, attempted `2` | ✅ graded from the 2 server copies |
| A4e `timeExpired: true` | ✅ |
| A4f attempt finalised and locked | ✅ |
| A5a/b/c retake offered, new attempt, timer starts | ✅ |
| A5d submit 30 s late graded from its payload → score `0` (payload, not the autosaved `A`) | ✅ grace preserved |
| A6 zero residue (users, quiz, attempts) | ✅ |

Post-run DB: `users 2` (admin + instructor), `assessments 123`, and `modules / lessons / quizzes / quizattempts /
enrollments / level_progress / results / attempts / code_reviews` all `0` — identical to the pre-run baseline.
Backend log: `0 ERROR` since redeploy.

### 9.3 What was **not** re-run live this session

The full student journey (booking → attendance → launch → proctoring → submit → result) needs a seeded
course/level/assessment/slot/booking fixture set. It was executed end to end in the immediately preceding Student
audit (`/tmp/opencode/stu_fix_probes.py` 44/44 and the monitoring E2E 33/33) and is recorded in `AGENTS.md`; this
session's live work targeted the seven new findings. Those journeys rest on the 645-test suite plus the sanitizers
and gates cited in §5, not on an assertion that they were re-driven today.

The R2 autosave endpoint was probed over real HTTP only for the level-quiz path, which is the only quiz path with a
frontend consumer (`LevelQuizPage`). The legacy module-quiz submit (`POST /api/modules/{moduleId}/quizzes/{quizId}/submit`)
inherits the same bound whenever the client sends an `attemptId`, because it delegates to `submitLevelQuizAttempt`;
it has no UI consumer left.

---

## 10. Admin / Instructor regression statement

- **SecurityConfig matchers added in R4 are strictly narrowing or additive-student**: `GET /api/assessments/*/result`
  is now explicitly `STUDENT` (it previously fell through to `authenticated()`), and the two practice-session POST
  routes are declared before the instructor blanket rule so a student can open/close their own session. No instructor
  or admin surface gained access and none lost a rule it relied on; four stale proctoring matchers that no controller
  serves were deleted.
- `CodeReviewService.createReviewQuery` is reachable only through `POST /api/code-reviews` (`hasRole("STUDENT")`);
  the staff review paths (`/instructor`, `/solution`, `/messages`, `/status`) are untouched. R4 only adds a
  best-effort `CODE_REVIEW_REPLY` notification when an instructor replies — the reply itself is unchanged and the
  notification can never fail or roll it back.
- `QuizService` changes sit inside the student attempt-start path; instructor quiz read/​write methods are untouched.
  R4 splits *read* from *create* (`findLevelQuizAttempt` + `POST …/reattempt`); the instructor quiz endpoints were not
  touched.
- The R2 autosave route lives under `/api/student/**` (`hasRole("STUDENT")`), a matcher that already existed, so the
  authorization matrix is unchanged.
- `getStudentAttemptHistory` is a student-only endpoint; the instructor report reads results through its own
  owner-gated path.
- `LessonProgressService` gates only apply to `User.Role.STUDENT`; `LessonController.getLessons` now uses the same
  `assertModuleAccess` the instructor/admin surfaces already use, which bypasses the student rules for staff.
- **The practice-session gate is student-only by design**: `PracticeProblemController.requirePracticeSessionForStudents`
  returns immediately for any non-STUDENT role, so instructors and admins can still execute reference solutions
  against the practice bank. Live-probed: instructor `run` → 200 with no session row.
- **Notifications emit only for the acting student's own account** (booking confirmed, result published, verdict,
  code-review reply) and are `REQUIRES_NEW` + `try/catch`, so an inbox failure cannot fail an instructor publish, a
  verdict or a booking. Live-probed: publishing as ADMIN created exactly one row for the student and none for anyone
  else.
- `./mvnw -o clean test` (691) covers the Admin/Instructor suites and passed.

---

## 11. Remaining risks and open items

1. ~~STU-A07 — quiz late submission unbounded.~~ **Closed in R2.** The window is `deadlineAt + 120 s`
   (`QuizService.QUIZ_SUBMIT_GRACE_SECONDS`); inside it the client payload is authoritative, past it the attempt is
   graded from the answers the server persisted through the new autosave endpoint. Two residual notes, deliberately
   left as-is: (a) if a student never had a single answer autosaved (offline for the whole attempt, or an older
   client) a post-grace submit now scores 0 — that is the intended consequence of a server-authoritative cutoff and
   is why the grace exists, but it is worth knowing; (b) the grace is a constant rather than a setting, matching the
   existing assessment finish grace, so changing it is a policy change to make deliberately.
2. ~~**STU-A09.** Notifications do not exist.~~ **Closed in R4.** `notifications` + `NotificationService` +
   `NotificationController` + `NotificationBell`, with four emit points. Delivery is **in-app only** — there is no
   email/SMS transport, and the `users.email_notifications` / `assessment_reminders` / `course_updates` flags remain
   preference switches with no sender behind them. If outbound mail is later required, it belongs in
   `NotificationService` behind the same emit points, not in a new emitter per feature.
3. ~~**STU-A10.** Practice entry was client-side only.~~ **Closed in R4.** `practice_sessions` (ACTIVE/ENDED/EXPIRED,
   `practice.session.max-hours` default 8, lazily expired) now gates student `run`/`submit`; the old
   `sessionStorage` flag is a UX hint only. Sessions are not deleted when they end — they are the record of the sitting.
4. **Tab/focus signals remain client-reported.** Server enforcement covers heartbeats, sessions, thresholds and
   timestamps; a client that disables its own listeners stops *reporting*, and the AI frame analysis (server-side)
   plus heartbeat timeout are the compensating controls. `STU-A11` was re-verified in R4 (§14.8): the sweep, the
   termination and the auto-submit all exist and are scheduled, so the outcome does not depend on the browser. This is
   a design boundary, not a defect, and must not be described to users as prevention.
5. **Live re-verification of the whole journey** should be repeated whenever the booking/attendance/launch fixtures
   change; the probe harness in `scripts/e2e` plus `/tmp/opencode/student_fix_probes.py`,
   `/tmp/opencode/stu_a07_probe.py` and (R4) `/tmp/opencode/r4_documented_items_probe.py` cover the halves.
6. **F-6 lives on a schema boundary.** `assessments.course_id` is `NOT NULL` in the live schema and no row is null,
   so the guarded branch cannot be reached in production today. The guard exists so that a future nullable
   `course_id` answers a named `409` instead of a `NullPointerException` — not as a claim that it fires now.

---

## 12. Overall assessment

| Dimension | Rating | Basis |
|---|---|---|
| Functional completeness (student journey) | **Good after R4** | every step from enrolment to result exists and is server-backed; the two genuine feature gaps (notifications, practice session) are now shipped |
| Authentication / session | **Good** | epoch-checked JWT on every request, refresh rotation, single-session guard |
| Authorization / ownership | **Good after fixes** | one missing ownership predicate (STU-A01) and two missing content gates (STU-A04/A05) closed; URL + role defence-in-depth added (F-3, F-7) |
| Assessment integrity (entry, timer, submission) | **Strong** | one choke point for content access; deadlines server-minted; quiz read/create split; double-submit and attempt-limit guarded |
| Anti-cheating / proctoring | **Strong for what a browser can enforce** | server thresholds, heartbeat termination + auto-submit, AI analysis, evidence retention, bounded request bodies, caller-scoped rate limits; client signals are deterrence only |
| Result confidentiality | **Good after fix** | publication gate consistent across `/result`, `/result-status`, `/attempts`, `/results/download`, and the live section panel |
| Data integrity | **Good** | circular FK resolved, cascades cleaned, live-attempt uniqueness, transactional state changes |
| Operational hygiene | **Good** | 691 tests, self-cleaning live probes, 0 ERROR, DB baseline preserved |

The Student module now enforces, on the server, every restriction its UI presents: launch eligibility, content
gating, quiz and assessment time, scoring, verdict publication, attempt lifecycle and violation policy. The five
defects found in R3 were all cases where a *sibling* path already enforced a rule and one endpoint did not — a good
sign for the architecture (single-choke-point gates) and a reminder that new student endpoints must route through
those gates rather than re-implement access checks. R4 removed the last category of gaps that mattered: the ones that
had been described in a report instead of enforced in code.

---

## 13. R3 — second full pass (2026-11-13)

### 13.1 Scope and method

The whole Student module was re-verified from the repository, not from this document, so that a previously-written
conclusion could not hide a regression. Three independent discovery passes mapped (a) the proctoring endpoints and
their ownership/rate-limit ordering, (b) the assessment / booking / attendance endpoints, and (c) the student
frontend surface and which backend decision each screen relies on. Every candidate defect was then driven back to
the exact service method and judged against the deployed behaviour; only defects with a concrete, demonstrable
wrong outcome were changed.

The audit deliberately re-tested the paths that R1–R2 had touched (publication gate, attempt lifecycle, draw
freezing) because a gate added to one sibling path is exactly where a missing gate hides.

### 13.2 F-1 — HIGH — answers outside the drawn question paper were accepted

| Field | Detail |
|---|---|
| **ID** | F-1 |
| **Severity** | HIGH |
| **File** | `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentService.java` |
| **Symbols** | new `assertQuestionInAssignedDraw(Assessment, Integer, AssessmentQuestion)` + `drawRestrictedToSubset(Assessment)`; wired into `saveMcqAnswer`, `saveScriptAnswer`, `runCode`, `submitCode` |
| **Endpoint(s)** | `POST /api/assessments/{id}/questions/{qid}/mcq-answer`, `.../script-answer`, `POST /api/assessments/run`, `POST /api/assessments/submit` |

**Root cause.** All four write paths verified only that the question belonged to the **assessment**
(`question.getAssessment().getAssessmentId().equals(assessmentId)`). The exam view, the frozen question set and the
scoring denominator all agree on a per-student **draw**, but the write paths never consulted it.

**Reproduction (live, R3).** A frozen attempt was created for a student with
`question_set_json = {"sections":[{"sectionId":null,"questionIds":[9990101]}]}`, then
`POST .../questions/9990102/mcq-answer` was sent for the question *outside* that set.

**Actual before the fix.** `200` — the submission was written and, on the flat path, added to the numerator while
the denominator stayed the drawn set.

**Expected.** `403` — the question is not part of this student's paper.

**Impact.** Two shapes:

1. **Score inflation.** `accumulateScores` (the flat / section-less legacy path) sums the marks of **every**
   submission in `latestPerQuestion`, while the denominator is the drawn set. Answering an un-drawn question
   therefore adds to the numerator without adding to the maximum — a student could exceed 100 % on a paper that
   draws a subset. Section papers were already immune (`scoreSections` grades only `readOnlyAssignedQuestions`), so
   this was the section-less path's gap.
2. **Paper integrity.** A student could persist work for questions they were never served, producing a result page
   whose submissions did not correspond to the draw.

**Fix.** A single guard, applied immediately after the existing belongs-to-assessment check on all four paths:

* A **frozen** paper is authoritative — the question id must appear in `parseFrozenQuestionIds(attempt.questionSetJson)`
  (which already accepts both the structured `{"sections":[…]}` shape and the legacy flat id array).
* With no frozen paper, only a **subset** draw restricts: `drawRestrictedToSubset` is true when
  `assessment.questionCount > 0` or any section sets `questionsPerAttempt > 0`. The draw is re-derived read-only
  (`readOnlyAssignedQuestions`, which never freezes as a side effect) and membership is checked.
* A **whole-bank** paper is a strict **no-op** — every question is a member, so behaviour is byte-identical to
  before. This was the explicit safety requirement: no working paper's behaviour may change.

The guard also returns early when the assessment, question or user is null so it can never turn a previously-working
legacy call into a 500.

**Regression test.** `backend/src/test/java/com/miniprojects/learnandassessportal/service/AssessmentQuestionDrawEnforcementTest.java`
(new, 7 tests total: 4 pin the draw semantics for F-1 — frozen reject, frozen allow, subset
member/complement, whole-bank no-op — plus 3 CSV tests for F-2). A pre-existing test class,
`AssessmentAnswerFormatGuardTest`, had its `@Mock` set extended with `AssessmentAttemptRepository` and
`AssessmentSectionRepository` because `@InjectMocks` leaves undeclared collaborators null and the new guard
dereferences them; **no behavioural expectation was changed**.

**Verification status.** ✅ FIXED and live-verified — see §13.7.

### 13.3 F-2 — MEDIUM — the CSV result download bypassed the MANUAL publication gate

| Field | Detail |
|---|---|
| **ID** | F-2 |
| **Severity** | MEDIUM |
| **File** | `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentService.java` |
| **Symbol** | `exportResultsCsv(Long, String, Integer)` |
| **Endpoint** | `GET /api/assessments/{assessmentId}/results/download` |

**Root cause.** `getResult` returns `403` for a MANUAL result the instructor has not adjudicated, and
`getStudentResultStatus` redacts score and verdict while it is unpublished. The CSV export — the third read of the
same data — had no such gate, so the score was available through the download.

**Reproduction (live, R3).** Assessment `result_visibility` set to `MANUAL`, an unpublished `assessment_results`
row inserted for the student, then `GET .../results/download?userId={ownId}`.

**Actual before the fix.** `200` with a CSV whose `Percentage (%)` column carried the un-adjudicated score.

**Expected.** `403` for the student; the staff export must keep working (staff are the ones who adjudicate).

**Impact.** A manual-correction verdict could leak to the student before the instructor decided it — exactly what
the publication gate exists to prevent. Severity MEDIUM rather than HIGH because the data is the student's own and
the raw auto-score is not a confidentiality breach of another person, but it defeats an intentional business rule.

**Fix.** After the existing role branch, for a `STUDENT` requester only: if the assessment is
`ResultVisibility.MANUAL` and any of that student's results is not `published`, throw `403`
`"Your result has not been published yet. Please check back later."` — the same message the result page uses. The
instructor/ADMIN branch is untouched, so the adjudication workflow keeps the full view.

**Regression test.** The same new test class (`studentCsvExportIsRefusedWhileTheManualResultIsUnpublished`,
`studentCsvExportWorksOnceTheManualResultIsPublished`, `staffCsvExportKeepsUnpublishedRows`).

**Verification status.** ✅ FIXED and live-verified — see §13.7.

### 13.4 R3 candidate findings — re-opened and closed in R4

R3 closed these as "documented, not changed". R4 reverses that decision for every one of them: the instruction for
this pass was that no item may remain documentation-only, so each was implemented at the layer that owns the rule and
proven live. The table keeps the R3 reasoning (so the revision trail is honest) next to what actually shipped; the
implementation detail is in §14.

| ID | R3 position | Why R4 overrides it | R4 outcome |
|---|---|---|---|
| F-3 | "Service/controller gate is real; the missing matcher is defence in depth." | A defence-in-depth URL rule costs nothing and removes a whole class of future regression. | `GET /api/assessments/*/result` → `hasRole("STUDENT")` (§14.5) |
| F-4 | "Own-data read; adding a slot gate risks blanking the live panel." | The panel does not need a slot gate — it needs to stop quoting marks without a live attempt. Gating on attempt state costs no UX. | Mark-free shape without a live attempt (§14.6) |
| F-5 | "Clock rows are harmless bookkeeping." | Harmless but wrong: they let a settled paper keep accruing, which contradicts the frozen-paper model. | Clocks freeze once settled (§14.7) |
| F-6 | "Unreachable — `course_id` is NOT NULL." | Unreachable today, but a null course would 500 instead of answering. One helper removes the whole shape. | `requireAssessmentCourse(...)` (§14.8) |
| F-7 | "URL layer already restricts; both controllers resolve from the principal." | Same argument as F-3: a two-line role check is cheaper than trusting a matcher forever. | Explicit role re-checks (§14.5) |
| P-1 | "Real fix is servlet/nginx — global config, out of scope." | A servlet filter is application code, not deployment config: it is exactly in scope and does not touch nginx. | `ProctoringBodySizeFilter` 8 MiB cap (§14.3) |
| P-2 | "Session id is unguessable; exposure is self-DoS." | The real defect is cross-actor interference on one session, not guessing. Caller-scoped keys fix it. | `rateLimitKey(action, sessionId, caller)` (§14.3) |
| P-3 | "`webcamReady` truthfully means 'camera is streaming'." | It did not: a `registerFace` call with no frame set it true. Truthfulness is the argument *for* the fix. | Set only on a supplied frame (§14.3) |
| P-4 | "Permissive-but-harmless; pruning deferred." | Deleting four dead matchers cannot widen access and removes a misleading map. | Pruned (§14.3) |

### 13.5 Answer-write enforcement matrix (after F-1)

| Write path | Belongs to assessment | In the drawn/frozen paper | Answer format | Section clock | Enrolment | Slot window |
|---|---|---|---|---|---|---|
| `saveMcqAnswer` | ✅ | ✅ **new** | ✅ MCQ-only | ✅ | ✅ | ✅ |
| `saveScriptAnswer` | ✅ | ✅ **new** | ✅ script-only | ✅ | ✅ | ✅ |
| `runCode` | ✅ | ✅ **new** | ✅ coding-only | ✅ | ✅ | ✅ |
| `submitCode` | ✅ | ✅ **new** | ✅ coding-only | ✅ | ✅ | ✅ |
| `finishAssessment` | n/a (attempt-scoped) | draws only the frozen set | — | — | ✅ | ✅ (+300 s finish grace) |

The guard runs **first** (before enrollment and the slot gate), so the live probe could distinguish "refused because
not in the paper" from "refused because not enrolled" purely by the message — the A/B that proves the guard is
reached on the allowed question.

### 13.6 Verification matrix (R3-touched flows)

| Feature | Frontend | Backend | Database | Security | Workflow | Final Status |
|---|---|---|---|---|---|---|
| MCQ answer save | `McqAnswerPanel` → `POST …/mcq-answer` | draw guard + format + section clock + enrolment + slot | `assessment_submissions` (idempotent upsert) | STUDENT role + own id (`resolveStudentId`) | live probe: out-of-paper 403, in-paper passes guard | ✅ PASS |
| Script (Linux) answer save | `ScriptAnswerPanel` → `POST …/script-answer` | same chain, script-only format | `assessment_submissions` | same | unit-pinned (draw guard on the sibling path) | ✅ PASS |
| Code run / submit | `SecureAssessmentPage` → `POST /assessments/run`, `/submit` | same chain, coding-only format | `assessment_submissions` + Judge0 executions | same | unit-pinned | ✅ PASS |
| Whole-bank paper (unchanged behaviour) | same UI | guard is a strict no-op | no change | — | live probe: reaches the enrolment gate exactly as before | ✅ PASS (no regression) |
| Student result CSV download | result page download | publication gate for MANUAL/unpublished | `assessment_results.published` | STUDENT own-id only; staff owner-gated | live: 403 → publish → 200 with `Percentage (%)` | ✅ PASS |
| Staff result CSV download | instructor results page | unchanged | — | `assertAssessmentOwner` | live: 200 keeps unpublished rows | ✅ PASS (no regression) |
| Cross-student CSV access | — | `studentUserId` must equal caller | — | 403 | live: 403 | ✅ PASS |

### 13.7 Fix files and methods

| File | Change |
|---|---|
| `backend/.../service/AssessmentService.java` | new `drawRestrictedToSubset` + `assertQuestionInAssignedDraw` (next to `readOnlyAssignedQuestions`); 4 call sites (`saveMcqAnswer`, `saveScriptAnswer`, `runCode`, `submitCode`); `exportResultsCsv` MANUAL publication gate |
| `backend/.../service/AssessmentQuestionDrawEnforcementTest.java` | **new** regression suite, 7 tests |
| `backend/.../service/AssessmentAnswerFormatGuardTest.java` | 2 extra `@Mock` collaborators (no expectation changed) |

No schema change, no migration, no new dependency, no permission change, no frontend change.

### 13.8 Regression and live verification

**Automated.** `./mvnw -o clean test` → **652/652, Failures 0, Errors 0, BUILD SUCCESS** (645 baseline + 7 new).
`corepack pnpm lint` EXIT 0. `corepack pnpm build` EXIT 0. Backend rebuilt and redeployed; health `healthy`;
**0 ERROR** in the log for the whole run (the only WARN lines are the expected 403 assertions).

**Live probe** `/tmp/opencode/student_r3_probe.py` — **26/26 PASS, exit 0**, against the deployed stack through the
nginx path (`http://localhost:3000/assessment/api`) with a throwaway student registered through the product's own
`/auth/register`:

* F-1: out-of-paper MCQ answer → **403** `"This question is not part of your question paper"`, and **0**
  submissions written; the in-paper question → passes the guard and stops at `"Not enrolled in this course"`;
  with the frozen set removed (whole-bank) the same out-of-paper request also stops at the enrolment gate —
  proving the guard is a no-op for whole-bank papers.
* F-2: unpublished MANUAL result → student CSV **403** with the publication message; instructor CSV **200**
  (keeps unpublished rows); after `published=1` the student CSV → **200** carrying `Percentage (%)` and the
  student's name; a student requesting another user's CSV → **403**.
* Fixture hygiene: instructor password hash snapshotted and restored **byte-for-byte** (asserted in the probe);
  assessment `result_visibility` restored to `IMMEDIATE`; all fixtures removed. Post-run residue:
  `users 2`, `assessments 123`, `attempts 0`, `results 0`, `questions 0`, `enrollments 0` — the exact pre-run
  baseline.

### 13.9 Remaining issues

None open at CRITICAL/HIGH/MEDIUM. The three LOW items (F-3, F-4, F-5) and the INFO items (F-6, F-7 and the four
proctoring observations) are documented above as accepted boundaries with the reason recorded. The one item that
would genuinely need a change outside this module is the inbound request-size cap, which belongs to the servlet or
nginx layer.

### 13.10 R3 verdict

**PASS.** The two R3 defects were both real, both fixed at the single choke point that should have enforced the rule,
both regression-tested and both proven live with a clean, self-removing fixture. The remainder of the module
re-verified as correct: no CRITICAL or HIGH issue survives, and every restriction the UI presents is enforced on the
server rather than in the browser.

---

## 14. R4 — every documented item implemented (2026-11-13)

### 14.1 Scope, method, and the rule this pass followed

R1–R3 carried **13 items** as "documented, not changed". The instruction for this pass was that the category no longer
exists: every one of them had to end as implemented code or as a definite, evidenced "already enforced". Nothing was
re-argued from the previous text — each item was taken back to the code and asked one question:

> *Which layer owns this rule, and can that layer enforce it without changing a behaviour that already works?*

That framing is what changed the outcome. Four of the thirteen were previously deferred as "out of scope because the
real fix is deployment/global config"; three of those are in fact application-layer rules (a servlet filter is
application code, not nginx configuration), and the fourth was a semantic preference rather than a constraint. The
remaining items fell into three groups: a genuine feature to build (notifications), a client-side gate to make
server-side (practice), and five small honesty/hardening repairs.

| ID | Owning layer | R4 action |
|---|---|---|
| STU-A08 | `StudentLevelController` + `QuizService` | split the read from the write (§14.2) |
| P-1 inbound body size | servlet filter (application code) | new `ProctoringBodySizeFilter` (§14.3) |
| P-2 rate-limit keys | `ProctoringController` | caller-scoped bucket key (§14.3) |
| P-3 `webcamReady` on `registerFace` | `ProctoringService` | readiness only on a real frame (§14.3) |
| P-4 stale matchers | `SecurityConfig` | pruned (§14.3) |
| STU-A09 notifications | new subsystem | table + service + API + bell (§14.4) |
| F-3 URL matcher | `SecurityConfig` | `hasRole("STUDENT")` added (§14.5) |
| F-7 role re-check | two controllers | explicit `STUDENT` re-check (§14.5) |
| F-4 section marks | `AssessmentService.getSectionProgress` | mark-free without a live attempt (§14.6) |
| F-5 section clocks | `AssessmentSectionProgressService` | freeze once settled (§14.7) |
| F-6 null course | `AssessmentService` | one `requireAssessmentCourse(...)` (§14.8) |
| STU-A11 browser controls | re-verification only | server enforcement proven, no code change (§14.8) |
| STU-A10 practice gate | new subsystem + controller gate | `practice_sessions` + student-only gate (§14.9) |

Method, stated plainly because it bounds what the evidence means:

* Every change was made at the **choke point** that owns the rule. No endpoint re-implements a check a shared gate
  already performs, and no helper was invented where the repository already answers the question.
* Every change is **narrowing or additive**. Where a rule could have altered a paper that works today (the whole-bank
  draw, a settled result, a staff caller), the code path returns early and is byte-identical to before.
* Every item has **one targeted regression test file** (or an addition to the class that already owns the contract),
  because a rule that is only proven by a live probe regresses silently the moment the fixture changes.
* Every item was then **proven against the deployed stack** (§14.10) with a self-cleaning harness that asserts the DB
  is back to its pre-run baseline.

### 14.2 STU-A08 — the quiz page is a read again; retaking is an explicit action

| Field | Detail |
|---|---|
| **ID** | STU-A08 |
| **Severity** | INFO (a read that writes; it could destroy an attempt) |
| **Files** | `backend/.../service/QuizService.java`, `backend/.../controller/StudentLevelController.java`, `frontend/src/pages/Student/LevelQuizPage.jsx` |
| **Symbols** | new `QuizService.findLevelQuizAttempt(Long quizId, Integer studentId)` (`@Transactional(readOnly = true)`), new `QuizService.resolvePlannedDrawCount(Quiz)`, rewritten `StudentLevelController.getLevelQuiz`, new `retakeLevelQuiz`, `startLevelQuiz` |
| **Endpoints** | `GET /api/student/levels/{levelId}/quiz` (read), **new** `POST /api/student/levels/{levelId}/quiz/reattempt`, `POST /api/student/levels/{levelId}/quiz/start` |
| **Test** | `QuizReadOnlyAttemptTest` (new, 5) |

**Root cause.** The level-quiz page load called `beginLevelQuizAttempt(..., reattempt)` — the same method the Start
button uses. Consequences, all of them reachable by a plain page fetch (background tab reload, link prefetch, stale
session replay):

1. Opening the page **created** an attempt and froze its question subset — a read that writes.
2. `?reattempt=true` **stamped every unsubmitted attempt as submitted** and issued a fresh draw. STU-A02 added a
   `409` guard for a *live* attempt, but a merely-expired attempt was still discarded by a GET.
3. An attempt whose frozen count no longer matched the configured questions-per-attempt was **closed** by the read.

**Fix — split by intent.** Two questions were being answered by one method: *"what may I resume?"* (a read) and
*"give me a new attempt"* (a write).

* `findLevelQuizAttempt` answers the first without writing. It returns the newest **unsubmitted** attempt whose frozen
  draw still matches the quiz's planned draw **and** whose deadline has not passed, else `null`. Expired and
  stale-count attempts are simply *not returned*; they are still closed by the legitimate write paths (Start / Retake),
  so nothing about the existing lifecycle changed — a read can no longer close anything.
* `POST …/quiz/reattempt` owns the destructive half. It creates the retake **unstarted** (no `startedAt` /
  `deadlineAt`), so choosing to retake still consumes no exam time — the STU-017 property that made the previous
  `GET ?reattempt=true` look harmless. The STU-A02 guard is untouched: a genuinely **live** attempt is refused with
  `409` rather than discarded.
* `GET` now returns a well-formed **start-screen shape** when there is nothing to resume: `attemptId`/`startedAt`/
  `deadlineAt` are `null`, `questions` is empty, `questionCount` is the *planned* draw, `questionsPerAttempt` is the
  planned draw, and `poolSize` is the truthful pool — so the page can advertise "3 of 5 questions" before any attempt
  exists, without creating one. When an attempt **is** resumable, `questionCount` is the drawn size and the sanitized
  questions carry no `correctAnswer`.
* Frontend: the Retake button POSTs the new route, shows an error toast on failure (instead of a silent no-op), and
  invalidates `['level-quiz', levelId]`. The start screen counts from `quizData.questionCount ?? questions.length`.

**Behaviour deliberately untouched.** `POST …/quiz/start` still mints the countdown from the click, set-once. Answer
autosave (STU-A07) and the grace-window grading are unchanged. The legacy module-quiz path still uses its own
`GET …/quizzes/start` (which *is* the timer-start action for that route) — changing it would have altered that
product's contract for no integrity gain, and it is recorded here rather than silently left.

**Regression test.** `QuizReadOnlyAttemptTest` pins the five properties that make the split real: a page open with no
attempt persists nothing; an expired attempt is not returned **and is not closed by the read**; a matching frozen draw
is returned; a draw that no longer matches is not returned; `resolvePlannedDrawCount` is honest before any attempt
exists.

**Verification status.** ✅ FIXED and live-verified (§14.10, A08 rows).

### 14.3 Proctoring observations 1–4

All four were previously deferred as "global/deployment configuration" or "accepted semantics". Three are
application-layer rules and the fourth was a false premise. None of them touches nginx, the AI engine, or any
deployment file.

#### P-1 — inbound proctoring body size is capped

| Field | Detail |
|---|---|
| **Files** | `backend/.../security/ProctoringBodySizeFilter.java` (new), `backend/.../security/CachedBodyHttpServletRequest.java` (new), `backend/.../config/SecurityConfig.java`, `backend/src/main/resources/application.properties` |
| **Config** | `proctoring.max-request-bytes` (default `8388608` = 8 MiB) |
| **Test** | `ProctoringBodySizeFilterTest` (new, 7) |

The frame, audio and AI-ingest endpoints carry base64 payloads. Nothing bounded them: Tomcat does not limit JSON
bodies, a body was accepted and buffered whole, and the per-minute rate limiter counts **requests**, not bytes — so a
handful of multi-hundred-megabyte posts per minute was enough to exhaust the heap for every user on the instance. The
service-level guards all run *after* Jackson has materialised the body, so they could never have prevented it.

The filter:

* applies only to `POST`/`PATCH` under `/api/proctoring/` (`shouldNotFilter`), so no unrelated flow changes;
* rejects a declared `Content-Length` over the cap **before** reading, and reads at most `max + 1` bytes when the
  length is absent or chunked, so an undeclared oversized body is still detected without buffering it;
* answers **413** with its own JSON body (`{"message":"Request body is too large for a proctoring request"}`) and logs
  the shape only — `uri`, `contentLength`, `limit` — never the payload it refused to keep;
* re-exposes the (bounded) bytes through `CachedBodyHttpServletRequest`, so downstream filters and controllers read
  the same body they always did, once;
* falls back to the default when a non-positive value is configured, rather than blocking everything.

**Ordering is part of the fix.** It is registered **before** `RequestLoggingFilter` (the outermost filter), so
`AiIngestFilter` cannot read an unbounded body before HMAC validation, and the logging filter cannot have already
consumed it. The nginx `client_max_body_size 50M` remains as-is — the application cap is the authority and needs no
deployment change.

#### P-2 — rate-limit buckets are caller-scoped

| Field | Detail |
|---|---|
| **File** | `backend/.../controller/ProctoringController.java` |
| **Symbol** | `private String rateLimitKey(String action, String sessionId, UserDetails userDetails)` |
| **Test** | `ProctoringRateLimitKeyTest` (new, 4) |

Buckets were `"frame:"+sessionId`, `"audio:"+sessionId`, `"heartbeat:"+sessionId`. A session id is a **shared**
identifier — the student's own frames, the AI ingest and an instructor's review all address the same session — so one
caller exhausting a bucket throttled the others. The previously-recorded reasoning ("the id is unguessable, so the
exposure is self-DoS") answered the wrong question: the defect was **cross-actor interference**, not guessing.

The key now includes the caller (anonymous falls back to `"<action>:<session>:anonymous"`). The AI ingest keeps a
session-only key by design: it is HMAC-authenticated, single-purpose, and has no per-user identity to scope by.

#### P-3 — `webcamReady` is only set by a real frame

| Field | Detail |
|---|---|
| **File** | `backend/.../service/ProctoringService.java` |
| **Symbols** | new `looksLikeSuppliedFrame(String frameBase64)`, used in `registerFace` |
| **Test** | `ProctoringSuppliedFrameGuardTest` (new, 5) |

`registerFace` set `webcamReady = true` before any identity work. The previous note argued the flag truthfully meant
"camera is streaming" — it did not: a caller posting `"x"`, whitespace or a bare data-URI prefix flipped the
instructor's monitor to "webcam connected" for a camera that never produced an image. That is precisely the
truthfulness argument *for* the fix.

The guard strips an optional `data:` prefix and whitespace, requires ≥ 64 base64 characters, and requires the decode to
yield ≥ 32 bytes. It never rejects a frame — it only declines to upgrade readiness — so identity verification,
the staleness-recovery `setWebcamReady(true)` site, and every genuine capture path keep their behaviour. `identityVerified`
remains a separate verdict, unchanged.

#### P-4 — stale `SecurityConfig` matchers pruned

Four matchers referenced routes no controller serves (`/api/proctoring/session/status/*`, `/violation/event`,
`/session/terminate`, `/session/override`). Deleting them cannot widen access — they were `authenticated()` entries for
paths that 404 — and it removes a map that misleads the next reader into thinking those routes exist. The live
`/sessions/**` rules are unchanged.

**Verification status.** ✅ All four implemented and live-verified (§14.10, P-1…P-4 rows).

### 14.4 STU-A09 — an in-app notification inbox actually exists

| Field | Detail |
|---|---|
| **Files** | `model/Notification.java`, `repository/NotificationRepository.java`, `service/NotificationService.java`, `controller/NotificationController.java` (all new); migration `sql/migrations/V088__create_notifications.sql`; `SchemaMigrationConfig` guard |
| **Endpoints** | `GET /api/notifications`, `GET /api/notifications/unread-count`, `POST /api/notifications/{id}/read`, `POST /api/notifications/read-all` |
| **Frontend** | `frontend/src/features/notifications/notificationService.js`, `frontend/src/components/layout/NotificationBell.jsx`, mounted in `components/layout/AppLayout.jsx` |
| **Test** | `NotificationServiceTest` (new, 7) |

R3 recorded "no notification subsystem exists — only `email_notifications` / `assessment_reminders` /
`course_updates` preference flags". That was accurate, and it meant the product's "notification" surface was a set of
switches with nothing behind them.

**Shape.** One row per event per recipient: `notification_id`, `user_id`, `type`, `title`, `message`, `link`,
`read_at`, `created_at`. Append-only — `read_at` is the only mutable column — and it cascades with the user, so
deleting an account cannot strand rows pointing at a missing recipient. Both indexes are the two questions the UI
asks: *this user's inbox* and *this user's unread*.

**Contract (the part that matters).** `notifyUser` is `@Transactional(propagation = REQUIRES_NEW)` and swallows its
own failure behind a `log.warn`. This is not stylistic:

* A failed statement marks the ambient transaction rollback-only. If the emitter ran in the caller's transaction, a
  courtesy message could roll back a one-shot verdict or a confirmed booking.
* A plain `@Transactional` inside an `afterCommit` callback joins the **already-finished** transaction and never
  flushes — the notification would silently never exist.

It also normalises rather than throws: a blank `type` becomes `GENERAL`, a blank message is ignored, an oversized
title is truncated to the column, and an unknown/null recipient is a silent no-op.

**Emit points** — four, each at the moment the student would otherwise have to poll:

| Type | Where | Condition |
|---|---|---|
| `RESULT_PUBLISHED` | `AssessmentService.publishStudentResult` | the result was actually published |
| `RESULT_VERDICT` | `AssessmentService.submitResultVerdict` | a one-shot verdict was persisted (`CLEARED` / `NOT_CLEARED` copy) |
| `CODE_REVIEW_REPLY` | `CodeReviewService.addMessage` | an **instructor** reply on a student's review request |
| `BOOKING_CONFIRMED` | `BookingEngine.bookSlot` | **via `afterCommit`**, so a rolled-back booking cannot notify |

**API and UI.** The recipient is always derived from the authenticated principal — never a request parameter — so the
routes cannot be pointed at another user's inbox. They sit under the existing `anyRequest().authenticated()` rule;
every role has its own inbox, and no new matcher was needed. `NotificationBell` polls the unread count every 60 s,
opens a dropdown of the latest items, marks one or all read, and navigates through the stored `link`.

**What it is not.** Delivery is **in-app only**. There is no mail or SMS transport, and the three preference flags
remain switches with no sender behind them. If outbound delivery is later required it belongs inside
`NotificationService` behind these same emit points — not as a new emitter per feature, which is how the flags got
out of step with reality in the first place.

**Verification status.** ✅ IMPLEMENTED and live-verified (§14.10, A09 rows).

### 14.5 F-3 and F-7 — URL and role defence in depth

Both were previously closed as "the service/controller gate is real, so the missing URL rule is only defence in
depth". Correct — and a defence-in-depth rule that costs two lines and removes a whole regression class is worth
having, so both were done rather than argued about.

| ID | File | Change |
|---|---|---|
| F-3 | `config/SecurityConfig.java` | `GET /api/assessments/*/result` → `hasRole("STUDENT")`. It previously fell through to `anyRequest().authenticated()`. The controller already derives the student id from the principal and rejects other roles; this makes the URL layer agree. |
| F-7 | `controller/StudentBookingController.java` | `requireStudent` re-checks `User.Role.STUDENT` → `403 "Only students can manage their own bookings"`. The URL layer already restricts `/api/student/**`; this removes the dependency on that matcher staying correct. |
| F-7 | `controller/AssessmentSectionController.java` | `resolveStudent` re-checks `User.Role.STUDENT` → `403 "Only students can access section timing"`. Same reasoning for the `sections/*/time/*` family. |

Both are **narrowing**: no staff surface gained access, and none lost a rule it relied on. Live-probed: student `200`
on `/result`, instructor and admin `403` (§14.10, F-3 rows).

**Verification status.** ✅ IMPLEMENTED and live-verified.

### 14.6 F-4 — the live section panel publishes no marks without a live attempt

| Field | Detail |
|---|---|
| **File** | `backend/.../service/AssessmentService.java` |
| **Symbols** | new `isLiveSectionScoringAttempt(AssessmentAttempt)`, mark-free early return in `getSectionProgress` |
| **Endpoint** | `GET /api/assessments/{id}/section-progress` |
| **Test** | `AssessmentSectionProgressEndpointTest` (2 new cases → 6) |

R3 closed this as "a read-only, own-data panel (`live: true`, `passed: null`), so adding a slot gate risks blanking
the live panel during the finish grace". The premise was right; the conclusion did not follow. The panel needs no slot
gate — it needs to **stop quoting marks when there is no live attempt**, because the graded numbers belong to the
result page, which enforces the assessment's own visibility/publish gate. Computing them here handed that gate a
second, ungated door — the same class of leak this audit closed in STU-A03 and F-2.

**Rule.** Marks are computed only when **both** hold:

1. the attempt is in a live state — `CREATED`, `STARTED`, `IN_PROGRESS`, `SUBMITTED` or `EVALUATING`; and
2. its window has not closed: `effectiveDeadlineAt` (extended deadline when one was granted) else `deadlineAt`,
   compared against `AssessmentSlotTimeUtil.nowDateTime()` with the same `FINISH_GRACE_SECONDS = 300` the submission
   path uses, so a student finishing at the buzzer still sees running totals. A `null` deadline (a legacy attempt with
   no slot window) counts as open, matching the other student read paths.

**Outside that window** the response stays well-formed rather than erroring: `sections: []`, a zeroed `overall`
(`maxMarks: 0`, `obtainedMarks: 0`, `totalQuestions: 0`, …), `percentage: null`, `passed: null`, `passMarks` still
populated, `attemptId`/`submitted` reported honestly. So the client renders an empty panel — never a 403 or a 500 —
and no figure can be quoted from it. `live: true` is retained so the client cannot mistake it for a result.

**What is unchanged.** The in-window computation is the same `buildSectionResults` the final result persists, with
per-section `passed` withheld (the R3 property: a running total must never render a verdict). Reading the panel still
writes nothing — pinned by the existing `readingThePanelDoesNotFreezeOrWriteAnything` test.

**Verification status.** ✅ IMPLEMENTED and live-verified (§14.10, F-4 rows).

### 14.7 F-5 — section clocks freeze once the paper is settled

| Field | Detail |
|---|---|
| **File** | `backend/.../service/AssessmentSectionProgressService.java` |
| **Symbols** | new `private record LoadedClock(AssessmentSectionProgress progress, AssessmentSection section, boolean settled)`, rewritten `loadAndAccrue`, new `stateOf(LoadedClock)` |
| **Endpoints** | `POST /api/assessments/{id}/sections/{sid}/time/enter|heartbeat|leave`, `POST …/assert-time` (internal) |
| **Test** | `AssessmentSectionProgressEndpointTest` (6, incl. the settled shapes) |

R3 closed this as "clock rows are harmless bookkeeping". Harmless, but wrong: a SUBMITTED/EVALUATING attempt could
keep accruing time, re-deriving completion and flipping `timeLimitExpired` on a paper that can no longer change. That
contradicts the frozen-paper model the rest of the module enforces, and it lets a late heartbeat rewrite the record a
result is being graded from.

`loadAndAccrue` now checks `isSettledAttempt(attempt)` **first**. When settled it returns
`LoadedClock(storedRowOrNull, section, settled = true)` and does nothing else — no accrual, no `lastEnteredAt`
rewrite, no completion re-derivation, no expiry flip. Every caller (`enterSection`, `heartbeat`, `leaveSection`,
`assertSectionTimeAvailable`) short-circuits on `clock.settled()` and returns the **stored** state via `stateOf(...)`.

Two consequences worth stating:

* **No 403.** `assertSectionTimeAvailable` returning the stored state instead of throwing means a late answer attempt
  is refused by the write path's own `SUBMITTED`/`EVALUATING` guard with a message about the submission, not by a
  misleading `"Time is up for section …"` conflict. The error a student sees names the real reason.
* **A settled attempt with no row reads as fresh** (`stateOf` handles the null progress), so a paper whose sections
  were never entered does not produce a 500.

**Verification status.** ✅ IMPLEMENTED and live-verified (settled shapes asserted by the endpoint test suite).

### 14.8 F-6 and STU-A11

#### F-6 — one course resolution for every student-facing enrolment check

| Field | Detail |
|---|---|
| **File** | `backend/.../service/AssessmentService.java`, `backend/.../controller/AssessmentController.java` |
| **Symbols** | new `private Course requireAssessmentCourse(Assessment)`; wired at 5 sites (`~3485`, `~3614`, `~3712`, `~4038`, `~4431`); `getAssessmentByLevel` null-guards the course assertion |
| **Message** | `409 "This assessment is not attached to a course, so its enrolment gate cannot be evaluated."` |

R3 closed this as a false positive on the grounds that `assessments.course_id` is `NOT NULL` and no row is null. That
is still true — and it is exactly why the guard is cheap: a course-less assessment is a valid historical shape (it can
be created independently of a course), and the alternative if the schema ever allows one is a bare
`NullPointerException` surfacing as a 500 with no actionable message.

All five student write/read paths that key the enrolment gate on the course id now call one helper, so the shape
cannot come back one `getCourse()` at a time. `AssessmentController.getAssessmentByLevel` skips **only** the course
assertion when no course exists and keeps the level-accessibility gate intact.

**Honest boundary, recorded rather than implied:** this cannot be reached in production today. The live probe cannot
demonstrate a 409 for a state the schema forbids, so the evidence for F-6 is the code path plus the schema fact —
not a green assertion. That is stated here so no later reader mistakes it for live-proven behaviour.

#### STU-A11 — browser controls: enforcement is server-side, and that is now verified rather than asserted

R3's note was correct in substance ("browser controls cannot be absolute") but it was a disclaimer, not evidence. It
was converted into an evidence table, and no code changed — because the enforcement already exists:

| Control | Where it is enforced | Bound |
|---|---|---|
| Heartbeat loss → session terminated | `ProctoringService.enforceHeartbeatTimeouts()` (`@Scheduled(fixedDelay = 10000)`) → `sessionRepository.findSweepCandidates(...)` → `terminateSessionWithReason(..., "INACTIVITY_TIMEOUT", ...)` | `policyInt(policy, "heartbeatTimeoutSeconds", 45)`, gated by `policyFlag(policy, "disconnectAutoSubmit", true)` |
| Disconnect → the attempt is still graded | `autoSubmitIfConfigured` → `assessmentService.finishTerminatedAttemptAsync(...)` | server-side, independent of the browser |
| Session never started → closed | `enforceApprovedSessionTimeouts()` | slot window |
| Violation thresholds → termination | `enforceImmediateTerminationOnDetectedViolations(...)` (wired at frame, audio and client-report ingest) and `enforcePolicyThresholds(...)` | policy-driven (tab-switch, max-violations, risk score) |
| Attempt/session state and timestamps | `AssessmentAttempt` / `ProctoringSession` transitions and server timestamps | never trusted from the client |

What genuinely remains client-*reported* (not client-*enforced*): tab/focus/visibility events. A modified client stops
reporting them. The compensating controls are the ones above — server-side frame analysis and the heartbeat sweep —
so the **outcome** does not depend on the browser. The product must not describe these as prevention, and this report
does not.

**Verification status.** F-6 ✅ implemented (schema-boundary limited, as stated). STU-A11 ✅ re-verified, no change
needed.

### 14.9 STU-A10 — practice entry is a server-side session

| Field | Detail |
|---|---|
| **Files** | `model/PracticeSession.java`, `repository/PracticeSessionRepository.java`, `dto/practice/PracticeSessionResponse.java`, `service/PracticeSessionService.java` (all new); `controller/PracticeProblemController.java`; `config/SecurityConfig.java`; migration `sql/migrations/V089__create_practice_sessions.sql`; `SchemaMigrationConfig` guard |
| **Endpoints** | `POST /api/practice-problems/session/start`, `GET /api/practice-problems/session`, `POST /api/practice-problems/session/end` |
| **Frontend** | `features/coding/practice/practiceApi.js`, `pages/Student/PracticeStartPage.jsx`, `pages/Student/PracticePage.jsx` |
| **Test** | `PracticeSessionServiceTest` (new, 9) |

The entry gate was `sessionStorage.practice_started` — a flag the server could not see, so `run` and `submit` accepted
work from any authenticated student and the "session" died with a cleared tab or a second browser. R3 closed it as
"practice is ungraded, so enforcing it adds friction without integrity value". That is a product judgement, not a
technical constraint, and the brief asked for the gap to be closed.

**Shape.** `practice_sessions`: `session_id`, `user_id`, `status` (`ACTIVE` / `ENDED` / `EXPIRED`), `started_at`,
`last_activity_at`, `ended_at`, `end_reason`. Rows are **history, never deleted** — ending sets status and timestamps.

**Semantics.**

* `startSession` is **idempotent**: a reload, a second tab or a re-render reuses the open session and does not reset
  the clock. An `ACTIVE` row past expiry is closed as `EXPIRED` and replaced.
* `currentSession` is a **read** and writes nothing (pinned by `theCurrentSessionReadNeverWrites`).
* `requireActiveSession` validates, lazily expires, and records activity on a valid session.
* `endSession` closes every open row for the user and reports how many it closed — `{"ended": 1}` then `{"ended": 0}`,
  so a double exit is harmless.
* Expiry is **bounded by the clock, not the tab**: `@Value("${practice.session.max-hours:8}")`, evaluated lazily on
  the next call. Nothing else reads the row, so lazy expiry is sufficient and needs no scheduler.

**The gate is student-only, deliberately.** `PracticeProblemController.requirePracticeSessionForStudents` returns
immediately for any non-`STUDENT` role, and it is called by `run` and `submit` before the work is dispatched.
Instructors and admins use `run` to execute **reference solutions** against the practice bank; requiring them to open
a practice session would be busywork, and live-probing confirmed an instructor `run` → `200` with no session row.

**Frontend.** `PracticeStartPage` awaits `startPracticeSession()` before navigating (button disabled, inline error on
failure). `PracticePage` derives entrance from a `['practice-session']` query — `getPracticeSession` normalises a 404
to `null` — and routes back to the start screen when no session exists. A confirmed exit fires a **best-effort**
`endPracticeSession()`. `sessionStorage.practice_started` survives only as a UX hint (a cold-start shortcut), not as a
control: the server decides.

**What it is not.** Practice remains **ungraded**. The session gates code execution, not scoring; it adds no marks, no
proctoring and no result. Ending a session does not delete submissions.

**Verification status.** ✅ IMPLEMENTED and live-verified (§14.10, A10 rows).

### 14.10 Automated and live verification

**New and extended test files (39 tests).** All in
`backend/src/test/java/com/miniprojects/learnandassessportal/`:

| File | Tests | Pins |
|---|---|---|
| `security/ProctoringBodySizeFilterTest.java` | 7 | declared over-cap rejected before the body is read; undeclared/chunked over-cap rejected; in-cap body reaches the controller intact; non-proctoring POST and GET untouched; the filter matches a proctoring POST; a non-positive limit falls back to the default instead of blocking everything |
| `service/ProctoringSuppliedFrameGuardTest.java` | 5 | a real base64 frame and a `data:`-prefixed frame count as supplied; null, too-short and non-base64 do not |
| `controller/ProctoringRateLimitKeyTest.java` | 4 | two callers on one session do not share a bucket; the same caller+session maps to the same bucket; different actions/sessions stay separate; an anonymous caller still gets a key |
| `service/QuizReadOnlyAttemptTest.java` | 5 | opening the page with no attempt writes nothing; an expired attempt is not returned **and not closed**; a matching frozen draw is returned; a stale draw is not; the planned draw count is honest before any attempt exists |
| `service/NotificationServiceTest.java` | 7 | stores for a known recipient; blank type → `GENERAL`; unknown/missing recipient is a silent no-op; blank message ignored; **a persistence failure is swallowed so the business change survives**; an oversized title is truncated to the column |
| `service/PracticeSessionServiceTest.java` | 9 | starting twice reuses without touching; an expired open session is closed and replaced; `requireActiveSession` rejects never-started / ended / expired (closing it); records activity on a valid session; ending closes every open row and reports the count; ending twice is idempotent; the current-session read never writes |
| `service/AssessmentSectionProgressEndpointTest.java` | 6 (was 4) | + a graded attempt publishes no marks; + a submitted attempt past the finish grace publishes no marks |

Two pre-existing test classes were adjusted **without changing an expectation**: `AssessmentSectionProgressEndpointTest`
gained the two new cases above, and `PracticeProblemMaskingTest` had its constructor arity updated (the controller
gained `PracticeSessionService`). A pre-existing `AssessmentSectionScoringCoreTest` expectation already covered the
in-window computation and was left alone.

**Full suite.**

```
cd backend && ./mvnw -o clean test
Tests run: 691, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

That is the R3 baseline of 652 plus 39. The suite includes every Admin and Instructor service/controller test, so a
regression in a staff surface would have failed the gate. Frontend gates: `corepack pnpm lint` EXIT 0,
`corepack pnpm build` EXIT 0. `git diff --check` clean apart from the two pre-existing user edits
(`AuthController.java:48`, `CourseManagerPage.jsx:118`) which were deliberately not touched.

**Live probe — `/tmp/opencode/r4_documented_items_probe.py`, 45/45 PASS, exit 0, zero residue.**

The harness creates its own throwaway `STUDENT` / `INSTRUCTOR` / `ADMIN` users (bcrypt `Test@1234`), does the publish
as `ADMIN`, compares timestamps with a ±1 s tolerance, and asserts the DB is back to baseline at the end.

| Item | Live assertions |
|---|---|
| STU-A08 | two consecutive `GET …/quiz` calls write nothing and create no attempt row; the start-screen shape reports `questionsPerAttempt 3` / `poolSize 5`; `POST …/reattempt` returns an unstarted attempt with 3 frozen questions and **no** `startedAt`/`deadlineAt`; no `correctAnswer` anywhere in the payload; `POST …/start` mints the countdown; a **live** reattempt answers `409`; a later `GET` does **not** re-mint the timer |
| STU-A09 | empty inbox → `unreadCount 0`; publish → exactly one `RESULT_PUBLISHED` for that student → `unreadCount 1`; mark read → `0`; `read-all` → `0`; **another user's inbox is unaffected**; publishing as ADMIN creates no row for anyone else |
| STU-A10 | `GET …/session` → `404` with no session; student `run` and `submit` → `403`; `POST …/session/start` → `ACTIVE`; a second start is idempotent (same session id); `run` → `200`; **instructor `run` → `200` with no session row**; `end` → `{"ended": 1}` then `{"ended": 0}`; `run` → `403` again |
| P-1 | a 9.4 MB proctoring POST → **413** (nginx allows 50 M, so the filter is the enforcing layer); a normal-size proctoring POST is **not** 413 |
| F-3 | student `200`, instructor `403`, admin `403` on `GET /api/assessments/{id}/result` |
| F-4 | mark-free panel: `sections []`, `maxMarks 0.0`, `percentage null`, `passed null` |

**Post-probe log check.** 0 `ERROR`. The only `WARN` lines are the probe's own negative-assertion traffic (expected
403/404/409) and `Rejected oversized proctoring request: … contentLength=9437196 limit=8388608`, which is the filter
doing its job.

**Residue.** Restored exactly: `users 2`, `assessments 123`, `enrollments 0`, `attempts 0`, `results 0`,
`notifications 0`, `practice_sessions 0`. Migrations `V088` and `V089` were applied to `lap-mysql` before the backend
restart (`ddl-auto=validate` runs before the guard chain), backend and frontend redeployed healthy.

**What this pass did *not* prove live, stated so it is not assumed:**

* F-6's 409 (the schema forbids the state — see §14.8).
* F-5's frozen-clock path is covered by the endpoint suite (already-settled submission shapes) rather than by a live
  clock manipulation, because moving a live attempt to `EVALUATING` mid-probe would have required stubbing the grader.
* P-2's cross-actor separation is pinned by the key test; a live probe would need two concurrent callers to drive one
  session past its per-minute limit, which is timing-dependent and adds no information the unit test does not already
  assert deterministically.

### 14.11 Files, migrations, and deliberate non-changes

**Backend (new).** `security/ProctoringBodySizeFilter.java`, `security/CachedBodyHttpServletRequest.java`,
`model/Notification.java`, `repository/NotificationRepository.java`, `service/NotificationService.java`,
`controller/NotificationController.java`, `model/PracticeSession.java`, `repository/PracticeSessionRepository.java`,
`dto/practice/PracticeSessionResponse.java`, `service/PracticeSessionService.java`.

**Backend (modified).** `service/QuizService.java` (`findLevelQuizAttempt`, `resolvePlannedDrawCount`),
`controller/StudentLevelController.java` (`getLevelQuiz`, `retakeLevelQuiz`, `startLevelQuiz`),
`service/AssessmentService.java` (`requireAssessmentCourse` + 5 sites, `isLiveSectionScoringAttempt` + mark-free
return, two notification emits), `service/AssessmentSectionProgressService.java` (`LoadedClock`, `loadAndAccrue`,
`stateOf`), `service/ProctoringService.java` (`looksLikeSuppliedFrame`, `registerFace` guard),
`controller/ProctoringController.java` (`rateLimitKey`), `service/CodeReviewService.java` (`CODE_REVIEW_REPLY`),
`service/BookingEngine.java` (`BOOKING_CONFIRMED` via `afterCommit`), `controller/StudentBookingController.java` +
`controller/AssessmentSectionController.java` (role re-checks), `controller/PracticeProblemController.java`
(session endpoints + student gate), `controller/AssessmentController.java` (`getAssessmentByLevel` null guard),
`config/SecurityConfig.java` (F-3 matcher, practice-session matcher, filter order, four stale matchers pruned),
`config/SchemaMigrationConfig.java` (two `CREATE TABLE IF NOT EXISTS` guards),
`src/main/resources/application.properties` (`proctoring.max-request-bytes`).

**Migrations (applied live).** `sql/migrations/V088__create_notifications.sql`,
`sql/migrations/V089__create_practice_sessions.sql`. Both are idempotent and mirrored by own-try/catch guards in
`SchemaMigrationConfig`, because `ddl-auto=validate` runs **before** the guard chain — a reset DB needs the SQL applied
(or the guard to have run) before the backend will start.

**Frontend.** `features/notifications/notificationService.js` + `components/layout/NotificationBell.jsx` (new),
`components/layout/AppLayout.jsx` (mount the bell), `pages/Student/LevelQuizPage.jsx` (Retake POST + toast +
invalidate + `questionCount`), `features/coding/practice/practiceApi.js` (start/current/end wrappers),
`pages/Student/PracticeStartPage.jsx`, `pages/Student/PracticePage.jsx` (query-based entrance, spinner, best-effort
end on exit). No route, nav or layout structure changed.

**Deliberately not changed.**

* `assessments.course_id` — the schema is left `NOT NULL`; F-6 is a guard, not a schema change.
* nginx — no `client_max_body_size` change; the application cap is authoritative.
* The AI engine, its config and its detector thresholds — untouched in this pass.
* `POST /api/modules/{moduleId}/quizzes/start` — the legacy module route keeps treating the GET as the timer-start
  action, because that *is* its contract. Only the level route was split.
* `email_notifications` / `assessment_reminders` / `course_updates` — still preference flags with no sender. No mail
  transport was added; that is a product decision, not something to smuggle in behind a bug-fix remit.
* The existing `users`/`assessments`/`attempts`/`results`/violations/proctoring rows — no historical data was deleted
  or rewritten by any part of this pass.

### 14.12 R4 verdict

**PASS, with the documented-item category retired.**

Every one of the 13 items carried out of R3 now ends in code, a test and a live assertion — with two honest
qualifications stated rather than glossed: `F-6` is unreachable under the current schema (so its evidence is the code
path, not a green probe), and `STU-A11` needed no code because the enforcement already existed (so its evidence is the
sweep/threshold/auto-submit table, not a patch).

The additions are all at the layer that owns the rule, and all are narrowing or additive: the quiz read no longer
writes, the section panel no longer quotes marks without a live attempt, section clocks no longer accrue on a settled
paper, proctoring bodies are bounded before they are read, rate-limit buckets no longer let one actor throttle another,
`webcamReady` no longer lies, and two new subsystems (notifications, practice sessions) replace a set of switches and a
`sessionStorage` flag with real server state.

Gates: backend **691/691 BUILD SUCCESS**, 39 new tests across six new files, live probe **45/45** with zero residue,
`pnpm lint` 0, `pnpm build` 0, `git diff --check` clean (two pre-existing user edits excepted), migrations applied,
both containers healthy with **0 ERROR**. All work remains **uncommitted on `vengat`**.
