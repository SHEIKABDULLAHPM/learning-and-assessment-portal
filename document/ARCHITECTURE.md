# Architecture & System Flow — Learning & Assessment Portal

**Branch:** `feature/aug17` (working tree) · **Last verified:** 2026-08-18
**Scope:** complete system analysis — topology, module map, core end-to-end flows (assessment, AI/non-AI proctoring, course chain, code execution, Linux), data model, security, and a consistency verification against `SYSTEM_FLOW_AUDIT.md`. This pass re-verifies the aug17 tree: mixed question types (SINGLE/MULTIPLE/FILL_BLANK), standardized scoring (`marksPerQuestion`/`partialCredit`), two-step CSV upload with preview, non-AI webcam monitoring, live frame-readiness, migrations V030–V033, and the production Judge0 sandbox fix.

---

## 1. System topology

```
┌──────────────┐   HTTP(S) :80     ┌──────────────┐   :8081   ┌──────────────┐
│   Frontend    │ ───────────────▶ │   Backend     │ ────────▶ │    MySQL     │
│ (Vite/React,  │   /assessment/*  │ (Spring Boot, │           │  :3306/3307  │
│  nginx serve) │                  │  single node  │           └──────────────┘
└──────────────┘                  │  (AI lease-gated │
        ▲                          └──────┬───────┘
        │  WS /topic /queue               │ HTTP + HMAC/X-AI-Service-Key
        └────────────────────┐            ▼
                             │   ┌─────────────────────┐
                             │   │  ai-proctoring-engine │  (FastAPI — face, YOLO person/phone,
                             │   │  Flask-SocketIO/HTTP  │   head-pose, noise, identity verify)
                             │   └─────────────────────┘
                             │   ┌─────────────────────┐
                             │   │  Judge0 (code exec)  │  — 4 containers (db/redis/server/workers)
                             │   └─────────────────────┘
                             │   ┌─────────────────────┐
                             └──▶│  Linux env (Docker)  │  — per (assessment, student) container
                                 └─────────────────────┘
```

**Services (`docker-compose.yml`)**: `mysql` (3307:3306), `backend` (single Spring instance, `TZ=Asia/Kolkata`, DB lease-gated AI capacity `PROCTORING_AI_CAPACITY_LIMIT=20` ≤ engine `MAX_SESSIONS=20`), `frontend` (nginx, serves the Vite build + proxies `/assessment/*`), `ai-proctoring-engine` (FastAPI), `judge0-db/redis/server/workers`, `lap-network`. The Linux assessment environment is created per-student by the backend via the Docker API. **Production (aiserver:/Data/aiproc, compose project `aiproc`)** shares an external `reverse-proxy` nginx with several other projects; the backend mounts `/var/run/docker.sock` and Judge0 runs a custom on-server `judge0-cgv2:latest` image (documented in `document/deploy/docker-compose.pcdp.yml`).

---

## 2. Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21+, Spring Boot (Web, Security, Data JPA, WebSocket/STOMP, Scheduling, Validation, Lombok), JWT + refresh-token rotation, bcrypt |
| Frontend | React 19 + Vite 7, react-router 7, TanStack Query 5, Tailwind v4, shadcn-style UI, Monaco editor, xterm.js, @stomp/stompjs + sockjs-client, lucide icons |
| AI engine | Python FastAPI — YOLOv8n person/object detection, face recognition (cosine similarity), head-pose tracker, noise (sound) detection, Flask-SocketIO client to backend |
| Code execution | Judge0 CE (isolated, 512 MB / 1 CPU); production uses the custom `judge0-cgv2` image (isolate box-id `% 100`, cgroup-v2, sudoers) |
| Linux tasks | Per-student Docker container (`linux-assessment-systemd`), single-command exec API, state-based hidden verifier scripts |
| Data | MySQL 8, JPA `ddl-auto=validate/update` + runtime `SchemaMigrationConfig` guard + manual `sql/migrations/V001…V034` (incl. `ai_capacity_leases`) |

---

## 3. Module map

