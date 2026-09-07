# System Flow Audit — Learning & Assessment Portal

**Project:** learning-and-assessment-portal
**Branch:** `feature/aug14` (working tree)
**Date:** 2026-08-14
**Scope:** full UI → backend → API → DB analysis across Admin / Instructor / Student roles, courses, assessments, proctoring, auth/RBAC, practice, profile.

> **Status update (2026-08-15):** every finding below is FIXED or STALE in the current tree — C1, H1–H4, marks weighting, maxTests cap, updateQuestion, finish fast-path, result-settings lock, slots matchers, login enumeration, slot-status 400, heartbeat 45, uploads ACL, Linux wiring, the stale `reference_embedding` / `PracticeSubmissionService` items, **C2 (sequential module unlock — now server-enforced** via `AuthorizationPolicyService.assertModuleUnlocked` + locked-module lesson stripping in `ModuleController`), and the **lesson-progress gap (now server-persisted** — `lesson_progress` table (V029 + schema guard), `LessonProgressService`/`Controller`, frontend keeps localStorage as offline fallback). See **`document/ARCHITECTURE.md` §7** for the full verification matrix.

> Every finding below was verified against source during this audit. Line numbers refer to the current working tree. Severity is CRITICAL/HIGH/MEDIUM/LOW.

---

## 1. Role-wise workflows — what works and what's missing

### Admin
- ✅ User CRUD, role assignment, course/assessment creation + instructor assignment (`AdminController`, `CourseAndAssessmentPage.jsx`).
- ✅ Enrollment management (`AdminController.enroll`/`unenroll`, `EnrollmentManagementPage.jsx`).
- ✅ System settings + assessment categories/types CRUD (`AssessmentCategoriesPage.jsx`).
- ✅ Admin bypasses all instructor ownership gates (`AuthorizationPolicyService` ADMIN shortcut).
- ⚠️ **Gap**: creating a course binds the **authenticated admin** as instructor-of-record (`CourseService.createCourse:46-54`); the real instructor is only assigned later via `PUT /admin/courses/{id}/assign`. Until assigned, module/lesson/quiz edits 403 for the intended instructor. **LOW** (confusing UX, not a security hole).

### Instructor
- ✅ Course content CRUD, quiz management, practice-problem CRUD, assessment creation/management, slot booking, monitoring, results, reports, code review.
- ✅ Ownership enforcement (`assertCourseOwner`/`assertModuleOwner`/`assertLessonOwner`/`assertQuizOwner`/`assertAssessmentOwner`) verified correct with ADMIN bypass.
- ⚠️ **Bug**: `InstructorDashboard.jsx:38-39,212-230` reads `course.status` / `course.enrolledCount` — **neither field exists on `Course.java`** (verified: only courseId, title, description, category, thumbnail, instructor, createdAt). Every course shows "Draft", stat cards always 0, and the status-branched quick actions never render. **HIGH (UI correctness)**.
- ⚠️ **Gap**: thumbnail edits in `EditCoursePage.jsx:49` are silently discarded — `updateCourse` (`CourseService:72-74`) only updates title/description/category. **LOW**.

### Student
- ✅ Course browse/enroll/unenroll, quiz taking, practice, slot booking, proctored assessment flow, results.
- ✅ **FIXED**: lesson completion/progress was **localStorage-only**; now server-persisted (`lesson_progress` table via `sql/migrations/V029` + `SchemaMigrationConfig` guard, `LessonProgressService` + `LessonProgressController` — `GET /courses/{id}/lesson-progress`, `PUT /lessons/{id}/progress`, both JWT-authenticated with enrollment gates). `CoursePlayerPage` merges server state with the localStorage cache (offline fallback + background convergence). `CourseEnrollment.completed` remains assessment-finish driven.
- ⚠️ **Gap**: unenroll (`CourseController.unenrollMe:129-140`) deletes only the enrollment row — assessment slots/sessions/submissions/results for that course become orphaned. **MEDIUM**.

---

## 2. CRITICAL findings

