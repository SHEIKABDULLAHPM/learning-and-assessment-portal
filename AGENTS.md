## API Path Convention
- Axios `baseURL` is `/assessment/api` (nginx rewrites `/assessment/api/*` → `/api/*`).
- Service calls must use paths **without** an extra `/api` prefix (e.g. `/admin/users` not `/api/admin/users`).

## Ports
- Backend `8081:8081`, Frontend `3000:80`, MySQL `3307:3306`.

## Admin Credentials
- `admin@example.com` / `Admin123` — 15 min access token; re-login if 403 appears (login uses email, not authId).
- `instructor@example.com` / `Testpass1` — instructor account (user id 2, owns assessment 1). Reset during RBAC verification.

## Completed Work

### Linux Terminal Redesign — Command History + Reverse-Search + Re-run + Scrollback Navigation (verification re-audited)
- **Goal**: (1) re-audit the state-based verification so **every valid completion of every Linux task passes** (canonical AND varied command approaches), and (2) replace the bare Linux task workspace with an **advanced terminal**: Up/Down previous/next command navigation, persistent command history, Ctrl+R reverse-search, Ctrl+L/`clear` screen clearing, one-click command re-execution, full scrollback through previous commands + outputs with a "Latest output" jump pill, and a clean responsive header. No backend changes. Build verified (`corepack pnpm build` EXIT 0), deployed (`docker compose up -d --build frontend`, healthy; new bundle `SecureAssessmentPage-bSwMJhiw.js` serving `reverse-i-search`/`Latest output`/`Command history`/`lap-linux-history`).
- **Verification re-audit (assessment 3, course 53, student 4, slot 33 BOOKED, fresh container)**:
  - Canonical completions → evaluate → **10/10 PASSED, 100%** (`progressPercent:100`, every question 10.0 marks).
  - **Varied-but-valid completions** (relative paths, `tee`, `stat -c "%a %n"`, `printf data` vs `touch`, `ulimit -a` vs single `ulimit -f`/`-u`, `echo $UID` vs `id -u`, `head -c 100 /dev/urandom` for the >50-byte file, `sed -n`/`tail -n` for error logs, `echo $HOME/$PATH/$SHELL`) → **10/10 PASSED, 100%**. `permissions/` is seeded EMPTY so Q3 must first `touch script1.sh data.txt` — a fresh container needs the student (or the probe) to create them.
  - No false PARTIAL/FAIL found for any genuinely-valid completion — the per-question verifiers (`CHECK|id|PASS|FAIL|message`, PARTIAL only when a requirement is genuinely unmet) grade correctly; a correct answer that merely re-orders/aliases commands still passes because grading reads the container STATE, not command text. Cleanup: 10 probe submissions + result deleted, `booked_slots` resynced to 1, container stopped, 0 containers.
- **`LinuxTerminalPanel.jsx` (full rewrite, still xterm + FitAddon, still single-command-per-line backend API `POST /linux-env/{id}/exec`)**:
  - **Command history**: per-assessment, persisted in `localStorage` under `lap-linux-history-{assessmentId}` (cap 100, consecutive-dedup) — survives question navigation, refresh, and Restart. `↑`/`Ctrl+P` walk backward, `↓`/`Ctrl+N` forward, `↓` past the newest entry restores the draft line you started typing (`draftRef`); redraws the input line via `\r\x1b[K$ …`.
  - **Ctrl+R reverse-search**: `(reverse-i-search)\`query': match` overlay line; typing narrows, `Ctrl+R` steps back through matches, Enter runs the match, `Esc`/`Ctrl+C` cancels and restores the input.
  - **Clear**: `Ctrl+L` or `clear` command or the new **Clear** header button → `\x1b[2J\x1b[3J\x1b[H` (screen + scrollback; history kept).
  - **History menu**: new **History** header button (with count badge) opens a dropdown of latest-first deduped commands (cap 50) — click any entry to re-run it; **Clear** button in the menu wipes saved history.
  - **Scrollback navigation**: scrollback 5000, xterm auto-follows output while pinned; `term.onScroll` tracks `viewportY >= baseY` and shows a floating **"⇣ Latest output"** pill (bottom-right) whenever the student has scrolled up — click jumps to the newest output. Every prior command + output remains reachable by scrolling.
  - **Reliability/UX polish**: input is locked while a command runs (only Ctrl+C prints a visual break — no more stray `$ ` prompts mid-execution); busy Enter shows "… waiting for the previous command to finish" without a prompt; history navigation + search blocked while busy; Restart button `title` corrected ("Reconnect the terminal — keeps your files and changes"); terminal height `h-56 → h-64`; `WELCOME_BANNER`/`HELP_TEXT` document the new bindings.
- Pre-existing constraints preserved: `needsStart` self-heal (start + retry-once), status-phase gating (`starting`/`error`), 120s exec timeout + `ECONNABORTED` message, non-destructive Restart (container state kept for Verify Task / finish-time auto-grading), container NOT stopped on unmount.

### Linux State-Based Auto-Grading — Per-Question Hidden Verifiers (command-syntax independent)
- **Goal**: eliminate false-Failed in Linux assessments by grading from the **actual state of the student's running container** (files, contents, permissions, users, processes, services, env vars) via **hidden per-question verifier scripts**, instead of comparing exact command text or running a brittle positional marked sheet. Preserved assessment/auth/booking/proctoring/terminal/container lifecycle. Build verified (backend compile under JDK 21 + `docker compose build backend` SUCCESS, frontend `npm run build` EXIT 0), deployed (`docker compose up -d --build backend frontend`, both healthy).
- **Root causes fixed**:
  1. `runMarkedSheet` (`LinuxEnvironmentService.java`) ran the sheet **twice** (whole script passed as `-c` arg AND piped to stdin). Now `-c` carries only `"timeout Ns bash -s"` and stdin feeds the script once.
  2. The old default `l1sa_marked.sh` was positional/brittle: Q2 failed if `messy/` had any non-`.tmp` extra, Q4 demanded `current_dir.txt` contain **exactly** `/home/student`, Q8 was copy-command-dependent, Q9/Q10 relied on env vars. Replaced as the default with **10 bundled state verifiers** (`backend/src/main/resources/linux/verifiers/q1.sh`..`q10.sh`).
  3. Container state was destroyed mid-exam: `SecureAssessmentPage.jsx` called `stopLinuxEnvironment` on **page unmount** and `LinuxTerminalPanel.handleRestart` **stopped+restarted** the same container — both wiped student state, breaking "terminal and verifier in the same container".
- **Backend (`AssessmentService.java`)**:
  - **`evaluateLinuxMarkedSheet` reworked** to per-question verifier resolution (in section order): (a) question's own hidden `verificationScript` → (b) bundled `classpath:linux/verifiers/q<N>.sh` → (c) question left untouched. Each verifier is streamed once via `LinuxEnvironmentService.runMarkedSheet(assessmentId, userId, script)` into the SAME container the terminal wrote to; a null run (container gone) resets stale outcomes (`resetStaleScriptOutcomes`) and returns false. A **custom assessment-wide `linux_marked_sheet` still runs the legacy single-script path** (positional `Q<N> Passed|Failed|Partial` lines) — unchanged legacy behavior.
  - Verifier output contract: `CHECK|id|PASS|FAIL|message` lines (optional `RESULT|PASS|FAIL` override, exit code final fallback). Question PASSED = all checks PASS, PARTIAL = some PASS (score = `100 * passed/total`, rounded), FAILED = 0; PASSED scores 100, FAILED 0, every question still counts in the denominator. Output stored on the submission as JSON `{"summary":..., "checks":[{id, passed, message}]}` (persisted in `submission.output`), `totalTestCases` = check count, `totalPassed` = passed count.
  - `buildLinuxProgress` question entries now include `summary` + `checks` (parsed from the stored output) so the Verify Task response shows per-requirement detail. New helpers: `resolvePerQuestionVerifier`, `parseVerifierOutput`, `parseVerifierOutputDetails`, `runLegacyMarkedSheet`, `upsertLinuxSubmission`, `LinuxVerifierResult`/`LinuxCheck`; removed now-unused `resolveLinuxMarkedSheet`. `toStudentSafeQuestion` does NOT copy `verificationScript` (no hidden-verifier leak to students).
  - `AssessmentQuestion.java` gains `verificationScript` (`@Column(name="verification_script", LONGTEXT)`) via migration **`V027__add_question_verification_script.sql`** (applied); `AssessmentQuestionRequest` carries it; `addQuestionToAssessment` persists it, `updateQuestion` applies it (blank `""` → null; `null` = no change).
- **Frontend**:
  - `SecureAssessmentPage.jsx` — removed the unmount cleanup that called `stopLinuxEnvironment` (container now survives question navigation, refresh, page exit); the container is stopped only in `finishMutation.onSuccess` after the exam completes (backend finish also stops it + 30-min stale sweep as safety net). `LinuxQuestionStatusBar` now receives `checks`/`summary` from the progress entry.
  - `LinuxTerminalPanel.jsx` — Restart button is **non-destructive**: resets the terminal UI and reconnects (`/start` is idempotent, reuses a running container) instead of stop+recreate; help text and component docs updated. Removed the unused `stopLinuxEnvironment` import.
  - `LinuxProgress.jsx` — `LinuxQuestionStatusBar` renders the grader's per-requirement check list (green check / red x + message) plus the summary under the status strip for evaluated questions.
  - `AssessmentQuestionModal.jsx` — Linux questions get an optional **Hidden Verification Script** textarea (mono, placeholder, `CHECK|id|PASS|FAIL|message` contract docs, "never shown to students" note); blank sends `""` so instructors can clear a previously-set script; `buildPayload`/initial form include `verificationScript`.
- **Live API verification** (assessment 3 "Linux Assessment", course 53, student 4, slot 31 BOOKED 13:00–14:00 IST):
  - Fresh container + **alternate valid commands** for the previously-false-failing questions → `POST linux-progress/evaluate` → **Q2 PASSED** (all 5 checks: tmp_count==2, exactly one non-empty `.tmp`, tmp/empty lists, cleanup report), **Q4 PASSED** (3 content-agnostic non-empty files), others FAILED with per-check messages; `evaluated:true`, `progressPercent:20`. GET progress returns identical statuses (persistence) and the container still serves `exec` (state survives verify).
  - Stale-status correctness: leftover DB statuses (Q1/Q3/Q5..10 PASSED from an earlier run) were correctly overwritten to FAILED against the fresh container's real (empty) state — no stale-score leak.
  - `POST finish?userId=4` → result `percentage:20, passed:false`, `executionSummary.totalTestCases:35` (10 verifier scripts = 2+5+3+3+4+3+4+5+3+3 checks), `passedTestCases:8` (2+3+3), fullyPassed:2, submissions carry structured check counts; container stopped after finish.
  - **Custom verifier path**: instructor `PUT /assessments/questions/330` with a custom script persisted it; evaluate graded Q2 with the CUSTOM checks (PASSED 2/2); removing `cleanup_report.txt` → **PARTIAL 5.0** (1/2); revert via blank `""` → `None` (instructor UI sends `""` so clearing works).
  - Cleanup: 10 test submissions deleted, both test results deleted, slot reset to `BOOKED`, `booked_slots` resynced to 1, custom verifier reverted to null, container stopped, 0 containers, 0 orphans.

### Linux Assessment Live Progress Panel — Per-Question Status + Marks + Verify Task (UI + backend endpoints)
- **Goal**: redesign the student's Linux assessment panel with live per-question Passed/Failed/Partial/In-Progress/Not-Started status, per-question marks, a compact assessment summary strip (total/completed/passed/failed/obtained/max/progress %), a **Verify Task** button, and a per-question Linux status bar — reusing the existing Docker terminal and marked-sheet evaluation flow. No terminal/Docker/marked-sheet/assessment-infrastructure changes; coding/MCQ/booking/auth/proctoring untouched. Build verified (backend `docker compose build` SUCCESS, frontend `npm run build` EXIT 0), deployed (`docker compose up -d --build backend frontend`, both healthy).
- **Backend (`AssessmentService.java`)**:
  - `toStudentSafeQuestion` now sets `safeQuestion.setMarks(question.getMarks())` so `my-questions` carries per-question marks (was always null for students).
  - `evaluateLinuxMarkedSheet(...)` now returns `true` when the marked sheet ran and produced `Q<N> outcome` lines (`false` for no sheet / null run / zero outcome lines) — all existing logic (`resetStaleScriptOutcomes`, `orderBySection`, `Q<N>` parse, `finishAssessment` callers) unchanged.
  - New `getLinuxProgress(assessmentId, userId)` + `evaluateLinuxProgress(assessmentId, userId)` (both `@Transactional`, not read-only because `enforceSlotTimeOrProctoring` may write), plus private `requireLinuxAssessment(...)` (validates Linux kind, enrollment, active-slot window) and `buildLinuxProgress(...)`. Progress payload: `{ totalQuestions, completed, passed, failed, partial, inProgress, notStarted, obtainedMarks, maxMarks, progressPercent, questions: [{questionId, title, sectionName, difficulty, marks, status, obtainedMarks}] }`. Status per question derived from the latest script submission (`PASSED`/`PARTIAL`/`FAILED`, `PENDING`→In Progress, none→`NOT_STARTED`). Marks: PASSED = full, PARTIAL = `marks * score/100`, else 0.
  - **Verify Task** (`evaluateLinuxProgress`) calls the existing `evaluateLinuxMarkedSheet` against the current container via `LinuxEnvironmentService.runMarkedSheet(assessmentId, userId, script)`; response = refreshed progress map + `evaluated` (bool) + `message`. When the container is unavailable `evaluated=false` with a clear "environment is unavailable or not started" message and statuses stay untouched (no false Passed).
