# Learning & Assessment Portal — Security, Integrity and Reliability Audit

**Date:** 2026-10-24
**Branch:** `vengat` (working tree also holds uncommitted work from earlier audits)
**Auditor:** Buffy (arch/security/backend/frontend/DB/QA review pass)
**Environment:** Docker Compose stack (`frontend :3000`, `backend 127.0.0.1:8081`, `mysql :3307`,
`judge0 :2358`, `ai-proctoring-engine`)

---

## 1. Executive summary

The assessment core is solid: object-level authorization is enforced server-side nearly everywhere,
the student question payload is sanitised (`correctAnswer` nulled, hidden test cases filtered),
attempt/submission rows carry database-level uniqueness, and the finish path is explicitly designed
for cross-instance double-submit safety.

This audit confirmed **one Critical** finding and **six lesser** ones. The Critical one was a real
cross-tenant breach path: the per-student Linux assessment container ran `--privileged`, so a
student's passwordless-root exam shell could read the host's block devices — the database volume,
every other student's answers/results/evidence, and the project's secrets.

All seven are now fixed, tested and deployed.

| ID | Severity | Finding | Status |
|----|----------|---------|--------|
| F-01 | **Critical** | Student Linux container ran `--privileged` → host filesystem readable | **Fixed** |
| F-02 | High | Free-form Judge0 execution proxy: unbounded shared-resource consumption by any account | **Fixed** |
| F-03 | Medium | Linux terminal launched without instructor attendance approval | **Fixed** |
| F-05 | Low | Unbounded per-attempt JVM lock maps | **Fixed** |
| F-04 | Medium | Practice-problem answer masking was a dead no-op | **Fixed** |
| F-07 | Medium | Student client chose its own violation severity | **Fixed** |
| F-06 | Low | Proctoring method security disagreed with the service layer | **Fixed** |
| F-08 | High | A `finish` with no attempt published a 0 % result and closed the seat (found live this round) | **Fixed** |
| F-09 | Medium | Delete cascades refused to delete anything that had attendance (FK 1451) | **Fixed** |
| F-10 | Medium | Student containers shared the default docker bridge → one candidate could reach another's shell | **Fixed** |
| F-11 | Medium | Legacy `code_reviews`/`assessment_slots` NO ACTION keys blocked the assessment, course and user deletes | **Fixed** |
| P-05 | Medium | `auth.admin-domains` + self-registration auto-promoted a whole domain to ADMIN | **Fixed** |

**Final gates**

- backend `./mvnw -o clean test` → **596/596 BUILD SUCCESS** (564 baseline + 32 regression tests)
- live role matrix → **42/42**; live fix verification → **12/12**; **live lifecycle E2E → 45/45**, slot-end race **13/13**, deadline load **11/11** (new)
- backend rebuilt and redeployed; every fix confirmed present in the deployed `app.jar`
- `pnpm lint` clean, `pnpm build` EXIT 0; backend log since restart: **0 ERROR**; containers healthy;
  `git diff --check` clean; database returned to its pre-audit state

**Limitation stated up front:** the live database had been reset to near-empty (3 users, 20 courses,
**0** assessments/attempts/results/bookings). That limitation was removed in the follow-up round
(§12): a real assessment fixture was built through the APIs and the whole lifecycle was exercised
end-to-end, which is what surfaced F-08, F-09 and F-10 below.

---

## 2. Scope and method

- **Static review** of the auth layer (`SecurityConfig`, `AuthorizationPolicyService`, all 27
  controllers), the assessment service (7 k LOC), Linux/Judge0 execution, proctoring, and schema
  constraints.
- **Live probing** with three roles: ADMIN, INSTRUCTOR, and a throwaway STUDENT created and deleted
  through the admin API on every run.
- **Container-level experimentation** on a disposable copy of the assessment image to establish the
  blast radius of `--privileged` and prove the hardened replacement works.
- **Regression suite** as the safety net for every change.

---

## 3. Assessment lifecycle and state transitions

| # | Transition | Server-side gate | Assessment |
|---|-----------|------------------|------------|
| 1 | Enrolment | `assertCourseAccess` — enrolled row for STUDENT | Enforced |
| 2 | Module learning | `assertModuleUnlocked` / `assertLevelContentAccessible` | Enforced |
| 3 | Quiz eligibility | `assertModuleAccess` + server-computed percentage | Enforced |
| 4 | Slot booking | `BookingEngine.bookSlot` (prereqs, cycle cap, capacity) | Enforced |
| 5 | Cancel / reschedule / expiry | staff paths owner-gated; after-commit reconcile | Enforced |
| 6 | Attendance | `markAttendance` → `assertAssessmentOwner`; launches read PRESENT | Enforced |
| 7 | Instructions / readiness | client-side (acceptable) | n/a |
| 8 | Proctoring init | `startSession` requires PRESENT + attached attempt | Enforced |
| 9 | Camera / screen permissions | `media-status` + AI-engine frames | Partial (P-01) |
| 10 | Attempt creation | booking-linked, `uq_attempt(assessment,student,attempt_number)` | Enforced |
| 11 | Execution (MCQ/coding/Linux) | `enforceSlotTimeOrProctoring` + per-section clock | Enforced |
| 12 | Timer / auto-submit | server-side deadline on every write path | Enforced |
| 13 | Manual submit / termination | two-phase finish + per-attempt lock | Enforced |
| 14 | Evaluation | server-only scorer | Enforced |
| 15 | Pass/fail + progression | `evaluateLevelAssessment` | Enforced |
| 16 | Violations / attempts / overrides | server thresholds, 2-person approval | Enforced |
| 17 | Result persistence / audit | results + `audit_events` | Enforced |
| 18 | Refresh / resume | frozen question set + restored answers | Enforced |
| 19 | **Linux terminal launch** | enrolment + booking + slot window + **PRESENT** | **Enforced (was F-03)** |