### C1 — Quiz pass gate is trivially bypassable (1 correct answer = 100%)
- `QuizService.evaluateQuiz:249-257` computes `percentage = correctCount / attemptedCount * 100` where `attemptedCount` counts **only answered questions** and `passed = percentage >= 50`.
- A student who answers 1 question correctly out of 10 (leaving the rest blank) scores **100% and passes** → module marked passed → satisfies the final-assessment unlock gate.
- `StudentQuizPage.handleSubmit:90-94` requires only ≥1 answer.
- **Fix**: percentage must be `correct / totalQuestions`.

### C2 — Sequential module unlock is only client-side — ✅ FIXED
- Was: `CoursePlayerPage`/`CourseSidebar` gated module access on "previous quiz ≥ 50%" while the backend only checked **enrollment** for module/lesson/quiz reads, so any enrolled student could read/take a locked module's content directly by URL. **HIGH**.
- **Fix (server-enforced)**: `AuthorizationPolicyService.assertModuleUnlocked` (called from `assertModuleAccess`) throws 403 unless the previous module's quiz best attempt ≥ 50%; `isStudentModuleLocked` strips locked modules' lessons from `GET /courses/{id}/modules`. All content reads are gated: `GET /modules/{id}`, `GET /modules/{id}/lessons`, `GET /modules/{id}/quizzes`, `GET /modules/{id}/quizzes/random` (via `QuizService.getRandomizedQuizForModule`). Attempt-history reads (`/attempts`, `/pass-status`) stay open — they reveal no content and the player needs them to render lock state. The hard booking gate (`checkAssessmentUnlock`) is unchanged.

### C3 — WebSocket / assessment authorization summary
- ✅ Verified **NOT** a hole: `WebSocketAuthInterceptor:65-101` gates `/topic/proctoring/assessment/*` to INSTRUCTOR/ADMIN with ownership checks, and `/topic/proctoring/session/*` to the owning student or owning faculty. Earlier concerns were false positives — the interceptor is correct.
- ✅ Verified `AiIngestSecurityService` nonce map **has** TTL eviction (`cleanupOldNonces` @Scheduled, `AiIngestSecurityService.java:85-88`).

---

## 3. HIGH findings

### H1 — Face-match threshold drift between deployment and code
- `docker-compose.yml:204` → `FACE_MATCH_THRESHOLD: ${FACE_MATCH_THRESHOLD:-0.6}` (continuous verification at deploy time)
- `ai-proctoring-engine/config.py:66` → default `0.35`; `analysis.py:26` registration threshold `FACE_REGISTRATION_CONFIDENCE_THRESHOLD` default `0.35`; `application.properties:87` + `ProctoringService.java:82` identity-confidence-threshold `0.35`.
- Registration accepts a face at similarity ≥0.35, but continuous verification in the deployed stack requires ≥0.6 → genuine students who passed registration get false **IDENTITY_MISMATCH** during the exam. **This is the single most behavior-changing deploy/code divergence.** (Also note AGENTS.md documents a "0.45" calibration that no longer matches code.)

### H2 — Missing question-belonging checks in 3 student write endpoints
- `runCode` validates the question belongs to the assessment (`AssessmentService.java:1009-1012`), but **`submitCode` (1098-1110), `saveMcqAnswer` (1027-1046), `saveScriptAnswer` (1063-1080)** load question and assessment independently.
- Impact: a student can pass a foreign `questionId`; `submitCode` will run that question's **hidden** test cases and return `expectedOutput` (instructor-only data) when `includeHidden=true`, and create submissions cross-linked to unassigned questions that pollute `finishAssessment` scoring and the instructor report. **HIGH (data leak + scoring corruption)**.

### H3 — `finalizeResultFromSubmissions` scores MCQ at 0% and includes script in denominator
- `AssessmentService.java:943-967`: sums `sub.getScore()` directly. MCQ answers are saved with `score=0, PENDING` (`saveMcqAnswer:1053`) and re-scored **only inside `finishAssessment`** (1194-1207). When a slot is marked COMPLETED via `updateAssessmentSlot` (912-913), every MCQ finalizes at 0%.
- `maxScore = size * 100` also counts script submissions, while `finishAssessment` excludes them (`scorable += 100`, 1219) — the two finalization paths produce different percentages for the same attempt.