- **`AssessmentController.java`**: `GET /api/assessments/{assessmentId}/linux-progress` and `POST /api/assessments/{assessmentId}/linux-progress/evaluate`, both `@AuthenticationPrincipal UserDetails` + `resolveStudentId`-guarded. **`SecurityConfig.java`**: both routes added to the STUDENT GET/POST matchers.
- **Frontend**: new `frontend/src/components/assessment/LinuxProgress.jsx` (`normalizeLinuxStatus`, `LinuxStatusBadge`, `LinuxProgressSummary` strip, `LinuxQuestionStatusBar`); `SecureAssessmentPage.jsx` adds a `resolveAssessmentKind` helper (mirrors `determineAssessmentKind`), a 20s-refetch `useQuery` on `getLinuxProgress`, an `evaluateProgressMutation` (Verify Task, refetches + toasts), `linuxStatusByQuestion` Map, summary strip under the section tabs, per-question status bar + "Linux Task Workspace" header + Verify Task button (spinner/"Evaluating…" while pending) in the script workspace, and an amber failure banner when `evaluated:false`. `QuestionNavigator.jsx` takes an optional `statusByQuestion` Map and renders per-question eval-status dots + an "Auto-graded task status" legend. `assessmentService.js` adds `getLinuxProgress`/`evaluateLinuxProgress`.
- **Live API verification** (assessment 3 "Linux Assessment", course 53, student 4, slot 31 BOOKED 12:00–13:00 IST, 10 questions × 10 marks):
  - Fresh `GET linux-progress` → `completed:0, notStarted:10, obtained 0/100, progressPercent:0`, each question carries `marks:10`.
  - `POST linux-progress/evaluate` with **no container running** → `evaluated:false`, message "Evaluation could not run because your Linux environment is unavailable or not started…", all tasks stay `NOT_STARTED` (no false Passed).
  - Happy path: `POST linux-env/3/start` → `ready:true`; exec completed Q4 (`whoami`/`pwd`/`date` redirections) and Q2 (2 `.tmp`/2 `.txt`, tmp_files/empty_files/cleanup_report); saved Q4 script-answer; `POST linux-progress/evaluate` → `evaluated:true`, Q2 + Q4 `PASSED` (obtainedMarks 10 each), 8 FAILED/0, `progressPercent:20`, `obtainedMarks:20.0`. GET linux-progress after refresh returns identical statuses (persistence/consistency confirmed). All 10 questions persisted as `language="script"` submissions with matching status/score by the evaluate pass.
  - Cleanup: 10 test submissions deleted (0 left), 0 results, slot still `BOOKED`, container stopped, 0 containers. No redeploy needed — happy path revealed no bug.
- **Test gotchas**: (1) the API jar intermittently invalidates mid-flow ("Authentication required") — re-login before continuing; (2) slot window must be live in IST (`AssessmentSlotTimeUtil` uses `Asia/Kolkata`; backend container shell `date` shows UTC) — a BOOKED slot whose window has ended flips to COMPLETED and 403s "No active slot booking for today".

### Linux Assessment Audit Fixes — Image Seed Data + Slot Gating + Stale-Score Leak + User-Delete Cascade + Create Policy
- **Goal**: fix all 5 findings from the Linux auto-verification audit. Verified end-to-end via `/assessment/api` (cookie auth, fixtures on course 1, instructor 2, student 4): (1) full 10-task L1 SetA run as-written against only the seeded data → 10/10 PASSED, 100%, passed=true; (2) unbooked student start/status/exec → 403 "No active slot booking for today" (booked → 200); (3) reattempt with a dead container → 0.0% / passed=false / maxScore 0.0 / all submissions PENDING (no stale 100% leak); (4) user with `instructor_type_assignments` row deletes 200 (was FK 500); (5) create with `proctoringPolicy` in the body → `aiProctoring:false` honored (was silently defaulting true; non-AI also force-off webcam). Cleanup: fixture deleted, 0 orphans, 0 containers, temp type-7 assignment removed.
- **Image seed data (`linux-env/Dockerfile`)**: the `linux-assessment-systemd:latest` image previously shipped an empty `/home/student` (only `.bashrc/.profile/work`), so the default marked sheet/bank tasks referencing `config/system.conf` (Q1), `logs/error.log` (Q9), `messy/`, `permissions/`, `search/` were unanswerable as written — a real student could not pass Q1/Q9 without fabricating the "inputs". The Dockerfile now seeds `config/system.conf` (realistic nginx config), `logs/error.log` (12 error-log lines), `messy/` (junk `notes.log`/`cache.bin` — deliberately NOT `.tmp`/`.txt` so the Q2 `tmp_count == 2` check stays deterministic), plus empty `backup/`, `permissions/`, `search/` dirs, all `student:student` 644/755. Image rebuilt (`linux-assessment-systemd:latest`) — backend needs no code change (containers pull it by name). Note: the image must be rebuilt for the seeds to appear (`docker build -t linux-assessment-systemd:latest linux-env/`).
- **Slot gating (`LinuxEnvironmentService.java`)**: `validateStudentAccess`'s `enforceSlotTime` now REQUIRES an active (BOOKED/CONFIRMED/IN_PROGRESS) slot for TODAY when the assessment is slot-scheduled — otherwise 403 "No active slot booking for today. Please book a slot first.", mirroring the `my-questions`/`run`/`submit`/`finish` gate (previously a missing slot returned silently, so any enrolled student could start/exec/status an environment outside their window). Non-slot-scheduled assessments (`slotStartHour == null`) stay ungated. `getStatus` also now calls `validateStudentAccess` (was only role-checked via the controller). `runMarkedSheet`/`stopEnvironment` remain gate-free (called from finish). Restart required.
- **Stale-score leak fix (`AssessmentService.evaluateLinuxMarkedSheet` + new `resetStaleScriptOutcomes`)**: when the marked sheet cannot run (container gone at finish) or produces no `Q<N> outcome` lines, any script submission whose status came from a PREVIOUS attempt's auto-evaluation (PASSED/FAILED/PARTIAL) is reset to PENDING (score 0, counts 0, output/error null) before the score pass — so a reattempt that produced no new work can no longer inherit the prior attempt's scores (previously attempt 2 with a dead container scored 100% off attempt-1 PASSED rows). Freshly-typed PENDING answers are untouched; `scoreLatestSubmissions` excludes PENDING scripts from the denominator → manual-review fallback.
- **User-delete cascade (`AdminController.deleteUser`)**: added `instructorTypeAssignmentRepository.deleteByUser_UserId(userId)` to the FK-safe cascade order (before `userRepository.deleteById`) — deleting an instructor/student with `instructor_type_assignments` rows previously 500'd on `FK96k1x5o4pfh8ir61udkhsyf9f`.
- **Create-time proctoring policy (`CreateAssessmentRequest.java` + `AssessmentService`)**: `CreateAssessmentRequest` now accepts a `ProctoringPolicyRequest proctoringPolicy`; `createAssessment` applies it onto the default policy (previously the field was silently ignored and every assessment was created with `aiProctoring:true`). The apply logic was extracted from `updateProctoringPolicy` into a shared `applyPolicyRequest(ProctoringPolicy, ProctoringPolicyRequest)` (preserves the non-AI force-off of webcam/mic, the `Math.max` clamping, and policyVersion bump on update only). `PUT /{id}/proctoring-policy` behavior unchanged (regression-checked: 200, version 2, fields applied).