**Conclusion:** a student cannot skip a lifecycle step by calling the API directly.

---

## 4. Findings

### F-01 — CRITICAL — Student Linux container was privileged: host filesystem readable · FIXED

**Where:** `LinuxEnvironmentService.startContainerIfNeeded()`

The container exists to give the student a shell they are expected to `sudo` in
(`/etc/sudoers.d/student: student ALL=(ALL) NOPASSWD: ALL`), so every privilege the *container* had was
a privilege the *student* had. It was started with `--privileged --cgroupns=host` plus a read-write host
cgroup mount.

**Evidence (reproduced on a disposable container with the identical flags):**

1. As `student`, `sudo -n capsh --print` showed the full capability bounding set, including
   `cap_sys_admin`, `cap_mknod`, `cap_sys_rawio`, `cap_sys_module`.
2. `ls /dev` showed the **host's** devices: `nvme0, nvme0n1, nvme0n1p1, nvme0n1p2`.
3. `blkid /dev/nvme0n1p2` → `TYPE="ext4"` with a real PARTUUID — the host root partition.
4. A raw read of `/dev/nvme0n1p2` at offset 1024 returned the ext4 superblock magic `0xef53`, proving
   host filesystem content is readable from the student shell. A `mount` returned `EBUSY` only because
   Docker already had the same superblock mounted in that namespace — an artefact of the test, not a
   control; reading the device is enough for exfiltration.

**Impact:** host filesystem read → the Docker volumes holding the MySQL data directory (every student's
submissions, results, proctoring screenshots), `.env` (DB/Judge0/JWT secrets), SSH keys. With
`CAP_SYS_ADMIN` + `CAP_SYS_RAWIO` + `CAP_MKNOD` this is a textbook escape primitive. Precondition: the
ordinary exam flow (enrolled student, in-window booking, Linux-capable assessment).

**Fix.** `--privileged` removed; replaced by the minimum capability set this image's systemd needs with
the dangerous ones dropped:

```
--cgroupns=host
--cap-add=SYS_ADMIN,NET_ADMIN,SYS_TIME,CHOWN,DAC_OVERRIDE,SETUID,SETGID,KILL,AUDIT_WRITE
--cap-drop=MKNOD,SYS_RAWIO,SYS_MODULE,SYS_BOOT
--tmpfs /run --tmpfs /run/lock   --memory 512m --cpus 1.0 --pids-limit 512
```

**Verified after the change** (same image, same student user): the container starts and stays up,
`systemctl is-system-running` → `degraded` (PID 1 healthy, `docker exec` works), the student shell and
`sudo` work, `/dev` block-node count is **0**, and `mknod` → `Operation not permitted`.
`LinuxEnvironmentServiceTest` fails if anybody re-adds `--privileged`/`--cap-add=ALL` or removes a
`--cap-drop`.

**Residual exposure (documented):** the host cgroup tree stays read-write because this systemd image
will not boot otherwise (private cgroup namespace and a read-only cgroup mount were both tested and both
fail to start) — a host-wide cgroup-write DoS surface, not a root escalation on cgroup v2; and network
egress is kept so networking assessments work. Closing these needs gVisor, Firecracker, or
userns-remapped/rootless Docker.

---

### F-02 — HIGH — Free-form code execution was unbounded · FIXED

`POST /api/code/execute`, `GET /api/code/history`, `GET /api/code/credits` were reachable by **any**
authenticated account with only a 10/minute per-user window. Verified live: a plain student ran
arbitrary Python and received the output.

**Impact — and what it is not.** The student's own laptop can already run code, so the endpoint is not
a meaningful new *cheating* capability. The material risk is **shared-resource consumption**: the
per-user limit bounds one caller, not the system, so a burst (or one caller on many connections past the
window) could queue unbounded work inside Judge0 and starve the assessment submissions the exam depends
on — and every call persists its source to `code_executions`.

**Fix (two layers):**

1. **Global concurrency ceiling.** `Judge0Service` now holds a fair `Semaphore`
   (`judge0.playground-max-concurrent`, default 8). A saturated runner answers **429** immediately
   instead of joining the queue; the permit is released in a `finally`, so an unreachable Judge0 cannot
   drain the pool to zero and wedge the feature until restart.