### 3.1 Backend (`backend/src/main/java/com/miniprojects/learnandassessportal`)
- **config/** — `SecurityConfig` (URL role matchers), `JwtAuthenticationFilter`, `WebSocketConfig` + `WebSocketAuthInterceptor` (topic ACL), `SchemaMigrationConfig` (column guard), `DataInitializer`, `RequestLoggingFilter`, `WebConfig`.
- **controller/** — `AuthController`, `AdminController`, `CourseController`, `ModuleController`, `LessonController`, `QuizController`, `AssessmentController`, `ProctoringController`, `CodeExecutionController`, `PracticeProblemController`, `LinuxEnvironmentController`, `ProfileController`, `LessonProgressController`.
- **service/** — `AssessmentService` (largest: questions, slots, scoring, results, reports, unlock), `ProctoringService`, `AssessmentQuestionUploadService` (two-step parse→validate→preview→import), `FrameCacheService` (timestamped frame cache → live readiness), `QuizService`, `CourseService`, `ModuleService`, `LessonService`, `LessonProgressService`, `PracticeProblem/Upload/SubmissionService`, `LinuxEnvironmentService`, `Judge0Service`, `AuthService`, `PasswordResetService`, `RefreshTokenService`, `RateLimiterService`, `EmailDispatcher`, `FileStorageService`, `BulkUploadService`, `ai/` (`AiProctoringGateway`, `HttpAiProctoringGateway`).
- **security/** — `AuthorizationPolicyService` (owner/access gates + ADMIN bypass), `PermissionService`, `UploadAccessFilter` (avatar ownership), `AiIngestFilter` + `AiIngestSecurityService` (HMAC + nonce TTL), `ActiveSessionRegistry`, `EvidenceEncryptionKeyProvider`, `EncryptedStringConverter`.
- **model/** — 31 entities: `User`, `Course`, `CourseEnrollment`, `Module`, `Lesson`, `Quiz`, `QuizAttempt`, `Assessment` (+`Category`/`Type`), `AssessmentQuestion`/`TestCase`/`Submission`/`Result`/`Slot`, `ProctoringPolicy`/`Session`/`Violation`/`ActionApproval`, `PracticeProblem`/`Submission`, `CodeExecution`, `RefreshToken`, `PasswordResetToken`, `SystemSetting`, `AuditEvent`, …

### 3.2 Frontend (`frontend/src`)
- **features/** — `auth`, `admin`, `instructor`, `student`, `assessment` (service + panel components), `proctoring` (service, policy helpers, media-session manager), `coding` (practice + Judge0 client), `user`.
- **pages/** — Admin (dashboard, users, enrollments, categories, settings), Instructor (dashboard, courses, assessments + 8 sub-pages incl. settings/security/questions/students/results/report, practice, monitoring), Student (dashboard, courses + player + quiz, practice, assessment slots, guidelines, proctoring setup, secure exam, results), `ProfilePage`.
- **routes/** — `AppRoutes.jsx` (45 routes; `ProtectedRoute` role gate, admin/student/instructor layouts).
- **components/** — shared UI (Button, Badge, Modal, EmptyState, PageHeader, StatCard, LoadingSpinner), assessment (ExamTimer, QuestionNavigator, AssessmentQuestionPanel, AssessmentOutputPanel, McqAnswerPanel, ScriptAnswerPanel, LinuxTerminalPanel, LinuxProgress, ViolationAlert), instructor (ModuleAccordion, LessonSection, AssessmentCSVUpload — two-step upload with preview), student (CourseSidebar, ContentRenderer, SlotCalendar, quiz parts), layout (AppLayout, Student/Instructor/AdminLayout), common (AuthProvider, ProtectedRoute, DesktopOnlyGate, PageHeader…).

### 3.3 AI engine (`ai-proctoring-engine/`)
- `app/routes/` — `analysis.py` (`/register-face`, `/analyze-frame`, `/analyze-audio`), `sessions.py` (`/start`, `/stop`, `/status`, `/violations`), `health.py`.
- `app/detectors/` — `yolo_detector` (person/phone/book/multi-face), `face_verifier` (identity, cosine similarity), `head_pose_tracker`, `noise_detector`, `analyzer`.
- `app/services/` — `session_store`, `violation_reporter` (POSTs violations to the backend).
- `app/websocket/` — Flask-SocketIO client for live session updates.

---

## 4. Core flows

### 4.1 Auth & RBAC
1. Login (`/auth/login`, identifier+password) → bcrypt verify → JWT access token (15 min) + rotating refresh token (HttpOnly cookie, `withCredentials`) → `/auth/me` rehydrates the session.
2. `JwtAuthenticationFilter` validates JWT + `ActiveSessionRegistry` (single-device enforcement). The epoch is **persisted on `users.session_epoch` (V031)** so both backend nodes agree on which access tokens are valid (an in-memory-only registry made tokens minted on one instance look stale on the other under load balancing); 401 → refresh interceptor (single in-flight, rotation + reuse detection).
3. **RBAC**: URL matchers (ADMIN/INSTRUCTOR/STUDENT) in `SecurityConfig` + `@PreAuthorize` on service methods + per-resource ownership checks in `AuthorizationPolicyService` (ADMIN bypasses). Verified: no URL/`@PreAuthorize` contradictions; owner checks consistent across course/module/lesson/quiz/assessment/proctoring.
4. WS: handshake `permitAll`, but CONNECT/SUBSCRIBE gated by `WebSocketAuthInterceptor` — `/topic/proctoring/assessment/*` = owning INSTRUCTOR/ADMIN, `/topic/proctoring/session/*` = owning student or owning faculty. Correct.

### 4.2 Course → Module → Lesson → Quiz → Assessment chain
```
Course ──has──> Module(s) [moduleOrder] ──has──> Lesson(s)
   │                                              └── completion: server-persisted (lesson_progress,
   │                                                  V029) + localStorage offline fallback
   │                                              Quiz(es) per module (randomized draw)
   └── CourseEnrollment (student) ──> assessment
   Assessment ── unlocks when ALL module quizzes ≥ 50% (checkAssessmentUnlock, server-enforced at booking)
```
- Quiz scoring: `percentage = correct / totalQuestions` (≥50% passes) — verified fixed (was `correct/attempted`).
- **Sequential module unlock is server-enforced** (`AuthorizationPolicyService.assertModuleUnlocked`): students get 403 on any content read of a module whose predecessor's quiz best attempt is < 50%, and `GET /courses/{id}/modules` strips locked modules' lessons. Player-side lock UI (`CourseSidebar`) is UX only — the backend is authoritative. The booking gate (`checkAssessmentUnlock`) is unchanged.

### 4.3 Assessment lifecycle
```
Create (instructor, type/category, compilers, duration, pass marks, negative marking,
       questions/attempt, attempt limit, slots, proctoring policy)
  → Configure (questions: coding/MCQ/Linux, question types SINGLE/MULTIPLE/FILL_BLANK, marks, sections, hidden tests, verification scripts)
  → Import (two-step CSV: parse → row-level validate + duplicate detect → no-save preview → import)
  → Settings (pass marks %, negative marking %, marks per question, partial credit, questions per attempt, attempt limit,
             result visibility, proctoring-info/detail flags)
  → Security (AI/non-AI, webcam/screen/audio, tab-switch limits, fullscreen, copy-paste, …)
  → Student: enroll → guidelines → book slot (server unlock gate + capacity + attempt limit)
  → Pre-checks (permissions, camera, screen, fullscreen, identity) → session start
  → Exam (timer, sections, navigator, bookmark/review, auto-save draft, violations, auto-submit)
  → Finish (two-phase: grade outside tx, commit result atomically; attempt-limit recheck;
           marks slot COMPLETED; closes proctoring session; course enrollment.completed if pass)
  → Result (IMMEDIATE or MANUAL+published; always includes proctoring details and per-question source/score)
  → Code review request (90% ≤ score < 99%, recomputed live)
```
**Question assignment** (`getAssignedQuestions`, single source of truth): MCQ/Linux/mixed → all questions (seeded random order per student when randomization on); coding → seeded 1-EASY + 1-MEDIUM draw; **`questionCount` set → N random questions from the whole bank (any kind), seeded per student**. The same call backs the exam, the scoring denominator, and the instructor report — always consistent. **Question types** (`assessment_questions.question_type`, V033): SINGLE_ANSWER / MULTIPLE_ANSWER (order-insensitive set match) / FILL_BLANK (case-insensitive, `correctAnswer` may be a JSON array of accepted answers) — mixed types coexist in one assessment with type-specific answer UI.

**Scoring** (`scoreLatestSubmissions`, shared by finish + slot-finalize) — the raw-marks model: a question earns `marks` (instructor-configured per-question marks / `marksPerQuestion`), wrong MCQ deducts `negativeMarking%` of marks, PARTIAL coding/Linux earns `partialCredit%` of marks, unanswered = no deduction (percentage clamped ≥ 0). Coding = Judge0 `passed/evaluated` × marks; MCQ = exact match; Linux script = auto-graded verifiers (PASSED/PARTIAL/FAILED) or manual review (PENDING excluded from denominator). **Result breakdown** (`buildExecutionSummary`) mirrors this exactly: Answered is derived (Total − Not Answered, never counted independently), Wrong = Answered − Correct, and the summary reports Correct / Wrong / Answered / Not Answered / Bookmarked / Total Marks / Negative Marks / Final Score.

### 4.4 AI vs Non-AI proctoring — the decision split
| Concern | AI | Non-AI |
|---|---|---|
| Session status on start | `PENDING_APPROVAL` (instructor approves) | `APPROVED` immediately |
| `register-face` | Hard gate (profile photo + engine similarity ≥ 0.45) | skipped, `identityVerified` stays false |
| `analyze-frame` | Engine analysis → identity + violations | short-circuit (no violations), **frame still cached** for monitor |
| `analyze-audio` | Engine noise analysis | skipped |
| Webcam stream to monitor | yes (AI frames) | **yes if `webcamMonitoring` enabled** — frames streamed/cached, never AI-analyzed (non-AI camera is optional, non-blocking) |
| Identity in monitor | from engine | always false |
| Thresholds | unified **0.45** (`FACE_MATCH_THRESHOLD` compose/engine, `identity-confidence-threshold` properties) | n/a |
| Feed readiness | derived from frame flow (webcam 6 s / screen 20 s staleness) | same staleness-derived readiness |

Session lifecycle: `start` → (AI: `PENDING_APPROVAL` → approve/reject) → `start-exam` (token) → heartbeat (watchdog, stale 45 s) → `media-status` (webcam/screen ready) → violations (`/violations/report`, engine ingest, tab-switch, etc.) → instructor actions (warn/flag/terminate/reject/rejoin/override) → end/auto-submit. **Monitor**: instructor polls `/sessions/monitor` + `/latest-frame` (ownership-checked), WS `/topic/proctoring/assessment/*` for live events. Feed rendering is **connected-only and staleness-derived**: `FrameCacheService` timestamps each frame and the session payload sets `webcamReady`/`screenReady` from real frame flow (webcam 6 s / screen 20 s thresholds) — a dead stream hides its feed and the badge flips gray, recovering automatically when frames resume.

### 4.5 Code execution & Linux tasks
- **Judge0**: `runCode` (sample cases, hidden masked) / `submitCode` (all cases incl. hidden); `maxTestsPerExecution` default 100; strict compiler allow-list enforced per assessment type (ADMIN-restricted `allowedCompilers`); question-belonging check on run/submit/MCQ/script endpoints (verified). **Production sandbox fix**: the stock image's isolate `@box_id = submission.id % 2147483647` failed every submission once ids crossed 100 (empty workdir → `No such file or directory - /box/Main.java` → status 13); the custom `judge0-cgv2` image uses `% 100` (+ cg-mem fallback) with cgroup-v2 isolate mode and a sudoers entry — Java/Python submissions are Accepted reliably.
- **Linux**: one container per (assessment, student); xterm terminal in the exam shell; `Verify Task` runs per-question hidden verifier scripts against the container's live state (command-syntax independent); finish-time marked-sheet auto-grade; container survives navigation, torn down after finish + 30-min stale sweep.

---

## 5. Data model highlights
- `users` (+ `session_epoch` V031 — cross-instance single-session enforcement). User-reference FKs that the app cascade must clear before a user row can be deleted: `coding_profiles`, `lesson_progress`, `practice_submissions`, `instructor_type_assignments` (all `NO ACTION`).
- `assessments` (incl. `negative_marking`, `question_count`, `marks_per_question`, `partial_credit`, V032) ←→ `assessment_slots` (per-student slot_date/slot_time, unique per window), `assessment_questions` (+ test cases, options, marks, `question_type` V033, verification script), `assessment_submissions` (unique per assessment+question+student; nullable `question_id` + `question_snapshot` V030 so deleting questions preserves historical answers), `assessment_results` (unique per attempt, `published`, `codeReviewEligible`).
- `proctoring_policies` (1:1, snapshot versioning, `questionRandomizationEnabled`), `proctoring_sessions` (status enum, token hash, evidence), `proctoring_violations` (FK → sessions.id), `proctoring_action_approvals`.
- Cascades verified FK-safe: user (incl. instructor-type assignments — bulk `@Modifying` deletes, and app cascade must also cover `coding_profiles` / `lesson_progress` / `practice_submissions`), course, module/lesson/quiz (+ attempts), assessment (violations → sessions → submissions → results → slots).

---

## 6. Security architecture
- JWT hardening, refresh rotation + reuse detection, generic auth error messages (**no account enumeration**), per-endpoint rate limits.
- Ownership-first authorization with ADMIN bypass; hidden-answer data (test cases, quiz answers) instructor-only via URL matchers.
- AI ingest: HMAC `X-AI-Service-Key` + nonce map with TTL eviction.
- Uploads: avatar owner ACL (`UploadAccessFilter`), evidence encryption, 90-day evidence retention.
- Session tokens: 48-byte SecureRandom, SHA-256 hash, TTL, ownership-enforced on every student proctoring endpoint. Single-session epoch persisted on `users.session_epoch` (V031) so the backend enforces it consistently (not just process-locally).
- AI capacity: DB-enforced `ai_capacity_leases` (V034) admission — atomic `INSERT…SELECT COUNT(*) < 20` — with engine `MAX_SESSIONS=20` as the final 503 backstop; leak-free via engine `stop_proctoring` on every terminal path + 60s reconcile sweep + heartbeat lease refresh. HMAC ingest verified including key rotation.
- WS topic ACL (verified correct).

---

## 7. Consistency verification vs `SYSTEM_FLOW_AUDIT.md` (2026-08-14)

| Finding | Status |
|---|---|
| C1 quiz % = correct/attempted | ✅ FIXED — `correct / totalQuestions` |
| H1 face-threshold drift (0.35 vs 0.6) | ✅ FIXED — unified at **0.45** everywhere |
| H2 question-belonging on submit/MCQ/script | ✅ FIXED — all 3 endpoints reject foreign questions |
| H3 finalize path scored MCQ 0% / script in denominator | ✅ FIXED — shared `scoreLatestSubmissions` |
| H4 questions/code not gated to exam window | ✅ FIXED — `enforceSlotTimeOrProctoring` throws without a today slot |
| InstructorDashboard fake `course.status/enrolledCount` | ✅ FIXED — reads `/instructor/dashboard/stats` |
| Linux flow dead UI | ✅ FIXED — xterm panel wired |
| Uploads ownership ACL | ✅ FIXED — `UploadAccessFilter` + tests |
| Per-question marks unused in grading | ✅ FIXED — weighted in `scoreLatestSubmissions` |
| `maxTestsPerExecution` 20 → perfect solutions fail | ✅ FIXED — default 100, status from executed only |
| `updateQuestion` PATCH nulls fields | ✅ FIXED — conditional updates |
| finish fast-path `details=null` | ✅ FIXED — builds question details |
| Result-settings editable mid-exam | ✅ FIXED — `assertPolicyEditable` lock |
| POST `/assessments/*/slots` missing matcher | ✅ FIXED — INSTRUCTOR/ADMIN matcher |
| Account enumeration | ✅ FIXED — unified "Invalid credentials" |
| Invalid slot-status → 500 | ✅ FIXED — 400 with valid values |
| Heartbeat timeout 3 sources (30/45/30) | ✅ FIXED — unified 45 |
| `reference_embedding` on every frame | ✅ STALE — sent only at registration |
| `PracticeSubmissionService` dead code | ✅ STALE — wired via `PracticeProblemController` + `PracticePage` |
| react-query key `['assessment-detail']` vs `['assessment']` | ✅ FIXED (this pass) — shared key |
| Guidelines question count vs per-attempt draw | ✅ FIXED (this pass) — shows drawn count + note |
| **C2 sequential module unlock client-side only** | ✅ **FIXED** — `assertModuleUnlocked` (403) + locked-module lesson stripping in `ModuleController` |
| **ActiveSessionRegistry process-local** | ✅ **FIXED (aug17)** — epoch persisted on `users.session_epoch` (V031) so token validity is enforced consistently (the platform now runs a single backend node) |
| **MCQ question types** | ✅ **aug17** — explicit `question_type` SINGLE_ANSWER/MULTIPLE_ANSWER/FILL_BLANK (V033), case-insensitive fill-blank with JSON-array accepted answers |
| **Scoring standardization** | ✅ **aug17** — `marksPerQuestion`/`partialCredit` (V032); Answered derived (Total − Not Answered), negative marking on wrong answers only; result breakdown mirrors `scoreLatestSubmissions` |
| **Bulk upload no-save preview** | ✅ **aug17** — two-step parse→validate→preview (`POST …/questions/upload-csv/preview`)→import |
| **Non-AI webcam monitoring** | ✅ **aug17** — `webcamMonitoring` configurable for non-AI exams (frames only, never analyzed); camera/mic/audio requirements still force-off |
| **Live frame readiness** | ✅ **aug17** — `FrameCacheService` timestamps + webcam 6 s / screen 20 s staleness drive `webcamReady`/`screenReady` |
| **Judge0 sandbox-id collision** | ✅ **FIXED (aug17 deployment)** — custom `judge0-cgv2` image (`isolate_job.rb` box-id `% 100`, cgroup-v2, sudoers); Java/Python Accepted |

### Known remaining gaps
1. **C2 — sequential module unlock is UX-only.** ✅ **RESOLVED this pass** — server-enforced via `assertModuleUnlocked` (403 on gated content reads) and locked-module lesson stripping in `ModuleController.getModulesByCourse`. Attempt-history reads (`/attempts`, `/pass-status`) intentionally stay open so the player can render lock state.
2. **Env-level LOW items** (documented in `SYSTEM_FLOW_AUDIT.md`): CORS allow-list defaults (scoped to private/LAN, env-overridable via `CORS_ALLOWED_ORIGINS`), `SECURITY_COOKIE_SECURE` default, evidence-key public default, empty `MAIL_HOST`, `requireDesktop` UA heuristic, AI engine `decode_frame` 500 on malformed base64, engine `violation_reporter` 3 s timeout, slot-schedule timezone (Asia/Kolkata fixed). MySQL is bound to `127.0.0.1:3307` in the repo compose (the production `aiproc` compose keeps `0.0.0.0:3307` as the server had it); engine `YOLO_CONFIDENCE` (0.30, frame-detection) is consistent between config and `.env.example`. (The former "ActiveSessionRegistry process-local" gap is **RESOLVED aug17** via `users.session_epoch` V031.)
3. **Lesson progress was localStorage-only.** ✅ **RESOLVED this pass** — server-persisted (`lesson_progress` V029 + schema guard, `LessonProgressService`/`LessonProgressController`, `GET /courses/{id}/lesson-progress`, `PUT /lessons/{id}/progress`), with localStorage kept as an offline fallback that converges in the background. `CourseEnrollment.completed` remains assessment-finish driven.

---

## 8. Verified-good (no change needed)
- WS authorization; AI ingest HMAC/nonce; delete cascades; slot booking (capacity/conflict/rebook/midnight-wrap/sweeps); result gating (MANUAL unpublished) + masking; attempt-limit consistency across `bookSlot`/`finishAssessment`/`ProctoringService`; connected-only + staleness-derived monitor feeds; non-AI identity gating; seeded per-student question consistency between exam/report/scoring; negative-marking + question-count wiring; server-side module unlock; server-persisted lesson progress with localStorage fallback (backend compiles/tests on JDK 21 — 7 test classes, 40 tests incl. `AssessmentQuestionUploadServiceTest` two-step import + `LessonProgressServiceTest`; frontend build green).