### H4 — Questions and code submission not gated to the exam window
- `getStudentQuestions` (577-583) only checks course access — no slot/session/time gate. `enforceSlotTimeOrProctoring` (2003-2017) returns silently when there is no **today** active slot, so `runCode`/`submitCode`/`finishAssessment` are not gated either.
- An enrolled student can pull the full question set and run/submit code any day before/after their slot. **MEDIUM-HIGH**.

---

## 4. Security & access-control issues

| Sev | Finding | Location |
|---|---|---|
| HIGH | MySQL root password defaults to `lap_dev_root` **and port is published on `0.0.0.0:3307`** | `docker-compose.yml:7-10`, `:34`, `application.properties:9` |
| ~~MEDIUM~~ ✅ FIXED | `GET /uploads/**` = `authenticated()` with no ownership/ACL — any logged-in user can fetch any uploaded file. **Fixed**: new `UploadAccessFilter` (registered after `JwtAuthenticationFilter` in `SecurityConfig`) allows INSTRUCTOR/ADMIN or the avatar owner (avatar filenames embed `avatar_{userId}_`), denies other students with 403; 7 unit tests | `SecurityConfig.java`, `security/UploadAccessFilter.java` |
| MEDIUM | `CORS_ALLOWED_ORIGINS` default `*` + `allowCredentials=true`; `SECURITY_COOKIE_SECURE` defaults false; `SameSite=Lax` in compose vs `Strict` in properties | `docker-compose.yml:39,47-48` |
| MEDIUM | Login distinguishes "User not found" vs "Invalid credentials" → **account enumeration** | `AuthService.java:98` vs `:301` |
| MEDIUM | `ActiveSessionRegistry` is process-local in-memory: restart or the dual `backend`/`backend-2` nodes lose/diverged epochs → revoked sessions may be re-accepted; rate-limit windows also per-instance | `docker-compose.yml:35,106` (ddl update vs validate too) |
| MEDIUM | `GET /{id}/proctoring-policy` and `/preview` (`AssessmentController:205,233`) are `anyRequest().authenticated()` with no course-access check, and **persist a default policy row as a GET side-effect** (`getOrCreateProctoringPolicy:1451-1455` → `ensureDefaultProctoringPolicy:1726-1733`) | any logged-in user reads any assessment's full proctoring controls |
| MEDIUM | `POST /api/assessments/*/slots` (instructor manual booking, `AssessmentController:371`) not in SecurityConfig → falls to `authenticated()`; only the service-level owner check stops students | `SecurityConfig.java` (no matcher) |
| MEDIUM | Result settings editable mid-exam: `updateResultSettings` (1383) and `updateAssessmentSettings` (353) are not locked while sessions are active, and `passMarks` is read at finish time → instructor can change pass marks/visibility during a live exam | `AssessmentService` |
| LOW | `GET /api/auth/me` (`AuthController:252-260`) validates JWT but not `activeSessionRegistry` (the filter does at `JwtAuthenticationFilter:63`) | inconsistent revoke behavior |
| LOW | `GET /api/instructor/**` only gated for GET; future non-GET endpoints would silently be `authenticated()` | `SecurityConfig.java:158` |
| LOW | `SECURITY_EVIDENCE_ENCRYPTION_KEY` has a hardcoded public default in `application.properties:102` (compose `:?`-requires it, but plain `java -jar` doesn't) | — |
| LOW | `MAIL_HOST` defaults empty → password-reset email silently skipped (functional gap) | `docker-compose.yml:57` |
| LOW | `requireDesktop` is a UA-string heuristic only, trivially spoofable | `ProctoringController.java:384-390` |
| GOOD | No @PreAuthorize/URL contradictions found; owner checks + admin bypass are consistent and correct across course/module/lesson/quiz/assessment/proctoring | all |

---

## 5. Bugs

| Sev | Finding | Location |
|---|---|---|
| MED | Per-question `marks` (V025) stored but **never used in grading** — 5-mark and 10-mark questions weigh identically; Linux CSV `Marks` column is decorative | `AssessmentService:1219`, `:961` |
| MED | `maxTestsPerExecution` default 20 (`:161-162`) silently marks test cases >20 as `passed=false`; with `passMarks=100` a perfect >20-test solution can never pass | `AssessmentService:1903-1910`, `:1154` |
| MED | `updateQuestion` (`:546-551`) unconditionally nulls `inputFormat/outputFormat/constraints/sampleInput/sampleOutput/starterCode` on a partial update (PATCH semantics) | `AssessmentService` |
| MED | `finishAssessment` idempotent fast-path (`:1186-1187`) builds result with `details=null` → execution summary/question details lost on page reload | `AssessmentService` |
| MED | Non-AI first-heartbeat race: session auto-approves and sets `lastHeartbeatAt=now` (`:442`); if the exam page's first heartbeat is > `heartbeatTimeoutSeconds` (30s default, 45 in props) after approval, session is terminated as `INACTIVITY_TIMEOUT` + **auto-submitted** → empty 0% attempt. Slow machines/network can trip this. | `ProctoringService:2220-2238`, `:161-176` |
| MED | `enforceImmediateTerminationOnDetectedViolations` (`:2316-2352`) — despite the name, requires `totalViolations >= maxViolationLimit` (5) to terminate, same condition as the counter path; a single CRITICAL violation does **not** terminate. Contradicts the documented "immediate HIGH/CRITICAL termination". | `ProctoringService` |
| MED | `reference_embedding` (full base64 face image) attached to **every** analyze-frame request | `ProctoringService:2748` |
| LOW | `buildExecutionSummary` (`:1270-1289`) always reports all questions answered | `AssessmentService` |
| LOW | Invalid slot-status string → `SlotStatus.valueOf` throws → 500 instead of 400 | `AssessmentService:903-905` |
| LOW | Policy numeric fields can't be set to 0/"unlimited" (`Math.max(1, …)`, `Math.max(5, …)`) | `AssessmentService:1475,1514,1520,1523` |
| LOW | MCQ instant-feedback path in `submitCode` (`:1126-1139`) reachable for generic typeless assessments containing MCQ questions — duplicates/races `saveMcqAnswer`+`finishAssessment` scoring | `AssessmentService` |
| LOW | HARD questions never assigned in pure coding assessments (draw is always 1 EASY + 1 MEDIUM) | `AssessmentService:585-614` |
| LOW | `getRandomizedQuizForModule` serves `quizId` = first quiz's id even when drawing from the whole module pool | `QuizService.java:112-116` |
| LOW | `react-query` cache key mismatch: `AssessmentResultsPage.jsx:20` uses `['assessment-detail', id]` vs `['assessment', id]` elsewhere | stale-read risk |
| LOW | V015 migration comment references V008 which doesn't exist in `sql/migrations/` (fresh V001→V025 apply never creates the per-student slot key the comment describes; current state relies on V023 `uq_slot_student_window`) | `V015` |
| LOW | `heartbeatTimeoutSeconds` has 3 sources (entity default 30, `application.properties:80` 45, `ProctoringService.java:180` 30); snapshot wins | drift |
| LOW | `buildPolicySnapshotJson` hardcoded fallback (15/6/30) diverges from entity defaults (5/3/30) if snapshot is corrupt/missing | `ProctoringService:2906-2958,3051-3065` |
| LOW | AI engine `decode_frame` 500s on truly malformed (non-image) base64 | `frame.py` |
| LOW | Engine `violation_reporter.py` 3s POST timeout; violations dropped silently under burst (no retry; backend reseed covers only analyze paths, not ingest) | `violation_reporter.py` |
| LOW | Slot schedule uses server-local timezone — students in other timezones see wrong "today"/"past" slots | `AssessmentSlotTimeUtil` |
| LOW | `YOLO_CONFIDENCE` compose default 0.45 vs `config.py` default 0.30 → fewer person detections in deployment | `docker-compose.yml:194` |

---

## 6. Missing / incomplete implementations

| Sev | Finding | Location |
|---|---|---|
| MED | `PracticeSubmissionService.submitSolution/getUserSubmissions/getProblemSubmissions` — **dead code, no controller calls them**; `PracticePage.jsx:45-47` only runs code, never persists a submission. `practice_submissions` table/history/stats effectively unused | `PracticeSubmissionService.java`, `PracticePage.jsx` |
| ~~MED~~ ✅ FIXED | Linux environment (container) flow was dead UI: `LinuxEnvironmentController` start/exec/status and `assessmentService.js` had **no consumer**; only `stopLinuxEnvironment` was called. **Fixed**: new `LinuxTerminalPanel.jsx` (xterm-based) wired into `SecureAssessmentPage` for script questions — starts the environment on mount, runs commands via `/linux-env/*/exec`, offers Restart (stop+start) and status/error states; the `LinuxEnvironmentService` orchestration is now reachable | `LinuxTerminalPanel.jsx`, `SecureAssessmentPage.jsx` |
| MED | `GET /assessments/my-results` + `getMyResults` (`assessmentService.js:329`) exist but unused (student dashboard reads `/my-slots`) | — |
| MED | Lesson-completion/progress has no backend (see §1 Student) | — |
| LOW | `getQuestions(Long)`/`getAssessmentSlots(Long)`/`getAvailableAssessments` are unguarded public helpers — harmless today, fragile to future call sites | `AssessmentService:517,784` |
| LOW | `referenceEmbedding` stores the full base64 face frame (misnamed) — biometric retention per session | `ProctoringSession` |
| LOW | AI engine warmup races model download (~100MB) — early requests can return no-face/failed detection | `app/__init__.py:46-91` |
| LOW | `QuizInProgress` timer is purely cosmetic — no server time limit; no elapsed time sent on submit | `QuizService` |

---

## 7. Backend / database / API / frontend integration issues

- ✅ All 41 `assessmentService.js` functions map 1:1 to `AssessmentController` routes; practice/code/quiz/course service calls all matched during review. No missing-endpoint bugs found in the student/instructor/admin paths.
- ✅ Course/module/lesson/quiz deletion cascades verified FK-safe and complete (proctoring violations→sessions, submissions→results→slots, quizAttempts→quizzes, enrollments). `deleteUser` cascade complete. `deleteAssessment` cascade complete.
- ⚠️ `backend` runs `ddl-auto=update` while `backend-2` runs `validate` (`docker-compose.yml:35,106`) — `update` silently mutates schema, and a later deploy with `validate` can fail to boot. **MEDIUM**.
- ⚠️ `ddl-auto=validate` means every entity column must have a manual migration. 25 migrations exist (V001–V025, **no V008**). Reviewed entities: `Course` has no `status`/`enrolledCount` (frontend expects them) — see §1. All other entity↔migration columns we checked are present.
- ⚠️ `AssessmentResult` report/result `sourceCode`/`score` masking and MANUAL-unpublished gating are implemented correctly (`getResult:1295-1308`, report `:1328-1346`).
- ✅ MCQ standard + multiple-answer scoring is order-insensitive; script answers excluded from pass %; section ordering by creation feed works.

---

## 8. Data-flow & validation issues

- **C1** (quiz %), **H2** (question-belonging), **H3** (finalize path) are the three data-correctness bugs above.
- `saveMcqAnswer` clears answers via a separate `delete` branch and saves `selectedOption:""` for clear — consistent with the UI.
- `enforceSlotTimeOrProctoring` slot-time window correctly uses `effectiveSlotMinutes` (no more hardcoded 1h) and handles midnight-wrap; but the no-slot early-return is what leaves H4 ungated.
- `BulkUploadService.processCsvBulkUpload` (`:73-91`) throws raw exceptions on invalid/missing `LessonType` → 500 "Failed to process CSV" instead of a validation message; no header validation. **LOW**.
- `@Valid` on auth endpoints + `GlobalExceptionHandler` covers 400/401/403/404/413/500 — good.
- `updateResultSettings` validates passMarks 0-100 and attemptLimit ≥1 — good.

---

## 9. Proctoring-specific findings

Covered above: H1 (threshold drift), H2/H3 (assessment-side), plus:
- `getMonitorSessions` drops COMPLETED-slot sessions from live view (review via logs) — intended.
- `enforceWebcamStaleness` (6s) + connected-only feed rendering verified working for AI and non-AI.
- `latest-frame` ownership check present and verified (`ProctoringController` → `findFacultyByEmail` + `assertFacultyAccessToAssessment`).
- `purgeExpiredEvidence` 90-day retention exists.
- Non-AI sessions: `identityVerified` gated false; webcam frames cached for monitor; audio loop AI-only. Consistent.
- WS handshake is `permitAll` but CONNECT/SUBSCRIBE are auth-gated correctly (see C3).
- Session token: 48-byte SecureRandom, SHA-256 hashed, TTL-capped, ownership-enforced on all student endpoints — good.

---

## 10. Prioritized fix list

1. **C1** — Quiz percentage: `correct / total`, not `correct / attempted` (`QuizService:249-257`). [critical]
2. **H2** — Add question-belonging checks to `submitCode`, `saveMcqAnswer`, `saveScriptAnswer` (mirror `runCode:1009-1012`). [critical — hidden-test leak]
3. **H1** — Unify face thresholds (pick one value; document it) across `docker-compose.yml:204`, `config.py:66`, `analysis.py:26`, `application.properties:87`, `ProctoringService:82`. [high]
4. **H3** — Extract MCQ re-scoring into a shared helper used by both `finishAssessment` and `finalizeResultFromSubmissions`; exclude script from maxScore in the finalize path. [high]
5. **C2/H4** — ✅ DONE: server-side module unlock enforced (`assertModuleUnlocked` + locked-module lesson stripping); active-slot gating on `getStudentQuestions`/`runCode`/`submitCode`/`finishAssessment` enforced via `enforceSlotTimeOrProctoring` (throws without a today slot, incl. midnight-wrap guard). [high]
6. **Security sweep** — MySQL creds + bind (`docker-compose:7-10`); explicit CORS allow-list; `SECURITY_COOKIE_SECURE=true` default; unify login error messages; add SecurityConfig matchers for `GET /{id}/proctoring-policy`+`preview` (instructor-gated, no GET write side-effect) and `POST /assessments/*/slots`; lock result settings while sessions active. [medium]
7. **MED batch** — wire/remove dead `PracticeSubmissionService`; ✅ hook the Linux container flow (done — `LinuxTerminalPanel`); use per-question marks in grading; raise/handle `maxTestsPerExecution`; guard `updateQuestion` partial updates; fix `finishAssessment` fast-path details; fix `InstructorDashboard` course fields (done — now reads `/instructor/dashboard/stats`). [medium]
8. **LOW batch** — 400 for bad slot status; 0 = unlimited for policy numbers; nonce/`reference_embedding` payload trim; V008 migration gap; server-side quiz timer; `my-results` consumer or removal; heartbeat race mitigations.

---

## Appendix — Verified-good (no change needed)

- Auth: JWT hardening (`JwtUtils`), refresh rotation + reuse detection, generic reset responses, role auto-derivation on register, per-endpoint rate limits.
- RBAC: consistent URL + `@PreAuthorize` + owner checks; WS topic authorization; AI ingest HMAC + nonce + TTL.
- Cascades: user/course/module/quiz/assessment/slot deletes.
- Slot booking: capacity, conflicts, rebook, active-status model, midnight-wrap, cleanup sweeps.
- Result gating (MANUAL unpublished), masking, attempt-limit consistency across `bookSlot`/`finishAssessment`/`ProctoringService`.