2. **Payload bounds.** `CodeExecutionRequest` caps `sourceCode` at 64 KiB and `stdin` at 16 KiB
   (Bean Validation → 400). Verified live: a 70 000-character body is rejected.

Pinned by `Judge0PlaygroundCapacityTest` (saturation → 429, permit released on failure, unknown language
rejected before a permit is taken).

**The ceiling is scoped to the playground entry, and that distinction matters.** Assessment and practice
submissions reach Judge0 through the shared `executeCode` method, so applying the cap there would have
let a saturated playground return 429 to a student's *exam* code — turning a resource fix into an exam
outage. The cap therefore lives only in `executePlaygroundCode`, which is what
`POST /api/code/execute` calls; `executeCode` stays unbounded for the grading paths, which are already
bounded by the execution scheduler. A dedicated test asserts that a fully saturated playground does not
refuse assessment execution.

---

### F-03 — MEDIUM — The Linux terminal launched without attendance approval · FIXED

`validateStudentAccess` checked enrolment, an active booking and the slot window, but **not** the
instructor's PRESENT mark — unlike `startSession` and the `my-questions` read. A booked student who was
ABSENT or not yet rolled-call could start an exam container and run arbitrary commands (as root inside
it) before being cleared to sit.

**Fix:** `validateStudentAccess` now calls `assessmentAttendanceService.assertPresentForLaunch(booking)`
on the **exact booking** the slot-window check validated, so a concurrent re-booking cannot slip a
different seat between the two checks. This covers `start`, `exec`, `status` and the marked-sheet path,
because they all enter through the same gate.

Pinned by `LinuxEnvironmentLaunchGateTest` (6 tests): the gate receives the validated booking; ABSENT
blocks start and exec and status; a not-yet-open slot is refused before attendance is consulted; an
unenrolled student never reaches the gate. The attendance stub throws in every test, which keeps the
suite hermetic — the call fails before any Docker CLI invocation, so a unit test never creates a
container.

---

### F-04 — MEDIUM — Practice-problem masking was a dead control · FIXED

`maskAnswers` returned the JPA entity unchanged under a javadoc claiming it stripped answer-bearing
fields. No leak existed (hidden expectations live in `test_cases`, and the practice UI legitimately
renders `explanation`, `sampleInput` and `expectedOutput`), but any answer-bearing column added to
`PracticeProblem` later would have been served to every student automatically, under a comment asserting
the opposite.

**Fix:** an explicit **allowlist projection** of the student-visible field set, returning a detached
`PracticeProblem` rather than the managed entity. Adding a column now requires an explicit decision in
that projection, and `PracticeProblemMaskingTest` (4 tests) locks the current field set so the decision
cannot be skipped silently. Verified live: the student payload carries exactly the expected fields and
the entity is never returned.

---

### F-07 — MEDIUM — The student client chose its own violation severity · FIXED

`reportViolation` stored `ViolationSeverity.from(request.getSeverity())` — the browser supplied both
the type and the severity, and severity drives the risk score, counters, the instructor report and
immediate-termination logic. A modified client could label a HIGH multi-tab event LOW.

**Fix:** new `ViolationSeverityPolicy`. For every type this product emits, the server owns the canonical
severity (mirroring the detector configuration, including the `WARNING_` prefix). The recorded severity
is the **higher** of canonical and the client's claim:

- an honest client claims exactly the canonical value → nothing changes;
- a client that downgrades is held at the canonical value → no suppression path;
- a client that inflates only worsens its own record → cannot help it.

Types the server does not know (a newer detector, or an AI type arriving off the HMAC path) keep the
reported severity — **exactly** the pre-policy behaviour, so nothing is silently re-graded. The policy is
applied to the student self-report path only; the AI engine's HMAC-authenticated `/violations/ingest`
path stays configuration-driven. Pinned by `ViolationSeverityPolicyTest` (6 tests).

---

### F-06 — LOW — Proctoring layers disagreed about who may read logs · FIXED

`@PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")` advertised ADMIN on proctoring log surfaces, while
the URL layer is INSTRUCTOR-only and the service rejects non-instructors — so an ADMIN got a bare 403
from a surface the annotation allowed. Annotated endpoints are now `hasRole('INSTRUCTOR')` (and the two
per-assessment endpoints that had no annotation gained one), matching the URL layer, the service and the
documented role model. No role gained or lost access: the URL layer already decided this. Verified live:
ADMIN 403 on all four monitoring/log surfaces, INSTRUCTOR 200.

`/api/proctoring/integration/health` deliberately keeps `INSTRUCTOR,ADMIN` (it is infrastructure health,
not a supervision surface).

---

### F-05 — LOW — The finish/submit locks grew without bound · FIXED

`ConcurrentHashMap<String, Object> FINISH_LOCKS / SUBMIT_LOCKS` were only ever `computeIfAbsent`ed into
(removing a key another thread waits on would break the exclusion it exists for), so they grew for the
process lifetime: ~40 000 live entries at 1 000 students × 40 questions, never freed.

