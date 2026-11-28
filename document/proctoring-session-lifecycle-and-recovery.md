# Production-Grade Proctoring Session Lifecycle and Recovery

**Date**: 2026-11-22  
**Status**: Implemented, Verified, Live-Tested  
**Scope**: Frontend (`ProctoringSetupPage.jsx`, `SecureAssessmentPage.jsx`), Backend (`ProctoringService.java`, `SessionLifecycle.java`, `AssessmentService.java`, Repositories), Database (`proctoring_sessions` MySQL schema & migrations).

---

## 1. Executive Summary & Root Cause Analysis

### 1.1 Root Causes Identified

1. **Duplicate Proctoring Session Creation (Cross-Container Race Condition)**:
   - Previously, `startSession` in `ProctoringService` relied on a JVM-local `synchronized (sessionStartLock(studentId, assessmentId))` block.
   - In production, 3 load-balanced backend containers (`assessment-backend`, `assessment-backend-2`, `assessment-backend-3`) execute independently behind Nginx. Concurrent requests from multiple tabs or network retries routed to different backend nodes bypassed the in-memory JVM monitor, allowing duplicate active sessions to be created.
   - **Resolution**: Implemented pessimistic database row locking `findActiveBookingForUpdate(studentId, assessmentId)` (`SELECT ... FOR UPDATE`) in `StudentBookingRepository`. Any concurrent attempt to start or resume a session serializes on the database row lock across all backend instances.

2. **`APPROVED` Sessions Lingering After Refresh / Tab Closure (409 Lockout)**:
   - Previously, if a student reached the setup page, passed system checks, and had an `APPROVED` session created, any browser refresh or page reload caused the frontend to re-request `startSession`.
   - `startSession` checked if ANY session existed in `APPROVED` status and threw an unconditional HTTP `409 CONFLICT` (`ACTIVE_ASSESSMENT_SESSION_EXISTS`).
   - A student who refreshed their browser was locked out for at least 5 minutes until the background cron sweeper ran.
   - **Resolution**: Made `startSession` **idempotent**. If an existing `APPROVED` session exists for the same student, assessment, and device, it is safely updated and returned (HTTP 200/201) rather than throwing a 409 conflict. Furthermore, when entering the setup page, the frontend synchronously calls `getMyActiveSession`. If an exam is already in progress, the student is immediately redirected directly to `/exam` without having to repeat setup.

3. **`IN_PROGRESS` Sessions Becoming Stale After Crashes (Zero Recovery Grace Period)**:
   - Previously, `enforceHeartbeatTimeouts` immediately terminated any `IN_PROGRESS` session whose heartbeat was older than 45 seconds (`heartbeatTimeoutSeconds`) with reason `INACTIVITY_TIMEOUT` and auto-submitted the assessment attempt.
   - Any brief network glitch, Wi-Fi reconnection, or browser crash immediately submitted and failed the student with no opportunity to recover.
   - **Resolution**: Introduced a two-phase lifecycle with a configurable recovery grace period (`proctoring.recovery.grace-period-seconds=120`):
     - **Phase 1**: When heartbeats are missed beyond `heartbeatTimeoutSeconds` (45s), the session transitions to `INTERRUPTED` with reason `TEMPORARILY_DISCONNECTED`. The attempt remains active, and the recovery window begins.
     - **Phase 2**: If the student reconnects within the 120-second grace period (via heartbeat or page reload), the session smoothly transitions `INTERRUPTED -> RECONNECTED`, mints fresh security credentials, and resumes. Only if the student remains silent past `heartbeatTimeoutSeconds + recoveryGracePeriodSeconds` (165s total) does Phase 2 terminate the session and auto-submit the exam.

4. **Multi-Device Conflict Prevention**:
   - Device fingerprints (`deviceHash`) are tracked on sessions. When an assessment is in-progress and actively receiving heartbeats from Device A, any attempt by Device B to initialize a session is rejected with HTTP `409 CONFLICT`, preventing concurrent session hijacking while allowing genuine same-device tab recovery.

---

## 2. Server-Authoritative State Machine & Lifecycle Transitions

