# Architecture & System Flow — Learning & Assessment Portal

**Branch:** `feature/aug15` (working tree) · **Last verified:** 2026-08-15
**Scope:** complete system analysis — topology, module map, core end-to-end flows (assessment, AI/non-AI proctoring, course chain, code execution, Linux), data model, security, and a consistency verification against `SYSTEM_FLOW_AUDIT.md`.

---

## 1. System topology

```
┌──────────────┐   HTTP(S) :80     ┌──────────────┐   :8081   ┌──────────────┐
│   Frontend    │ ───────────────▶ │   Backend     │ ────────▶ │    MySQL     │
│ (Vite/React,  │   /assessment/*  │ (Spring Boot, │           │  :3306/3307  │
│  nginx serve) │                  │  dual nodes   │           └──────────────┘
└──────────────┘                  │  backend/2    │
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

**Services (`docker-compose.yml`)**: `mysql` (3307:3306), `backend` + `backend-2` (dual Spring instances, `TZ=Asia/Kolkata`), `frontend` (nginx, serves the Vite build + proxies `/assessment/*`), `ai-proctoring-engine` (FastAPI), `judge0-db/redis/server/workers`, `lap-network`. The Linux assessment environment is created per-student by the backend via the Docker API.

---

## 2. Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21+, Spring Boot (Web, Security, Data JPA, WebSocket/STOMP, Scheduling, Validation, Lombok), JWT + refresh-token rotation, bcrypt |
| Frontend | React 18 + Vite, react-router, TanStack Query, Tailwind v4, shadcn-style UI, Monaco editor, xterm.js, @stomp/stompjs + sockjs-client, lucide icons |
| AI engine | Python FastAPI — YOLOv8n person/object detection, face recognition (cosine similarity), head-pose tracker, noise (sound) detection, Flask-SocketIO client to backend |
| Code execution | Judge0 CE (isolated, 512 MB / 1 CPU) |
| Linux tasks | Per-student Docker container (`linux-assessment-systemd`), single-command exec API, state-based hidden verifier scripts |
| Data | MySQL 8, JPA `ddl-auto=validate/update` + runtime `SchemaMigrationConfig` guard + manual `sql/migrations/V001…V029` |

---

## 3. Module map

### 3.1 Backend (`backend/src/main/java/com/miniprojects/learnandassessportal`)
- **config/** — `SecurityConfig` (URL role matchers), `JwtAuthenticationFilter`, `WebSocketConfig` + `WebSocketAuthInterceptor` (topic ACL), `SchemaMigrationConfig` (column guard), `DataInitializer`, `RequestLoggingFilter`, `WebConfig`.
- **controller/** — `AuthController`, `AdminController`, `CourseController`, `ModuleController`, `LessonController`, `QuizController`, `AssessmentController`, `ProctoringController`, `CodeExecutionController`, `PracticeProblemController`, `LinuxEnvironmentController`, `ProfileController`, `LessonProgressController`.
- **service/** — `AssessmentService` (largest: questions, slots, scoring, results, reports, unlock), `ProctoringService`, `QuizService`, `CourseService`, `ModuleService`, `LessonService`, `PracticeProblem/Upload/SubmissionService`, `LinuxEnvironmentService`, `Judge0Service`, `AuthService`, `PasswordResetService`, `RefreshTokenService`, `RateLimiterService`, `EmailDispatcher`, `FileStorageService`, `BulkUploadService`, `ai/` (`AiProctoringGateway`, `HttpAiProctoringGateway`).
- **security/** — `AuthorizationPolicyService` (owner/access gates + ADMIN bypass), `PermissionService`, `UploadAccessFilter` (avatar ownership), `AiIngestFilter` + `AiIngestSecurityService` (HMAC + nonce TTL), `ActiveSessionRegistry`, `EvidenceEncryptionKeyProvider`, `EncryptedStringConverter`.
- **model/** — 30 entities: `User`, `Course`, `CourseEnrollment`, `Module`, `Lesson`, `Quiz`, `QuizAttempt`, `Assessment` (+`Category`/`Type`), `AssessmentQuestion`/`TestCase`/`Submission`/`Result`/`Slot`, `ProctoringPolicy`/`Session`/`Violation`/`ActionApproval`, `PracticeProblem`/`Submission`, `CodeExecution`, `RefreshToken`, `PasswordResetToken`, `SystemSetting`, `AuditEvent`, …

### 3.2 Frontend (`frontend/src`)
- **features/** — `auth`, `admin`, `instructor`, `student`, `assessment` (service + panel components), `proctoring` (service, policy helpers, media-session manager), `coding` (practice + Judge0 client), `user`.
- **pages/** — Admin (dashboard, users, enrollments, categories, settings), Instructor (dashboard, courses, assessments + 8 sub-pages incl. settings/security/questions/students/results/report, practice, monitoring), Student (dashboard, courses + player + quiz, practice, assessment slots, guidelines, proctoring setup, secure exam, results), `ProfilePage`.
- **routes/** — `AppRoutes.jsx` (45 routes; `ProtectedRoute` role gate, admin/student/instructor layouts).
- **components/** — shared UI (Button, Badge, Modal, EmptyState, PageHeader, StatCard, LoadingSpinner), assessment (ExamTimer, QuestionNavigator, AssessmentQuestionPanel, AssessmentOutputPanel, McqAnswerPanel, ScriptAnswerPanel, LinuxTerminalPanel, LinuxProgress, ViolationAlert), student (CourseSidebar, ContentRenderer, SlotCalendar, quiz parts), instructor (ModuleAccordion, LessonSection), layout (AppLayout, Student/Instructor/AdminLayout), common (AuthProvider, ProtectedRoute, DesktopOnlyGate, PageHeader…).

### 3.3 AI engine (`ai-proctoring-engine/`)
- `app/routes/` — `analysis.py` (`/register-face`, `/analyze-frame`, `/analyze-audio`), `sessions.py` (`/start`, `/stop`, `/status`, `/violations`), `health.py`.
- `app/detectors/` — `yolo_detector` (person/phone/book/multi-face), `face_verifier` (identity, cosine similarity), `head_pose_tracker`, `noise_detector`, `analyzer`.
- `app/services/` — `session_store`, `violation_reporter` (POSTs violations to the backend).
- `app/websocket/` — Flask-SocketIO client for live session updates.

---

## 4. Core flows

### 4.1 Auth & RBAC
1. Login (`/auth/login`, identifier+password) → bcrypt verify → JWT access token (15 min) + rotating refresh token (HttpOnly cookie, `withCredentials`) → `/auth/me` rehydrates the session.
2. `JwtAuthenticationFilter` validates JWT + `ActiveSessionRegistry` (single-device enforcement per assessment); 401 → refresh interceptor (single in-flight, rotation + reuse detection).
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
  → Configure (questions: coding/MCQ/Linux, marks, sections, hidden tests, verification scripts)
  → Settings (pass marks %, negative marking %, questions per attempt, attempt limit,
             result visibility, proctoring-info/detail flags)
  → Security (AI/non-AI, webcam/screen/audio, tab-switch limits, fullscreen, copy-paste, …)
  → Student: enroll → guidelines → book slot (server unlock gate + capacity + attempt limit)
  → Pre-checks (permissions, camera, screen, fullscreen, identity) → session start
  → Exam (timer, sections, navigator, bookmark/review, auto-save draft, violations, auto-submit)
  → Finish (two-phase: grade outside tx, commit result atomically; attempt-limit recheck;
           marks slot COMPLETED; closes proctoring session; course enrollment.completed if pass)
  → Result (IMMEDIATE or MANUAL+published; detailed/source-code gated by showDetailedResult)
  → Code review request (90% ≤ score < 99%, recomputed live)
```
**Question assignment** (`getAssignedQuestions`, single source of truth): MCQ/Linux/mixed → all questions (seeded random order per student when randomization on); coding → seeded 1-EASY + 1-MEDIUM draw; **`questionCount` set → N random questions from the whole bank (any kind), seeded per student**. The same call backs the exam, the scoring denominator, and the instructor report — always consistent.

**Scoring** (`scoreLatestSubmissions`, shared by finish + slot-finalize): coding = Judge0 `passed/evaluated` × marks; MCQ = exact match (order-insensitive multi-answer), **wrong = −negativeMarking% of marks**; Linux script = auto-graded verifiers (PASSED/PARTIAL/FAILED) or manual review (PENDING excluded from denominator). Percentage clamped ≥ 0.

### 4.4 AI vs Non-AI proctoring — the decision split
| Concern | AI | Non-AI |
|---|---|---|
| Session status on start | `PENDING_APPROVAL` (instructor approves) | `APPROVED` immediately |
| `register-face` | Hard gate (profile photo + engine similarity ≥ 0.45) | skipped, `identityVerified` stays false |
| `analyze-frame` | Engine analysis → identity + violations | short-circuit (no violations), **frame still cached** for monitor |
| `analyze-audio` | Engine noise analysis | skipped |
| Webcam stream to monitor | yes (AI frames) | yes (cached frames, best-effort, non-blocking) |
| Identity in monitor | from engine | always false |
| Thresholds | unified **0.45** (`FACE_MATCH_THRESHOLD` compose/engine, `identity-confidence-threshold` properties) | n/a |

Session lifecycle: `start` → (AI: `PENDING_APPROVAL` → approve/reject) → `start-exam` (token) → heartbeat (watchdog, stale 45 s) → `media-status` (webcam/screen ready) → violations (`/violations/report`, engine ingest, tab-switch, etc.) → instructor actions (warn/flag/terminate/reject/rejoin/override) → end/auto-submit. **Monitor**: instructor polls `/sessions/monitor` + `/latest-frame` (ownership-checked), WS `/topic/proctoring/assessment/*` for live events; connected-only feed rendering (per-stream `webcamReady`/`screenReady`).

### 4.5 Code execution & Linux tasks
- **Judge0**: `runCode` (sample cases, hidden masked) / `submitCode` (all cases incl. hidden); `maxTestsPerExecution` default 100; strict compiler allow-list; question-belonging check on run/submit/MCQ/script endpoints (verified).
- **Linux**: one container per (assessment, student); xterm terminal in the exam shell; `Verify Task` runs per-question hidden verifier scripts against the container's live state (command-syntax independent); finish-time marked-sheet auto-grade; container survives navigation, torn down after finish + 30-min stale sweep.

---

## 5. Data model highlights
- `assessments` ←→ `assessment_slots` (per-student slot_date/slot_time, unique per window), `assessment_questions` (+ test cases, options, marks, verification script), `assessment_submissions` (unique per assessment+question+student), `assessment_results` (unique per attempt, `published`, `codeReviewEligible`).
- `proctoring_policies` (1:1, snapshot versioning, `questionRandomizationEnabled`), `proctoring_sessions` (status enum, token hash, evidence), `proctoring_violations` (FK → sessions.id), `proctoring_action_approvals`.
- Cascades verified FK-safe: user (incl. instructor-type assignments), course, module/lesson/quiz (+ attempts), assessment (violations → sessions → submissions → results → slots).

---

## 6. Security architecture
- JWT hardening, refresh rotation + reuse detection, generic auth error messages (**no account enumeration**), per-endpoint rate limits.
- Ownership-first authorization with ADMIN bypass; hidden-answer data (test cases, quiz answers) instructor-only via URL matchers.
- AI ingest: HMAC `X-AI-Service-Key` + nonce map with TTL eviction.
- Uploads: avatar owner ACL (`UploadAccessFilter`), evidence encryption, 90-day evidence retention.
- Session tokens: 48-byte SecureRandom, SHA-256 hash, TTL, ownership-enforced on every student proctoring endpoint.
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

### Known remaining gaps
1. **C2 — sequential module unlock is UX-only.** ✅ **RESOLVED this pass** — server-enforced via `assertModuleUnlocked` (403 on gated content reads) and locked-module lesson stripping in `ModuleController.getModulesByCourse`. Attempt-history reads (`/attempts`, `/pass-status`) intentionally stay open so the player can render lock state.
2. **Env-level LOW items** (documented in `SYSTEM_FLOW_AUDIT.md`): CORS allow-list defaults (scoped to private/LAN, env-overridable via `CORS_ALLOWED_ORIGINS`), `SECURITY_COOKIE_SECURE` default, `ActiveSessionRegistry` process-local (dual nodes), evidence-key public default, empty `MAIL_HOST`, `requireDesktop` UA heuristic, AI engine `decode_frame` 500 on malformed base64, engine `violation_reporter` 3 s timeout, slot-schedule timezone (Asia/Kolkata fixed). MySQL is already bound to `127.0.0.1:3307` in compose; engine `YOLO_CONFIDENCE` (0.30, frame-detection) is consistent between config and `.env.example`.
3. **Lesson progress was localStorage-only.** ✅ **RESOLVED this pass** — server-persisted (`lesson_progress` V029 + schema guard, `LessonProgressService`/`LessonProgressController`, `GET /courses/{id}/lesson-progress`, `PUT /lessons/{id}/progress`), with localStorage kept as an offline fallback that converges in the background. `CourseEnrollment.completed` remains assessment-finish driven.

---

## 8. Verified-good (no change needed)
- WS authorization; AI ingest HMAC/nonce; delete cascades; slot booking (capacity/conflict/rebook/midnight-wrap/sweeps); result gating (MANUAL unpublished) + masking; attempt-limit consistency across `bookSlot`/`finishAssessment`/`ProctoringService`; connected-only monitor feeds; non-AI identity gating; seeded per-student question consistency between exam/report/scoring; negative-marking + question-count wiring; server-side module unlock; server-persisted lesson progress with localStorage fallback (backend compiles, 26/26 tests incl. `LessonProgressServiceTest`, frontend build).