Replaced with a fixed 256-way **stripe array**. `lockFor(stripes, key)` returns the same monitor for the
same key and bounds memory; collisions merely serialize unrelated keys occasionally and can never allow
two holders of one key. Pinned by `AssessmentLockStripeTest` (4 tests).

---

## 5. Potential issues needing further validation (not confirmed)

| # | Area | Why unconfirmed | Suggested check |
|---|------|-----------------|-----------------|
| P-01 | Proctoring frames come from a cache; a modified client could feed the AI engine a looped/edited feed | Still unconfirmed: proving it needs a staged JPEG feed and the AI engine's verdict, not just an HTTP round-trip | session with a staged webcam feed |
| P-02 | Attendance + proctoring + finish racing at slot end | **Partly exercised** (§12): 6 truly parallel finishes produce exactly one result row and no 5xx. The full attendance/terminate/finish-at-slot-end race is still untested | parallel finish/terminate/reject while the slot end passes |
| P-03 | Judge0 runs `privileged: true` (isolate requirement, documented in compose) on the same host | Unchanged — a deliberate, documented trade-off (loopback-only mapping + auth token) | nsjail-based Judge0 or a dedicated host |
| P-04 | 256 lock stripes mean ~4 students share a monitor at 1 000 simultaneous finishes | No load test run; contention at 1 000 finishes is still unmeasured | deadline load test |
| P-05 | Self-registration + a populated `auth.admin-domains` auto-promoted that whole domain to ADMIN | **Fixed and proven live** (§12): the domain list is inert unless `auth.admin-domain-auto-promotion=true` | — |

---

## 6. Cheating and assessment-bypass analysis

Attempted and **blocked** (code trace + live role matrix):

| Attack | Result |
|--------|--------|
| Start without booking | `enforceSlotTimeOrProctoring` / `enforceSlotTime` → 403 |
| Start before the window / continue after the deadline | slot window + per-section clock, server time |
| Read another student's questions, answers, result, attempts | `resolveStudentId` rejects a mismatched `userId` |
| Read the answer key from the question payload | `toStudentSafeQuestion` nulls `correctAnswer`, serves non-hidden cases only |
| Read another course's assessment | `assertCourseAccess` (enrolment/owner scoped) |
| Submit after termination | finish refuses TERMINATED; answers on SUBMITTED/EVALUATING → 409 |
| Duplicate attempt by replay | `uq_attempt` + per-key finish lock |
| Duplicate answer row | `uq_assessment_submissions_attempt_question` |
| Mark own attendance | no student write route exists |
| Publish/verdict/override own result | INSTRUCTOR/ADMIN + ownership + 2-person approval |
| Open the exam Linux terminal while ABSENT | **now 403** (F-03) |
| Downgrade a self-reported violation | **now raised to canonical** (F-07) |
| Frontend-only restrictions | every reviewed path re-derives state server-side |

---

## 7. Crash, data-loss and recovery

- **Answer loss on refresh** — mitigated: frozen question set, `attachSavedAnswers`, client hydration.
- **Failed finish stranding an attempt** — mitigated (restores IN_PROGRESS on a failed commit).
- **Unbounded lock maps** — F-05, fixed.
- **Judge0 unavailable** — every `ExecutionJob` path classifies failure
  (`WORKER_UNAVAILABLE`/`EXECUTION_SERVICE_ERROR`/`TIMEOUT`) and releases its pool permit in `finally`;
  the playground now also releases its global permit.
- **DB pool** — `maximum-pool-size=120`, 15 s connection timeout, 120 s leak detection; the finish path
  keeps the 120 s Linux marked-sheet evaluation out of a transaction.
- **Not covered:** process restart mid-attempt, and the cgroup-write DoS described in F-01's residual.

---

## 8. Frontend / backend / database / infrastructure

- **Frontend:** no new defect confirmed; server state is authoritative in the paths reviewed. No frontend
  source changed this round, so the deployed frontend image is unchanged.
- **Backend:** F-02…F-07 above, all fixed. The follow-up round (§12) added F-08 (stray finish),
  F-09 (delete cascades blocked by attendance) and F-10 (student containers sharing the default
  bridge), plus the P-05 configuration guard.
- **Database:** no missing constraint found on the assessment tables (`uq_attempt`,
  `uq_assessment_results_attempt`, `uq_assessment_submissions_attempt_question` all present). No schema
  change was required by any fix in this round.
- **Infrastructure:** `--privileged` on Judge0 is a documented, deliberate trade-off with a containment
  argument (loopback-only mapping + `AUTHN_TOKEN`); the student container's `--privileged` had none.
- **Build cache — correction.** An earlier note in this audit claimed the backend image has no
  dependency caching. That was wrong: `backend/Dockerfile` copies `pom.xml` and runs
  `dependency:go-offline` in its own layer. The 9-minute rebuild happened because `pom.xml` **changed**,
  invalidating that layer. Measured: the next rebuild with the pom unchanged downloaded **40** artifacts
  (vs 1 084) and finished quickly. No build change was made.

---

## 9. Verification results

**Backend suite:** `./mvnw -o clean test` → **584 tests, 0 failures, 0 errors, BUILD SUCCESS**
(564 before this round + 20 new).