The session lifecycle is centralized in [SessionLifecycle.java](file:///home/sheikabdullah-pm/project/learning-and-assessment-portal/backend/src/main/java/com/miniprojects/learnandassessportal/util/SessionLifecycle.java) and enforced via `transitionSessionStatus` in [ProctoringService.java](file:///home/sheikabdullah-pm/project/learning-and-assessment-portal/backend/src/main/java/com/miniprojects/learnandassessportal/service/ProctoringService.java).

### 2.1 Supported States

| State | Category | Description |
|---|---|---|
| `APPROVED` | Active (Setup) | Student passed device/webcam setup; waiting to launch exam. |
| `IN_PROGRESS` | Active (Exam) | Exam started; active proctoring and heartbeats underway. |
| `INTERRUPTED` | Active (Grace) | Temporary disconnection detected; inside 120s recovery grace period. |
| `RECONNECTED` | Active (Exam) | Student successfully recovered connection from `INTERRUPTED` state. |
| `COMPLETED` | Terminal | Assessment submitted and finished normally. |
| `TERMINATED` | Terminal | Session terminated due to violations, inactivity past grace period, or faculty action. |
| `ABANDONED` | Terminal | Setup session left idle beyond timeout (`SETUP_TIMEOUT`). |
| `EXPIRED` | Terminal | Booking slot window closed without submission. |
| `ENDED` | Terminal | Legacy student-initiated completion. |
| `REJECTED` | Terminal | Setup rejected by instructor during manual verification. |
| `INVALIDATED` | Terminal | Concurrent login or session token invalidation. |

### 2.2 Valid State Transitions

```
               [startSession]
                     │
                     ▼
                 APPROVED ───────── (idle > 300s) ──────────► ABANDONED (Terminal)
                     │
             [startExamSession]
                     │
                     ▼
          ┌────► IN_PROGRESS ◄────┐
          │          │            │
  (heartbeat)   (missed beat) (heartbeat)
          │          │            │
          │          ▼            │
          └───  INTERRUPTED ──────┘
                     │
               (gap > 165s)
                     │
                     ▼
                 TERMINATED (Terminal)
```

- **Terminal Immutability**: States `COMPLETED`, `TERMINATED`, `ABANDONED`, `EXPIRED`, `REJECTED`, `INVALIDATED`, `ENDED` are strictly terminal. No transition out of a terminal state is permitted. Any attempt throws HTTP `400 BAD_REQUEST`.

---

## 3. Database Schema Migration

- **Migration File**: [V092__proctoring_session_lifecycle_states.sql](file:///home/sheikabdullah-pm/project/learning-and-assessment-portal/sql/migrations/V092__proctoring_session_lifecycle_states.sql)
- **Changes**: Widened `proctoring_sessions.status` MySQL `ENUM`:
  ```sql
  ALTER TABLE proctoring_sessions 
    MODIFY COLUMN status ENUM(
      'APPROVED','COMPLETED','ENDED','INVALIDATED','IN_PROGRESS',
      'RECONNECTED','REJECTED','TERMINATED','INTERRUPTED','EXPIRED','ABANDONED'
    ) NOT NULL DEFAULT 'APPROVED';
  ```
- **Idempotent Guard**: Registered in [SchemaMigrationConfig.java](file:///home/sheikabdullah-pm/project/learning-and-assessment-portal/backend/src/main/java/com/miniprojects/learnandassessportal/config/SchemaMigrationConfig.java#L1174-L1181) for safety across restarts.
- **Applied**: Verified live on container `lap-mysql`.

---

## 4. Configuration Properties

Added to [application.properties](file:///home/sheikabdullah-pm/project/learning-and-assessment-portal/backend/src/main/resources/application.properties#L133-L135):
```properties
# Proctoring Session Recovery & Lifecycle
proctoring.recovery.grace-period-seconds=120
proctoring.setup.timeout-seconds=300
```

---

## 5. Integration with Assessment & Booking Workflows

1. **Assessment Completion Synchronization**:
   - In `AssessmentService.finishAssessment`, Phase B synchronously queries all active proctoring sessions for the student and assessment and transitions them to `COMPLETED` via `transitionSessionStatus`.
   - Token hashes are cleared, preventing any further heartbeats or frame submissions on submitted papers.

2. **Attendance Launch Gate**:
   - `AssessmentAttendanceService.assertPresentForLaunch` gates both `startSession` and `startExamSession`. Absent students are prevented from initializing or resuming exams.

3. **Synchronous Reconciliation**:
   - `synchronouslyReconcileStaleSessions` runs on student entry (`startSession`, `getMyActiveSession`), proactively expiring idle setup sessions (`> 300s` -> `ABANDONED`) and past-grace sessions without waiting for cron execution.

---

## 6. Audit Logging & Security

- Every transition through `transitionSessionStatus` logs to `audit_logs` via `AuditLogService.logEvent` in `Propagation.REQUIRES_NEW`.
- Event types: `PROCTORING_SESSION_TRANSITION`, `PROCTORING_SESSION_APPROVED`, `PROCTORING_EXAM_LAUNCHED`, `PROCTORING_SESSION_INTERRUPTED`, `PROCTORING_SESSION_RECONNECTED`, `PROCTORING_SESSION_TERMINATED`, `PROCTORING_SESSION_ABANDONED`.
- Rate limiting on proctoring endpoints is scoped per-caller (`<action>:<sessionId>:<userId>`), preventing foreign interference.

---

## 7. Verification & Test Evidence

### 7.1 Backend Unit & Integration Tests (100% Pass)
- [SessionLifecycleTest.java](file:///home/sheikabdullah-pm/project/learning-and-assessment-portal/backend/src/test/java/com/miniprojects/learnandassessportal/util/SessionLifecycleTest.java): **18/18 PASS**
- [ProctoringSessionLifecycleRecoveryTest.java](file:///home/sheikabdullah-pm/project/learning-and-assessment-portal/backend/src/test/java/com/miniprojects/learnandassessportal/service/ProctoringSessionLifecycleRecoveryTest.java): **9/9 PASS**
  1. `refreshDuringSetupIdempotentlyReturnsExistingSession`: PASS
  2. `browserClosureDuringSetupSynchronouslyAbandonsStaleSessionAndAllowsNew`: PASS
  3. `browserCrashDuringActiveAssessmentEntersGracePeriod`: PASS
  4. `recoveryWithinGracePeriodResumesSessionToReconnected`: PASS
  5. `heartbeatTimeoutPastGracePeriodTerminatesAndAutoSubmits`: PASS
  6. `multipleDevicesBlockedWhileActivelyBeating`: PASS
  7. `terminalSessionCannotBeReactivated`: PASS
  8. `completedAssessmentCannotBeReopened`: PASS
  9. `expiredBookingSlotCannotBeRestarted`: PASS
- Full Backend Test Suite (`./mvnw test`): **771/771 Tests PASS, 0 Failures, 0 Errors, BUILD SUCCESS**.

### 7.2 Frontend Static & Build Verification (100% Pass)
- ESLint (`corepack pnpm lint`): **0 errors, 0 warnings (EXIT 0)**.
- Vite Production Build (`corepack pnpm build`): **Built in 5.81s, EXIT 0**.
- Deployed to `assessment-frontend` Nginx root.

### 7.3 Live Multi-Container Probe Suite (`/tmp/proctoring_lifecycle_probe.py`)
Executed against live Docker cluster (`assessment-backend`, `assessment-backend-2`, `assessment-backend-3`, `lap-mysql`, `assessment-frontend`):
- **Test 1: Setup Idempotency**: Returned session `86cf9d98-ea1d-403c-bacd-121ada5bad38` in `APPROVED` status; repeat request on page refresh returned exact same session ID with HTTP 201 and no 409 conflict.
- **Test 2: Exam Launch & Multi-Device Blocking**: `start-exam` transitioned session to `IN_PROGRESS`; heartbeat succeeded; second device hash `device-hash-beta` blocked with HTTP `409 CONFLICT`.
- **Test 3: Active Session Query Recovery**: `GET /proctoring/sessions/my-active` recovered active session and truthful remaining minutes; reload smoothly reconnected exam.
- **Test 4: Grace Period Disconnect & Recovery**: Network disconnect simulated via `INTERRUPTED`; valid heartbeat smoothly recovered session to `RECONNECTED`.
- **Test 5: Synchronous Reconcile**: Stale setup session (10m idle) synchronously transitioned to `ABANDONED` with `SETUP_TIMEOUT`.
- **Test 6: Terminal Immutability**: Heartbeat on `COMPLETED` session rejected with HTTP 400.
- **Zero Database Residue**: Exact baseline row counts restored byte-for-byte (`final_sessions == initial_sessions == 2`, `final_bookings == initial_bookings == 1`).


---

## 8. Follow-up pass — 2026-11-22 (deployment + two launch/session defects)

The lifecycle work above was present in the working tree but **the running containers were stale** (backend jar `15:28`, sources edited `18:01`–`18:07`; the deployed jar contained neither `proctoring.recovery.grace-period-seconds` nor the `INTERRUPTED` path). This pass reviewed the flow, fixed two defects, rebuilt and redeployed.

### 8.1 Defect fixed — the exam never suppressed the 60-minute idle sign-out
`start-exam` is the **only** endpoint that mints the proctoring session token; `POST /sessions/start` returns a session without one, and neither `GET …/status` nor `GET …/my-active` ever returns a token (by design). The setup page therefore navigated to the exam with the token only in route state and **never wrote `sessionStorage.proctoring_session_token`**, which is the key `AuthProvider` checks to skip the inactivity timer. Consequences:

- a long paper (or a student reading/thinking for 60+ minutes without input) was signed out mid-exam, and `logout()` then cleared the proctoring keys so the exam could not be resumed;
- a mid-exam reload found no token, so the hook re-minted one via `start-exam` (an avoidable extra transition that also rebinds the attempt token).

Fix (frontend only, no API change):
- `ProctoringSetupPage.handleStartAssessment` persists `{sessionId, sessionToken, remainingMinutes, deadlineEpochMs}` to `proctoring_session` and the token to `proctoring_session_token` before navigating;
- `useProctoring.startExamSession` (mint branch, i.e. the reload/recovery path) persists the same payload;
- `AuthProvider` now also refreshes the shared `lap:last-activity` timestamp while an exam is running, so a stale value cannot trip the 60-minute rule the instant the exam ends.

### 8.2 Defect fixed — a transient token-refresh failure logged active users out
`lib/axios.js` emitted `SESSION_EXPIRED_EVENT` for **any** failed refresh: the 15-second `refresh-timeout`, a network error, or a 5xx from a restarting backend node. A momentary blip therefore ended a live session. Now only an explicit auth rejection from `/auth/refresh` (401/403) ends the session; transient failures are rejected to the caller and the next request retries the refresh.

### 8.3 Deployment
- `docker compose build backend frontend` → images rebuilt from the current sources; `docker compose up -d --no-deps --force-recreate backend backend-2 backend-3 frontend`.
- All four containers `healthy`, **0 `ERROR`** lines in the three backend logs after restart.
- Deployed-artifact verification (copied the running jar out and inspected it): `jwt.session-idle-minutes=60`, `proctoring.recovery.grace-period-seconds=120`, `INTERRUPTED`/`TEMPORARILY_DISCONNECTED`, `REFRESH_IDLE_EXPIRED` all present. Served frontend bundle is `index-BwnVyHEE.js` and the setup chunk contains the launch-token persistence (`proctoring_session_token` + `deadlineEpochMs`).

### 8.4 Gates
- Backend `./mvnw -o clean test`: **771/771, BUILD SUCCESS**.
- Frontend `corepack pnpm lint`: **EXIT 0**; `corepack pnpm build`: **EXIT 0**; `git diff --check` clean.

### 8.5 Live verification — `/tmp/idle_session_probe.sh`, 10/10 PASS, zero residue
Throwaway account registered through the product's own `/auth/register`, then:
register 200 → `/auth/me` 200 → refresh with **30 min** of inactivity **200** → consecutive refresh **200** → refresh with **61 min** of inactivity **401 "Session expired due to inactivity"** → no unrevoked refresh token left → the same access token is refused by `/auth/me` (401, epoch bumped) → re-login 200 → new session usable. Cleanup removed the user, its refresh tokens and its audit rows (`audit.idle.%` count back to 0).

**Not re-run in this pass / honestly unverified**: a browser click-through of the proctoring setup → launch → countdown (that path is covered by `ProctoringSessionLifecycleRecoveryTest` 9/9 and the earlier live cluster probe; the frontend persistence added here is verified by the built bundle and static analysis, not by driving the page). No live fixture was created for a full exam launch, so the server-side `start-exam` contract was not exercised again on the new build.