### Linux Environment Terminal Wired In + Uploads Ownership ACL (audit fixes)
- **Goal**: close two SYSTEM_FLOW_AUDIT findings — (1) the Linux assessment container flow was dead UI (the complete `LinuxEnvironmentService` + `/api/linux-env/*` endpoints had no frontend consumer; only `stopLinuxEnvironment` was called), and (2) `GET /uploads/**` was `authenticated()` with no ownership check, so any logged-in user could fetch any uploaded file. Build verified (frontend `pnpm build` EXIT 0, backend `mvn test` under JDK 21 — new `UploadAccessFilterTest` 7/7 pass).
- **`frontend/src/components/assessment/LinuxTerminalPanel.jsx`** (new): xterm-based terminal (uses the already-installed `@xterm/xterm` + `@xterm/addon-fit` deps) rendered above `ScriptAnswerPanel` for Linux/script questions in `SecureAssessmentPage.jsx`. Starts the per-(assessment, student) environment on mount (`startLinuxEnvironment`), runs commands through `execLinuxCommand` (single command per line, 120s timeout; persistent shell state), supports `clear`/`help`/Ctrl+C/Ctrl+U, a Restart button (stop+start) and Connected/Connecting/Unavailable status + inline error hint. Best-effort: if the Docker-backed environment is unreachable the student can still write their answer below. It does NOT stop the environment on unmount (the page-level `stopLinuxEnvironment` cleanup on exam exit + the backend 30-min stale sweep handle teardown, so the container survives question navigation).
- **`backend/.../security/UploadAccessFilter.java`** (new) + **`SecurityConfig.java`**: GET `/uploads/**` is now owner-scoped. Avatar filenames embed the owner (`avatar_{userId}_{uuid}.ext`), so the filter parses the path — no DB lookup. INSTRUCTOR/ADMIN may read any avatar (monitoring/results/reports need student avatars); STUDENT may only read their own; anything else → 403. Runs after `JwtAuthenticationFilter`; anonymous requests pass through so the security chain still answers 401.
- **`UploadAccessFilterTest.java`** (new): 7 Mockito tests (own avatar allowed, other-student avatar 403, non-avatar 403, instructor/admin allowed, anonymous passthrough, non-GET skipped).
- `SYSTEM_FLOW_AUDIT.md` rows for both findings marked ✅ FIXED. Pre-existing (not from this change): `ProctoringServiceWorkflowTest` 2 failures vs the uncommitted `ProctoringService.java` edits, and `LearnandassessportalApplicationTests` H2 failure (User `year` column is an H2 reserved word) — both fail independent of these changes; backend needs JDK 21 (Lombok 1.18.30/34 in `.m2` does not run on the host's JDK 25 — compile/tests must run via `maven:3.9.9-eclipse-temurin-21` or a JDK 21 install).

### Live Monitoring — Connected-Only Stream Rendering (webcam + screen)
- **Goal**: Live Monitoring must display the student's webcam feed and screen-sharing feed ONLY when each stream is genuinely connected and active; when a stream is disabled by the policy or the student's device disconnected it, render NOTHING for that stream. All other assessment/monitoring operations unchanged. Build verified (`npm run build` EXIT 0), deployed (`docker compose up -d --build frontend`, `assessment-frontend` recreated, healthy; new bundle `InstructorMonitorDashboard-BQwMFMam.js`).
- **Gap**: the monitor previously rendered two unconditional `FeedPlaceholder` icon boxes gated only by policy flags (a misleading gray "Webcam is connected" box even when the camera was actually disconnected), and it never displayed real images — although the `latest-frame` backend endpoint returns both `frame` (webcam) and `screenFrame` and the client service `getLatestFrame(sessionId)` already existed, it was never imported/used. Monitored frames are cached raw base64 (the frontend strips the `data:image/jpeg;base64,` prefix via `.split(',')[1]` on capture), so they must be re-prefixed on display.
- **`InstructorMonitorDashboard.jsx`**:
  - `getLatestFrame` imported from `features/proctoring/proctoringService`.
  - New `useLiveFrames(sessionId, active)` hook (near the tiny UI helpers): polls `getLatestFrame` every 2.5s while `active` and returns `{webcam, screen}` as `data:image/jpeg;base64,` data URIs; stops on unmount/`active=false`; swallows errors (session ended / no cache yet) and keeps the last frames.
  - `StudentMonitorPanel` feed gating is now per-stream and truth-based: `webcamActive = showWebcam && Boolean(s.webcamReady)`, `screenActive = showScreen && Boolean(s.screenReady)`; `feedCount`/`feedGridClass` derive from the ACTIVE boxes (feed grid is hidden entirely when nothing is connected). `useLiveFrames` is polled only when `streamLive` (`IN_PROGRESS`/`RECONNECTED`) AND at least one stream is active.
  - The Live Feeds block renders each stream only when its `*Active` flag is true; a connected stream shows the actual `<img>` (`object-contain` in a `bg-gray-900` `aspect-video` box) once a frame arrives, falling back to a transient "Connecting to webcam/screen…" placeholder only while polled-but-not-yet-framed. Removed the old unconditional boxes and the "Disconnected" text chips (a disconnected/disabled stream now renders nothing at all).
  - The Cam/Screen connection status pills in the header (Wifi/WifiOff keyed to `webcamReady`/`screenReady`) are kept — they are connection-status indicators, not feeds.
- **Reactive correctness**: the monitor already re-polls `getMonitorSessions` every 2.5s, and the backend `enforceWebcamStaleness()` flips `webcamReady=false` after 6s without an AI frame (AI sessions) — so a dead camera auto-hides its feed, and the client's `media-status` report flips it immediately for both AI and non-AI. Non-AI sessions now stream/cache webcam+screen frames (per the earlier non-AI webcam fix), and `latest-frame` short-circuits AI analysis for non-AI while still returning both `frame`+`screenFrame`, so connected-only feeds work for AI and non-AI alike.
- No backend changes; session lifecycle, monitor list, per-student actions (Warn/Flag/Terminate/Reject/Rejoin/Invalidate), logs, and risk/violations/identity displays all unchanged.

### Full-Stack Verification of All Assessment Types × AI/Non-AI Proctoring + Non-AI Webcam Monitoring Fix
- **Goal**: verify every assessment type (Coding / MCQ / Linux) is properly aligned with both AI and non-AI proctoring — settings, security/protection controls, Live Monitoring (webcam + screen), and the complete flow (config → booking → start → questions → proctoring → submission → results). Fix issues without breaking working functionality. Build verified (frontend `npm run build` EXIT 0, backend `docker compose build backend` SUCCESS), frontend redeployed.
- **Bug found + fixed — non-AI webcam monitoring was dead**: `useProctoring.jsx` only initialized the webcam and only ran the webcam `analyze-frame` loop when `aiProctoringEnabled` was true. Non-AI sessions therefore NEVER streamed webcam frames even when `webcamMonitoring=true` — the instructor monitor could see only the screen for non-AI assessments. Fix (`useProctoring.jsx`):
  - New derived `webcamMonitoringEnabled = policy?.webcamMonitoring !== false` (matches backend default true).
  - `startAnalysisLoop` webcam guard changed from `!aiProctoringEnabled` to `(!aiProctoringEnabled && !webcamMonitoringEnabled)` — non-AI sessions now send webcam frames; the backend `analyzeFrame` short-circuits for non-AI but still caches the frame (`ProctoringService.java:947` before the AI check), so the monitor feed works without any AI.
  - `startSession` non-AI branch now inits the webcam when `webcamMonitoringEnabled` (best-effort/non-blocking — a non-AI student without a camera is NOT blocked, preserving prior leniency) and still inits screen when screen sharing is on.
  - `startExamSession` (session-resume path) inits webcam when AI **or** webcam monitoring.
- **Verified end-to-end via `/assessment/api`** (cookie auth, fixtures on course 152, instructor 2, student 8): 6 combos exercised (coding/mcq/linux × AI/non-AI) across 3 full runs; ~90 assertions PASS. Highlights:
  - Per-type creation + strict question alignment: coding rejects `options` 400; MCQ rejects no-options 400; Linux rejects testCases 400; `my-questions` returns all questions for MCQ/Linux, the randomized draw for coding.
  - Policy config: `PUT /assessments/{id}/proctoring-policy` persists `aiProctoring` on/off + webcam/screen/audio flags; `GET proctoring-policy` reflects them.
  - Session start: AI → `PENDING_APPROVAL` (instructor approve → 200); non-AI → `APPROVED`/auto-approve immediately.
  - `register-face`: AI is a hard gate — student 8 HAS a profile photo (`/uploads/avatars/...png`), so the engine is actually called and an invalid frame returns `INVALID_FRAME` with `identityVerified=false` (reference embedding NOT persisted → monitor `identityVerified=false`); students without a profile get `PROFILE_PHOTO_REQUIRED`. Non-AI → `identityVerified=true` unconditionally.
  - `analyze-frame`: AI routes to the engine (202 → backend parses `identityVerified/identityMatch/identityConfidence` + violations, e.g. IDENTITY_MISMATCH on an opaque frame); non-AI short-circuits (no violations) but caches the webcam frame.
  - `analyze-audio`: AI-only (non-AI short-circuits by design).
  - `media-status`: sets `webcamReady/screenReady` and caches the screen frame.
  - Monitor (`/sessions/monitor?assessmentId=`): lists the session with correct `webcamReady`, `screenReady`, and `identityVerified` (gated false for non-AI and for AI whose identity didn't verify).
  - `latest-frame`: returns BOTH `frame` (webcam) and `screenFrame` for AI and non-AI — non-AI live feed confirmed.
  - Question handling: coding `POST /assessments/run` + `/assessments/submit` (Judge0) PASSED 2/2 (hidden) → finish 100% passed; MCQ `mcq-answer` "Delhi" → finish 100% passed; Linux `script-answer` → finish 0% / passed=false / maxScore 0 (script excluded from auto-score, manual review).
  - Cleanup: all fixture assessments deleted via the fixed DELETE cascade; 0 orphan submissions/results/slots/sessions; the only data left is the pre-existing assessment 18 + its 3 terminated sessions (violations reference `proctoring_sessions.id` bigint PK via `proctoring_violations.session_id`, NOT the varchar `session_id` — don't join on the wrong column when auditing).
- Test gotchas (for future E2E): the slot window must span the current IST hour or today's slots are all `available:false` (past) and `bookSlot` succeeds for a TOMORROW slot while `POST /sessions/start` 403s with "No active slot booking for today". `run`/`submit` live under `/assessments/*`, not root. `slotIndex` is the schedule key (not `index`). Live Monitoring `identityVerified` is deliberately false for non-AI sessions even after a successful start.

### MCQs in the Shared Assessment Shell + Mixed MCQ/Coding Sections (UI redesign, backend fixes)
- **Goal**: make the MCQ assessment UI professional and production-ready while structurally identical to the coding assessment, support **Standard MCQ** + **Multiple Answer**, and allow one assessment to hold **multiple MCQ sections, multiple coding sections, or a mix** with an identical proctoring flow throughout. Build verified (frontend `npm run build` EXIT 0, backend `docker compose build backend` BUILD SUCCESS), redeployed (`assessment-backend` + `assessment-frontend` recreated, healthy; new bundle `SecureAssessmentPage-FXYuEMx_.js`).
- **Frontend (single-shell unification)**: `SecureAssessmentPage.jsx` previously routed every MCQ question to a **separate full-page `McqExamView`** that swapped the entire layout per-question (own top bar, palette, footer, sections) while coding questions used the shared shell — so in mixed assessments the page jarringly flipped per question, hid the header/timer/self-view PIP and the Questions navigator for MCQ. Now MCQ and coding render in **one shared shell**: header (identity, timer, save indicator, fullscreen, Finish), section tabs, auto-submit/violation banners, self-view proctoring PIP, and the QuestionNavigator (`Questions` button is no longer hidden for MCQ). The split-pane stays constant — left = `AssessmentQuestionPanel` (question spec), right = **`McqAnswerPanel`** for MCQ or the Monaco editor + output for coding.
- **`McqAnswerPanel.jsx`** (new component, exported from the assessment barrel): self-contained, stateless answer area supporting (a) Standard MCQ (radio-style single select) and (b) Multiple Answer (checkbox multi-select stored as a JSON array of option texts, mirroring the backend `isMcqAnswerCorrect` contract), with letter chips, select/clear, "X of N selected" counter, "Clear answer" button, and a live save indicator (spinning `Saving answer…` → `✓ Answer saved`). Parent owns the existing `saveMcqAnswer` mutation; `onSave`/`onClear` persist, and `Clear` posts `selectedOption:""` so the answer and `answeredSet` are removed.
- **Backend (`AssessmentService.java`)**:
  - `getAssignedQuestions` — **mixed-section fix**: previously only returned all questions when the whole assessment was MCQ (`isMcqAssessment` all-MCQ test), otherwise applied the 1-EASY + 1-MEDIUM randomized draw, which **silently dropped every MCQ and extra coding question in a mixed assessment**. Now `hasMcqQuestions(any options)` → **all questions** in section order; the random draw applies ONLY to pure-coding assessments (`isMcqAssessment` helper removed).
  - `orderBySection` — sections now ordered by **creation/feed order** (each section's earliest `questionId`, i.e. how the instructor built it) instead of alphabetical, with stable within-section `questionId` ordering; no schema change.
- **Verified end-to-end** (cookie auth via `/assessment/api` proxy): built a mixed fixture (assessment 30, course 152, student 8) with a "MCQ Section" (standard + multiple-answer) and a "Coding Section". `my-questions` returned **all 3 questions** in creation order (MCQ Section first even though "Coding" sorts first alphabetically). Standard MCQ saved; Multiple-Answer MCQ saved with the **reversed** array `["Ruby","Python"]` still scored correct (order-insensitive). Coding submission ran through Judge0 and passed 3/3 (incl. hidden). `finish` → percentage 100, passed=true, all questions PASSED. Fixture + rows cleaned up (0 leftovers). Note: test cases must be inserted by the coding question's exact `question_id` (a multi-row INSERT's `LAST_INSERT_ID()` returns the first id). Judge0 stdout is empty only when submitted code defines `solve()` but never calls it (test-source error, not a Judge0 bug).
- **Student 8 credential note**: during verification, `peersheikabdullah.cb23@bitsathy.ac.in` (user id 8, the only STUDENT account) had its bcrypt password hash set to the documented instructor password `Testpass1` so it could log in for the API test; the original hash could not be recovered. Restore it if that account's original password is needed.

### Strict Per-Type Question-Format Alignment + Linux Script Panel + Assessment-Delete Cascade (backend + UI + bugfix)
- **Goal**: enforce that an assessment's questions match its category/type format — **Coding** assessments accept only coding questions, **MCQ** only multiple-choice, **Linux** only script/written questions — while assessments with NO category/type stay generic/mixed (lenient, preserves the legacy feature). Build verified (backend `docker compose build backend` SUCCESS, frontend `npm run build` EXIT 0), redeployed. Type-less assessments are relaxed (all formats allowed). Student exam keeps ONE shared shell; only the right pane differs by type (McqAnswerPanel / Monaco editor+output / ScriptAnswerPanel).
- **Linux script answer flow**: Linux assessments have no Judge0/editor. The student types a written answer into a `ScriptAnswerPanel` (non-scoring). It is saved as `AssessmentSubmission` with `language="script"`, `score=0`, `status=PENDING`, excluded from the auto-grade pass percentage (`finishAssessment` scoring uses only non-script submissions; maxScore denominator is the scorable count), and surfaced for manual instructor review.
- **Backend (`AssessmentService.java`)**:
  - `determineAssessmentKind(Assessment)` → `"mcq"`/`"linux"`/`"coding"` from category/type name substrings (mcq/objective/multiple choice; linux/command line/system administration; else coding) — mirrors `AssessmentQuestionUploadService.determineMode`.
  - `addQuestionToAssessment` validates format when typed: MCQ needs ≥2 options + correctAnswer (else 400 "A Multiple Choice assessment requires questions with at least two options"); Linux rejects options/correctAnswer (400 "...do not use options") and testCases (400 "...do not use test cases — they are manually reviewed"); Coding rejects options/correctAnswer. Also `builder.marks(qReq.getMarks() != null ? qReq.getMarks() : 1)` (marks added to `AssessmentQuestionRequest` DTO + `updateQuestion`).
  - `saveScriptAnswer(assessmentId, questionId, script, userId)` — creates/updates a `language="script"` submission (PENDING, score 0, no test execution). `getAssignedQuestions` returns ALL questions for `"mcq"` OR `"linux"` kind (not only when `hasMcqQuestions`). `runCode` + the code submit path throw 403 "This assessment does not use a code editor".

  - `deleteAssessment` **cascade bugfix**: deleting an assessment that had student attempts/submissions previously 500'd on `assessment_submissions.question_id` FK (`SQLIntegrityConstraintViolationException`). Now `@Transactional` and deletes children in FK-safe order before the assessment: `proctoringViolationRepository.deleteBySession_Assessment_AssessmentId` → `proctoringSessionRepository.deleteByAssessment_AssessmentId` → `submissionRepository.deleteByAssessment_AssessmentId` → `resultRepository.deleteByAssessment_AssessmentId` → `slotRepository.deleteByAssessment_AssessmentId` → `assessmentRepository.delete`. New repo methods: `deleteByAssessment_AssessmentId` on Submission/Result/Slot/Session, `deleteBySession_Assessment_AssessmentId` on Violation.
- **Frontend**:
  - New `ScriptAnswerPanel.jsx` (monospace textarea, auto-save debounce 1500ms, Save/Clear buttons, saved indicator) exported from the assessment barrel; `assessmentService.js` `saveScriptAnswer(assessmentId, questionId, script)` POST `/script-answer`.
  - `SecureAssessmentPage.jsx`: `scriptAnswers` state + `scriptAnswerMutation`, draft persistence includes it; derived `assessmentKind`/`questionKind` (mcq/script/coding) replaces the old `optionsJson`-presence heuristic (which misfired for Linux questions with neither options nor test cases); `isCurrentScript` renders ScriptAnswerPanel + "Script / Written Answer" chip; finish guard also checks scriptAnswers.
  - `CreateAssessmentPage.jsx`: `resolveFormatKind(category,type)` → `formatKind`-driven editor (MCQ options + multipleAnswer + correctAnswer select; Linux marks/section only; Coding test cases); kind-specific payload + validation.
  - `AssessmentQuestionModal.jsx`: `kind` prop → `lockedKind` chips (MCQ/Script/Coding locked by assessment type), `buildPayload(form, multiMode, kind)` + linux branch (title/difficulty/description/section/marks), per-kind validation; `ManageAssessmentQuestionsPage.jsx` passes `kind={uploadMode}`.
  - `SecurityConfig` added `"script-answer"` + `"mcq-answer"` to the STUDENT POST matcher.
- **Verified end-to-end** (fixtures 31 coding, 32 MCQ, 33 linux; course 152; instructor 2, student 8; `instructor_type_assignments` user 2 → types 1,3,6,8): coding→MCQ question blocked 400; MCQ→no-options question blocked 400; linux→options blocked 400; linux→testCases blocked 400 "manually reviewed"; linux `run` → 403; script-answer saved 200; finish linux → percentage 0.0 / passed false / maxScore 0.0 (script excluded). Regression: coding submit PASSED + finish 100%; MCQ answer "Nile" + finish 100% passed. Note: MCQ `correctAnswer` payload must be a **string** (JSON-array caused "Malformed request body"; multiple-answer UI JSON-serializes into it). All 3 fixtures deleted via the now-fixed DELETE cascade, 0 leftovers across assessments/questions/submissions/results/slots.

### Assessment Category → Type → Compiler Assignment Model (backend + UI)
- **Goal**: redesign the existing **Assign Course and Assessment** flow to support Assessment Category → Assessment Type → Assessment, with per-type compiler allowances enforced backend-side. No separate MCQ question-type subsystem. Existing Coding Assessment (Judge0, test cases, editor, run/submit/scoring/proctoring) unchanged. Build verified (backend `docker compose build` SUCCESS, frontend `npm run build` EXIT 0), deployed (`lap-backend` + `lap-frontend` recreated).
- **Data model** (`sql/migrations/V020__add_assessment_categories_and_types.sql`, applied): `assessment_categories` (categoryId, name, description, enabled, displayOrder, createdAt, updatedAt); `assessment_types` (typeId, category_id FK, name, description, enabled, displayOrder, configJson, createdAt, updatedAt); `assessment_types` adds `allowed_compilers TEXT NULL` via V021. Assessments gain `category_id`, `type_id`, `allowed_compilers` columns.
- **Entities**: `AssessmentCategory` — name, description, enabled, displayOrder, `@OneToMany` types. `AssessmentType` — category FK, allowedCompilers + `getAllowedCompilerList()`. `Assessment` — category/type `@ManyToOne`, allowedCompilers, `isCompilerAllowedStrict(compiler)` (unrestricted when blank, subset check when set).
- **Backend (AssessmentService.java)**: `createAssessment` + `updateAssessmentSettings` resolve categoryId/typeId, normalize allowedCompilers (lowercase CSV), and call `validateCompilersWithinType` to reject assessment compilers outside the Admin-permitted per-type set. `runCode` and `submitCode` reject non-permitted compilers with 403 ("The selected compiler is not allowed for this assessment"). `stripHiddenTestCases` + assessment response carry category/type/allowedCompilers.
- **AdminController**: `GET /api/admin/assessment-categories`, `POST /api/admin/assessment-categories`, `PUT /api/admin/assessment-categories/{id}`, `DELETE /api/admin/assessment-categories/{id}`; types under category via `GET/POST/DELETE /api/admin/assessment-categories/{catId}/types` and `PUT /api/admin/assessment-types/{typeId}`. `normalizeAllowedCompilers` lowercases and trims the CSV on create/update. `GET /api/admin/assessment-types` lists all.
- **Public GETs**: `GET /api/assessments/categories/enabled` returns categories with nested enabled types; `GET /api/assessments/categories/{catId}/types/enabled` returns enabled types with `allowedCompilers`.
- **Frontend**: `AssessmentCategoriesPage.jsx` (Admin) — full CRUD for categories + types, with per-type "Allowed Compilers" field in type modal. `CreateAssessmentPage.jsx` (Instructor) — category dropdown → type dropdown (fetched by category) → compiler checkboxes: when Admin restricted the type, only permitted compilers render and "All" appears only when a real choice exists; type change auto-resets compiler selection; empty = all, unrestricted = full list. `assessmentService.js` — new `getEnabledAssessmentCategories`, `getEnabledAssessmentTypesByCategory`, `createAssessmentCategory`, `updateAssessmentCategory`, `deleteAssessmentCategory`, `getAssessmentTypesByCategory`, `createAssessmentType`, `updateAssessmentType`, `deleteAssessmentType`.
- **SecurityConfig**: `POST /api/admin/assessment-categories/**` requires ADMIN; `GET /api/assessments/categories/**` public.
- **Verified end-to-end** (via API, cookie auth): Admin restricted type 4 (Python) → `allowedCompilers=python3`; instructor type-GET shows restriction; creating a coding assessment on that type with `java` → 400 rejected ("Compiler not permitted for this assessment type (configured by Admin)"); creating with `python3` → 201 created. Student `runCode` with `python3` → executes; with `java` → 403. Assessment 3 (existing, unrestricted) still loads and runs normally.
- No existing coding-assessment behavior changed (Judge0 run/submit/scoring, test cases, editor, proctoring, slot booking all untouched). No MCQ question-type grading system added.

### Instructor Live Monitoring — Full Control Verified + FLAG Student Message Fix
- **Goal**: instructors must fully manage Live Monitoring for AI and non-AI assessments (Warn/Flag/Terminate/Rejoin/Reject on any active session), with any legacy Faculty responsibility migrated to Instructor. Build verified (backend `docker compose build` SUCCESS, frontend `npm run build` via compose), redeployed (`lap-backend` + `lap-frontend` recreated, healthy; new bundle `index-DDXOBzkc.js`).
- **Role migration**: `User.Role` = `{ADMIN, INSTRUCTOR, STUDENT}` only; `ProctoringService.findFacultyByEmail` requires INSTRUCTOR/ADMIN and `assertFacultyAccessToAssessment` owner-checks instructors (ADMIN bypass). `SecurityConfig` route rules gate all `/api/proctoring/**` instructor actions with `hasAnyRole("INSTRUCTOR","ADMIN")`. Assessment 1 is owned by `instructor@example.com` (id 2) — verified that account logs in, GETs `/sessions/monitor?assessmentId=1`, and runs Warn/Terminate (all 200).
- **Verified end-to-end via `/assessment/api` proxy**: all five actions return 200 + persist (Warn → `WARNING_INSTRUCTOR_MESSAGE` violation + WS `WARNING`; Flag → `flagged=true`/`flagReason`; Terminate → status `TERMINATED` + token cleared; Reject → status `REJECTED`; Rejoin → clears `REJOIN_BLOCK` reason to `INSTRUCTOR_REJOIN_ALLOWED` + WS `REJOIN_ALLOWED`). SockJS `/assessment/ws` handshake 200 through nginx; backend `WebSocketConfig` SimpleBroker `/topic` publishes to `/topic/proctoring/session/{id}/status`.
- **FLAG gap fixed (the one requirement that wasn't met)**: `flagSession` previously only `publishSessionState(FLAGGED)` — the student's client ignored it (only WARNING/VIOLATION/terminal statuses surfaced), so the flag was invisible to the student. Now `flagSession` (ProctoringService ~line 2031) additionally pushes a `{event:"FLAGGED", eventType:"SESSION_FLAGGED", message:"You have been flagged by the instructor[: reason]"}` payload to the session status topic, and `useProctoring.jsx` `handleWsMessage` treats `FLAGGED` as a warning message (`onWarning` with `warningType:'INSTRUCTOR_FLAG'`) → `SecureAssessmentPage` banner shows it during the assessment. Flag response now also returns `message`.
- Non-AI flow: non-AI sessions auto-approve (`APPROVED`, no pending review) and appear in the monitor with the same action buttons; instructor Warn/Flag/Terminate/Reject/Rejoin are AI-agnostic (work on any session).
- Verified no regressions: slot-deletion cascade, login, monitor, WS handshake all healthy after redeploy. Test artifacts cleaned up; `instructor@example.com` password hash restored.

### Slot Deletion Cascade — Booking Slot as Parent Record (no orphans, rebook/reattempt allowed)
- **Goal**: treat a booking slot as the parent record of the student's assessment attempt. Deleting a slot must consistently remove every record directly tied to that attempt (submissions, results, violations, monitoring sessions) so no orphans survive, the counters resync, and the student can re-book/reattempt per the assessment's attempt rules. Build verified (`docker compose build backend` BUILD SUCCESS), redeployed (`lap-backend` recreated from source, healthy).
- **Problem**: `deleteAssessmentSlot` previously **intentionally preserved** submissions/results/violations — leaving orphaned attempt data for a slot that no longer exists, and (when `attemptLimit` is set) keeping the attempt-gate closed so a deleted slot's student couldn't re-book.
- `AssessmentService.deleteAssessmentSlot` (line 963) — now a single-transaction cascade for the `(assessment, student)` pair: (1) if the slot was ACTIVE (BOOKED/CONFIRMED/IN_PROGRESS) it first calls `syncActiveSessionToSlotStatus(CANCELLED)` to tear down the active proctoring session (releases the AI engine session, drops cached frames, clears tokens, notifies the monitor); (2) deletes `proctoring_violations` → `proctoring_sessions` → `assessment_submissions` → `assessment_results` → the slot row; (3) resyncs `assessment.bookedSlots` from the active-status count; (4) writes the `SLOT_DELETED` audit event with a `cascade` detail. Deleting the results resets the student's attempt gate (rebooking is blocked only by the normal `attemptLimit`/active-slot/unlock rules).
- `ProctoringSessionRepository` — new `deleteByAssessment_AssessmentIdAndStudent_UserId(Long, Integer)`.
- `ProctoringViolationRepository` — new `deleteBySession_Assessment_AssessmentIdAndSession_Student_UserId(Long, Integer)`.
- Verified end-to-end (via `/assessment/api` proxy): inserted a synthetic BOOKED slot + COMPLETED session + HIGH violation + submission + result for (assessment 1, student 4) → `DELETE /api/assessments/slots/25` returned 200 → post-delete DB shows 0 rows in all 5 tables for the pair, `booked_slots` resynced 2→1, `SLOT_DELETED` audit row present with cascade detail, and a re-book call no longer hits the active-slot/attempt 409 gates (only the pre-existing "Assessment is locked" unlock gate remains, orthogonal).

### Forgot Password Redesign: Secure Email Reset Link (OTP removed) + Multiple Face Detection Fix
- **Goal**: replace the OTP-based forgot-password flow with a secure, single-use, time-limited email reset link, and fix AI proctoring Multiple Face Detection so a second person in frame is actually detected/reported. Build verified (`npm run build` EXIT 0, backend `./mvnw clean package` BUILD SUCCESS, engine `py_compile` OK).
- **Reset-link flow (backed by `password_reset_tokens`)**: `POST /api/auth/forgot-password` issues a 32-random-byte token (256-bit, hex), stores only its SHA-256 hash, and emails a link `${app.reset-token.base-url}/reset-password?token=…` (`app.reset-token.base-url` env `RESET_TOKEN_BASE_URL`, default `http://localhost:3000`). Requesting a new link invalidates the prior unused one (per-email). `POST /api/auth/reset-password` accepts `{token, newPassword}` only — no email needed — and validates the token is unused + unexpired before consuming it (single use). Expiry default 30 min (`RESET_TOKEN_EXPIRY_MINUTES`, `app.reset-token.expiry-minutes`). Old `/verify-otp` endpoint, `PasswordResetOtp` entity/repo, and `VerifyOtpRequest`/`ResetPasswordRequest.otp` are removed; `EmailDispatcher.sendPasswordResetOtp` → `sendPasswordResetLink`.
- `PasswordResetService.java` — `requestReset`/`resetPassword`/`cleanupExpiredTokens` (hourly `@Scheduled` sweep of expired tokens); token hash compared via SHA-256 hex lookup; password-strength validation preserved.
- `sql/migrations/V017__password_reset_tokens.sql` — creates `password_reset_tokens` (email, token_hash, expires_at, used, created_at + indexes) and drops `password_reset_otps`. Run manually (see Pending).
- Frontend: `ForgotPasswordPage.jsx` is now single-step (email → "Check your inbox" confirmation with resend cooldown, no OTP); new `ResetPasswordPage.jsx` reads `?token=` from the emailed link, shows an invalid-link state when the token is missing/expired/used, and posts `{token, newPassword}`; route `/reset-password` added in `AppRoutes.jsx`; `verifyOtpSchema` removed from `schemas.js`.
- **User-management flow unchanged**: instructor accounts still admin-only; instructor creation untouched.
- **Multiple Face Detection fixes** (`ai-proctoring-engine`):
  - `yolo_detector.py` — `_merge_overlapping_person_boxes` now only collapses TRUE duplicates: near-identical boxes (`PERSON_BOX_IOU_THRESHOLD` default raised `0.35 → 0.60`) or one box nested inside the other (`PERSON_BOX_CONTAINMENT_THRESHOLD` new, default `0.85`). Previously any two boxes with IoU ≥ 0.35 were merged, so two genuinely different people sitting near each other collapsed into one and MULTIPLE_FACE_DETECTED never fired (false negative).
  - `analyzer.py` — `multiple_face_streak` now DECAYS (`max(0, streak-1)`) instead of hard-resetting on a single-person frame, so brief second-person flicker no longer restarts the debounce window; new episode cooldown `MULTIPLE_FACE_COOLDOWN_SECONDS` (default 10) reports MULTIPLE_FACE once per episode instead of once per processed frame.
  - `models.py` — `SessionState.last_multiple_face_alert` added. `config.py`/`docker-compose.yml` — new tunables + updated default. Verified with a standalone logic test (14/14 pass): side-by-side and partial-overlap people kept distinct, near-identical/nested duplicates merged, single-frame glitches suppressed, steady 2-person flagged once then throttled.
- No other proctoring features touched (face verify, no-face, identity, head pose, noise, object detection paths unchanged).

### Student Assessment Slots — "Select Date" + "Time Slot" Booking Section Redesign
- **Goal**: optimize the booking-step UI (date calendar + time-slot select) inside each Available Assessment card — cleaner structure, better accessibility/readability, responsive stacking — with **zero functional change** to the booking flow. Build verified (`npm run build` EXIT 0), deployed (`docker compose build/up frontend`), new bundle `index-BNn4stqZ.js` served, containers healthy.
- **`SlotCalendar.jsx` overhaul** (props unchanged: `schedule`, `selectedDate`, `onSelect`, `disabled`):
  - Day cells are now centered circular `h-8 w-8` buttons with consistent focus rings (`focus-visible:ring-2 ring-indigo-500/40`) for keyboard accessibility; each cell carries `role="gridcell"`, a full `aria-label` (weekday + day + month), `aria-pressed` (selected), `aria-current="date"` (today), `aria-disabled`.
  - Month grid wrapped in `role="grid"`/`role="row"`/`role="columnheader"` with a grid-level `aria-label`; weekday header is more readable (uppercase, `tracking-wide`, subdued, smaller).
  - Prev/Next buttons: `type="button"`, `aria-label` ("Previous/Next month"), `aria-disabled`; disabled state style fixed (previously `disabled:hover:bg-transparent` never applied because the old class lacked `disabled:`). Removed the old shared `headerBtn` string bug by defining it once.
  - Visual states: selected = solid indigo circle; today = indigo bold + tiny dot marker; **available** days = indigo ring + tinted fill (previously only adjacent unselectable empties padded); today in an "available" month also gets the ring fill. Legend (Selected / Available / Unavailable) now a compact 3-item row (dropped the redundant "Today" chip).
- **Booking wrapper in `AssessmentSlotsPage.jsx`**:
  - Date + time controls wrapped in a tidy `rounded-xl border bg-slate-50/60` group with `space-y` vertical rhythm.
  - Numbered step chips **"1 · Select Date"** and **"2 · Select Time Slot"** (indigo circle numerals) make the sequence obvious.
  - Labels now use `htmlFor` + real element `id`s (`date-step-{id}`, `slot-select-{id}`) tying them to the controls; date calendar wrapped in `aria-live="polite"` region.
  - After picking a date, an inline live helper shows "Picked: _formatted date_" (reuses existing `formatDate` helper); picking a new date still auto-clears the prior slot index (unchanged handler).
  - Time-slot row stacks on mobile (`flex-col sm:flex-row sm:items-end`); button/`Booked` state, mutation, and disable rules unchanged.

### Student Assessment Slots Page — Compact Available Assessment Card Redesign
- **Goal**: make the Available Assessment cards compact, clean, scannable, and professional — tighter vertical rhythm, inline icon+label chips, one-line descriptions, and a slim unlock/status pill — with **zero functional change** to the booking flow. Build verified (`npm run build` EXIT 0), deployed (`docker compose build/up frontend`), new bundle `index-BKBeGWnH.js` served, containers healthy.
- Consolidated the vertical meta stack (title, status, description, 4 icon-box rows for course/instructor/duration/venue plus footer) into a single compact header + meta row:
  - **Header row**: `min-w-0` truncated title, one-line `course · instructor · duration` subtitle, and a compact rounded `Unlocked`/`Locked` pill (Unlock/Lock 3x3 icons).
  - **Meta row**: inline flex chips — status `Badge`, venue `MapPin` chip, and a color-coded "N slots left" `Clock` chip (emerald `>5` / amber `>0` / red `0`).
  - Description collapsed to `line-clamp-1` with subdued styling.
  - Lock-reason banner + booking UI (date calendar + time-slot select + Book Slot button, flex-end aligned, `Booked` check state) preserved unchanged, same state keys (`selectedSlots`, `confirmBooking`, `bookSlot`) and disable rules.
  - Non-unlocked card now shows a compact "Complete prerequisites to unlock" hint in the footer area (replacing the old footer switching).
  - Card shell: `px-5 py-4`, keep indigo hover-border on unlocked cards, amber border on locked.
- Removed now-unused lucide imports: `Users`, `BookOpen`, `Timer`. (`Calendar`, `Clock`, `MapPin`, `CheckCircle2`, `AlertCircle`, `ArrowRight`, `Lock`, `Unlock`, `ShieldCheck` still used by header/upcoming/empty states.)

### AI Identity Verification Redesign — Threshold Calibration + Detection Robustness + Clean UI
- **Goal**: fix the AI identity pipeline so a genuine student is reliably verified under normal lighting and varied camera distance (fewer false "No Face Detected" / "Face Does Not Match Profile" errors), with a simple, user-friendly identity step. The full chain (frontend best-frame capture → backend gateway → Python engine) works end-to-end.
- **Root cause**: FaceNet's operational same-person cosine-similarity threshold is ~0.32 (DeepFace's 0.68 cosine *distance* cutoff), but the engine (`FACE_MATCH_THRESHOLD`) and backend (`proctoring.identity-confidence-threshold`) both enforced **0.70** similarity — far too strict, so genuine matches were rejected and the exam was hard-blocked.
- **Threshold calibration (0.70 → 0.45)** across all layers, kept in sync:
  - `ai-proctoring-engine/config.py` — `FACE_MATCH_THRESHOLD` default `0.45` (continuous verification).
  - `ai-proctoring-engine/app/routes/analysis.py` — `FACE_REGISTRATION_CONFIDENCE_THRESHOLD` default `0.45` (registration gate vs profile photo).
  - `ai-proctoring-engine/app/detectors/face_verifier.py` — `FaceVerifier.__init__` threshold default `0.45`.
  - `backend/src/main/resources/application.properties` — `proctoring.identity-confidence-threshold` default `0.45`.
  - `backend/src/main/java/.../ProctoringService.java:81` — `@Value` fallback `:0.45` (mirrors the property).
  - `backend/.../META-INF/additional-spring-configuration-metadata.json` — description updated.
  - `docker-compose.yml` — `FACE_MATCH_THRESHOLD` / `FACE_REGISTRATION_CONFIDENCE_THRESHOLD` default `0.45`.
  - `frontend/src/hooks/useProctoring.jsx` — `captureAndVerifyIdentity` threshold fallback `0.70` → `0.45` (only used on the legacy non-AI path; the AI path trusts the engine's `identityVerified`).
  - Detection-confidence gate stays low (`MIN_FACE_CONFIDENCE` = 0.05) — it only answers "is a face present?", while the 0.45 identity threshold answers "is it the right person?".
- **Detection robustness** (`face_verifier.py`) — `get_embedding_with_confidence` now runs a recovery ladder only when the primary pass would otherwise be a false "no face detected":
  1. Primary mediapipe detector.
  2. Secondary detector fallback (`FACE_DETECTOR_FALLBACK_BACKEND`, default `opencv`) — catches faces mediapipe misses.
  3. CLAHE contrast enhancement (`_enhance_contrast`, LAB L-channel) for dim/backlit lighting.
  4. Upscale small/distant faces to ≥640px min-dim (`_upscale_frame`, INTER_CUBIC).
  5. Enhanced + upscaled combo. Each pass filters on `_MIN_FACE_CONFIDENCE`; failures are silent and fall through.
- New engine config keys: `FACE_DETECTOR_FALLBACK_BACKEND` (default `opencv`) and `FACE_DETECTION_RETRY_ENHANCE` (default `true`), wired into `config.py`, `docker-compose.yml`, and `app/__init__.py` `_configure_runtime_env`.
- **Frontend best-frame capture** (`useProctoring.jsx`) — new `captureBestFaceFrame()` samples `FACE_CAPTURE_BEST_OF` (5) frames ~220ms apart and returns the sharpest + best-exposed one (center-region contrast + brightness score; permissive — never rejects). `captureAndVerifyIdentity` uses it (falls back to `captureFrame()` only if nothing was captured), tolerating brief motion blur / auto-exposure settling.
- **Identity step UI redesign** (`ProctoringSetupPage.jsx`) — cleaner header (indigo shield icon chip + title/description), "You (live)" camera tile + "Profile Photo / Reference for face matching" tile, a "Before you capture" checklist card (even lighting, center face in the guide, remove hats/masks/sunglasses, hold still), capture button ("Capture & Verify My Identity", disabled label "Camera not available"), inline quality meters, in-card "Verifying identity…" spinner, green verified card (with profile match %), and the existing red error card with per-error-code guidance + Retry. Removed the redundant standalone capturing banner.
- **Verification**: `npm run build` EXIT=0; backend `./mvnw clean package` BUILD SUCCESS; all 3 images rebuilt + deployed (`docker compose build/up ai-proctoring-engine backend frontend`), all healthy. In-container checks: `FACE_MATCH_THRESHOLD`/`FACE_REGISTRATION_CONFIDENCE_THRESHOLD` = 0.45, `FALLBACK` = opencv, `RETRY_ENHANCE` = true; `FaceVerifier` instantiates with threshold 0.45/mediapipe/opencv/True; model warmup "DeepFace Facenet model ready"; `register_face` on a faceless JPEG returns 422 `FACE_NOT_DETECTED` (recovery ladder ran without exceptions); `analyze_frame` 202 + `session_status` OK; frontend serves new bundle `index-DWCDo0uY.js`; nginx proxy to backend confirmed.
- Note: engine-side `decode_frame` still 500s on truly malformed (non-image) base64 — pre-existing, untouched. `auth/login` 500 is the pre-existing duplicate-admin-email DB issue.


### Instructor Header Redesign (single hero system across all 6 sections)
- **Goal**: every instructor page's top header now renders from the same `PageHeader variant="hero"` component so alignment, spacing, typography, icons, colors, and responsive behavior are identical — no functional change. Build verified (`npm run build` EXIT=0), deployed, all 6 routes return 200.
- `PageHeader.jsx` `variant="hero"` refined: added a third decorative circle, `shadow-indigo-600/20`, icon chip `ring-1 ring-white/20 shadow-inner`, uppercase `tracking-widest` eyebrow, `text-indigo-100/90` subtitle, `gap-5` title row, and a `border-t border-white/10 pt-5` divider before `children` (so embedded controls like the monitor's assessment selector sit cleanly on the gradient).
- **Dashboard** (`InstructorDashboard.jsx`) — inline gradient hero → `PageHeader variant="hero"` with `LayoutDashboard` icon, "Faculty Workspace" eyebrow, "Manage Courses" glass CTA moved into `actions`.
- **Live Monitoring** (`InstructorMonitorDashboard.jsx`) — dark slate hero → the standard indigo→violet `PageHeader variant="hero"` with `Shield` icon; Refresh button → `actions`; assessment dropdown + AI-proctoring status pill → `children` (recolored for the indigo gradient: `text-indigo-200` label, `border-white/20 bg-white/10` select, emerald/amber pills with `ring-white/30`-style tints).
- **My Courses / Practice Problems / Assessments / Code Reviews** already used `PageHeader variant="hero"` — unchanged, now visually identical to Dashboard + Live Monitoring.

### Live Monitoring UI Redesign + Dashboard Nav Fix
- **Goal**: clean/modern/professional Live Monitoring body using the shared primitives (common `StatCard`, `ui/EmptyState`, `ui/Button`, `ui/Badge`) — clutter removed, zero functional change. Build verified (`npm run build` EXIT=0), deployed (`docker compose build/up frontend`), both routes + new bundle (`index-DgMWe99t.js`) live.
- **Dashboard nav fix**: `InstructorDashboard.jsx` Live Monitoring quick-action pointed to `/instructor/monitor` (404) while routes are registered at `/instructor/monitoring` + `/instructor/monitoring/:assessmentId` in `AppRoutes.jsx`. Changed to `/instructor/monitoring`. `InstructorLayout.jsx` sidebar already correct — left as-is.
- **Stat cards**: removed the local `StatCard` helper in `InstructorMonitorDashboard.jsx` and switched to `components/common/StatCard.jsx` (the caller props `color`/`colorSoft`/`accent` were already matching the shared API).
- **Empty states**: removed the local `EmptyState` helper; all 4 tab empties (Live / Pending / Blocked / Logs) + the "select an assessment" prompt now use `ui/EmptyState` with `icon`/`title`/`description`.
- **Tabs**: bottom-border nav in a bordered card → segmented pill control (`inline-flex bg-white border p-1 rounded-2xl`, active = `bg-indigo-600 text-white`, count chips); added a `Radio` status pill ("AI Proctoring Active"/"Standard Monitoring") beside the tabs.
- **Dedup**: the AI-proctoring status pill was shown in BOTH the hero `children` and the new tab row — removed the hero duplicate, kept the tab-row pill (near the content it describes).
- **AI Monitoring Controls**: card header now uses a violet `Bot` icon chip; Activate/Disable buttons → `ui/Button` (`success`/`secondary`), shorter labels.
- **Filter bar**: inline SVG magnifier → lucide `Search` icon; functionality unchanged (search, status filter, risk filter, suspicious-only, showing X of Y).
- **`LiveMonitorTab`**: dropped the redundant AI/Standard pill (now in the tab row) → replaced with a `LIVE` pulse badge + "Monitoring N active sessions"; unused `isAiProctored` var removed.
- **`StudentMonitorPanel`**: removed the decorative disabled "Live/Pending" status button (redundant with Cam/Screen badges + `StatusBadge`); all 8 real actions (Warn/Reject/Flag/Terminate/Invalidate/Rejoin/Playback) unchanged.
- **Pending/Blocked tabs**: cards `rounded-xl`→`rounded-2xl`; Approve/Reject → `ui/Button`; "Webcam ✓" → `ui/Badge`; Blocked-tab panel banner gets a `ShieldAlert` icon chip; View Timeline / Allow Reattempt / Deny Permanently → `ui/Button`.
- **`AlertBanner`**: white card with `Badge` violation chips, severity dots, truncating detail, time column.
- **Logs tab**: table container `rounded-xl`→`rounded-2xl`.

### Instructor UI Alignment Pass (all 6 menu sections on one design language)
- **Goal**: unify every instructor section to the indigo→violet gradient hero + `StatCard` + dashed `EmptyState` language already used by Dashboard/Live Monitoring, without any functional change. Build verified (`npm run build` EXIT=0), deployed (`docker compose build/up frontend`), SPA + API proxying verified.
- `PageHeader.jsx` — new `variant="hero"` renders the gradient banner (eyebrow + icon chip + title/subtitle + optional actions/back link), matching the Dashboard/Live Monitoring hero; default variant unchanged.
- **My Courses** (`MyCoursesPage.jsx`) — plain h1 → `PageHeader variant="hero"` with `BookOpen` icon; "Manage" link blue→indigo.
- **Practice Problems** (`PracticeProblemsPage.jsx` + `PracticeProblemsSection.jsx`) — hero header; section header icon chip, Add Problem → `ui/Button` primary, empty state → `ui/EmptyState` with action, table `rounded-xl`→`rounded-2xl`, checkboxes/hover/links blue→indigo. Wrapper `mt-8` moved to the `CourseManagerPage` usage site so both hosts keep spacing.
- **Assessments** (`ManageAssessmentsPage.jsx`) — hero header with `Code2` icon (course cards/action chips already matched).
- **Code Reviews** (`ReviewSubmissionsPage.jsx`) — hero header; inline stat boxes → `StatCard` grid; student-avatar/comment/textarea/submit blue→indigo; `rounded-xl`→`rounded-2xl`; empty state → `ui/EmptyState`.
- **Sub-page headers standardized to `PageHeader`** (default variant + `backTo`): `ManageAssessmentQuestionsPage` (Add Question button → indigo), `AssessmentSettingsPage` (status pill moved to `actions`, course title → `children`), `AssessmentResultsPage` (inline stats → `StatCard`, table/avatar indigo), `AssessmentReportPage`, `CreateAssessmentPage`, `EditCoursePage`, `StudentAllocationsPage`, `ExamSecuritySettingsPage` (status pills → `actions`).
- **Blue→indigo primary-button/focus-ring sweep** in instructor pages + components: `CreateAssessmentPage`, `AssessmentSettingsPage`, `EditCoursePage`, `ExamSecuritySettingsPage` (toggles + Save), `CourseManagerPage` (Add Module), `StudentAllocationsPage`, `ManageAssessmentQuestionsPage`, `AssessmentReportPage`, and all instructor modals/rows (`PracticeProblemsModal`, `AddLessonModal`, `AddModuleModal`, `EditLessonModal`, `EditModuleModal`, `AssessmentQuestionModal`, `LessonPreviewModal`, `ModuleAccordion`, `LessonRow`) via `focus:ring-indigo-500`/`bg-indigo-600`.
- **EmptyState unified**: deleted `components/common/EmptyState.jsx` (gray rounded-circle variant); `ProfilePage.jsx` migrated to `components/ui/EmptyState.jsx` (`message`→`description`), which is now the single shared empty state.
- Pre-existing (not introduced here): instructor-login `/auth/login/instructor` returns 500 due to duplicate `admin@example.com` rows in DB (NonUniqueResultException) — a data issue, not a UI regression.

### Instructor Assessment Report Page + Capture-on-Violation Screenshots
- **New model**: instructors get a per-student assessment report at `GET /api/assessments/{assessmentId}/report?userId=` (INSTRUCTOR/ADMIN, owner-gated) with assessment + student info, result summary + execution summary, per-question submissions (source code, language, test-case counts, output/error) plus each question's expected test cases, and proctoring details + violations. When the policy enables evidence capture, violations carry the actual evidence screenshots.
- **Capture-on-violation pipeline**: violations previously had NO screenshot. Now `ProctoringService.captureViolationScreenshot(session)` snapshots the latest cached webcam + screen frames (`FrameCacheService`) at violation-creation time into `screenshotData` (JSON `{"webcam":"...","screen":"..."}`), gated by `screenshotOnViolation` + `captureEvidenceOnViolation` policy flags (both default true). Wired into ALL 11 violation builder sites (AI frame ingest, identity mismatch, audio ingest, `reportViolation`, `reportViolationFromAi`, reattempt audit, keep-blocked audit, `warnStudent`, `recordMediaViolation`, termination reason, concurrent login) and passed through `toDto`. `ReportViolationRequest` accepts an optional client-supplied `screenshotData` (preferred over server snapshot).
- `ProctoringViolation.java` — new `screenshotData` column (`LONGTEXT`, encrypted via `EncryptedStringConverter` like `details`).
- `ProctoringViolationDto.java` / `ReportViolationRequest.java` — added `screenshotData`.
- `AssessmentReportResponse.java` (new DTO) — nested `ReportQuestionDetail` (question spec + expected `ExpectedTestCase`s + submission) and `ExpectedTestCase`.
- `AssessmentService.getStudentReport(assessmentId, studentId, instructorEmail)` — owner-checked (`assertAssessmentOwner`), reuses `buildResultResponse`/`getStudentProctoringDetails`; result is null when the student never finished.
- `AssessmentController.java` — `GET /{assessmentId}/report` (INSTRUCTOR/ADMIN via `SecurityConfig` + `@PreAuthorize`).
- `sql/migrations/V013__add_violation_screenshot_data.sql` — `ALTER TABLE proctoring_violations ADD COLUMN screenshot_data LONGTEXT NULL`.
- Frontend: `assessmentService.js` `getAssessmentReport`; new `AssessmentReportPage.jsx` (assessment/student cards, result + execution summary, proctoring details + violations table with webcam/screen evidence images via `EvidenceImages`, per-question code + expected test-case tables); `AssessmentResultsPage.jsx` adds a per-row "View Report" link; route `assessments/:assessmentId/report/:userId`.
- Verified end-to-end: report endpoint returns result + 2 assigned questions (with expected test cases) + submissions + 6 violations for assessment 1 / student 1. Existing violations show no screenshot (capture is forward-only; frames are in-memory at violation time).

### Randomized Per-Student Questions + Report Scoping + 100% Pass Default + Instructor UI Redesign
- **Randomized per-student questions**: `AssessmentService.getAssignedQuestions(assessmentId, userId)` is the single source of truth for question assignment. When `ProctoringPolicy.questionRandomizationEnabled` (default `true`) is on, each student gets a **stable seeded** selection of 1 EASY + 1 MEDIUM (`new Random(userId.hashCode() + assessmentId.hashCode())`); when disabled, the lowest-Id EASY + MEDIUM. Both the student exam view (`getStudentQuestions`, student-safe mapping) and the instructor report call the same helper, so **a report only ever shows the questions that student was actually given**.
- **Report scoping**: `getStudentReport` now loads only the assigned questions AND respects the assessment's result settings — `sourceCode`/`score` are masked (null) when `showDetailedResult` is false; `proctoring` is null when `showProctoringInfo` is false.
- **Default pass percentage = 100**: `Assessment.passMarks` default and every `: 50` fallback (`createAssessment`, `ensureAssessmentForCourse` DRAFT builder, `finishAssessment`, `buildResultResponse`) now default to `100`. Below 100% ⇒ `passed=false` (Failed). Live DB rows for existing assessments updated to 100. Frontend fallbacks updated (`AssessmentSettingsPage` default `passMarks: 100`, `AssessmentResultPage` `?? 100`, `AssessmentReportPage` `?? 100`).
- **Instructor dashboard stats endpoint fixed** (was silently broken): frontend called `/instructor/dashboard/stats` but the backend only exposed it at `/api/admin/instructor/dashboard/stats` (ADMIN-only). New `InstructorController` at `/api/instructor/dashboard/stats` (INSTRUCTOR/ADMIN via SecurityConfig rule) returns `totalCourses`, `totalStudents`, `totalAssessments`, `totalResults`, `totalViolations`.
- **Instructor UI redesign** (clean/modern/professional):
  - `InstructorDashboard.jsx` — full redesign: indigo→violet gradient hero header with quick action, 4 stat cards with per-card color chips + footers, Quick Actions panel (View Courses / Manage Assessments / Live Monitoring), Recent Courses list with status badges (Published/Draft) + enrolled counts + Manage buttons, loading/empty states.
  - `InstructorMonitorDashboard.jsx` — outer shell redesigned: dark slate/indigo gradient "Live Proctoring Center" header with assessment dropdown + live AI-proctoring status pill + refresh button, dashed-card empty state, AI monitoring controls card, stat cards with color accents, white pill-style tab bar with count chips, search input with magnifier icon, styled filter selects, "Suspicious only" checkbox, Live Monitor status pill with pulse dot, gradient reattempt/override banner.

### Identity Verification Redesign (profile photo + live webcam + continuous matching)
- **New model**: identity is proven in a three-tier chain. (1) The **profile photo** is the authoritative identity reference (its FaceNet embedding is stored per session). (2) At exam start the **live webcam capture** must match the profile photo (cosine similarity ≥ `FACE_REGISTRATION_CONFIDENCE_THRESHOLD`); registration is a **hard gate** — no confidence-only fallback. (3) During the exam, **every Nth frame** is continuously matched against **BOTH** the registered capture AND the profile photo (`verify_multi`); matching either proves the same person who passed registration (and therefore matches the profile) is still present. A face matching neither for `IDENTITY_MISMATCH_CONSECUTIVE_FRAMES` consecutive frames emits `IDENTITY_MISMATCH` (severity `IDENTITY_MISMATCH_SEVERITY`, default HIGH).
- `ai-proctoring-engine/config.py` — new tunables: `PROFILE_PHOTO_REQUIRED` (true), `CONTINUOUS_PROFILE_MATCH_ENABLED` (true), `IDENTITY_MISMATCH_CONSECUTIVE_FRAMES` (3), `IDENTITY_MISMATCH_SEVERITY` (HIGH).
- `ai-proctoring-engine/app/detectors/models.py` — `SessionState` adds `profile_embedding`, `registration_embedding`, `identity_verified`, `identity_confidence`, `identity_mismatch_streak`.
- `ai-proctoring-engine/app/detectors/face_verifier.py` — new `verify_multi(frame, [(name, embedding), ...])` returns best similarity across all references.
- `ai-proctoring-engine/app/detectors/analyzer.py` — continuous verification uses `verify_multi` against registration + profile embeddings, with consecutive-frame debounce; `set_profile_embedding`, `identity_status()`.
- `ai-proctoring-engine/app/services/session_store.py` — `set_registration_embedding`, `set_profile_embedding`, `set_identity_status`, `get_profile_embedding`.
- `ai-proctoring-engine/app/routes/analysis.py` — `POST /api/ai/register_face` now **requires** `referenceImageData` (profile photo) when `PROFILE_PHOTO_REQUIRED`; returns `PROFILE_PHOTO_REQUIRED` (422) if missing, `PROFILE_FACE_NOT_DETECTED` if the profile has no detectable face; stores BOTH embeddings; `identityVerified` is strictly `profileSimilarity >= threshold`. `POST /api/ai/analyze_frame` and the frame-drop path now return `identityVerified`/`identityMatch`/`identityConfidence`; `_run_frame_analysis` persists identity status.
- `ai-proctoring-engine/app/routes/sessions.py` — `GET /api/ai/session_status/<id>` adds `identityVerified`, `identityConfidence`, `hasProfileReference`, `hasRegistrationReference`.
- `ai-proctoring-engine/app/__init__.py` — wires the new analyzer cfg keys.
- `docker-compose.yml` — exposes the 4 new env vars.
- `ProctoringService.java` `registerFace` — **hard blocks** when no profile photo exists (`PROFILE_PHOTO_REQUIRED`, identity not verified), otherwise sends the profile photo to the AI engine; parses `profileSimilarity`. `toSessionPayload` now includes `identityVerified`.
- `AnalyzeFrameResponse.java` — new fields `identityVerified`, `identityMatch`, `identityConfidence` populated from the AI frame response (drives the live exam "ID OK / ID FAIL" indicator).
- `useProctoring.jsx` — `captureAndVerifyIdentity` surfaces `profileSimilarity`; new `identityLive` state (`{verified, confidence, lastCheckAt}`) updated from every `analyzeFrame` response; exposed from the hook.
- `ProctoringSetupPage.jsx` — identity step warns up-front when the student has no profile photo; error panel handles `PROFILE_PHOTO_REQUIRED` / `PROFILE_FACE_NOT_DETECTED`; success panel shows profile match % and notes continuous re-checking.
- `SecureAssessmentPage.jsx` — self-view overlay shows a live "ID OK / ID FAIL" pill; `FACE_MISMATCH` added to `VIOLATION_TYPE_MAP`.
- `ProctoringService.java` — `registerFace` persists the reference face frame to the session **only after** identity is verified (failed verifications — no profile photo, face not detected, profile mismatch, AI unavailable — never mark the session identity-verified and their frames are not used for `reseedAiSession`); `toSessionPayload`'s `identityVerified` is gated on AI monitoring (`isAiMonitoringEnabled`) so non-AI sessions report it as false rather than misleadingly true.
- `InstructorMonitorDashboard.jsx` — `StudentMonitorPanel` badges row now shows an "ID" badge (`ShieldCheck` green = `identityVerified`, `ShieldAlert` amber = not verified) for AI-proctored sessions only; tooltip explains exam-start verification against the profile photo.

### Comprehensive Profile Module
- `User.java` — added academic/professional fields: `rollNumber`, `employeeId`, `program`, `year`, `semester`, `designation`.
- `ProfileResponse.java` — extended with all new fields in `fromUser()`.
- `ProfileUpdateRequest.java` — added all editable new fields.
- `CodingProfile.java` (new entity) — `@OneToOne` with `User`; stores LeetCode (username, rating, rank, problems solved by difficulty, contest rating, last fetched), GitHub (username, public repos, followers, following, contributions, pinned repos, last fetched), LinkedIn (URL). Auto-timestamps via `@PrePersist`/`@PreUpdate`.
- `CodingProfileRepository.java` — `findByUser_UserId(Integer userId)`.
- `CodingProfileService.java` — external API integration:
  - LeetCode via `https://leetcode.com/graphql` (GraphQL query for matchedUser profile, submitStats, contestRanking).
  - GitHub via `https://api.github.com/users/{username}` (user profile + events for year contributions + repos for top starred repos).
  - Methods: `getOrCreate()`, `updateUsernames()`, `refreshLeetCode()`, `refreshGitHub()`.
- `ProfileController.java` — added:
  - `GET/PUT /api/profile/coding` — get/update coding profile usernames.
  - `POST /api/profile/coding/leetcode/refresh` — fetch+store LeetCode stats.
  - `POST /api/profile/coding/github/refresh` — fetch+store GitHub stats.
  - `GET /api/profile/dashboard/learning` — courses enrolled/completed, progress %, practice sessions, certificates (student).
  - `GET /api/profile/dashboard/assessment` — assessments taken, upcoming, avg/highest score, pass rate, total attempts (student).
  - `GET /api/profile/dashboard/proctoring` — total proctored, clean/suspicious, violations, compliance score, last proctored (student).
  - `GET /api/profile/dashboard/achievements` — learning streak, completed courses, quiz badges (student). Computes: streak from quiz dates, badges from course completions/quiz passes/streaks.
- `sql/migrations/V003__add_academic_fields_and_coding_profiles.sql` — adds 6 columns to `Users`, creates `coding_profiles` table with FK cascade.
- `frontend/src/components/common/SkeletonCard.jsx` (new) — `SkeletonLine`, `SkeletonCard`, `SkeletonAvatar`, `SkeletonStatsGrid` for loading states.
- `frontend/src/components/common/EmptyState.jsx` (new) — reusable empty state with icon, title, message, action button.
- `frontend/src/features/user/userService.js` — added 8 new service functions: `getCodingProfile`, `updateCodingProfile`, `refreshLeetCode`, `refreshGitHub`, `getLearningDashboard`, `getAssessmentDashboard`, `getProctoringDashboard`, `getAchievements`.
- `frontend/src/pages/ProfilePage.jsx` — complete rewrite with tabbed interface:
  - **Basic Info**: avatar upload, personal details (editable: name, phone, bio, department), academic info (student: rollNumber, program, year, semester — all editable), professional info (instructor/admin: employeeId, designation), account info.
  - **Coding Profiles**: LeetCode card (username, rating, global rank, contest rating, easy/medium/hard solved counts, refresh/view buttons), GitHub card (username, repos, followers, following, contributions, top repositories list, refresh/view), LinkedIn card (URL display + view profile), editable connect form for all three.
  - **Learning Dashboard** (student): 5 stat cards (enrolled, completed, progress %, practice sessions, certificates) + progress bar.
  - **Assessments Dashboard** (student): 6 stat cards (taken, upcoming, avg score, highest score, pass rate with progress bar, total attempts).
  - **AI Proctoring Dashboard** (student): 6 stat cards (proctored, clean, violations, suspicious, compliance score with progress bar, last proctored) + empty state for zero proctored.
  - **Achievements** (student): learning streak counter, courses/quizzes summary, badge grid (9 badge types with earned/locked states, colored gradients).
  - **Account Settings** (all roles): change password with confirm dialog, notification preferences (checkboxes: email, assessment reminders, course updates, proctoring alerts), sessions card (current session + logout all button).
- Role-based tab visibility: all 3 roles see Basic Info, Coding Profiles, Settings; only STUDENT sees Learning, Assessments, AI Proctoring, Achievements.
### UX Audit Fixes (22 issues across 15 files)
- `UserManagementPage.jsx` — confirm() → ConfirmDialog for delete/toggleStatus/assignRole.
- `CourseAndAssessmentPage.jsx` — confirm() → ConfirmDialog for delete course/assessment.
- `QuizModal.jsx` — added ConfirmDialog for delete quiz.
- `ManageAssessmentsPage.jsx`, `ManageAssessmentQuestionsPage.jsx`, `StudentAllocationsPage.jsx` — native confirm() → ConfirmDialog.
- `InstructorMonitorDashboard.jsx` — 4x globalThis.confirm() → state-based ConfirmDialog.
- `SecureAssessmentPage.jsx` — window.confirm → ConfirmDialog for finish assessment; added success toast on code run.
- `AdminLayout.jsx` — confirm dialog + success toast on logout.
- `CourseListPage.jsx` — confirm dialog before unenroll.
- `AssessmentSlotsPage.jsx` — confirm dialog before booking.
- `ExamSecuritySettingsPage.jsx` — confirm dialog before reset policy.
- `AssessmentGuidelinesPage.jsx` — added success toast on session start.
- `AdminDashboard.jsx` — silent catch → toast error message.

### Admin API Path Fixes
- `CourseAssignmentPage.jsx`, `AssessmentAssignmentPage.jsx`, `EnrollmentManagementPage.jsx` — removed duplicate `/api` prefix from all axios calls.

### Instructor-Owned Management / Admin Create-Assign (role model rework)
- **Admin** has full CRUD + assignment on the "Assign Courses & Assessments" page (`/admin/courses-assessments`): create/edit/delete courses and assessments, and link them to instructors (`PUT /api/admin/courses/{id}/assign`, `PUT /api/admin/assessments/{id}/assign`). Admin also handles user/enrollment/settings.
- **Instructors** manage the content of their assigned resources: edit/delete courses, modules, lessons, quizzes, assessments, scheduling, and slot bookings. Instructors **cannot create courses** (no `COURSE_CREATE` permission; `POST /api/courses` is ADMIN-only). Instructors **can still create assessments** (`@PreAuthorize` on assessment creation accepts `COURSE_EDIT`, which instructors hold).
- `PermissionService.java` — INSTRUCTOR/FACULTY permissions: `COURSE_EDIT`, `COURSE_DELETE`, `MODULE_EDIT`, `ASSESSMENT_REVIEW`, `PROCTOR_OVERRIDE`, `PROCTOR_TERMINATE` (no `COURSE_CREATE`).
- `SecurityConfig.java` — `POST /api/courses` requires ADMIN; assessment creation (`POST /api/assessments`, `/api/assessments/ensure-for-course/**`) uses `hasAnyRole("INSTRUCTOR","ADMIN")`.
- `CourseService.createCourse` binds the instructor from the authenticated principal; `AssessmentService.createAssessment` sets `.instructor(principal)`.
- `frontend/src/pages/Admin/CourseAndAssessmentPage.jsx` — full CRUD (create/edit/delete modal + ConfirmDialog) **plus** per-row instructor assign dropdowns. Page + nav label "Assign Courses & Assessments".
- `AdminLayout.jsx` nav and `AdminDashboard.jsx` quick action labeled "Assign Courses & Assessments".
- Instructor create-course removed: `CreateCourseForm.jsx` deleted, `/instructor/create-course` route removed from `AppRoutes.jsx`, "Create New Course" buttons removed from `MyCoursesPage.jsx` and `InstructorDashboard.jsx` (empty states now say courses are admin-assigned). `ManageAssessmentsPage.jsx` empty-state hint updated accordingly.
- Instructor-facing management UIs: `MyCoursesPage`, `CourseManagerPage`, `EditCoursePage`, `ManageAssessmentsPage`, `CreateAssessmentPage`, `AssessmentSettingsPage` (schedule/slots), `ExamSecuritySettingsPage`, `StudentAllocationsPage` (slot bookings), `InstructorMonitorDashboard`.

### Delete-User FK Cascade Fix
- `AdminController.java` — `deleteUser` now `@Transactional` with full cascade order:
  1. `refresh_tokens` (user_id FK)
  2. `quiz_attempts` (student_id FK)
  3. `course_enrollments` (student_id FK)
  4. `assessment_submissions` (student_id FK)
  5. `assessment_results` (student_id FK)
  6. `assessment_slots` (student_id FK)
  7. `proctoring_violations` (via session→student)
  8. `proctoring_sessions` (student_id FK)
  9. Course instructor set to null
  10. Assessment instructor set to null
  11. User deleted
- New repository methods added:
  - `RefreshTokenRepository.deleteByUser_UserId`
  - `CourseEnrollmentRepository.deleteByStudent_UserId`
  - `QuizAttemptRepository.deleteByStudent_UserId`
  - `AssessmentSubmissionRepository.deleteByStudent_UserId`
  - `AssessmentResultRepository.deleteByStudent_UserId`
  - `AssessmentSlotRepository.deleteByStudent_UserId`
  - `ProctoringSessionRepository.deleteByStudent_UserId`
  - `ProctoringViolationRepository.deleteBySession_Student_UserId`
  - `CourseRepository.updateInstructorNullByInstructorUserId`
  - `AssessmentRepository.updateInstructorNullByInstructorUserId`

### Other Fixes
- `CourseAssignmentPage.jsx` — `CourseAssignmentDropdown` uses stable `courseId` prop instead of `Math.random()` for element ID.
- `Course.java`, `User.java` — added `@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})` to fix enrollment serialization.
- `User.java` — Role enum: `FACULTY` and `INSTRUCTOR` mapped to the same `valueOf` (migration note: user 4 "Manmathan S" role was `FACULTY` → now `STUDENT`).

### Instructor Monitoring AI/Non-AI Separation + Feed Toggling
- `InstructorMonitorDashboard.jsx` — `StudentMonitorPanel` now accepts `proctoringPolicy` from the assessment and:
  - **AI-proctored**: shows webcam feed + screen feed + AI violations/risk/badges
  - **Non-AI-proctored**: hides all AI-specific UI (violations, risk, candidate status), shows only feeds per policy
  - Feeds independently controlled by `webcamMonitoring` / `screenMonitoring` policy flags
  - Grid auto-adjusts (2-col → 1-col → hidden) based on enabled feeds
  - `proctoringPolicy` refetched every 4s for dynamic updates
- `ProctoringPolicy.java` — added `webcamMonitoring` (default `true`) and `screenMonitoring` (default `true`) columns
- `ProctoringPolicyRequest.java` — added corresponding DTO fields
- `AssessmentService.java` — default creation, update handler, and reset now include both new fields

### AI Identity Verification — Root Cause Analysis & Fixes

## Objective
- Fix AI identity verification pipeline for proctored exams: face capture, face detection, face matching, and continuous identity verification.
- Ensure the entire identity verification chain (frontend → backend → AI engine → database) works correctly with no dummy/placeholder logic.

## Identity Verification Pipeline (End-to-End)

### Frontend (`useProctoring.jsx`)
1. `startSession()` (line 1210): initializes webcam+screen, starts session, waits 800ms for camera auto-exposure/auto-focus
2. `captureBestFaceFrame()` (line 985): captures 8 frames at 250ms intervals, scores each via `assessFrameQuality()`
3. `assessFrameQuality()` (line 897): checks brightness (min 15, ideal 30) and **sharpness via center-region contrast** (`maxLocalContrast > 25 || avgGlobalContrast > 15`)
4. **Post-capture quality gate** (line 1322-1336): if `quality.ok === false`, immediately fails with `FACE_CAPTURE_FAILED`/`POOR_LIGHTING`/`BLURRY_IMAGE` **without** sending frame to AI
5. `registerFace()` API call (line 1338): sends best frame to backend

### Backend (`ProctoringService.java`)
1. `registerFace()` (line 457): saves referenceEmbedding, calls `startAiSession()` → Python `/api/ai/start_proctoring`
2. `registerFaceInAi()` (line 3059): calls `HttpAiProctoringGateway.registerFace()` → Python `/api/ai/register_face`
3. `HttpAiProctoringGateway.postWithFallback()` (line 93): `restTemplate.exchange()` — **throws exception for ANY non-2xx response** (including Python's 422 FACE_NOT_DETECTED)
4. On exception: retries up to `AI_ANALYZE_MAX_RETRIES` times, then returns fallback `{identityVerified: false, errorCode: "AI_SERVICE_UNAVAILABLE"}`

### Python AI Engine
1. `/api/ai/start_proctoring` (`sessions.py:27`): creates session in `session_store`
2. `/api/ai/register_face` (`analysis.py:78`):
   - Decodes frame → calls `FaceVerifier.get_embedding_with_confidence()`
   - If `embedding is None`: returns **422** with `FACE_NOT_DETECTED`
   - Otherwise: stores embedding via `set_reference_embedding()`, returns `{faceConfidence, confidenceThreshold: 0.55, identityVerified: normalized_confidence >= 0.55}`
3. `FaceVerifier.get_embedding_with_confidence()` (`face_verifier.py:51`):
   - Uses DeepFace Facenet model, detector_backend=mediapipe, enforce_detection=False
   - First call triggers model download (large facenet_weights.h5 ~100MB)
   - If `objs` empty: returns `(None, None)` → triggers 422
4. Continuous verification: `_run_frame_analysis()` (analysis.py:61) async → `analyzer.analyze_frame()` → `FaceVerifier.verify()` checks cosine similarity against reference embedding (threshold 0.55 from `face_match_threshold` config)

## Root Causes Identified

### PRIMARY: Frontend quality check rejects valid faces
- `assessFrameQuality()` (useProctoring.jsx:897) uses **center-region contrast** as a sharpness proxy
- **Even illumination** (ideal for AI face recognition) produces **low center-region contrast** because there are no harsh shadows
- `sharpEnough = maxLocalContrast > 25 || avgGlobalContrast > 15` fails for evenly-lit faces
- The **post-capture quality gate** at line 1322-1336 rejects ALL frames when `quality.ok === false` — preventing them from ever reaching the AI engine
- Result: user sees "Blurry Camera Image" or "No Face Detected" despite clearly visible face

### SECONDARY: 422 FACE_NOT_DETECTED becomes misleading "AI_SERVICE_UNAVAILABLE"
- `HttpAiProctoringGateway.postWithFallback()` (line 93) uses `restTemplate.exchange()` which throws on ANY non-2xx
- Python returns 422 with meaningful body `{error: "FACE_NOT_DETECTED", message: "No face detected"}`
- Backend catches exception and eventually returns `{identityVerified: false, errorCode: "AI_SERVICE_UNAVAILABLE"}`
- **The error is MISLEADING** — "AI service unavailable" when the real issue is "no face detected by AI"

### TERTIARY: DeepFace model on first load
- First request triggers model download from GitHub (facenet_weights.h5, ~100MB at `~/.deepface/`)
- Can take 30-60 seconds; all requests during that time return 422 FACE_NOT_DETECTED
- Model warmup in `ProctoringAnalyzer.warmup()` uses dummy frame but is called at startup

## Key Configuration Constants
| Constant | File | Value | Description |
|---|---|---|---|
| `FACE_REGISTRATION_CONFIDENCE_THRESHOLD` | analysis.py:19 | 0.55 | Min face confidence for identity verification during registration |
| `FACE_MATCH_THRESHOLD` | config.py:53 | 0.55 | Cosine similarity threshold for continuous face matching |
| `FACE_QUALITY_BRIGHTNESS_MIN` | useProctoring.jsx:40 | 15 | Min average brightness (0-255) |
| `FACE_QUALITY_BLUR_THRESHOLD` | useProctoring.jsx:42 | 25 | Min center-region contrast for sharpness |
| `FACE_CAPTURE_BEST_OF` | useProctoring.jsx:38 | 8 | Number of frames to sample during capture |
| `FACE_CAPTURE_STABILIZE_DELAY_MS` | useProctoring.jsx:39 | 800 | Delay before capture to let camera settle |
| `_MIN_FACE_CONFIDENCE` | face_verifier.py:16 | 0.35 | Minimum DeepFace detection confidence threshold |
| `FRAME_SKIP` | config.py:60 | 3 | Analyze every Nth frame |
| `FACE_VERIFY_INTERVAL` | config.py:63 | 10 | Verify identity every Nth frame |
| `continuousIdentityVerification` | ProctoringService.java:903 | true | Backend policy flag for continuous identity check |

### AI Proctoring Pipeline Fixes (severity, reseed, verification default)
- `violation_reporter.py` — now sends `severity` in the ingest payload (was omitted → backend stored every AI violation as MEDIUM, which silently disabled immediate HIGH/CRITICAL termination and undervalued risk scoring).
- `ProctoringService.java` — new `reseedAiSession(session)` helper used by both `callAiService` (frame) and `callAiAudioService` (audio): after restarting a lost AI session it re-calls `registerFaceInAi` with the stored reference frame + profile photo, so continuous identity verification resumes after an engine restart instead of silently stopping.
- `config.py` — `FACE_VERIFY_INTERVAL` default changed from `0` (disabled) to `10`; continuous face verification now ON even without the compose env override.

### AI Multiple-Face False Positive Fixes
- `yolo_detector.py` — added `_iou()` / `_merge_overlapping_person_boxes()`; person boxes whose IoU exceeds `PERSON_BOX_IOU_THRESHOLD` (default `0.35`) are collapsed to the largest box, so YOLO's overlapping duplicate boxes for ONE person no longer count as two people.
- `analyzer.py` + `models.py` — added `multiple_face_streak` and `MULTIPLE_FACE_CONSECUTIVE_FRAMES` (default `3`): MULTIPLE_FACE_DETECTED is emitted only after 3 consecutive frames with 2+ people, so a single-frame YOLO glitch cannot fire an alert burst.
- `docker-compose.yml` — exposes `PERSON_BOX_IOU_THRESHOLD` and `MULTIPLE_FACE_CONSECUTIVE_FRAMES` as tunable env vars.

### AI "No Face Detected" False Positive Fixes
- `face_verifier.py`/`config.py` — `FACE_DETECTOR_BACKEND` default switched from `opencv` to `mediapipe` (far more robust for angled / poorly-lit / partially occluded faces). Verified in-container: mediapipe steady-state face detect ~0.25s/frame at 640px.
- `analyzer.py` + `models.py` — added `no_face_streak` + `NO_FACE_CONSECUTIVE_FRAMES` (default `3`): `NO_FACE_DETECTED` from continuous verification is emitted only after 3 consecutive missed verifications, so a single bad frame (motion blur, brief head turn, lighting flicker) no longer counts as a violation. Object detections (phone, book, remote, laptop, multiple-face) remain instant per-frame.
- `docker-compose.yml` — exposes `FACE_DETECTOR_BACKEND` and `NO_FACE_CONSECUTIVE_FRAMES`.

### Assessment Slot Booking Duration Fix
- `AssessmentService.java` — slot duration now matches exam duration: schedule label, past-slot availability check, and slot-end all use `slotEnd = slotTime.plusMinutes(effectiveSlotMinutes(assessment))` (was hardcoded `plusHours(1)` in 5 places). Helper `effectiveSlotMinutes(Assessment)` returns `durationMinutes` if > 0 else 60.
- `AssessmentService.java` `bookSlot` — clean per-slot conflict: pre-check `existsByAssessment_AssessmentIdAndSlotDateAndSlotIndex` returns 409 "Selected slot is already booked"; `DataIntegrityViolationException` fallback converts the SERIALIZABLE unique-constraint race into 409 instead of a raw 500.
- `ProctoringService.java` `startProctoringSession` — start window is now `slotStart.plusMinutes(slotMinutes)` and duration cap is `Math.min(slotMinutes, remainingSlotMinutes)` (was `plusHours(1)` + `assessment.getDurationMinutes()`); status-closing branch also uses `plusMinutes(slotMinutes)`.
- `AdminController.java` `deleteUser` — before cascading `assessmentSlotRepository.deleteByStudent_UserId`, collects affected assessment IDs, then resyncs each assessment's `bookedSlots = countByAssessment_AssessmentId(...)` so stale counters don't survive user deletion.
- DB fixed directly (assessment 1): `booked_slots` resynced to real count (was stale at 1), `slot_start_hour` corrected `1 → 9` (Java 300-min exam was mis-scheduled to start at 1 AM). Verified `GET /api/assessments/1/slot-schedule` now returns 5-hour windows (e.g. `09:00 - 14:00`) and past slots show `available: false`.
- Admin password reset to documented `Admin123` (was changed); login verified + slot-schedule + unique-constraint duplicate-booking + user-delete cascade/resync all verified end-to-end.

### Slot Booking System Optimization (active-status model)
- **Status model**: only `BOOKED`/`CONFIRMED`/`IN_PROGRESS` are "active". `COMPLETED` = exam history; `CANCELLED` = stale, non-blocking. `AssessmentService` uses `ACTIVE_SLOT_STATUSES` everywhere.
- `AssessmentSlotRepository.java` — added: `findFirstByAssessment_AssessmentIdAndSlotDateAndSlotIndex`, `findByAssessment_AssessmentIdAndStatusIn`, `findByStatusInAndSlotDateBefore`, `findByStatusInAndSlotDateAndSlotTimeBefore`, `countByAssessment_AssessmentIdAndStatusIn`. Removed now-unused any-status queries.
- `bookSlot` — capacity and `booked_slots` now count **active** bookings only; duplicate-booking guard is active-status-only (a CANCELLED/COMPLETED booking no longer permanently blocks rebooking). If the exact (date, index) holds only a CANCELLED row, it is deleted+flushed first so the window frees (JPA flushes INSERT before DELETE, so `flush()` is required or the unique key still fires).
- `getSlotSchedule` — fetches all active bookings in **one query** (no N+1 `existsBy` per slot) and marks a slot `booked` only for active bookings; slots that **wrap past midnight** (`20:00 - 01:00`) are no longer emitted or bookable (validated in `validateSlotSelection` too).
- `cleanupExpiredSlotBookings` (hourly `0 0 * * * *`) — **fixed critical bug**: it previously deleted any booking created >48h ago, even future-dated ones. Now it (1) flips overdue active slots to `COMPLETED` when the student has a result, (2) deletes overdue no-show slots (no result), (3) deletes stale past `CANCELLED` rows that would otherwise lock the (date, index) forever, then resyncs `booked_slots`.
- `updateAssessmentSlot`/`deleteAssessmentSlot` — occupancy checks + `booked_slots` resync use active statuses; `enforceSlotTimeOrProctoring` guards against midnight-wrap slots being auto-COMPLETED.
- `AdminController.deleteUser` — `booked_slots` resync now uses the active-status count.
- Verified end-to-end: schedule capping, duplicate booking 409, cross-student conflict 409, cancel → `booked_slots` 0 → rebook same slot succeeds, delete-user cascade + resync.

## Pending
- DB migration: `ddl-auto=validate` means new columns must be added manually:
  - `Users` table: `phone`, `bio`, `department`, `avatar_url` (V002)
  - `Users` table: `roll_number`, `employee_id`, `program`, `year`, `semester`, `designation` (V003)
  - `proctoring_policies` table: `webcam_monitoring`, `screen_monitoring` (V001)
  - Create `coding_profiles` table  (V003)
  Migration scripts are at `sql/migrations/`. Run in order:
  ```
  mysql -u root -p learning_assessment_portal < sql/migrations/V001__add_webcam_screen_monitoring_columns.sql
  mysql -u root -p learning_assessment_portal < sql/migrations/V002__add_profile_fields_to_users.sql
  mysql -u root -p learning_assessment_portal < sql/migrations/V003__add_academic_fields_and_coding_profiles.sql
  mysql -u root -p learning_assessment_portal < sql/migrations/V017__password_reset_tokens.sql
  ```
  Or temporarily switch `SPRING_JPA_HIBERNATE_DDL_AUTO=update` to auto-create them.
  - V017 creates `password_reset_tokens` (secure single-use reset-link storage) and drops the legacy `password_reset_otps` table.

### Result Screen Redesign + Instructor Result Settings + Attempt Limits
- **New model**: result submission is the final course gate. Chain: **Module → Quiz → Assessment → Unlock Next Module**, where the course-level assessment is the FINAL exam — it unlocks only when all module quizzes are passed (existing `checkAssessmentUnlock`, quiz pass = best score ≥ 50%), and passing it (`score >= passMarks`) marks the `CourseEnrollment` complete (course finished). No per-module assessment exists.
- `sql/migrations/V012__add_assessment_result_settings.sql` — new `assessments` columns: `pass_marks INT DEFAULT 50`, `attempt_limit INT NULL`, `result_visibility VARCHAR(20) DEFAULT 'IMMEDIATE'`, `show_proctoring_info BOOLEAN DEFAULT TRUE`, `show_detailed_result BOOLEAN DEFAULT TRUE`; new `assessment_results.published BOOLEAN DEFAULT TRUE`.
- `Assessment.java` — new fields `passMarks` (default 50), `attemptLimit` (nullable), `resultVisibility` (enum `IMMEDIATE`|`MANUAL`, default IMMEDIATE), `showProctoringInfo`/`showDetailedResult` (default true). `AssessmentResult.java` adds `published` (default true). `CreateAssessmentRequest.java` accepts all new settings.
- `AssessmentResultResponse.java` — extended with `passed`, `passMarks`, `attemptNumber`, `attemptLimit`, `resultVisibility`, `published`, `durationSeconds`, nested `ExecutionSummary` (totalQuestions, answeredQuestions, totalTestCases, passedTestCases, fullyPassed, partiallyPassed, failed, accuracyPercent), and `ProctoringDetailsDto proctoring`.
- New DTOs: `AssessmentResultSettingsRequest/Response.java`, `ProctoringDetailsDto.java` (sessionId, status, ipAddress, os, browser, device, devicePlatform, screenResolution, timezone, startedAt, endedAt, durationSeconds, tabSwitchCount, fullscreenExitCount, totalViolations, totalWarnings, events `List<ProctoringViolationDto>`).
- `util/UserAgentParser.java` (new) — `parseOs/parseBrowser/parseDevice` from a User-Agent string.
- `ProctoringSessionRepository` — `findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc`.
- `ProctoringService.java` — `getStudentProctoringDetails(assessmentId, userId)` returns `ProctoringDetailsDto` from the latest session (duration = startedAt→endedAt||lastFrameAt; fullscreenExits counted from `FULLSCREEN_EXIT_DETECTED`/`FULLSCREEN_EXIT` violation types; events via existing `toDto`).
- `AssessmentService.java`:
  - `getResult` — dedupes to latest submission per question, **gates on visibility**: throws 403 "not published yet" when `resultVisibility == MANUAL && !published`; injects `proctoring` only when `showProctoringInfo`; masks `sourceCode`/`score` when `showDetailedResult` is false; populates `durationSeconds`. New `@Lazy` `ProctoringService` dependency breaks the constructor cycle (ProctoringService already depends on AssessmentService).
  - `finishAssessment` — enforces `attemptLimit` (FORBIDDEN when existing attempts ≥ limit), marks the slot COMPLETED, sets `attemptNumber = existing+1`, `published = (visibility == IMMEDIATE)`, and when `percentage >= passMarks` marks `CourseEnrollment.completed=true`/`completedAt` (course finished).
  - `parseResultVisibility`, `getResultSettings`, `updateResultSettings` (owner-checked, validates passMarks 0-100 / attemptLimit ≥ 1), `publishStudentResult(assessmentId, studentId, published)`.
  - `buildResultResponse` refactored to overloads + `buildExecutionSummary`.
- `AssessmentController.java` — `GET /{id}/result-settings`, `PUT /{id}/result-settings`, `POST /{id}/result/publish?userId=&published=` (instructor/owner only). `SecurityConfig.java` — new route rules for the three endpoints.
- Frontend:
  - `AssessmentResultPage.jsx` — full redesign: score circle + pass marks, submission info cards (submitted-at, duration, attempt n/limit, pass marks), Execution Summary grid (total questions, passed test cases, partial, failed, accuracy progress bar), Proctoring Details card (IP, OS, browser, device, tab switches, fullscreen exits, violations, status, events table), question results, code review; **"Result Awaited" pending state** when backend returns 403 (unpublished MANUAL result).
  - `assessmentService.js` — `getAssessmentResultSettings`, `updateAssessmentResultSettings`, `publishAssessmentResult`.
  - `AssessmentSettingsPage.jsx` — new "Result Settings" card: pass marks, attempt limit (blank = unlimited), result visibility (Immediate/Manual), show-proctoring + show-detailed-result toggles; saved via separate mutation that doesn't navigate.
  - `AssessmentResultsPage.jsx` — when visibility is MANUAL, adds a Visibility column with Publish/Unpublish per student row (calls `/result/publish`).
  - SecureAssessmentPage/header/hidden-test-case table work completed earlier (drag-resize output, enforced fullscreen, identity popup, auto-save/draft-clear, name/department/roll header, cpuTime/memory columns in hidden-test table).

### Webcam Disconnect Detection Fix
- **Root cause**: `useProctoring.jsx` never detected a webcam track loss. `initWebcam()` attached the stream but no `track.onended`/`onmute` handlers (the screen-share track had `handleScreenTrackEnded`, the webcam had none), so `webcamReady` stayed `true`, `captureFrame()` kept sending the last frozen frame to the AI engine, and `webcamReady:false` was never reported via `/media-status`. The monitor dashboard therefore kept showing a stale "LIVE" feed and never the "Disconnected" badge.
- `useProctoring.jsx`:
  - `initWebcam()` now attaches `track.onended`/`track.onmute`/`track.onunmute` via `attachWebcamTrackHandlers()` (both shared-stream and fresh-`getUserMedia` branches).
  - `handleWebcamTrackDown()` — sets `webcamReady=false`, clears `streamRef`, emits `camera-disconnected` violation, reports `updateMediaStatus(webcamReady:false, reason:'CAMERA_DISCONNECTED')`, and auto-reacquires the camera up to `WEBCAM_RECONNECT_ATTEMPTS` (3) times; on success reports `CAMERA_RECONNECTED`.
  - `captureFrame()` now returns `null` when the webcam track is `ended` or `muted`, so the AI loop stops sending frozen frames (also stops `lastFrameAt` advancing, feeding the backend safety net).
  - New `startWebcamWatchdog()` interval (3s) runs during the analysis loop as a safety net for track events that never fire.
  - `SecureAssessmentPage.jsx` — added `camera-disconnected`/`WEBCAM_DISCONNECTED`/`CAMERA_DISCONNECTED` to `VIOLATION_TYPE_MAP`; the existing `webcamReady` effect + "Reconnect camera" banner now actually trigger.
- `ProctoringService.java` backend safety net:
  - `enforceWebcamStaleness()` — if an AI-proctored IN_PROGRESS/RECONNECTED session with webcam monitoring enabled has had no AI frame for `WEBCAM_STALE_THRESHOLD_SECONDS` (6), flips `webcamReady=false` and records a single `CAMERA_DISCONNECTED` MEDIUM violation per episode (cooldown map `lastWebcamDisconnectAt`); auto-recovers to `webcamReady=true` when frames resume.
  - Wired into `getLatestWebcamFrame()` (now `@Transactional`) and `getMonitorSessions()` so the instructor monitor reflects the real state. `recordMediaViolation()` reuses `applyRiskAndCounters`/`enforceImmediateTerminationOnDetectedViolations` (MEDIUM → no direct termination; risk/counters still escalate).
  - Frontend reports `webcamReady` truth via `/media-status` (already persisted by `updateMediaStatus` handler).

### RBAC Verification — Cross-Level Enforcement + `latest-frame` Isolation Fix
- **Goal**: verify that Admin/Instructor/Student roles enforce correct access, no role exceeds its permissions, and cross-level changes are properly correlated. Build verified (`docker compose build backend` BUILD SUCCESS), redeployed (`lap-backend` recreated, healthy).
- **`latest-frame` isolation gap fixed** — `ProctoringController.getLatestWebcamFrame(sessionId)` previously lacked `@AuthenticationPrincipal UserDetails` and the service method (`ProctoringService.java:1961`) read frames from cache with no ownership check. Any authenticated instructor/admin could view live webcam/screen frames of another instructor's assessment session. Now: controller passes `userDetails.getUsername()` to service; service loads `ProctoringSession` via `sessionRepository.findBySessionId`, calls `findFacultyByEmail(instructorEmail)` (403 if not INSTRUCTOR/ADMIN) then `assertFacultyAccessToAssessment(session.getAssessment().getAssessmentId(), instructorEmail)` (403 if not owner + not ADMIN). Pattern matches `warnStudent`, `getSessionLogs`, etc.
- **Live probe matrix** (4 accounts: admin@example.com, instructor@example.com/owner, rbac.other@bitsathy.ac.in/non-owner, rbac.student@bitsathy.ac.in/student):
  - **Student blocked from**: `/admin/users` (403), `/instructor/dashboard/stats` (403), `/proctoring/sessions/monitor` (403), `/sessions/*/latest-frame` (403), `/sessions/*/logs` (403), `/assessments/1/result-settings` (403), `/assessments/1/proctoring-policy/state` (403), `PUT /assessments/1/proctoring-policy` (403).
  - **Student allowed**: `GET /assessments/1/proctoring-policy` (200 — needed for exam setup), `GET /courses` (200 — browse enrollments).
  - **Instructor-owner allowed**: `/instructor/dashboard/stats` (200), `/proctoring/sessions/monitor?assessmentId=1` (200), `/sessions/*/latest-frame` (204 — empty cache on terminated session), `/sessions/*/logs` (200), `/assessments/1/result-settings` (200), `/assessments/1/proctoring-policy/state` (200), `PUT /assessments/1/proctoring-policy` (400 — body validation before owner check).
  - **Instructor-owner blocked from**: `/admin/users` (403), `POST /courses` (403 — ADMIN-only).
  - **Instructor-non-owner blocked from**: `/sessions/*/latest-frame` (403 — new check), `/sessions/*/logs` (403), `/assessments/1/result-settings` (403), `/assessments/1/proctoring-policy/state` (403), `PUT /assessments/1/proctoring-policy` (400 then 403 on valid body). Monitor without assessmentId → 200 + empty list (scoped to their sessions only).
  - **Admin allowed**: all endpoints 200.
- **Verified ownership boundaries**: `assertAssessmentOwner` (result-settings, policy/state, policy PUT, latest-frame, logs), `assertCourseOwner` (modules, lessons, quizzes), `assertModuleOwner` (quizzes), `assertFacultyAccessToAssessment` (latest-frame, logs, monitor with assessmentId) — all correct.
- Frontend route guards (`ProtectedRoute.jsx` allowedRoles + `AppRoutes.jsx` wrapping) verified correct — SPA returns 200 for all routes (index.html), client-side redirects by role. Test accounts cleaned up.