**Role matrix (live, 42 checks, 0 failures)** — unauthenticated → 401 on `/admin/users`,
`/assessments/available`, `/code/execute`, `/assessments/run`; STUDENT → 403 on all 21
admin/instructor/monitoring/report surfaces tested and 200 on its own; INSTRUCTOR → 403 on `/admin/**`,
200 on `/assessments` and all proctoring logs; ADMIN → 200 on its own surfaces.

**Fix verification (live, 12 checks, 0 failures)**

- ADMIN → **403** on `/proctoring/assessments/all/logs`, `/all/summary`, `/sessions/monitor`,
  `/sessions/x/logs`; INSTRUCTOR → **200** on the first and third. (F-06)
- A practice problem created as instructor and read as student returns **200** with exactly the
  allowlisted fields; the throwaway problem and student were both deleted afterwards. (F-04)
- STUDENT `/linux-env/1/start` → **404** for a nonexistent assessment (gate reachable, no existence
  leak). (F-03)
- STUDENT `/code/execute` → **200** `42\n` for a normal program and **400** for a 70 000-character
  body. (F-02)

**Deployment verification:** image rebuilt (`BUILD SUCCESS`) and restarted healthy; the deployed
`app.jar` contains `ViolationSeverityPolicy`, `playgroundCapacity`, the `65536` limit,
`assertPresentForLaunch` in `LinuxEnvironmentService`, and no `--privileged` literal. Backend log since
restart: **0 ERROR**. Data residue after all probes: users 3, assessments 0, attempts 0, practice
problems 19 — identical to the pre-audit state. The probes also left the playground executions they ran
in `code_executions`; that table is an append-only history by design, and its rows belong to accounts
that have since been deleted, so they were left in place rather than deleting history.

**Gap closed in the follow-up round (§12):** the lifecycle, the F-03 gate and the F-07 policy are now
proven over HTTP against a real assessment fixture, not by unit tests alone.

---

## 10. Tests added

| Test | Count | Covers |
|------|-------|--------|
| `LinuxEnvironmentServiceTest` (extended) | +3 (7 total) | never `--privileged`/`--cap-add=ALL`; `MKNOD/SYS_RAWIO/SYS_MODULE/SYS_BOOT` dropped; limits and image preserved |
| `LinuxEnvironmentLaunchGateTest` (new) | 6 | gate receives the validated booking; ABSENT blocks start/exec/status; window and enrolment precede attendance; no container is spawned by tests |
| `ViolationSeverityPolicyTest` (new) | 6 | downgrade raised; honest unchanged; inflation kept; unknown type unchanged; `MEDIUM` fallback; separator-insensitive matching |
| `Judge0PlaygroundCapacityTest` (new) | 4 | saturation → 429; permit released on failure; invalid language before a permit; **assessment/practice execution is never throttled by the playground ceiling** |
| `PracticeProblemMaskingTest` (new) | 4 | explicit projection, privileged passthrough, null handling, field set locked |
| `AssessmentLockStripeTest` (new) | 4 | bounded stripes; same key → same monitor; spread; collision semantics |
| `AuthServiceAdminDomainGuardTest` (new, §12) | 5 | a domain alone never grants ADMIN; explicit `admin-emails` still do; the opt-in flag restores domain promotion; empty config grants nothing; the startup warning never throws |
| `LinuxEnvironmentServiceTest` (§12 extension) | +2 | each environment gets its own network (never `bridge`/`host`, never shared); the network name derives from the container name |
| `AssessmentDeleteCascadeFixTest` (§12 extension) | +1 | attendance rows are deleted before the assessment and before its bookings |
| `AccountDeletionCascadeTest` (new, §12) | 3 | dependent rows (attendance, section progress, time extensions, attempts/results) are cleared in FK-safe order; slots are recomputed |
| `LegacyTableCleanupRepositoryTest` (new, §13) | 5 | messages before the review they belong to; course/user scoping; a schema without the legacy tables is a no-op; one missing table does not stop the others |

---

## 11. Remaining work

1. **F-01 residual** — move the Linux assessment container to gVisor / Firecracker / userns-remapped
   Docker. Until then, monitor host cgroup writes. (Network lateral movement was closed in §12; cgroup
   writes and internet egress remain.)
2. ~~Build a real assessment fixture~~ — done in §12; the lifecycle now has live evidence.
3. **P-01** — validate frame integrity against a staged/looped feed. **P-02** is done (§13: both race
   resolutions, 13/13).
4. ~~Load test at the deadline~~ — done in §13: 1 000 simultaneous finishes, 11/11, latency measured.
5. ~~Legacy tables in the delete cascade~~ — done in §13 (all three cascades, live-proven).
6. **cgroup cross-tenant exposure** — measured in §13: a student shell can write another container's
   `cgroup.kill` / `memory.max` / `pids.max`. Needs a delegated `--cgroup-parent` subtree or a sandbox
   runtime; both are host-level changes and were deliberately left to a maintenance window.
7. **P-01 frame integrity** — still the one hypothesis with no evidence either way; it needs a staged
   feed and the AI engine's liveness verdict.
8. **Latency at scale** — correctness holds at 1 000 finishes but the median wait reaches 7.7 s (§13);
   separating lock-stripe contention from connection-pool queuing needs a profiled rerun.

---

## 12. Follow-up round — the lifecycle, live (2026-10-26)

**Why this round happened.** §11 item 2 was the honest gap: everything that needed a real assessment
rested on code review. So a fixture was built through the APIs and the whole lifecycle was driven over
HTTP. Doing that surfaced three defects and one configuration hole that no amount of reading had.

### What was built

A controlled fixture (explicit ids 9001+, deleted afterwards): an MCQ assessment with one section and
two questions, a Linux-capable assessment, one live booking slot, a booking per probe student, and
ingenrolled probe accounts created through `/auth/register`. The whole run is one script
(`/tmp/opencode/lifecycle_e2e.py`) with numbered assertions and exact-id cleanup.

### New findings

**F-08 (High) — a stray `finish` published a 0 % result and closed the seat.** A student whose booking
existed but who had never started (no attempt row, no answers — a stale tab, a retried request, or a
seat that was never admitted) could `POST /assessments/{id}/finish` and get a **200 with a published 0 %
result**. The grading run also flipped the booking to `COMPLETED`, which dropped the student out of the
roll-call (so the instructor could no longer mark them PRESENT) and locked them out of an exam they
never sat. Now: **409** ("There is nothing to submit for this assessment…) and nothing is written. The
legacy pre-V035 shape — no attempt row but real answers — still submits.

**F-09 (Medium) — the delete cascades could not delete anything that had attendance.**
`assessment_attendance` holds **NO ACTION** keys onto both `assessments` and `booking_slots`, and `DELETE
/api/assessments/{id}` did not remove the rows. Consequence: an assessment that was *actually sat* (had
a roll call) failed with **FK 1451** while one that was merely created deleted fine — the worst possible
shape for a cleanup path, because it only breaks on real data. `CourseService.deleteCourse` had the same
gap. Both cascades now delete the attendance rows before the assessment/bookings. Admin account deletion
was extended the same way earlier in this round (attendance on both ends — the student who was rolled
call and the instructor who marked them — plus section progress, time extensions and the attempt rows).

**F-10 (Medium) — student containers shared the default docker bridge.** Each exam container was started
with no `--network`, so every candidate's environment sat on the same bridge. Each of those containers
runs systemd + sshd with passwordless root, so one candidate could connect to a classmate's container and
read or alter their work mid-exam. Each environment now gets its **own** user-defined network
(`lap-linux-net-<assessment>-<student>`, created on start, removed on stop/sweep). Live proof: the
container's `NetworkMode` is that network, it has **exactly one member**, and from the student shell
`getent hosts assessment-backend|mysql|judge0-server|lap-mysql` resolves **nothing**. Internet egress is
preserved (networking assessments need it) — that egress was already an accepted residual, lateral
movement was not.

**P-05 (Medium) — domain-wide admin promotion is now opt-in.** `auth.admin-domains` granted ADMIN to
every address at the domain, *including accounts created by the public self-registration endpoint*, which
is a self-service privilege escalation for anyone who can receive mail there (an entire student cohort,
since the login domain is `@bitsathy.ac.in`). Domain promotion is now gated behind
`auth.admin-domain-auto-promotion` (default **false**); `auth.admin-emails` still works, and the startup
log says which mode is in effect. Proven live by running the image twice against the same database with
`AUTH_ADMIN_DOMAINS=@bitsathy.ac.in`: promotion off → the self-registered account is **STUDENT**;
`AUTH_ADMIN_DOMAIN_AUTO_PROMOTION=true` → **ADMIN**. The probe accounts were deleted afterwards.

### Live evidence (42/42 here; 45/45 after §13 added the legacy-table checks)

| Area | Result |
|------|--------|
| Attendance is the launch gate | no PRESENT mark → `POST /proctoring/sessions/start` **403** "Attendance pending…" and **no session created**; roll call lists both seats **ABSENT**; after PRESENT → **201** |
| Exam start | `start-exam` → **200** `IN_PROGRESS` + session token, exactly **one** attempt bound (`STARTED`) |
| Questions / answers | `my-questions` → **200**, 2 questions, **no `correctAnswer`**; both answers saved **200** |
| Live scoring | `section-progress` → `answeredQuestions 2`, `obtainedMarks 2.0`, `maxMarks 2.0` |
| Finish | `finish` → **200**, `totalScore 2.0`, `percentage 100.0`, verdict `CLEARED`; `result-status` `hasResult true`; attempt history **1** |
| F-07 severity | `MULTI_TAB` reported **LOW** → stored **HIGH**; an unknown type reported LOW → stays **LOW** |
| F-08 stray finish | `finish` on an unstarted booking → **409**; seat stays **BOOKED**, 0 results, attendance untouched |
| F-03 Linux gate | ABSENT → `POST /linux-env/9002/start` **403** "Attendance pending…"; after PRESENT → **200** `ready:true`, `whoami` → **student** |
| F-10 isolation | `NetworkMode=lap-linux-net-9002-<id>`, network members **1**, backend/MySQL/Judge0 names unresolved from the shell, no other container shares the network; `stop` removes container **and** network |
| P-02 concurrency | 6 genuinely parallel `finish` calls: **no 5xx**, exactly **1** result row, 1 distinct result id |
| F-09 cascade | `DELETE /assessments/9001` and `/9002` → **200** with attempts, results, attendance, section progress, sessions and bookings attached; **0** orphan rows afterwards |
| Account cascade | 12 leftover probe accounts (each owning attempts/results/sessions/violations) deleted through the admin API → **200**, no FK error, 0 rows left |

Also verified in a browser (no source change; checking the deployed bundle actually renders): admin login →
dashboard → **System Settings** (retention/cleanup cards present, `admin/settings` + `evidence-cleanup/status`
**200**), instructor → **Live Monitoring** hub and **Assessment Attendances** (empty-state copy, "0 of 0
present"), student → courses and profile (initial fallback, `profile/me` **200**), **0 console errors**.

### Residual risk accepted in the fixed area (F-01 / F-10)

1. **Host cgroup tree mounted read-write** — this image's systemd refuses to boot otherwise (both
   alternatives were tested). **Measured, and worse than "a DoS surface":** see §12's cgroup
   measurement — a student shell can write `cgroup.kill`, `memory.max` and `pids.max` on **other
   containers**, so this is cross-tenant, not merely host-wide.
2. **Internet egress** from the student container is unrestricted, because networking assessments need it.
3. **Judge0 still runs `privileged: true`** (its bundled isolate requires it) — documented trade-off,
   loopback-only mapping plus an auth token.

Going further on any of these needs gVisor / Firecracker / userns-remapped Docker, not a flag change.

### Gate on the cgroup change (deliberately not made)

Fixing the cgroup exposure means changing **host** cgroup configuration (a delegated
`--cgroup-parent` subtree bind-mounted rw while the root stays read-only, or a sandbox runtime).
That host is shared with unrelated projects (cvat, n8n, cms, expert, judge0), and a wrong
`cgroup.subtree_control` or a stale slice would affect all of them, not just this portal. So this
round **measured the exposure and changed nothing**: every probe was read-only (`test -w`, directory
listing, mount inspection) and no cgroup file was written, on the container's own cgroup or anyone
else's. The hardening is left as a maintenance-window change, specified below.

### Gates after the final edit

- backend `./mvnw -o clean test` → **601/601 BUILD SUCCESS**
- `corepack pnpm lint` EXIT 0, `corepack pnpm build` EXIT 0
- `git diff --check` clean; backend healthy; **0 ERROR** and no `HikariPool` warning during the 1 000
  finish wave
- deployed `app.jar` re-checked: contains `lap-linux-net-`, `admin-domain-auto-promotion` and the legacy
  cleanup SQL; no `src/main` file is newer than the image build
- database back to its pre-audit state: users **3**, assessments **0**, attempts **0**, results **0**,
  bookings **0**, attendance **0**, sessions **0**, violations **0**, slots **4**, `code_reviews`/
  `code_review_messages`/`assessment_slots` **0**; no `lap-linux-*` container or network left behind

---

## 13. Second follow-up — the open items, worked (2026-10-26, later)

### F-11 (Medium) — the legacy tables could still block three cascades · FIXED

`code_reviews`, `code_review_messages` and `assessment_slots` are created and maintained by the
runtime schema guard and have **no JPA entity**, but their constraints are real: `code_reviews` holds
NO ACTION keys onto `assessments`, `courses`, `users` **and `assessment_results`**. Effects, all
reproducible on real data and none visible when the tables are empty (which they were until this
round):

- `DELETE /assessments/{id}` failed with FK 1451 for any assessment that had ever had a code-review
  request — and died on the *result* delete too, because the review points at the result row;
- `DELETE /courses/{id}` failed the same way (the review references the course);
- deleting a student or an instructor who ever opened or answered a review failed, since both sides
  reference `users`.

Now cleaned by [LegacyTableCleanupRepository](../../backend/src/main/java/com/miniprojects/learnandassessportal/repository/LegacyTableCleanupRepository.java),
which runs **first** in all three cascades (messages → reviews → slots, because the messages point at
the review which points at the result) and is table-existence guarded, so a database without these
tables is a normal no-op rather than an error. Live-proven: a seeded review + message + legacy slot on
the fixture assessment, then `DELETE /assessments/9001` → **200**, all three row types gone, the
unrelated review kept; then admin account deletion of the owner → **200** with their reviews gone.

### P-02 — the slot-end race, exercised for real · 13/13

The old note said it "needs concurrent live sessions". It now has them: four students inside one exam
when the window closes, with `POST /finish`, the instructor's `terminate`, and an attendance flip to
ABSENT all released on the same barrier. Two runs, forcing both resolutions:

| Ordering | Finish | Terminate | Attendance | Outcome |
|----------|--------|-----------|------------|---------|
| finish wins (3 students) | **200** | 200 (after completion) | **409** (seat already closed) | graded, 1 result each |
| terminate wins (1 student) | **409** | 200 | 409 | attempt **TERMINATED**, **no result** |

Invariants held in both: **no 5xx**, never more than one result row per student, every attempt closed
(none left `IN_PROGRESS`/`SUBMITTED`/`EVALUATING`), no duplicate attempt, and every accepted finish
corresponds to a real result. The 409 on an attendance flip after completion is the correct answer —
the seat is no longer live.

### P-04 — the deadline load test · 11/11 at N=1000

N students seeded inside one exam, then N finishes fired at the same instant (`ThreadPoolExecutor(N)`
plus a barrier), then a second wave of repeat finishes.

| N | wall | p50 | p95 | p99 | max | 5xx | duplicate results |
|---|------|-----|-----|-----|-----|-----|-------------------|
| 100 | 1.4 s | 0.95 s | 1.29 s | 1.33 s | 1.34 s | 0 | 0 |
| 1000 | 14.3 s | 7.68 s | 13.70 s | 14.01 s | 14.11 s | 0 | 0 |

All 1 000 finishes returned **200**, exactly **1 000 result rows**, one per student, every attempt
`COMPLETED`, and the second wave added nothing. No `HikariPool` warning and no `ERROR` in the backend
log during the wave — the 120-connection pool queued rather than failed.

**The honest reading:** correctness scales cleanly; **latency does not**. Median finish goes from
0.95 s at 100 to 7.7 s at 1 000 (8×) while wall time grows 10×, i.e. throughput saturates around
70 finishes/s. Whether that is the 256 lock stripes or the pool is not separable from this run (both
are in the path). With the 300 s finish grace it is safe at 1 000, but a cohort much larger than that
on one deadline would see a long tail. That is the number P-04 asked for.

### The cgroup exposure, measured (and deliberately not touched)

A disposable container started with **exactly** the production flag set (own network, capability set,
`--cgroupns=host`, `/sys/fs/cgroup` rw) was inspected **read-only** — `test -w`, listing, mount
inspection. No cgroup file was written, in the probe container or anywhere else on the host:

| Probe | Result |
|-------|--------|
| `/proc/self/cgroup` inside | `0::/system.slice/docker-<id>.scope/init.scope` — the **host** namespace, not a private one |
| cgroup mount | `cgroup2 ... rw,nosuid,nodev,noexec,relatime,nsdelegate,memory_recursiveprot` |
| root of the cgroup fs | **writable** (`/sys/fs/cgroup`), and `cgroup.subtree_control` / `cgroup.procs` **writable** |
| **sibling containers** | **visible** (32 `docker-*` scopes) and their `cgroup.procs`, **`cgroup.kill`**, `memory.max`, `pids.max` all report **writable** |
| other projects by name | `cms-mysql`, `cvat_db`, `n8n-local-n8n-1`, `expert-postgres`, `linux-backend`, `judge0-server`, `lap-mysql`, `assessment-backend` — **all unreachable** (F-10 holds) |

So the residual is **not** "host-wide cgroup writes (DoS)" as previously described: a student shell
can target **another container's** cgroup — `cgroup.kill`, or a `pids.max`/`memory.max` of 1 — i.e.
cross-tenant denial of service, including the unrelated projects on this host. This is the most
serious thing found in this round and it is a **pre-existing F-01 residual**, not a regression.

**No host change was made, on purpose.** The fixes (a delegated `--cgroup-parent` subtree bind-mounted
rw with the root read-only, or gVisor/Firecracker/userns-remapped Docker) all change **host** cgroup
configuration, and this host runs other people's projects. A wrong `cgroup.subtree_control` or a
stale slice is host-wide, so the change belongs in a maintenance window with a rollback plan, not in
an audit pass. What this round adds is the measurement and the exact shape of the fix.

### The probes are now in the repository

`/tmp` dies with the machine, and these three probes are the only evidence for the paths above, so
they live in [scripts/e2e](../../scripts/e2e/README.md): `lifecycle_e2e.py` (45 checks),
`slot_end_race.py` (13), `load_finish.py [N]` (11), plus `sql.sh` and `fixture.sql`. All three were
re-run **from the repo** after the move: 45/45, 13/13, 11/11, each ending with zero residue. The README
records the traps that cost time here — cookie-only auth over loopback, one session per user, the
`@bitsathy.ac.in` + enrolled-account rule, the desktop User-Agent, and the slot not being
assessment-scoped.

### §5 status after this round

| # | Status |
|---|--------|
| P-01 frame integrity | **still unvalidated** — needs a staged/looped feed and the AI engine's own liveness verdict; the proxy path cannot answer it |
| P-02 slot-end race | **covered** (13/13, both resolutions) |
| P-03 Judge0 privileged | unchanged, documented trade-off |
| P-04 lock-stripe contention | **measured** (numbers above); correctness holds, latency grows 8× from 100 → 1 000 |
| P-05 admin-domain escalation | **fixed and proven live** |
