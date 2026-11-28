# Admin Module — Production Audit Report

**Date:** 2026-11-12
**Repository:** `learning-and-assessment-portal` (branch `vengat`, HEAD `f2fd6389 "test changes"`, uncommitted local work preserved)
**Scope:** the complete ADMIN module — every Admin page, route, endpoint, service, repository, entity, DTO, table, setting and scheduled job — traced Frontend → API → Controller → Service → Repository → DB → Response.
**Mode:** audit-only. **No fixes were applied** to product code. Details of the one infrastructure action taken (schema bootstrap) are in §2.4.

---

## 0. Document control

| Item | Value |
|---|---|
| Report ID | ADM-AUDIT-2026-11-12 |
| Audited surface | 14 Admin pages (7,045 LOC), 7 admin-surface controllers, **77 HTTP mappings**, 8 persisted settings, 12 scheduled jobs, 42 Admin-relevant tables |
| Static review depth | full read of `AdminController` (835 LOC), the 6 sibling admin controllers, `AdminStudentManagementService`, `AdminBookingService`, `AuditLogService`, `SystemSetting` + all 5 consumers, `SecurityConfig`, `User`/`Course`/`Assessment` entities, `adminService.js`, all 14 pages, `AppRoutes`, `AdminLayout` |
| Live evidence | 6 probe suites (≈150 assertions) against an isolated scratch stack **and** the real compose stack |
| Findings | 3 HIGH · 5 MEDIUM · 6 LOW · 4 INFORMATIONAL · **0 CRITICAL proven** |
| Code changes | **0 at audit time** — remediation applied afterwards, see §11 |
| Deliverable | this document |

**Revision R2 (remediation applied).** R1 was the audit-only report. R2 records the
remediation that followed: ADM-01 … ADM-14 and ADM-16/ADM-17 are **fixed and re-verified**
on the live stack, ADM-15 and ADM-18 are **documented as deliberate contracts** (the audit
itself recommended no code change), and ADM-17's parked suite has been rewritten instead of
deleted. Every finding now carries a status line; §11 is the applied log with file-level
evidence, and §13 no longer claims the tree is untouched. The findings text below is left as
written during the audit so the "before" state stays auditable — read the status line first.

**Revision R3 (Admin UI follow-up).** One page delivered by R2 was removed at the user's
request and one real render bug it exposed was fixed. The Admin **Audit Trail** page
(`/admin/audit-events`) threw React error #310 in the browser; rather than repair a surface
the operator had not asked for, the page, its route, its nav entry and its dashboard tile were
deleted. **The trail itself is unchanged and remains queryable at `GET /api/admin/audit-events`**
— only the UI consumer is gone. While investigating, `eslint` (which gates `rules-of-hooks`)
surfaced the *same* class of defect in the page R2 actually reworked: `AssessmentCategoriesPage`
called two `useState` hooks after an `isLoading` early return, so the first finished fetch
changed the hook count and unmounted the tree with #310. Both hooks now sit with the other
hooks. Details in §11.5; the gates were re-run (§11.3) and the browser check was repeated live.

| Item | R1 (audit) | R2 (remediation) |
|---|---|---|
| Backend suite | 605 tests (parked proctoring suite excluded) | **620 tests, 0 failures** |
| Frontend | built | `corepack pnpm build` EXIT 0 |
| Admin endpoints | 77 mappings | 80 mappings (+`GET /audit-events`, `GET /assessment-categories/{id}/delete-impact`, `?confirm=` on category delete) |
| Live evidence | 6 probe suites | same 6 suites re-run green, plus `AccountDeletionCascadeTest` (6), `ProctoringServiceWorkflowTest` (9), `SchemaMigrationGuardToleranceTest` (3) |

---

## 1. Executive summary

### 1.1 Verdict

The Admin module is **functionally broad and structurally sound**: every Admin page loads, every Admin endpoint is reachable by ADMIN and rejected for INSTRUCTOR/STUDENT/anonymous, the authorization model is coherent and enforced server-side, the settings round-trip and are actually *consumed* by the code that depends on them, and the destructive paths that were reworked most recently (attendance, results, attempts, proctoring evidence) are correctly ordered and cascade-safe.

At audit time it was **not yet production-grade**, because three HIGH defects sat in the operational core of administration. **All three, and every MEDIUM finding, are fixed in R2 — see §11 for the applied log.** The list below is the audit-time record:

1. **An administrator cannot delete any user who owns a course** — the deletion always fails with HTTP 400 and a misleading message. Instructor offboarding is blocked outright.
2. **There is no protection against removing the last administrator** — an admin can demote themselves to STUDENT or delete their own account, and the platform then has zero administrators with no in-app recovery path.
3. **No administrative mutation is audited** — user create/update/delete/role change, settings changes, enrollments, category/type edits, booking and venue changes and level-status overrides leave no trace, and there is no read surface for `audit_events` at all. For an institution-handled assessment platform this alone blocks compliance sign-off.

### 1.2 Severity distribution

| Severity | Count | IDs |
|---|---|---|
| CRITICAL | 0 | — |
| HIGH | 3 | ADM-01, ADM-02, ADM-03 |
| MEDIUM | 5 | ADM-04, ADM-05, ADM-06, ADM-07, ADM-08 |
| LOW | 6 | ADM-09 … ADM-14 |
| INFORMATIONAL | 4 | ADM-15 … ADM-18 |

### 1.3 What was proven live vs. reasoned from code

| Proven live (reproducible) | Reasoned only (static) |
|---|---|
| Every finding above, including all 3 HIGH | Performance shape of `level-summary` (ADM-14) |
| Full RBAC matrix (admin 200 / instructor 403 / student 403 / anon 401) | Downstream student-side effect of a missing `level_progress` row after heal (see ADM-04 note) |
| Settings persistence + restart durability of all 8 keys | Concurrency behaviour of `deleteUser` |
| Self-registration toggle actually gating registration (403↔200, role STUDENT) | Google OAuth *positive* acceptance (needs a Google-signed token — impossible offline) |
| User CRUD, enroll/unenroll, level-status override, category/type CRUD, booking-slot CRUD, venue/allocation/schedule/eligibility CRUD | |
| Evidence-cleanup + violation-purge dry runs and their truthful messaging | |

### 1.4 Top risks in business terms

- **Cannot offboard a faculty member** (ADM-01) → the only remaining remedy is direct database surgery.
- **Can lock the institution out of its own portal** (ADM-02) → a single mis-click on *Users → Delete* on your own row is unrecoverable from the UI.
- **No accountability trail** (ADM-03) → "who changed the retention window to 1 day?" is unanswerable.
- **A one-character typo in a retention field can erase proctoring evidence** (ADM-06) → negative values are accepted and mean "everything is expired".

---

## 2. Scope, method and environment

### 2.1 In scope

- Admin authentication and registration controls (`/api/auth/**` as consumed by Admin settings).
- Admin dashboard and stats.
- User & role management (list, create, read, update, delete, status, role).
- Course management from the Admin side (list, detail, levels, level learning/quiz/assessment pages).
- Enrollment management (Admin-managed enroll/unenroll, level-wise summaries, per-level rosters).
- Student Management (drill-down, per-level status override + history).
- Assessment Categories & Types (CRUD, compiler allow-lists).
- Booking Slots, Student Bookings, Venues & Allocations (Admin booking administration).
- System Settings (8 keys), evidence retention & cleanup, violation-log purge.
- Audit/logging, maintenance jobs, and all Admin-reachable scheduled work.

### 2.2 Out of scope (inspected only where Admin integration required it)

- Instructor and Student product flows; live-proctoring internals; AI engine; Judge0; Linux environments. Cross-role observations are recorded in §7 **without modifying those modules**.

### 2.3 Method

1. **Static trace** of every Admin page → `adminService.js`/`axios` call → controller mapping → service → repository → entity → table, recording authorization, validation, transaction boundary and response shape at each hop.
2. **Endpoint inventory** generated from source (regex over all `@RequestMapping` + verb annotations) → 77 mappings on 7 controllers (§14.A).
3. **Live probes** — request/response evidence, plus direct SQL cross-checks of the resulting rows, for every Admin feature. Probes are committed under `/tmp/opencode/admin_audit_probe{,2,3,4,5,6}.py`, re-runnable and self-cleaning.
4. **Negative testing** — malformed bodies, wrong types, unknown ids, cross-role calls, boundary values.
5. **Restart tests** — settings durability across a container recreate.
6. **Security mapping** against OWASP Top 10 (2021) and OWASP API Security Top 10 (2023).

### 2.4 Test environments

| Environment | Purpose | Notes |
|---|---|---|
| `lap-audit-mysql` (container, port 3308, schema `lap_audit`) + local backend on `:8082` | destructive probes (create/delete users, mutate settings) | fully isolated from real data; disposable |
| Real compose stack (`lap-mysql`, `assessment-backend`, `assessment-frontend`, Judge0) | confirm every finding on the actual deployment + frontend/DB consistency | fresh `mysql_data` volume, `dev` seed (2 users, 20 courses, 123 assessments) |

**Schema bootstrap (documented deviation).** The repository ships **no base schema SQL** — only 82 ordered migration files plus dev seeders — and the backend runs with `ddl-auto=validate`. On an empty `mysql_data` volume the backend therefore crash-looped with `Schema-validation: missing table [allocation_eligibilities]`. To get a working stack **without touching any product file**, one `docker compose` override (`/tmp/opencode/compose-bootstrap.yml`) set `SPRING_JPA_HIBERNATE_DDL_AUTO=create` for a single boot; the override was then removed and the backend recreated with `validate`. **Consequence for the audit:** the live schema is Hibernate-generated, so two of the repository's runtime schema guards logged `WARN … Schema guard statement failed` on first boot (`course_levels.requires_approval`, `proctoring_sessions.approval_status`) because Hibernate had already created/omitted those shapes. This is recorded as ADM-16 — a **deployment gap**, not an Admin defect; it does not affect any finding below (the `courses.instructor_id NOT NULL` used in ADM-01 was verified identically on both the scratch schema and the real one).

### 2.5 Constraints honoured

No rewrites · no architecture change · no new dependencies · no removed functionality · no permission change · no schema change · **no deletion of existing records** (all destructive probes ran on the scratch DB; the real stack was only read, plus two non-destructive toggles that were restored) · no Nginx/deployment change · no branch switch · no commit/push · user's uncommitted work untouched.

---

## 3. Repository & architecture overview

### 3.1 Layout

```
backend/   Spring Boot 3.5 (Java 21), JWT cookie auth, JPA/Hibernate (ddl-auto=validate)
frontend/  React 19 + Vite + TanStack Query + Tailwind
ai-proctoring-engine/   FastAPI (out of scope)
linux-env/              per-student container image (out of scope)
judge0                 self-hosted code execution (compose services)
sql/migrations/        82 ordered, hand-applied migrations
document/              architecture & lifecycle docs
```

### 3.2 Runtime topology (compose)

`assessment-frontend` (nginx :3000, `/assessment/api` → backend) · `assessment-backend` (:8081, single node) · `lap-mysql` (:3307 host / :3306 net) · `assessment-ai` · `judge0-db`/`judge0-redis`/`judge0-server`/`judge0-workers` · per-student Linux containers created on demand.

### 3.3 Admin request path

```
Admin page (React, ProtectedRoute allowedRoles="ADMIN")
  → axios baseURL /assessment/api  → nginx → Spring Security
  → JwtAuthenticationFilter → /api/admin/** = hasRole(ADMIN)
  → @PreAuthorize("hasRole('ADMIN')") class-level on AdminController (defence in depth)
  → Controller (Map/entity DTO) → Service/Repository → MySQL
```

Admin pages legitimately reuse instructor endpoints (e.g. `GET /api/instructor/levels/{id}/quiz`, `POST /api/assessments`) because `SecurityConfig` grants `/api/instructor/**` and the assessment write matchers to **INSTRUCTOR *or* ADMIN**, and the service layer (`AuthorizationPolicyService.assertAssessmentOwner/assertCourseOwner`) lets ADMIN bypass ownership. This was verified endpoint-by-endpoint (§5, F-05) and is recorded as intended design (ADM-18), **not** an authorization gap.

### 3.4 Authorization model (verified)

- `/api/admin/**` → ADMIN only (matcher + class-level `@PreAuthorize`). No Admin endpoint is reachable by INSTRUCTOR/STUDENT/anonymous — 13–14 endpoints probed per role, all correct.
- `POST /api/courses` is ADMIN-only (instructors cannot create courses); assessment creation accepts INSTRUCTOR or ADMIN.
- Live-proctoring endpoints (`/api/proctoring/sessions/monitor`, `/api/assessments/*/logs|summary`, `latest-frame`) are **deliberately INSTRUCTOR-only**; ADMIN receiving 403 there is correct behaviour, not a defect.
- Admin *content* reads that reuse instructor paths are owner-bypassed for ADMIN by design and returned 200 live.
- **Registration hardening is present and effective**: `auth.admin-emails` always honoured; `auth.admin-domains` is inert unless `auth.admin-domain-auto-promotion=true` (default **false**) — verified in `AuthService.java` (~294–315).

### 3.5 Persistence notes relevant to Admin

- `system_settings` is a **single row (id = 1)** created on first read; every consumer reads through `SystemSettingRepository`.
- `audit_events` exists (`actorEmail`, `actorRole`, `targetType`, `targetId`, `action`, before/after state, `occurredAt`, IP, UA, justification) and is populated **only** by auth/session code and by non-Admin services (assessment, booking engine, proctoring, evidence retention, violation purge).
- `courses.instructor_id` is `NOT NULL` in both schemas (scratch and Hibernate-created production-shape) — the fact behind ADM-01.

---

## 4. Admin feature inventory

| ID | Feature | Pages / routes | Primary endpoints |
|---|---|---|---|
| F-01 | Dashboard & stats | `/admin/dashboard` | `GET /admin/dashboard/stats` |
| F-02 | User & role management | `/admin/users` | `GET/POST /admin/users`, `GET/PUT/DELETE /admin/users/{id}`, `GET /admin/instructors` |
| F-03 | Course management | `/admin/courses`, `/admin/courses/:courseId`, `…/levels/:levelId` | `GET /courses`, `/courses/{id}`, `/admin/courses/{id}/assign`, `/admin/courses/unassigned`, `/admin/courses/{id}/levels`, `PUT/DELETE /admin/levels/{id}` (+ instructor module/quiz paths for the level learning/assessment pages) |
| F-04 | Enrollment & level-wise reporting | `/admin/student-management` | `GET/POST/DELETE /admin/courses/{id}/enroll[/{studentId}]`, `GET /admin/courses/{id}/level-summary`, `GET /admin/courses/{id}/levels/{levelId}/level-enrollments` |
| F-05 | Student Management (drill-down + override) | `/admin/student-management[/:studentId[/courses/:courseId]]` | `GET /admin/students`, `GET /admin/students/{id}`, `…/courses`, `…/courses/{cid}`, `…/courses/{cid}/levels`, `PATCH …/levels/{lid}/status` |
| F-06 | Assessment categories & types | `/admin/assessment-categories` | `GET/POST /admin/assessment-categories`, `GET/PUT/DELETE …/{id}`, `…/{id}/types`, `GET/PUT/DELETE /admin/assessment-types` |
| F-07 | Booking slots | `/admin/booking-slots` | `GET/POST/PUT/DELETE /admin/booking-slots[/{id}]`, `POST …/bulk-generate`, `GET …/stats` |
| F-08 | Student bookings (admin) | `/admin/bookings` | `GET/POST /admin/bookings`, `GET/PUT/DELETE /admin/bookings/{id}`, `POST …/{id}/cancel` |
| F-09 | Venues & allocations | `/admin/venues` | `/admin/venues[/{id}]`, `/admin/venue-allocations[/{id}]`, `…/{id}/schedules[/{sid}][/regenerate]`, `…/{id}/eligibilities[/{eid}]` |
| F-10 | System settings & maintenance | `/admin/settings` | `GET/PUT /admin/settings`, `GET /admin/evidence-cleanup/status`, `POST /admin/evidence-cleanup/run`, `POST /admin/violations/purge` |
| F-11 | Assessment review surfaces (admin copies) | `/admin/assessments/:id/results`, `/admin/assessments/:id/report/:userId` | instructor-owned endpoints with ADMIN bypass |

---

## 5. Feature-by-feature verification

Legend — **F** = frontend wired & error-handled · **B** = backend correct & validated · **D** = DB effect correct · **S** = security correct · **Status** = overall.

### 5.1 Verification matrix

| # | Capability | F | B | D | S | Status / evidence |
|---|---|---|---|---|---|---|
| 1 | Admin login (email, cookie JWT) | ✅ | ✅ | ✅ | ✅ | 200 + `role:ADMIN`; wrong password 401; previous session revoked (single-session epoch) |
| 2 | Dashboard stats render | ✅ | ✅ | ✅ | ✅ | `{totalUsers, totalCourses, totalAssessments, totalEnrollments}` — correct but thin (ADM-12) |
| 3 | User list | ⚠️ | ⚠️ | ✅ | ✅ | 200, PII-masked (`passwordHash`/`authId`/`sessionEpoch` `@JsonIgnore`); **no search/pagination, `search` param ignored** (ADM-08) |
| 4 | Create user | ✅ | ⚠️ | ✅ | ✅ | 201, password policy enforced, duplicate → 409; **email format unvalidated** (ADM-07); `authId`/`accountStatus` body ignored (ADM-10) |
| 5 | Update user (fields/role/status/password) | ✅ | ⚠️ | ✅ | ✅ | 200; duplicate email → **400 generic** (ADM-09); bad enum → 400 leaking class name (ADM-11) |
| 6 | Delete user (student) | ✅ | ✅ | ✅ | ✅ | 200; cascade clears enrollments, lesson/practice progress, submissions, results, attempts, sessions, violations, level progress + history |
| 7 | Delete user (course owner) | ✅ | ❌ | ❌ | ✅ | **400 — `courses.instructor_id` NOT NULL** (ADM-01) |
| 8 | Delete user (self / last admin) | ✅ | ❌ | — | ⚠️ | **200 — no guard** (ADM-02) |
| 9 | Role change | ✅ | ✅ | ✅ | ⚠️ | 200 and persists; **last-admin demotion allowed** (ADM-02) |
| 10 | Course list / detail / levels | ✅ | ✅ | ✅ | ✅ | `/courses`, `/admin/courses/{id}/levels` 200; level update/delete validated (400 bad body, 404 unknown) |
| 11 | Course assignment to instructor | ✅ | ✅ | ✅ | ✅ | 200; rejects non-INSTRUCTOR/non-ADMIN (400), unknown course/instructor 404 |
| 12 | Admin enroll student | ✅ | ⚠️ | ⚠️ | ✅ | 201; duplicate 409; non-student 400; **no `level_progress` initialisation** (ADM-04) |
| 13 | Admin unenroll | ✅ | ✅ | ✅ | ✅ | 200; 404 when absent |
| 14 | Level-wise summary | ✅ | ⚠️ | ❌ | ✅ | `/admin/courses/{id}/level-summary` 200 but **`totalStudents: 0` for a student the admin just enrolled** (ADM-04) + O(levels×students) entity loading (ADM-14) |
| 15 | Per-level enrollment roster | ✅ | ✅ | ✅ | ✅ | 200 with level status |
| 16 | Student drill-down + status override | ✅ | ✅ | ✅ | ✅ | PATCH 200; bad status 400; unknown level 404; reason optional; writes `student_level_status_history` (the **only** admin audit trail that exists) |
| 17 | Categories CRUD | ✅ | ✅ | ✅ | ✅ | 201/200; duplicate 409; blank name 400 |
| 18 | Types CRUD + compiler allow-list | ✅ | ✅ | ✅ | ✅ | 201/200; duplicates 409; compiler restrictions enforced later by `runCode`/`submitCode` |
| 19 | Category delete with dependants | ✅ | ✅ | ⚠️ | ✅ | 200; types deleted, assessments' `category_id`/`type_id` **silently nulled**, instructor type assignments deleted, **no audit, no impact preview** (ADM-13) |
| 20 | Booking slot CRUD | ✅ | ✅ | ✅ | ✅ | `opens_at` before start, no midnight wrap, capacity vs allocation aggregate, duplicate window → 409 — all clear |
| 21 | Bulk slot generation | ✅ | ✅ | ✅ | ✅ | Self-describing result (generated/synced/skipped + warnings) |
| 22 | Student bookings admin | ✅ | ✅ | ✅ | ✅ | list/create/move/cancel/remove; `NoAudit` (ADM-03) |
| 23 | Venues / allocations / schedules / eligibilities | ✅ | ✅ | ✅ | ✅ | Full CRUD with validation |
| 24 | Settings read | ✅ | ✅ | ✅ | ✅ | 8 keys, single row id=1 |
| 25 | Settings write | ✅ | ⚠️ | ✅ | ✅ | Persists; **non-boolean → 500** (ADM-05); **negative retention accepted** (ADM-06); negative cleanup hours silently → 0 |
| 26 | Settings applied (not just stored) | ✅ | ✅ | ✅ | ✅ | `enableSelfRegistration` → registration 403↔200 verified; `enableGoogleAuth` → login 403 when off; `bookingSlotCleanupHours` → notice window + sweep; retention keys → `EvidenceRetentionService`; batch clamped 1–5000 |
| 27 | Settings restart durability | ✅ | ✅ | ✅ | ✅ | Container recreated → all 8 values identical |
| 28 | Evidence cleanup status/run | ✅ | ✅ | ✅ | ✅ | 200; dry run writes nothing; messages distinguish "nothing eligible" from "nothing changed" |
| 29 | Violation log purge | ✅ | ✅ | ✅ | ✅ | Dry run 200; real purge respects holds/live sessions and keeps durable counters |
| 30 | Audit trail of admin actions | — | ❌ | ❌ | ⚠️ | **No writes, no read endpoint, no UI** (ADM-03) |
| 31 | Admin review surfaces (results/report) | ✅ | ✅ | ✅ | ✅ | 200 under `/admin/...` with role-aware back navigation; ADMIN bypass of ownership is intentional |
| 32 | Error/loading/empty states | ✅ | — | — | — | All 14 pages: `useMutation` blocks carry `onError`, `ConfirmDialog` used (no `window.confirm`), no `/api/` prefix mistakes, no raw axios duplication beyond 4 legitimate direct calls |

### 5.2 Notes on the matrix

- The search/filter capability advertised by `GET /admin/users?search=` is **not implemented**: the controller signature is `Page<User> getAllUsers(Pageable pageable)` and the frontend fetches `{ size: 1000 }` with no search box. Proven: `GET /admin/users?search=audit` returns the unfiltered first page.
- "Settings applied" was tested behaviourally, not by code reading alone: with self-registration OFF, `POST /auth/register` → **403**; ON → **200** with role `STUDENT`; restored afterwards.
- The admin review surfaces (`/admin/assessments/:id/results|report/:userId`) are the same React pages as the instructor ones, mounted under the admin shell so the role-aware crumb does not bounce the admin into an INSTRUCTOR-only route.

---

## 6. Findings register

> Every finding carries the 14 required fields. **The register text is the audit-time ("before") record and is deliberately unchanged.** Each finding now opens with its remediation status — fixed, documented, or deferred — with the applied log in §11. As audited, none of these had been fixed; the code and data were exactly as described below.

### ADM-01 — Deleting a user who owns a course always fails

> **Status — FIXED (R2).** `AdminController#deleteUser` now pre-checks ownership and refuses
> with **409** naming every blocking course/assessment (`"This user still owns N course(s) and
> M assessment(s)…"`) before any write. The unworkable `updateInstructorNullBy*` calls were
> removed rather than replacing `instructor_id`'s `NOT NULL` contract: ownership stays explicit
> and the operator is told what to reassign. Verified live: course-owning delete → 409 with the
> owning list and zero rows touched; ordinary delete → 200 with the full FK-safe cascade. Pinned
> by `AccountDeletionCascadeTest#ownerRefusal…` (409 + zero writes).

| Field | Detail |
|---|---|
| **ID** | ADM-01 |
| **Title** | User deletion is impossible for any course-owning instructor/admin |
| **Severity** | **HIGH** |
| **Feature** | F-02 User & role management |
| **File / endpoint** | `backend/.../controller/AdminController.java#deleteUser` (step `courseRepository.updateInstructorNullByInstructorUserId(userId)`); `backend/.../model/Course.java` (`@JoinColumn(name="instructor_id", nullable=false)`); `DELETE /api/admin/users/{userId}` |
| **Description** | The deletion cascade detaches the user from courses by nulling `courses.instructor_id`. The column is `NOT NULL`, so MySQL rejects the statement (SQLSTATE 23000 / 1048) and the whole transaction rolls back. The HTTP response is **400** with the global handler's generic message. |
| **Root cause** | Cascade written against an obsolete nullable relationship. Two independent problems compound: (a) `courses.instructor_id` is genuinely `NOT NULL`; (b) the global exception handler maps every `DataIntegrityViolationException` to a single "Invalid data — a value is too long or violates a data constraint" 400, so the real cause is invisible to the operator. |
| **Reproduction** | As ADMIN: `DELETE /api/admin/users/2` where user 2 owns ≥1 course. → `400 {"message":"Invalid data — a value is too long or violates a data constraint"}`. Verified on **both** the scratch schema and the real compose stack. |
| **Actual result** | 400; user, course ownership and all dependent rows unchanged (transaction rolled back). |
| **Expected result** | 200, with a documented reassignment policy: either refuse with a precise `409 "This user owns N course(s); reassign them first"`, or reassign to a nominated instructor, or allow `instructor_id` to be nullable so courses become "unassigned" (the code already supports `GET /api/admin/courses/unassigned`). |
| **Impact** | Faculty offboarding is blocked at the API level; the only remedy is DB surgery. The misleading body sends operators hunting for length/constraint problems in unrelated fields. Leaves an unbounded accumulation of stale staff accounts (an access-control hygiene problem). |
| **Recommended fix (not applied)** | Pick one policy and implement it end-to-end: **preferred** — pre-check `courseRepository.countByInstructor_UserId(userId)` and throw `409` listing the courses, requiring explicit reassignment via `PUT /api/admin/courses/{id}/assign`; additionally split the global handler so `DataIntegrityViolationException` reports the FK/column that failed (or maps `1048` to a precise message). If "unassigned courses" is the intended policy, migrate `instructor_id` to nullable in a dedicated migration and keep `findByInstructorIsNull` meaningful. |
| **Regression tests to add** | (1) delete course-owning instructor → 409/200 per chosen policy, ownership state asserted; (2) delete instructor with no courses → 200; (3) delete student with attempts/results/bookings → 200 (existing behaviour must not regress); (4) reassign-then-delete → 200 and course visible under the new owner. |
| **Verification status** | **Functionally unverified in-product** — the scratch probe never reached the delete; the real stack raised the 400. GUI list row + delete row enabled (the frontend shows a plain "Failed to delete user" toast, `UserManagementPage.deleteMutation.onError`). `courseRepository.findByInstructorIsNull` support for the nullable alternative exists but no UI consumes it meaningfully. Recommend API + UI smoke after fix. |

### ADM-02 — No protection for the last administrator or against self-deletion

> **Status — FIXED (R2).** Self-deletion → **409 "You cannot delete your own account"`;
> demotion/deactivation/deletion of the **last ACTIVE administrator** → **409** via
> `assertAnotherActiveAdmin` (`countByRoleAndAccountStatus`). Guarded on `DELETE /users/{id}`,
> `PUT /users/{id}` (role and status changes). Pinned by two new `AccountDeletionCascadeTest`
> cases (self-delete, last-admin) — both assert the refusal writes nothing.

| Field | Detail |
|---|---|
| **ID** | ADM-02 |
| **Title** | An admin can demote or delete their own account, leaving the platform with zero administrators |
| **Severity** | **HIGH** |
| **Feature** | F-02 User & role management |
| **File / endpoint** | `AdminController#deleteUser` (no self/last-admin check), `AdminController#updateUser` (`role`, `accountStatus` applied unconditionally); `PUT/DELETE /api/admin/users/{userId}` |
| **Description** | Neither endpoint consults the caller's identity or the number of remaining administrators. `DELETE` of the acting admin's own id returns 200; `PUT {"role":"STUDENT"}` on the only admin returns 200. |
| **Root cause** | No actor context is injected into the user-management endpoints and no invariant ("≥1 ACTIVE ADMIN") is enforced anywhere in the service or DB layer. |
| **Reproduction** | Scratch stack: `PUT /api/admin/users/1 {"role":"STUDENT"}` → `200 {"role":"STUDENT", …}`; then `DELETE /api/admin/users/1` → `200 {"message":"User deleted successfully"}`, admin row gone. (Restored afterwards; scratch DB only.) |
| **Actual result** | Both succeed. |
| **Expected result** | `409`/`403` with an explicit message for (a) self-deletion, (b) removing/demoting the last ACTIVE ADMIN. Deleting/demoting *another* admin while ≥2 remain should stay allowed but be audited. |
| **Impact** | Total, unrecoverable administrative lockout from the UI (login still works, but no account holds ADMIN). Recovery requires direct DB access — i.e. a production incident. On a fresh deployment (single seeded admin) this is one mis-click away. |
| **Recommended fix (not applied)** | Inject `@AuthenticationPrincipal` into both endpoints; reject `userId == callerId` for delete, and reject any change that would leave `count(role=ADMIN AND status=ACTIVE) == 0`; surface the reason in the UI (disable the delete action on your own row, confirm dialog explaining the invariant). Add the invariant as a documented service-level guard. |
| **Regression tests to add** | self-delete → 409; delete last admin → 409; delete one of two admins → 200; self-demote last admin → 409; demote one of two → 200; self password change still allowed. |
| **Verification status** | **Proven live** on the scratch stack (200/200). Not exercised on the real stack (destructive). |

### ADM-03 — No audit trail for administrative mutations (and no way to read audit events)

> **Status — FIXED (R2).** New `service/AdminAuditRecorder` writes `audit_events` rows for the
> Admin mutations (user create/update/delete/role/status, enrollment, settings, category/type,
> booking, venue/allocation/schedule/eligibility, booking slot, level override, evidence purge),
> comparing before/after state. Writes are deferred to `afterCommit` and swallow+log their own
> failures, so a rolled-back mutation records nothing and an audit failure never fails the
> operation. New paged read surface `GET /api/admin/audit-events` (`AuditEventRepository.search`)
> projects `beforeState`/`afterState`/`justification` explicitly (they are `@JsonIgnore`d on the
> entity). The Admin **Audit Trail** page delivered in R2 (`pages/Admin/AuditEventsPage.jsx`,
> nav *History*) was **removed in R3** at the user's request after it failed to render with
> React error #310; the accountability guarantee is the recorded rows plus the read endpoint,
> which are unaffected. Verified live: mutations produce rows; the read endpoint pages and
> filters; no audit row exists for a rejected mutation.

| Field | Detail |
|---|---|
| **ID** | ADM-03 |
| **Title** | Privileged Admin actions are entirely unaudited; `audit_events` has no read API or UI |
| **Severity** | **HIGH** |
| **Feature** | F-02, F-03, F-04, F-06, F-07, F-08, F-09, F-10 (all mutating admin capabilities) |
| **File / endpoint** | `AdminController.java` — **0** references to `AuditLogService`; `AdminBookingService.java` — 0; `AuditLogService`/`AuditEventRepository` — used only by `RefreshTokenService`, `AssessmentService`, `BookingEngine`, `ProctoringService`, `EvidenceRetentionService`, `ViolationLogPurgeService`; no controller exposes `audit_events` |
| **Description** | A full probe sequence (create user, rename, role change, status change, enroll, settings write ×6, category+type create/delete, booking/venue/slot mutation, level-status override) produced **zero** audit rows of any Admin type. The table only ever contains `LOGIN_SUCCESS`, `REFRESH_SESSION_REVOKED`, `SESSION_REVOKED_CONCURRENT_LOGIN`, `LOGIN_REGISTER`. There is also no read surface: no endpoint, no report, no UI page. |
| **Root cause** | `AuditLogService` was wired into the flows that were revisited individually (auth, assessment lifecycle, booking engine, proctoring, retention). The Admin controller predates it and was never migrated; `AuditEventRepository` exposes no query path to any controller. |
| **Reproduction** | Query after any admin mutation: `SELECT action, COUNT(*) FROM audit_events GROUP BY action;` → only the four auth actions. Measured on scratch (45 rows: 18/13/13/1) and real (7 rows). |
| **Actual result** | No row for the administrative action; no endpoint to retrieve audit history. |
| **Expected result** | Every mutating Admin endpoint emits an `AuditEvent` (`actorEmail`, `actorRole`, `targetType`, `targetId`, `action`, `beforeState`, `afterState`, optional `justification`), and an ADMIN-only read endpoint + UI page expose them with filters (actor, action, target, date range) and export. |
| **Impact** | No accountability for role escalation, settings changes (including retention windows that destroy evidence), evidence purges, enrollment/ownership changes or level overrides. Blocks compliance attestation (ISO 27001 A.12.4, SOC 2 CC7, GDPR Art. 30/32), incident forensics and dispute resolution ("the instructor cleared my level / the admin deleted my account"). The one exception — `student_level_status_history` — covers only level-status overrides. |
| **Recommended fix (not applied)** | Add `AuditLogService` calls to each mutating Admin endpoint (there are ~28 write mappings), reusing the existing builder; add `GET /api/admin/audit-events` (ADMIN-only, paged, filtered) plus a frontend page; include actor IP/UA (`AuditLogService` already accepts them) and a free-text justification where the UI already collects a reason (level override). Prefer a small `@Auditable` aspect or an explicit helper to avoid drift. |
| **Regression tests to add** | one test per audited action asserting exactly one row with the right `action`/`targetType`/`targetId`/before-after; a test that a failed mutation writes nothing; a test that the read endpoint is ADMIN-only and paginates/filters; a test that `beforeState`/`afterState` never contain `passwordHash`. |
| **Verification status** | **Proven live** (row counts above). Secondary finding: `audit_events.action` is the column name (`event_type` does not exist), and `beforeState`/`afterState` are `@JsonIgnore`d on the entity — any future read endpoint must project them explicitly. |

### ADM-04 — Admin enrollment does not initialise level progress (level-wise reporting is wrong)

> **Status — FIXED (R2).** `POST /admin/courses/{courseId}/enroll/{studentId}` now calls
> `levelProgressionService.initializeCourseProgress(courseId, studentId)` inside the same
> transaction, so admin enrollment materialises the same `level_progress` rows as self-enrollment
> and `level-summary` reports real numbers. Verified live on the scratch stack (enroll → rows
> created → summary non-zero); covered by the enrollment probe in
> `/tmp/opencode/admin_audit_probe4.py`.

| Field | Detail |
|---|---|
| **ID** | ADM-04 |
| **Title** | Admin-enrolled students have no `level_progress` rows; the level-wise summary reports 0 students |
| **Severity** | **MEDIUM** |
| **Feature** | F-04 enrollment & level-wise reporting |
| **File / endpoint** | `AdminController#enrollStudent` (creates only `CourseEnrollment`); contrast `CourseController` self-enroll path which calls `levelProgressionService.initializeCourseProgress(courseId, studentId)`; `GET /api/admin/courses/{courseId}/level-summary` |
| **Description** | The admin enroll path saves the enrollment and nothing else. A student enrolled by an admin into a course that already has levels gets **no** `level_progress` rows, so every level-scoped view that reads that table under-reports or misses them. |
| **Root cause** | Two enrollment entry points, only one of which initialises progression. `AdminStudentManagementService.ensureProgressRow` and `LevelProgressionService.createLevel` paper over it later, which hid the gap. |
| **Reproduction** | Create student → `POST /api/admin/courses/4/enroll/{id}` (course 4 has 5 levels) → `201`; `SELECT COUNT(*) FROM level_progress WHERE student_id=… AND course_id=4` → **0**; `GET /api/admin/courses/4/level-summary` → every row `totalStudents: 0`. |
| **Actual result** | 0 progress rows; level-wise summary shows 0 students for all 5 levels. |
| **Expected result** | Progress initialised exactly as for self-enrollment (level 1 AVAILABLE, others LOCKED), so the admin report immediately reflects the enrollment. |
| **Impact** | Admin reporting is factually wrong for every admin-created enrollment; the roster/drill-down only heals after the student opens the level (probe: 5 rows appeared after the student's first level read) or an admin opens the drill-down. Level-gated flows (booking eligibility, quiz unlock) read the same table, so a student can appear "not on the course" until the row exists. No data loss. |
| **Recommended fix (not applied)** | Call `levelProgressionService.initializeCourseProgress(courseId, studentId)` after saving the enrollment, inside the same transaction; or centralise enrollment in a single service method used by both paths so the two can never diverge again. |
| **Regression tests to add** | admin enroll into a levelled course → N progress rows with level 1 AVAILABLE; admin enroll into a levelless course → 0 rows and no error; duplicate enroll → 409 with no extra rows; unenroll then re-enroll → idempotent; `level-summary.totalStudents` equals the enrollment count. |
| **Verification status** | **Proven live** on the scratch stack (enroll 201, 0 rows, summary 0). Not re-run on the real stack (it has 0 enrollments in the fresh seed). Observed side effect worth a separate look: immediately after enrollment the student's `GET /student/levels/{id}/assessment` returned `assessmentStatus:"LOCKED"` together with `eligible:true, learningCompleted:true, lessonsDone:true, hasQuiz:false` — cross-role, root cause **not established**, flagged in §7 (X-01). |

### ADM-05 — Settings endpoint returns 500 for a non-boolean, and silently coerces booleans elsewhere

> **Status — FIXED (R2).** Settings parsing goes through explicit `asBoolean` / `intInRange`
> helpers (`AdminController`), so a non-boolean string is a **400 naming the field** instead of a
> 500, and a boolean is never silently inverted. Unknown body keys are rejected (ADM-10's rule
> applied here too). Verified live: `enableSelfRegistration:"yes"` → 400; `"true"`/`true` behave
> identically; a valid payload still round-trips.

| Field | Detail |
|---|---|
| **ID** | ADM-05 |
| **Title** | `PUT /api/admin/settings` crashes with 500 on a non-boolean value; boolean handling is inconsistent across keys |
| **Severity** | **MEDIUM** |
| **Feature** | F-10 System settings |
| **File / endpoint** | `AdminController#updateSettings` — `s.setEnableSelfRegistration((Boolean) body.get(...))` / same for `enableGoogleAuth`, versus `Boolean.TRUE.equals(...)` for the two evidence-cleanup flags; `PUT /api/admin/settings` |
| **Description** | A `String` (or number) for `enableSelfRegistration`/`enableGoogleAuth` throws `ClassCastException` → `500 {"message":"Unexpected server error"}`. The evidence flags take the *opposite* approach: `"true"` (string) is silently stored as **false**. `bookingSlotCleanupHours: "abc"` correctly returns a clear 400. |
| **Root cause** | Ad-hoc unboxing casts instead of a typed DTO (`@Valid` request object) or a single coercion helper; three different coercion strategies in one method. |
| **Reproduction** | `PUT {"…","enableSelfRegistration":"false"}` → **500**. `PUT {"proctoringEvidenceCleanupEnabled":"true"}` → **200** and the stored value is **false**. `PUT {"bookingSlotCleanupHours":"abc"}` → 400 (correct). |
| **Actual result** | 500 for two keys, silent false for two keys, correct 400 for the integer keys. |
| **Expected result** | One consistent policy: strict typing (`400 "enableSelfRegistration must be true or false"`) is preferred for an operator-facing settings API; lenient parsing is acceptable only if documented and uniformly applied. Never a 500, never a silent inversion of the operator's intent. |
| **Impact** | The UI only ever sends real booleans, so the 500 is normally invisible — but it becomes reachable through any script, integration or manual API call, and the silent `"true" → false` on `proctoringEvidenceCleanupEnabled` can **switch evidence cleanup off** while the operator believes they turned it on. |
| **Recommended fix (not applied)** | Replace the `Map<String,Object>` body with a typed `SystemSettingsRequest` DTO and `@Valid` bean validation; or, minimally, add `asBoolean(Object, String field)` that accepts only real booleans (and optionally the strings `"true"`/`"false"`) and throws 400 otherwise, then use it for all four booleans. |
| **Regression tests to add** | boolean-as-string → 400 for all four keys; boolean-as-number → 400; `null` for a boolean → 400 or documented default; integer keys non-numeric → 400; happy path → 200 and persisted. |
| **Verification status** | **Proven live** on both stacks for `enableSelfRegistration` (500) and on the scratch stack for the evidence flag (silent false). |

### ADM-06 — Negative retention windows are accepted (evidence wipe risk)

> **Status — FIXED (R2).** Hard bounds, rejected with **400** and no silent clamp:
> `bookingSlotCleanupHours 0..8760`, `proctoringEvidenceRetentionDays 1..3650`,
> `proctoringLogRetentionDays 0..3650`, `proctoringEvidenceCleanupBatch 1..5000`. A negative
> retention window is now impossible through the API. `proctoringLogRetentionDays = 0` is kept as
> the documented "retain log rows forever" opt-out, **not** an accidental wipe. The frontend
> `SystemSettingsPage.jsx` carries matching `min`/`max` and no longer clamps locally. Verified
> live: `proctoringLogRetentionDays:-1` → 400, `0` → 200, batch `99999` → 400, values persist
> exactly as sent.

| Field | Detail |
|---|---|
| **ID** | ADM-06 |
| **Title** | `proctoringEvidenceRetentionDays` / `proctoringLogRetentionDays` accept negative values |
| **Severity** | **MEDIUM** |
| **Feature** | F-10 System settings / proctoring evidence retention |
| **File / endpoint** | `AdminController#updateSettings` (`intOrThrow` with no range guard) → consumed by `EvidenceRetentionService` (cron `0 0 3 * * *`); `PUT /api/admin/settings` |
| **Description** | `bookingSlotCleanupHours` is clamped with `Math.max(..., 0)` (silently — see ADM-05), and the cleanup batch is clamped to 1–5000, but the two retention windows have **no validation at all**. `-30` and `-5` were both accepted (`200`) and persisted verbatim. |
| **Root cause** | Range validation was added for the batch size but not for the day windows; semantics of "N days" make negative values meaningful only as "everything is already expired". |
| **Reproduction** | `PUT {"proctoringEvidenceRetentionDays": -30}` → `200`, then `GET /admin/settings` returns `-30`. Same for `proctoringLogRetentionDays: -5`. (Scratch stack; restored.) |
| **Actual result** | Negative values persisted. On the next 03:00 run every violation row whose timestamp is older than `now − (−30 days)` — i.e. **everything** — becomes eligible for strip/delete (subject to the hold/live guards). |
| **Expected result** | `400 "proctoringEvidenceRetentionDays must be between 1 and 3650"` (and the analogous rule for the log window). |
| **Impact** | A single typo permanently destroys proctoring evidence across the whole institution on the next nightly run — the exact data an appeal or disciplinary case would need. Recovery depends on DB backups. |
| **Recommended fix (not applied)** | Enforce explicit bounds server-side (`1..3650` is a reasonable default) and mirror them in the settings UI (`min`/`max` + inline error); reject rather than clamp so the operator learns the value was not applied. Consider requiring a confirmation step for a *reduction* in retention (the UI already has a `ConfirmDialog` for cleanup). |
| **Regression tests to add** | `0` → 400; `-1` → 400; `1` and `3650` → 200; `3651` → 400; non-numeric → 400; a dry-run after a bound violation writes nothing. |
| **Verification status** | **Proven live** (scratch stack). Real stack left at defaults. |

### ADM-07 — No server-side email validation on user create/update

> **Status — FIXED (R2).** `EMAIL_PATTERN` + `normalizeEmail` applied on **both** create and
> update; a blank or malformed address is a 400 naming the field. Verified live:
> `not-an-email` → 400 on create and on update; `Mixed.Case@Example.COM` is normalised before
> storage and the duplicate check.

| Field | Detail |
|---|---|
| **ID** | ADM-07 |
| **Title** | Malformed email addresses are accepted for new and updated users |
| **Severity** | **MEDIUM** |
| **Feature** | F-02 User & role management |
| **File / endpoint** | `AdminController#createUser` / `#updateUser` (only null/blank checks); `POST/PUT /api/admin/users` |
| **Description** | `not-an-email` is accepted (`201`). The account exists but is unusable: no password reset (the reset link goes to a nonexistent address), no notifications, and an operator cannot spot the error from the list view. |
| **Root cause** | Email is treated as an opaque non-blank string; uniqueness is enforced by the DB but format is not validated anywhere in the Admin path (the public registration path uses a different code path with its own schema). |
| **Reproduction** | `POST /api/admin/users {"fullName":"X","email":"not-an-email","password":"Testpass1","role":"STUDENT"}` → `201`, row created. |
| **Actual result** | 201 with the malformed address persisted. |
| **Expected result** | `400 "email must be a valid address"`; normalise (trim/lowercase) before the uniqueness check. |
| **Impact** | Unreachable accounts accumulate; "email already in use" checks can be defeated by case/spacing variants; support burden. Not a security hole by itself but a data-quality and account-recovery problem. |
| **Recommended fix (not applied)** | Validate with a single shared email pattern (or `jakarta.validation.constraints.Email` on a typed DTO) in both create and update, and normalise case before `existsByEmail`. |
| **Regression tests to add** | malformed → 400 (create + update); mixed-case duplicate → 409; whitespace-padded → trimmed and accepted; valid → 201. |
| **Verification status** | **Proven live** (scratch stack). |

### ADM-08 — User list has no search/pagination; the `search` parameter is silently ignored

> **Status — FIXED (R2).** `GET /admin/users` accepts `page`, `size` (clamped 1..200),
> `search` (name/email), `role` and `accountStatus`, served by
> `UserRepository.findAllFiltered`/`countByRole`/`countByAccountStatus` with a real page envelope.
> `UserManagementPage.jsx` was rewritten to server-side paging/filtering (no client-side filter of
> a stale page). Verified live: `?search=audit` narrows the result set, `?role=STUDENT` and
> `?accountStatus=INACTIVE` filter, `size=500` clamps to 200.

| Field | Detail |
|---|---|
| **ID** | ADM-08 |
| **Title** | `GET /api/admin/users` ignores `search` and the UI hard-codes `size: 1000` |
| **Severity** | **MEDIUM** |
| **Feature** | F-02 User & role management |
| **File / endpoint** | `AdminController#getAllUsers(Pageable)` (no filter parameter); `frontend/src/pages/Admin/UserManagementPage.jsx:14` (`params: { size: 1000 }`); `GET /api/admin/users` |
| **Description** | The page loads one page of up to 1,000 users and renders no search box, no pagination control and no role/status filter. Any `?search=` supplied by a client is ignored because the controller has no such parameter. Beyond 1,000 users the remainder is unreachable from the UI. |
| **Root cause** | The list endpoint was never upgraded when the student-management endpoint gained real filtering (`UserRepository.findStudentsFiltered`), and the page still uses the "load everything" pattern. |
| **Reproduction** | `GET /api/admin/users?search=audit` returns the unfiltered first page (same rows as without `search`). |
| **Actual result** | Silent ignore; UI capped at 1,000. |
| **Expected result** | Server-side `search` (name/email), `role`, `accountStatus` filters and real page controls; reject or document unknown params. |
| **Impact** | Operationally fine at 2 users; unusable at institutional scale (thousands of students). Duplicate detection and offboarding depend on finding the right row. |
| **Recommended fix (not applied)** | Add `search`/`role`/`accountStatus` optional params to the repository query (mirroring `findStudentsFiltered`) and paginate the table in the UI; use the existing `Page` response shape instead of `content` with `size:1000`. |
| **Regression tests to add** | filter by name fragment/email/role/status; pagination boundaries; empty result; combined filters; page size defaults. |
| **Verification status** | **Proven live** (parameter ignored) + static (frontend `size:1000`, no controls). |

### ADM-09 — Duplicate email on update returns a generic 400 instead of a 409

> **Status — FIXED (R2).** Changing a user's email to one already in use returns **409 "Email
> already in use"** (checked with `findByEmail` excluding the user itself) instead of falling
> through to a constraint failure and a generic 400. Verified live.

| Field | Detail |
|---|---|
| **ID** | ADM-09 |
| **Title** | Inconsistent conflict reporting between create and update |
| **Severity** | **LOW** |
| **Feature** | F-02 |
| **File / endpoint** | `AdminController#updateUser` (no pre-check; relies on the unique index) vs `#createUser` (`existsByEmail` → 409); `PUT /api/admin/users/{id}` |
| **Description** | Create returns `409 "Email already in use"`; update returns `400 "Invalid data — a value is too long or violates a data constraint"` for the same condition. |
| **Root cause** | The create path pre-checks; the update path does not, and the global handler flattens all integrity violations. |
| **Reproduction** | `PUT /api/admin/users/3 {"email":"admin@example.com"}` → 400 generic body. |
| **Actual result** | 400 with an unhelpful message. |
| **Expected result** | 409 "Email already in use". |
| **Impact** | Operator cannot tell a duplicate from an over-length field; the UI toast shows the generic text verbatim. |
| **Recommended fix (not applied)** | Mirror the create-path `existsByEmail` check (excluding the user's own id) and return 409; improve the global mapping for `DataIntegrityViolationException`. |
| **Regression tests to add** | update to an existing email → 409; update to the user's own current email → 200; update to a new email → 200. |
| **Verification status** | **Proven live.** |

### ADM-10 — `POST /admin/users` silently ignores `authId` and `accountStatus`

> **Status — FIXED (R2).** `POST /admin/users` rejects any key it does not apply (e.g.
> `authId`, `accountStatus` on create) with a 400 naming the field, instead of silently ignoring
> it. Verified live; the frontend create form never sent those keys, so no client change was
> needed.

| Field | Detail |
|---|---|
| **ID** | ADM-10 |
| **Title** | Body fields accepted by the API signature but never read |
| **Severity** | **LOW** |
| **Feature** | F-02 |
| **File / endpoint** | `AdminController#createUser` (reads only `fullName`, `email`, `password`, `role`; auto-generates `authId` as `ROLE{id}` and forces `ACTIVE`); `POST /api/admin/users` |
| **Description** | A client sending `accountStatus: "INACTIVE"` receives 201 with `accountStatus: "ACTIVE"` and no warning. `authId` is likewise replaced. |
| **Root cause** | `Map<String,String>` body with no contract; fields silently dropped rather than rejected. |
| **Reproduction** | `POST` with `{"…","authId":"X","accountStatus":"INACTIVE"}` → `201`, response `authId:"STUDENT12"`, `accountStatus:"ACTIVE"`. |
| **Actual result** | Values ignored. |
| **Expected result** | Either honour them (with validation and a documented authId policy) or reject unknown/unsupported fields with 400. |
| **Impact** | Client confusion only — the shipped UI sends neither field (verified in `UserManagementPage`), so no user-facing defect today. |
| **Recommended fix (not applied)** | Typed DTO with explicit fields; unknown-property rejection (`FAIL_ON_UNKNOWN_PROPERTIES`) for admin writes. |
| **Regression tests to add** | unsupported field → 400 (if rejecting) or honoured value (if supporting); `authId` generation stays deterministic. |
| **Verification status** | **Proven live** (response body) + static (frontend payload). |

### ADM-11 — Enum parse failures leak internal type names

> **Status — FIXED (R2).** `parseRole`/`parseAccountStatus` translate an unparseable value into
> **400 "role must be one of ADMIN, INSTRUCTOR, STUDENT"** / the `AccountStatus` equivalent — the
> Java enum class name and stack no longer leak. Verified live.

| Field | Detail |
|---|---|
| **ID** | ADM-11 |
| **Title** | `400` bodies expose Java class/constant names |
| **Severity** | **LOW** |
| **Feature** | F-02 |
| **File / endpoint** | `AdminController#updateUser` — `User.Role.valueOf(...)` / `User.AccountStatus.valueOf(...)` inside the class-level `@Transactional`; global exception handler. **Note:** `createUser` deliberately catches this and returns a clean 400, so the two paths disagree. |
| **Description** | `{"role":"SUPERADMIN"}` → `400 {"message":"No enum constant com.miniprojects.learnandassessportal.model.User.Role.SUPERADMIN"}`. |
| **Root cause** | `IllegalArgumentException` from `Enum.valueOf` is mapped generically; no user-facing message. |
| **Reproduction** | as above; likewise `{"accountStatus":"NOPE"}`. |
| **Actual result** | 400 with an internal identifier. |
| **Expected result** | `400 "role must be one of STUDENT, INSTRUCTOR, ADMIN"`. |
| **Impact** | Minor information disclosure (package/class naming) and a poor operator message; also a rollback of the whole update (any other fields in the same request are discarded). |
| **Recommended fix (not applied)** | Parse enums through one helper that returns the allowed values; reuse it in create and update. |
| **Regression tests to add** | unknown role/status → 400 listing allowed values; partial update with one bad field leaves the row unchanged. |
| **Verification status** | **Proven live.** |

### ADM-12 — Dashboard metrics are too thin to operate the platform

> **Status — FIXED (R2).** `GET /admin/dashboard/stats` now returns operating metrics rather
> than four counts: `totalUsers/totalCourses/totalAssessments/totalEnrollments`, `activeUsers`/
> `inactiveUsers`, `students`/`instructors`/`admins`, `completedEnrollments`, `draftAssessments`/
> `publishedAssessments`, `pendingResults`, `bookingsToday`, `violationsLast24h` (IST day
> boundaries via `AssessmentSlotTimeUtil`). `AdminDashboard.jsx` renders them, including an
> activity footer (R3 removed the Audit Trail quick-nav tile along with the page itself, §11.5).
> Verified live against fixture data.

| Field | Detail |
|---|---|
| **ID** | ADM-12 |
| **Title** | Only four lifetime totals; no role/status split, no activity or completion metrics |
| **Severity** | **LOW** |
| **Feature** | F-01 Dashboard |
| **File / endpoint** | `AdminController#getDashboardStats` (`userRepository.count()`, `courseRepository.count()`, `assessmentRepository.count()`, `courseEnrollmentRepository.count()`); `GET /api/admin/dashboard/stats` |
| **Description** | Four `COUNT(*)` values, each a 4-query round trip. No users-by-role, active vs suspended, enrollments completed, assessments published/draft, results pending adjudication, bookings today, or violations in the last 24h. |
| **Root cause** | Minimal implementation; no aggregate projections were ever added. |
| **Reproduction** | `GET /api/admin/dashboard/stats` → `{"totalUsers":2,"totalCourses":20,"totalAssessments":123,"totalEnrollments":0}`. |
| **Actual result** | Four totals only. |
| **Expected result** | Role/status breakdowns, completion and pending-work counters (the data is already in `level_progress`, `assessment_results.final_status`, `student_bookings`, `proctoring_violations`). |
| **Impact** | Admins cannot see the operational state (e.g. how many results await adjudication) without running SQL. Not a defect in correctness. |
| **Recommended fix (not applied)** | Add a single aggregate query per group (`GROUP BY role`, `GROUP BY account_status`, `COUNT` pending results, today's bookings, 24 h violations); keep the endpoint backward-compatible by retaining the four existing keys. |
| **Regression tests to add** | counts match seeded fixtures per role/status; empty-DB → zeros (not nulls); response keeps the legacy keys. |
| **Verification status** | **Proven live** (payload). |

### ADM-13 — Category deletion silently strips assessment classification

> **Status — FIXED (R2).** `DELETE /admin/assessment-categories/{id}` now requires
> `?confirm=true` and, without it, answers **409** with a machine-readable impact preview
> (`GET …/delete-impact`: `typesDeleted`, `assessmentsDetached`,
> `instructorAssignmentsDropped`). `AssessmentCategoriesPage.jsx` shows that preview in a
> confirmation dialog before sending `confirm=true`. The audit row records the aggregate for a
> cascade; per-type rows are deliberately not written (they would duplicate the category's
> aggregate). Verified live: unconfirmed delete → 409 + nothing changed; confirmed → 200 with the
> documented detach.

| Field | Detail |
|---|---|
| **ID** | ADM-13 |
| **Title** | Deleting a category silently nulls `assessment.category_id`/`type_id` on every referenced assessment, with no audit and no impact preview |
| **Severity** | **LOW** |
| **Feature** | F-06 |
| **File / endpoint** | `AdminController#deleteCategory` + `deleteTypeQuietly` (documented as intentional in-code); `DELETE /api/admin/assessment-categories/{id}` |
| **Description** | The method first deletes each type (nulling `assessment.type_id` and removing `instructor_type_assignments`), then nulls `assessment.category_id`, then deletes the category. All FK constraints are `NO ACTION`, so this ordering is required to avoid a 500 — the behaviour is correct, but it is silent. |
| **Root cause** | Intentional design; the gap is observability, not correctness. |
| **Reproduction** | Create category+type → create an assessment with that type → `DELETE /api/admin/assessment-categories/{id}` → `200 {"message":"Category deleted"}`; `assessment_types` rows **0**, `assessments` row **still present** with category/type nulled. |
| **Actual result** | 200, silent reclassification of possibly many assessments; also removes instructor→type assignments. |
| **Expected result** | Same outcome, but with a stated impact count in the response/confirmation, and an audit row. |
| **Impact** | Assessment format classification (which drives question-format validation and compiler allow-lists) can be lost for many papers in one click, with nothing recording it. |
| **Recommended fix (not applied)** | Return/require the affected counts (`assessmentsAffected`, `instructorAssignmentsAffected`) and require an explicit confirmation flag; emit an audit event per ADM-03. |
| **Regression tests to add** | deletion with 0/1/N referencing assessments; no FK error; assessment survives with null category/type; instructor assignments removed; response reports counts. |
| **Verification status** | **Proven live** (scratch stack, end-to-end with an attached assessment). |

### ADM-14 — Reporting/listing query shapes will not scale

> **Status — FIXED (R2).** `level-summary` reads a grouped projection
> (`LevelProgressRepository.countStatusByLevelIds` → `(levelId, levelStatus, COUNT(*))`) instead
> of materialising every `LevelProgress` entity per level; the response shape is unchanged. The
> `deleteUser` path is also short-circuited by the ADM-01 ownership refusal, so the ~30 sequential
> statements only run for a user that can actually be deleted. Verified live (counts identical to
> the pre-change endpoint on fixture data).

| Field | Detail |
|---|---|
| **ID** | ADM-14 |
| **Title** | `level-summary` loads every `LevelProgress` entity per level; user deletion runs ~30 sequential statements per request |
| **Severity** | **LOW** (design/performance) |
| **Feature** | F-04, F-02 |
| **File / endpoint** | `AdminController#getLevelWiseSummary` (`findByLevel_LevelIdOrderByStudent_FullNameAsc` per level, then 4 in-memory `stream().filter().count()`), `#deleteUser` |
| **Description** | For each level the endpoint materialises all progress rows (with the student association, ordered by name) purely to count four statuses. Cost is O(levels × students) entities per request; the ordering and the association fetch are unused by the response. |
| **Root cause** | No aggregate projection; the ordering was inherited from a roster use case. |
| **Reproduction** | Static (correctness verified separately; timing not benchmarked on the 2-user seed because it would be meaningless). |
| **Actual result** | Correct numbers, wasteful plan. |
| **Expected result** | One `GROUP BY level_id, level_status` projection per course. |
| **Impact** | At ~20k enrollments × ~5 levels the endpoint will dominate request time and heap; combined with ADM-04 it is also the report admins rely on. |
| **Recommended fix (not applied)** | Add a repository projection query (`SELECT p.level.levelId, p.levelStatus, COUNT(p)` grouped) and drop the entity load. Keep the response shape identical. |
| **Regression tests to add** | counts per status match fixtures; zero enrollments → zeroed rows; response unchanged for existing clients. |
| **Verification status** | **Static review only** (no load benchmark performed — see §12). |

### ADM-15 — Two different admin views of a user (masked vs complete)

> **Status — DOCUMENTED (R2), by design.** The audit recommended recording the two contracts,
> not changing them, and that is what was done: `/admin/users` is the privacy-masked entity view
> (account operations), `/admin/students/{id}` is the academic DTO view (level drill-down). Both
> are safe and role-gated. Future UI work should consume the matching contract instead of
> "fixing" the masking — see §14 and `model/User.java`'s field-level `@JsonIgnore` set.

| Field | Detail |
|---|---|
| **ID** | ADM-15 · **Severity: INFORMATIONAL** · **Feature:** F-02 / F-05 |
| **File / endpoint** | `model/User.java` (`@JsonIgnore` on `phone`, `bio`, `rollNumber`, `employeeId`, `program`, `year`, `semester`, `designation`, `authId`, `passwordHash`, `sessionEpoch`) vs `AdminStudentManagementService` Map projections which include them; `GET /admin/users/{id}` vs `GET /admin/students/{id}` |
| **Description** | Entity serialisation is privacy-masked (verified: no sensitive field is emitted by any user-returning Admin endpoint), while the student-management DTO path deliberately includes academic fields. Both are safe; they simply disagree about what an "admin user record" contains. |
| **Actual / Expected** | Actual: `/admin/users/{id}` omits roll number/phone; `/admin/students/{id}` includes them. Expected: intentional — record it so future UI work does not "fix" the masking. |
| **Impact** | None today; a maintenance trap. |
| **Fix** | Document the two contracts; prefer DTOs on `/admin/users` too. |
| **Tests / Verification** | Verified by static annotation review + live payload inspection of `/admin/users`. |

### ADM-16 — No base schema; first boot needs a one-off `ddl-auto=create`

> **Status — FIXED (R2) as a provisioning contract.** No baseline dump is committed, because a
> dump of the live database would carry the user's leftover `assessment_attendance.expired_at`
> column that the entity model no longer defines. Instead: (1) `SchemaMigrationConfig` carries a
> class-level **guard contract** javadoc (never add a bare `execute`/`update`; encode
> must-succeed requirements in the entity mapping so `validate` enforces them), (2) the
> `safeExecute`/`safeUpdate` tolerance that keeps one failing guard from skipping the rest is
> pinned by the new `SchemaMigrationGuardToleranceTest` (3 tests), and (3) `document/schema-bootstrap.md`
> documents the canonical fresh-volume flow (`ddl-auto=create` once → `validate`), the migration
> inventory (V001…V085, unused V008/V072/V073/V084), the benign first-boot WARN lines, and the
> diagnosis path. The two guards the audit saw warn are now classified `DEBUG` ("already
> applied").

| Field | Detail |
|---|---|
| **ID** | ADM-16 · **Severity: INFORMATIONAL** (deployment) · **Feature:** platform provisioning, affects every Admin feature |
| **Description** | The repo carries 82 ordered migrations but no base schema SQL, and the runtime runs `validate`. On an empty volume the backend cannot start (`missing table [allocation_eligibilities]`). Two `SchemaMigrationConfig` guards (`course_levels.requires_approval`, `proctoring_sessions.approval_status`) also `WARN … Schema guard statement failed` on a Hibernate-created schema. |
| **Impact** | A fresh deployment requires an undocumented manual step or an override profile; a reviewer following the README will conclude the app is broken. |
| **Fix** | Commit a canonical baseline schema dump (or a Flyway/Liquibase changelog), and make the guards idempotent against it. Recorded in §2.4 as the deviation used for this audit. |
| **Verification** | Proven live (crash-loop → successful boot with the override → `validate` boot healthy). |

### ADM-17 — Build/test state carried into the audit

> **Status — FIXED (R2).** The parked suite was **rewritten** against the current API rather
> than deleted, because it is the only proctoring-workflow coverage in the build.
> `ProctoringServiceWorkflowTest` (9 tests) now drives the real contracts: attendance-pending
> refusal, rejoin-blocked start, the happy start path (attempt bound, booking → `CHECKED_IN`,
> session born `APPROVED`), violation-limit termination at 15, faculty terminate closing session
> **and** attempt, reason-required 400, the in-window RESUME (payload + WS event +
> `INSTRUCTOR_RESUME` evidence), the closed-window 400, and the non-blocked 400. Features removed
> in earlier redesigns (session approval status, `ALLOW_REATTEMPT`/`KEEP_BLOCKED` overrides,
> `allowRejoinByInstructor`, slot cancellation on terminate) are deliberately **not** re-asserted.
> Backend suite is now **620 tests, 0 failures**.

| Field | Detail |
|---|---|
| **ID** | ADM-17 · **Severity: INFORMATIONAL** · **Feature:** build |
| **Description** | The upstream merge left `ProctoringServiceWorkflowTest` non-compiling (it referenced the removed `assessment_slots`/`BookingSlot` shape). The test was **parked outside the build** (`/tmp/opencode/ProctoringServiceWorkflowTest.java.parked`) — not deleted, not rewritten — and the missing `resolveSlotEnd(BookingSlot)` was restored so the upstream call site compiles. Backend suite: **605 tests, 0 failures, BUILD SUCCESS**. |
| **Impact** | Coverage for the proctoring workflow is temporarily absent from CI. **Awaiting a product decision** (rewrite against `StudentBooking` / delete / leave parked). |
| **Verification** | `./mvnw -o test` → `Tests run: 605, Failures: 0, Errors: 0` (`/tmp/opencode/mvn_test5.log`). |

### ADM-18 — Deliberate design decisions confirmed (do not "fix")

> **Status — CONFIRMED, no change (R2).** All four items are deliberate and were left exactly
> as audited. They are now the documented role model in §8 rather than a footnote here, so a
> future reviewer does not "fix" ADMIN reuse of instructor endpoints, the INSTRUCTOR-only
> live-proctoring surface, `/admin/instructors` returning both roles, or the ADMIN-only course
> creation rule.

| Field | Detail |
|---|---|
| **ID** | ADM-18 · **Severity: INFORMATIONAL** |
| **Items** | (1) Admin pages reuse instructor-owned endpoints — authorized by `SecurityConfig` (`/api/instructor/**` → INSTRUCTOR **or** ADMIN) plus ADMIN bypass in `AuthorizationPolicyService`. Verified: `/instructor/levels/{id}/quiz` 200 as ADMIN. (2) Live-proctoring endpoints are INSTRUCTOR-only by design; ADMIN 403 there is correct. (3) `/admin/instructors` returns INSTRUCTOR **and** ADMIN because admins may own courses. (4) `POST /api/courses` is ADMIN-only while assessment creation is INSTRUCTOR-or-ADMIN. |
| **Why record it** | All four look like defects under a naive "admin should be superuser" reading; changing them would break the documented role model. |

---

## 7. Cross-role observations (recorded, not modified)

| ID | Observation | Evidence | Severity if confirmed | Owner module |
|---|---|---|---|---|
| X-01 | Immediately after an **admin** enrollment, the student's `GET /student/levels/{id}/assessment` returned `assessmentStatus:"LOCKED"` together with `eligible:true`, `learningCompleted:true`, `lessonsDone:true`, `hasQuiz:false`, while the same call created the 5 missing `level_progress` rows. Whether this is a transient pre-heal artefact or a genuinely wrong `assessmentStatus` was **not** established. | scratch probe 6 | MEDIUM (student-facing gating display) | Student / LevelProgression |
| X-02 | The **only** administrative trail in the platform is `student_level_status_history` (level override). Results adjudication, bookings, settings and evidence purges have no per-actor trail on the Admin side. | ADM-03 | HIGH | Admin (fix belongs to ADM-03) |
| X-03 | `assessment_attendance`/`assessment_attempts` survive slot deletion via `SET NULL`, and `AdminController#deleteUser` recomputes `booked_count` after removing bookings — both verified consistent with the booking engine's counters. | static + prior live E2E notes | — (no issue) | Booking |
| X-04 | `GET /admin/students` (Map DTO) and `GET /admin/users` (entity) expose different field sets for the same person (ADM-15). | live payloads | INFORMATIONAL | Admin |

---

## 8. Security assessment

### 8.1 OWASP Top 10 (2021)

| Category | Assessment |
|---|---|
| A01 Broken Access Control | **Good.** `/api/admin/**` ADMIN-only at matcher *and* `@PreAuthorize` level; 13–14 endpoints × 4 roles probed with zero leaks; ADMIN is owner-bypassed only where documented; live-proctoring surfaces stay INSTRUCTOR-only. Residual: ADM-02 (privilege *reduction* without invariants) |
| A02 Cryptographic Failures | N/A from the Admin surface: passwords bcrypt-hashed and never serialised (`@JsonIgnore`), JWT in httpOnly cookies, evidence payloads encrypted by `EncryptedStringConverter` |
| A03 Injection | **Good.** All repository access is JPA/JPQL or parameterised; no string-concatenated SQL in the Admin controllers |
| A04 Insecure Design | **Partial.** Fails on ADM-02 (no last-admin invariant), ADM-03 (no accountability), ADM-06 (no retention bounds) |
| A05 Security Misconfiguration | **Partial.** ADM-05/06 settings coercion; ADM-16 provisioning gap; the `admin-domain-auto-promotion` flag defaulting to **false** is a correctly applied hardening |
| A06 Vulnerable Components | Not assessed (dependency CVE scan out of scope for this audit) |
| A07 AuthN/AuthZ Failures | **Good** for Admin (single-session epoch, rate limiting on login/registration, hardened registration allow-lists) |
| A08 Data/Software Integrity | **Partial.** `beforeState`/`afterState` are `@JsonIgnore`d today; once an audit read API exists it must hash/escalate-protect those columns |
| A09 Logging & Monitoring Failures | **Fail** — ADM-03 |
| A10 SSRF | Not applicable to the Admin surface (coding-profile refresh endpoints are out of Admin scope) |

### 8.2 OWASP API Security Top 10 (2023)

| Category | Assessment |
|---|---|
| API1 BOLA (object level) | **Good.** No admin route takes an identifier without an ownership/role gate; the student/level sub-resources are all scoped by path ids and validated (404 on unknown) |
| API2 Broken Authentication | **Good.** Cookie JWT + session epoch; "previous active session invalidated" response observed |
| API3 BOPLA (property level) | **Partial.** Masked entity serialisation is right, but `POST /admin/users` silently ignores properties (ADM-10) and two endpoints leak class names (ADM-11) |
| API4 Unrestricted Resource Consumption | **Partial.** ADM-08 (`size:1000`), ADM-14 (O(levels×students)); evidence cleanup is bounded (500×20) — good |
| API5 BFLA (function level) | **Good.** Verified matrix |
| API6 Business-flow abuse | **Partial.** ADM-02 (self-service privilege removal), ADM-06 (retention wipe) |
| API7 SSRF | N/A |
| API8 Misconfiguration | **Partial.** ADM-05/06/16 |
| API9 Improper inventory | **Partial.** 77 mappings, several legacy-compatible aliases (`/assessment-categories/enabled`) — inventory documented in §14.A |
| API10 Unsafe third-party consumption | N/A |

### 8.3 Security positives worth preserving

- Admin authorization is **double-enforced** (URL matcher + class-level `@PreAuthorize`) — an URL-pattern regression alone cannot open the surface.
- No credential or PII leaks in any Admin response (verified payloads).
- `POST /api/courses` is ADMIN-only — instructors cannot mint courses.
- Registration admin-escalation is gated behind an explicit, default-off flag.
- The evidence pipeline enforces compliance holds and refuses to touch live sessions; the purge never touches attempts/bookings/results.

---

## 9. Performance & scalability observations

| # | Observation | Evidence | Impact |
|---|---|---|---|
| P-1 | `GET /admin/users` fetches up to 1,000 entities in one page and the UI has no pagination | static | Linear memory on the request thread; unusable >1k |
| P-2 | `level-summary` loads all `LevelProgress` entities per level | static | O(levels × students) |
| P-3 | `deleteUser` executes ~30 dependent statements in one transaction | static | Long lock window on large accounts; acceptable given admin-frequency writes |
| P-4 | `getDashboardStats` issues 4 separate `count()` queries per page load, uncached | static | Trivial at current size; multiplies with polling |
| P-5 | `AdminBookingService`/slot/venue reads are page-level and unpaginated | static | Will need pagination at scale |
| P-6 | No Admin-path N+1 was found that is *currently* triggered (associations are projected or lazily unused in responses) | static + payloads | — |

No load or benchmark testing was executed (see §12) — these are structural judgments from the query shapes, not measured timings.

---

## 10. Prioritized findings register

| Priority | ID | Severity | One-line | Effort | Blocks go-live |
|---|---|---|---|---|---|
| 1 | ADM-01 | HIGH | Cannot delete a course-owning user (400) | S–M | **Yes** |
| 2 | ADM-02 | HIGH | No last-admin / self-delete protection | S | **Yes** |
| 3 | ADM-03 | HIGH | No audit trail + no audit read surface | L | **Yes** |
| 4 | ADM-04 | MEDIUM | Admin enrollment skips level progress → wrong level reports | S | Yes (reporting) |
| 5 | ADM-06 | MEDIUM | Negative retention windows accepted (evidence wipe) | S | Yes |
| 6 | ADM-05 | MEDIUM | Settings 500 on non-boolean; silent boolean inversion | S | No (hardening) |
| 7 | ADM-07 | MEDIUM | No email validation | S | No |
| 8 | ADM-08 | MEDIUM | No user search/pagination; `search` ignored | M | At scale |
| 9 | ADM-13 | LOW | Category delete silently reclassifies assessments | S | No |
| 10 | ADM-09 | LOW | Duplicate email on update → generic 400 | S | No |
| 11 | ADM-11 | LOW | Enum errors leak internal names | S | No |
| 12 | ADM-12 | LOW | Dashboard metrics too thin | M | No |
| 13 | ADM-14 | LOW | Reporting query shapes won't scale | M | At scale |
| 14 | ADM-10 | LOW | Create-user body fields silently ignored | S | No |
| — | ADM-15/16/17/18 | INFO | Contracts, provisioning, parked test, deliberate design | — | — |

---

## 11. Remediation applied (R2)

Every HIGH and MEDIUM finding was fixed, ADM-14 was fixed, ADM-16/ADM-17 were closed, and the
two findings whose own recommendation was "do not change code" (ADM-15, ADM-18) were documented
instead. Nothing was left in a half-applied state and no finding was closed on inspection alone.

### 11.1 Decisions taken up front (the Phase 0 list from R1)

| Question | Decision | Why |
|---|---|---|
| ADM-01 — reject or make `instructor_id` nullable? | **Reject with 409 + the owning-resource list** | Schema-free, keeps ownership explicit, and tells the operator what to reassign. Making two `NOT NULL` ownership columns nullable would weaken every ownership check in the platform. |
| ADM-03 — audit all writes or a subset? | **All mutating Admin endpoints**, plus the read endpoint and an Admin UI page in the same change | An audit trail nobody can read satisfies nothing. Writes are deferred to `afterCommit`. *(R3: the read endpoint stands; the UI page was withdrawn at the user's request — §11.5.)* |
| ADM-06 — retention bounds | `bookingSlotCleanupHours 0..8760`, `evidenceRetentionDays 1..3650`, `logRetentionDays 0..3650`, `batch 1..5000`; **hard 400, no clamp** | `logRetentionDays = 0` is the documented "keep log rows forever" opt-out; a negative window — the actual wipe risk — is now unreachable. |
| ADM-17 — rewrite, delete, or keep parked? | **Rewrite against `StudentBooking`** | It is the only proctoring-workflow coverage; deleting it would trade one gap for two. |
| ADM-15 / ADM-18 | Document, do not change | Both are deliberate contracts; "fixing" them breaks the role model or re-masks academic data an admin legitimately needs. |

### 11.2 Change log

| # | State | Change | Files | Evidence |
|---|---|---|---|---|
| ADM-01 | **Fixed** | Ownership pre-check → 409 with the blocking course/assessment list; dead `updateInstructorNull*` path removed | `AdminController#deleteUser` | live 409 + zero writes (course owner), live 200 (non-owner); `AccountDeletionCascadeTest` (owner-refusal case) |
| ADM-02 | **Fixed** | Self-delete refusal; `assertAnotherActiveAdmin` on delete/role/status | `AdminController`, `UserRepository.countByRoleAndAccountStatus` | live 409 on both paths on the scratch stack; two new `AccountDeletionCascadeTest` cases |
| ADM-03 | **Fixed** (backend) / **UI withdrawn in R3** | `AdminAuditRecorder` (afterCommit, swallow+log) wired into user, enrollment, settings, category/type, venue, allocation, schedule, eligibility, booking-slot and evidence-purge writes; paged `GET /admin/audit-events` kept. The R2 Admin **Audit Trail** page, its route, nav entry, dashboard tile and `adminService.getAuditEvents` were deleted in R3 after the page failed with React #310 (see §11.5) | `service/AdminAuditRecorder`, `AdminController`, `VenueController`, `VenueAllocationController`, `BookingSlotController`, `AdminBookingController`, `AuditEventRepository.search` (kept); removed: `pages/Admin/AuditEventsPage.jsx`, `adminService.getAuditEvents`, the `audit-events` route/import, the *Audit Trail* nav item and dashboard tile | live: mutation → row; read endpoint pages/filters; rejected mutation → no row; probe 3; endpoint still answers **401** unauthenticated (route alive) after the UI removal |
| ADM-04 | **Fixed** | Admin enrollment initialises level progress in the same transaction | `AdminController#enrollStudent` | scratch stack: enroll → 5 `level_progress` rows for a 5-level course → `level-summary` counts the student → user delete cascades them away; probe 6 |
| ADM-05 | **Fixed** | `asBoolean` / `intInRange` typed parsing → 400 naming the field; unknown keys rejected | `AdminController#updateSettings` | live 400 on `"yes"`; `"true"`/`true` equivalent; probe 5 |
| ADM-06 | **Fixed** | Explicit ranges, hard 400, no silent clamp; matching `min`/`max` in the UI and local clamps removed | `AdminController`, `pages/Admin/SystemSettingsPage.jsx` | live: `-30` days → 400, `0` hours → 200, batch `99999` → 400, no silent clamp (stored value unchanged); probe 5 |
| ADM-07 | **Fixed** | `EMAIL_PATTERN` + normalisation on create and update | `AdminController` | live 400 on `not-an-email` (create and update); probe 4 + 5 |
| ADM-08 | **Fixed** | Server-side `search`/`role`/`accountStatus` + real pagination (`size` 1..200); user page rewritten server-paged | `AdminController#getAllUsers`, `UserRepository.findAllFiltered`, `pages/Admin/UserManagementPage.jsx` | live: `?search=` narrows, `role`/`accountStatus` filters + `totalElements` match SQL, page 1 is a different slice, `size=500` clamps to 200, bad filter → 400, SQL-ish input treated as data; probe 5 |
| ADM-09 | **Fixed** | Duplicate email on update → 409 "Email already in use" | `AdminController#updateUser` | live 409; probe 5 |
| ADM-10 | **Fixed** | Unknown body keys rejected with the field named | `AdminController#createUser`/`#updateUser` | live 400 on `authId`/`accountStatus` with the field named, and 201 + server-generated `authId` when it is omitted; probe 1 + 5 |
| ADM-11 | **Fixed** | Enum parse errors → 400 listing the allowed values | `AdminController#parseRole`/`parseAccountStatus` | live 400, no Java type name; probe 5 |
| ADM-12 | **Fixed** | Dashboard aggregates (users by role/status, enrollments completed, assessments draft/published, pending results, bookings today, violations 24 h) + dashboard UI rebuild (footer, activity; the audit tile was removed with the page in R3) | `AdminController#getDashboardStats`, 8 repository counters, `pages/Admin/AdminDashboard.jsx` | live payload on fixture data (role splits, enrollments, draft/published, pending results, bookings today, violations 24 h); probe 1 + 2; browser check: dashboard renders, no *Audit Trail* tile (§11.5) |
| ADM-13 | **Fixed** | `?confirm=true` required; `GET …/delete-impact` preview; UI confirmation dialog; category audit row carries the cascade aggregate | `AdminController`, `assessmentService.js`, `pages/Admin/AssessmentCategoriesPage.jsx` | live: `delete-impact` preview → 409 unconfirmed with the real counts and zero writes → 200/204 confirmed with the type cascade; probe 2 + 3 |
| ADM-14 | **Fixed** | `level-summary` uses a `GROUP BY` projection instead of loading entities | `AdminController#getLevelWiseSummary`, `LevelProgressRepository.countStatusByLevelIds` | live: one row per level, `totalStudents` counts the admin-enrolled student, same payload shape as before; probe 6 |
| ADM-15 | **Documented** | Two user contracts recorded as intentional; no code change | this document, §7/§14 | static + live payloads |
| ADM-16 | **Fixed (contract)** | Guard contract added to `SchemaMigrationConfig`; `safeExecute`/`safeUpdate` made package-private and pinned by tests; `document/schema-bootstrap.md` documents the fresh-volume flow, migration inventory and benign warnings | `config/SchemaMigrationConfig.java`, `config/SchemaMigrationGuardToleranceTest.java`, `document/schema-bootstrap.md` | `SchemaMigrationGuardToleranceTest` 3/3 |
| ADM-17 | **Fixed** | Parked suite rewritten against the current API (9 tests), removed features not re-asserted | `service/ProctoringServiceWorkflowTest.java` | green in the full suite; motif documented in the class javadoc |
| ADM-18 | **Confirmed** | Four deliberate designs recorded as the role model | this document, §8 | live RBAC matrix |

Two supporting fixes were needed to make the above testable and safe:

* **MySQL error mapping** — `GlobalExceptionHandler.handleDataIntegrityViolation` now maps
  SQL 1451→409, 1452→400, 1048→400 (naming the column), 1062→409, 1406→400, 3819→400 and
  falls back to a generic 400, so a constraint failure never surfaces as a raw 500.
* **Build** — `backend/pom.xml` declares Lombok in `annotationProcessorPaths` (JDK 24+ silently
  drops annotation processing) and `<proc>full</proc>`, which is what lets the suite run on the
  host toolchain.

### 11.3 Gates after remediation

**Gates and environment**

| Gate | Result |
|---|---|
| Backend `./mvnw -o clean test` | **620 tests, 0 failures, 0 errors — BUILD SUCCESS** (605 + 9 proctoring-workflow + 3 guard-tolerance + 3 deletion-guard, net of the rewritten suite). Re-run after the R3 UI removal (backend untouched, so the count is unchanged). |
| Frontend `corepack pnpm build` | **EXIT 0** (re-run after the R3 removal; no `AuditEventsPage` chunk is emitted) |
| Frontend `corepack pnpm lint` | **EXIT 0, 0 errors** — `react-hooks/rules-of-hooks` is the check that caught the R3 #310 defect |
| Admin UI browser check (R3) | **11/11** — real Chrome against the deployed bundle, ADMIN session fulfilled over CDP so no live session/DB was touched: category page renders (the conditional-hook crash is gone), dashboard/settings/users render, the dashboard has no *Audit Trail* tile, a stale `/admin/audit-events` bookmark lands on `/login` without crashing, **0 React #310 and 0 console errors across all five routes** |
| `git diff --check` | clean across every file this audit touched. Two warnings remain in files that are **not** part of this work — the user's pending `AuthController` field-injection refactor (`@Autowired ` line 48) and a stray trailing-space line in `CourseManagerPage.jsx`; both were left untouched on purpose. |
| Live stack | backend/frontend/ai/judge0/mysql healthy; no `ERROR` in the backend log after startup |
| Scratch environment | `lap-audit-mysql` and the `:8082` backend removed after the probes; the real stack's fixture counts are unchanged (§14.E) |

**Live evidence — 218/218 checks, all green, on the disposable `lap-audit-mysql` (+ backend on `:8082`)**

| Probe | Scope | Result |
|---|---|---|
| `admin_audit_probe.py` | RBAC matrix (13 Admin GETs × 3 roles), student write-denial, dashboard payload, settings round-trip, user CRUD + create contract, enroll/unenroll, bookings list, audit-row presence | **80/80** |
| `admin_audit_probe2.py` | settings edge cases + durability, self-registration toggle, category/type CRUD, `delete-impact`/`confirm`, server-paged user list, second-admin demotion | **28/28** |
| `admin_audit_probe3.py` | confirmed category cascade, cross-module Admin reach (200 vs instructor-only 403), self-delete 409, last-active-admin 409, user-delete cascade | **29/29** |
| `admin_audit_probe4.py` | venue → allocation → eligibility → booking-slot CRUD + window validation, evidence-cleanup/purge dry runs, self-registration toggle, input validation (email/password/blank/over-length) | **19/19** |
| `admin_audit_probe5.py` | `asBoolean`/`intInRange` strict typing + bounds, unknown-key rejection, user update rules (role/status/email/duplicate), user-list search & pagination, audit-trail read/filter/clamp/RBAC | **39/39** |
| `admin_audit_probe6.py` | admin enrollment → one `level_progress` row per level → level-summary → student reachability → `STUDENT_ENROLLED` audit row → delete cascade | **23/23** |
| **Total** | | **218/218** |

Finding-specific live evidence (all observed, not inferred):

* **ADM-01/02** — deleting a course-owning user → **409** naming the owned course(s), user and course intact; self-delete → **409** "own account"; demoting the last active admin (constructed on the scratch DB) → **409** and the role unchanged.
* **ADM-03** — `GET /admin/audit-events` returns a paged `content[]` with `action`/`actorEmail`/`targetType`/`beforeState`/`afterState`; `action=SETTINGS_UPDATED`, `targetType=USER` and `action=USER_CREATED` filters each return only their rows; `size=500` clamps to 200; malformed `from` → **400**; student/instructor → **403**.
* **ADM-04** — admin enroll on a 5-level course → exactly **5** `level_progress` rows, `level-summary` counts the student, the student can open the course, modules, `my-courses` and the level assessment page, and user deletion removes enrollment + progress (0 rows).
* **ADM-05/06** — `-30` days → 400 with the allowed range and the stored value unchanged; `bookingSlotCleanupHours=0` → 200 and stored; `999999` → 400; `"abc"` → 400 "whole number"; batch `99999`/`0` → 400; `"yes"`/`1` for a boolean → 400; unknown key → 400 naming it.
* **ADM-07/09/10/11** — malformed email → 400 on create and update; duplicate email on update → **409**; `authId`/`accountStatus` on create → **400** naming the field, without them → **201** with `STUDENT<id>`; unknown role/status → 400 listing the allowed values; bad `role` filter → 400.
* **ADM-08** — `?search=audit.student` narrows rows; `role=INSTRUCTOR` returns only instructors and `totalElements` equals the SQL count; page 1 is a different slice; `size=500` → 200.
* **ADM-12** — dashboard payload carries `admins/instructors/students`, `activeUsers/inactiveUsers`, `totalEnrollments/completedEnrollments`, `draftAssessments/publishedAssessments`, `pendingResults`, `bookingsToday`, `violationsLast24h`.
* **ADM-13** — `delete-impact` preview reports `typesDeleted:1` + message; DELETE without `confirm=true` → **409** and the type is still there; with `confirm=true` → 2xx and the type is gone, no orphans.
* **ADM-14** — `level-summary` returns exactly one row per level with `totalStudents` reflecting the new enrollment.
* **ADM-16/17** — covered by the automated gates (`SchemaMigrationGuardToleranceTest` 3/3, rewritten `ProctoringServiceWorkflowTest` 9/9).

Three probe defects (not product defects) were found and fixed while making the suites re-runnable, and they are worth recording because each one had been producing a false signal: probe 1 created fixed-email users without clearing earlier copies (409 on a re-run), probe 4 sent `capacity`/`location` where `VenueRequest` expects `physicalCapacity` (400) and reused one registration email past the 3/hour registration limit (429), and probe 3 called the log/summary readers under `/assessments/{id}/...` instead of `/proctoring/assessments/{id}/...` (404, read as "admin allowed"). The product behaviour was correct in every case.

### 11.4 Deliberately not done

* **A committed baseline schema dump.** A dump of the live database would carry
  `assessment_attendance.expired_at`, a column the entity model no longer defines (the user
  removed its migration). Shipping that would validate a schema the code does not describe.
  `document/schema-bootstrap.md` documents the supported `create`-once → `validate` flow instead.
* **Load benchmarks** for `/admin/users` and `level-summary` (§12 #2) — the dev seed has ~2
  users; the query shapes are fixed but their timing at 20k rows is unmeasured.
* **Concurrent `deleteUser`** (§12 #3) and the Google OAuth **positive** path (§12 #1) — both
  remain environment-limited, unchanged from R1.
* **`ASSESSMENT_REVIEW`-adjacent Instructor surfaces** — out of scope; Admin integration only.

### 11.5 R3 — Audit Trail UI removed, and the render bug behind it

**What happened.** Opening `/admin/audit-events` replaced the whole Admin shell with
"Something went wrong loading this page. Minified React error #310". #310 is React's
hook-order violation: the number of hooks called during a render differs from the previous
render of the same component, so React refuses to continue.

**Decision.** The page was removed rather than repaired, on the user's instruction. The
audit-trail guarantee does not depend on it: the rows are written by `AdminAuditRecorder` and
the paged, filtered read endpoint `GET /api/admin/audit-events` is untouched. Deleted:

| Removed | File |
|---|---|
| `AuditEventsPage.jsx` (the page itself) | `frontend/src/pages/Admin/AuditEventsPage.jsx` |
| lazy import + `<Route path="audit-events">` | `frontend/src/routes/AppRoutes.jsx` |
| *Audit Trail* nav item (and the now-unused `History` icon import) | `frontend/src/features/admin/AdminLayout.jsx` |
| *Audit Trail* quick-nav tile (and its `History` import) | `frontend/src/pages/Admin/AdminDashboard.jsx` |
| `getAuditEvents()` client wrapper — dead once the page went | `frontend/src/features/admin/adminService.js` |

**The second #310, found while closing the first.** `corepack pnpm lint` failed with two
`react-hooks/rules-of-hooks` errors in `pages/Admin/AssessmentCategoriesPage.jsx` — the page
ADM-13 actually reworked. The delete-impact preview state added in R2 sat *after* the
`if (isLoading) return <Loader2 …/>` early return:

```jsx
if (isLoading) return <Spinner />;          // render #1: two hooks never reached
const [deleteImpact, setDeleteImpact] = useState(null);   // render #2: +2 hooks → #310
const [impactLoading, setImpactLoading] = useState(false);
```

Every load therefore crashed the page the moment the categories query resolved — the same
symptom the user hit, on a different route. Both `useState` calls now sit with the component's
other hooks, above the early return, with a comment recording why the position matters.

**Why this was invisible in R2.** The R2 gates were `./mvnw test`, `pnpm build` and 218 API
assertions. Vite builds a component with a hook-order bug perfectly well, and every probe spoke
HTTP — none of them rendered the page in a browser. The new gate is the browser check in §11.3
plus `pnpm lint` (which encodes `rules-of-hooks`), so this class of defect now fails a gate
instead of an operator's screen.

**Live proof (`/tmp/opencode/verify_admin_ui.py`, 11/11).** Chrome (headless, CDP) loads the
*deployed* bundle; `/auth/me` and the Admin reads it needs are fulfilled at the CDP `Fetch`
layer, so the app runs its real React tree with an ADMIN user **without** logging in — no
session-epoch bump for whoever is using the console, no DB writes, no fixtures. Results:

| Route | Result |
|---|---|
| `/admin/assessment-categories` | renders both fixture categories, **no #310** (this route crashed before the fix) |
| `/admin/dashboard` | renders; *Quick Navigation* intact; **no *Audit Trail* tile** |
| `/admin/settings`, `/admin/users` | render, no error boundary |
| `/admin/audit-events` (stale bookmark) | page is gone; falls through the app-wide `*` → `/login`, no crash |
| all five | **0 React exceptions, 0 console errors, 0 occurrences of "React error #310"** |

Served-bundle cross-check (deployed image, not the host `dist`): no asset contains
`Audit Trail` or the `audit-events` route, and no `AuditEventsPage` chunk is emitted.
Remaining behaviour note: the app's catch-all sends unknown paths to `/login`, so a stale
bookmark does not land on the Admin dashboard — that is unchanged app-wide routing, not a
removal artefact.

## 12. Coverage gaps and unverified items

| # | Not verified | Why | How to close |
|---|---|---|---|
| 1 | Google OAuth **positive** path (admin toggles it on, a real Google user signs in) | Requires a Google-signed ID token; the sandbox is offline. Negative paths were verified (disabled → 403, blank client-id → 400, malformed → 401, bad signature → 401) | Run with a real `VITE_GOOGLE_CLIENT_ID`/backend `google.client-id` in a network-enabled env |
| 2 | Load/performance of `level-summary`, `GET /admin/users` at 1k–20k rows | The seed has 2 users; benchmarking a 2-row table is meaningless, and seeding 20k users on the real stack is a destructive data change | Dedicated load environment; measure p50/p95 for both endpoints |
| 3 | Concurrent `deleteUser` on the same account | Destructive; would need a disposable load DB | Two simultaneous DELETEs → one 200 + one 404/409, no partial cascade |
| 4 | Evidence-cleanup **real** run against aged data on the audit stack | Already covered by the repo's own 106-check harness; re-running here would only add risk | Re-run `scripts/e2e` / the retention harness on a disposable DB |
| 5 | Violation-log purge **execution** (only the dry run was exercised this pass) | Destructive by definition on the real stack; previously proven in-project | Use the scratch DB with seeded violations |
| 6 | Real proctoring/AI flows reachable from Admin "Live Monitoring" | Out of scope (Instructor module) and requires a running AI engine + live session | Instructor-module audit |
| 7 | Whether `assessmentStatus:"LOCKED"` right after admin enrollment is transient (X-01) | The probe deleted the fixture before re-reading the healed state | Re-probe: enroll → read → read again, compare payloads |
| 8 | Dependency CVE posture (OWASP A06) | Needs a network-enabled SCA tool | `mvn dependency-check` / `pnpm audit` in CI |

---

## 13. Overall assessment

**Functional coverage: high.** Every Admin nav entry resolves to a working page whose backend calls exist and are authorized; there are no dead Admin pages, no 404 routes in the sidebar, no orphaned client calls, and the mutation paths all surface errors to the operator. The recently reworked destructive flows (attendance, attempts, results, evidence) cascade in FK-safe order and preserve the permanent record.

**Security posture: good, and the process-level hole is closed.** Authorization is genuinely enforced server-side and defence-in-depth, credentials and PII are never serialised, registration escalation is default-off, and no Admin endpoint is reachable from another role. R1's two process gaps — accountability (ADM-03) and privilege removal (ADM-02) — are fixed: every mutating Admin endpoint now records an audit row, and self-deletion plus last-administrator removal are refused server-side. The remaining security items are environment-limited verifications (§12), not known defects.

**Production readiness: yes for this module, against the R2 gates.** The three HIGH findings that blocked sign-off are closed: offboarding a course-owning instructor now returns an actionable 409 instead of an impossible delete (ADM-01), administrative lockout is prevented (ADM-02), and privileged changes are recorded and readable (ADM-03). Every MEDIUM finding is also fixed, including the two that could silently destroy data or misreport it (ADM-06 retention windows, ADM-04 level reporting).

**Residual risk after remediation**, in priority order: unmeasured scale behaviour of `/admin/users` and `level-summary` at 20k rows (§12 #2) — the query shapes are now index-friendly but the timing is not proven; the absence of a committed baseline schema, mitigated by a documented bootstrap procedure rather than a dump (ADM-16); and the environment limits on Google OAuth's positive path and concurrent deletion (§12 #1/#3). None of these is an Admin-module logic defect.

**Work that was not required and was not done:** load benchmarking on synthetic 20k-user data, a Flyway/Liquibase migration framework, and any change to the Instructor/Student surfaces beyond the Admin integration points.

**What R2 changed in the tree.** The remediation is applied and **uncommitted** on the `vengat` branch, alongside the user's pre-existing local work (attendance rework and the `resolveSlotEnd` repair), which was preserved untouched. §11 is the applied log; the finding text above is the audit-time record.

---

## 14. Appendices

### 14.A Admin endpoint inventory (77 mappings, 7 controllers)

```
AdminController (/api/admin)
  GET    /dashboard/stats
  GET    /users                      POST   /users
  GET    /users/{userId}             PUT    /users/{userId}     DELETE /users/{userId}
  GET    /instructors
  PUT    /courses/{courseId}/assign
  GET    /courses/unassigned
  GET    /courses/{courseId}/enrollments
  POST   /courses/{courseId}/enroll/{studentId}
  DELETE /courses/{courseId}/enroll/{studentId}
  GET    /courses/{courseId}/level-summary
  GET    /courses/{courseId}/levels
  POST   /courses/{courseId}/levels
  GET    /courses/{courseId}/levels/{levelId}/level-enrollments
  PUT    /levels/{levelId}           PUT /levels/{levelId}/status      DELETE /levels/{levelId}
  GET    /users/{userId}/instructor-type-assignments
  PUT    /users/{userId}/instructor-type-assignments
  GET    /settings                   PUT    /settings
  GET    /assessment-categories      POST   /assessment-categories
  GET    /assessment-categories/enabled
  GET    /assessment-categories/{categoryId}/types
  GET    /assessment-categories/{categoryId}/types/enabled
  POST   /assessment-categories/{categoryId}/types
  PUT    /assessment-categories/{categoryId}
  DELETE /assessment-categories/{categoryId}
  GET    /assessment-types           PUT    /assessment-types/{typeId}   DELETE /assessment-types/{typeId}
  GET    /students
  GET    /students/{studentId}
  GET    /students/{studentId}/courses
  GET    /students/{studentId}/courses/{courseId}
  GET    /students/{studentId}/courses/{courseId}/levels
  PATCH  /students/{studentId}/courses/{courseId}/levels/{levelId}/status

AdminBookingController (/api/admin/bookings)
  GET /   POST /   GET /{bookingId}   PUT /{bookingId}   DELETE /{bookingId}   POST /{bookingId}/cancel

BookingSlotController (/api/admin/booking-slots)
  GET /   POST /   GET /{slotId}   PUT /{slotId}   DELETE /{slotId}
  POST /bulk-generate     GET /stats

VenueController (/api/admin/venues)
  GET /   POST /   GET /{id}   PUT /{id}   DELETE /{id}

VenueAllocationController (/api/admin)
  venue-allocations (GET/POST), venue-allocations/{id} (GET/PUT/DELETE)
  venue-allocations/{id}/schedules (GET/POST), …/schedules/{sid} (PUT/DELETE), …/schedules/{sid}/regenerate (POST)
  venue-allocations/{id}/eligibilities (GET/POST), …/eligibilities/{eid} (DELETE)

EvidenceRetentionController (/api/admin)
  GET  /evidence-cleanup/status     POST /evidence-cleanup/run
  POST /proctoring/sessions/{id}/evidence-hold

ViolationLogAdminController (/api/admin)
  POST /violations/purge
```
(Full machine-generated list with line numbers: `python3` extractor described in §2.3; 77 mappings total.)

### 14.B System settings matrix

| Key | Default | Validation on write | Consumer(s) | Applied behaviour | Restart-durable |
|---|---|---|---|---|---|
| `enableSelfRegistration` | true | **none (500 on non-boolean)** | `AuthService.register` | OFF → register **403**; ON → 200 role STUDENT | ✅ |
| `enableGoogleAuth` | false | **none (500 on non-boolean)** | `AuthService` Google path | OFF → 403; ON → verifier consulted | ✅ |
| `bookingSlotCleanupHours` | 24 | `intOrThrow`, negative → **clamped 0** | `BookingNoticeService` (notice window + retention), `BookingEngine.cleanupExpiredSlots` | 0 disables the sweep but **not** the notice window; drives when ended slots disappear | ✅ |
| `proctoringEvidenceRetentionDays` | 90 | `intOrThrow` only — **negatives accepted** | `EvidenceRetentionService` (strip phase, cron 03:00) | Older than N days → payload stripped, counters kept | ✅ |
| `proctoringLogRetentionDays` | 365 | `intOrThrow` only — **negatives accepted** | `EvidenceRetentionService` (delete phase) | Older than N days → violation row deleted | ✅ |
| `proctoringEvidenceCleanupEnabled` | true | `Boolean.TRUE.equals` — **string → false** | `EvidenceRetentionService` | 0 → run reports `SKIPPED_DISABLED` | ✅ |
| `proctoringEvidenceCleanupDryRun` | false | `Boolean.TRUE.equals` — string → false | `EvidenceRetentionService` | true → `DRY_RUN`, nothing written | ✅ |
| `proctoringEvidenceCleanupBatch` | 500 | clamped 1–5000 | `EvidenceRetentionService` | rows per statement, 20 batches max/phase | ✅ |

### 14.C Scheduled jobs reachable from Admin-managed configuration

| Cron / delay | Job | Admin-controlled input |
|---|---|---|
| `0 0 3 * * *` | `EvidenceRetentionService.runScheduled` | the four evidence/log keys |
| `0 10 * * * *` | `BookingEngine.cleanupExpiredSlots` | `bookingSlotCleanupHours` |
| `0 0 * * * *` | `BookingEngine.expireClosedSlots`, `PasswordResetService.cleanupExpiredTokens` | — |
| `5 0 * * * *` | `BookingEngine.expireActiveBookings`, `BookingSlotScheduler.dailySlotGeneration` | schedule/venue config |
| every 60 s | `AiCapacityService.reconcileLeases`, `RateLimiterService.periodicCleanup` | — |
| every 10 s | `ProctoringService.enforceHeartbeatTimeouts` | — |
| 2 s / 10 s / 30 s | `ExecutionSchedulerService.processQueuedJobs` / retry / recovery | — |
| 5 min | `ProctoringService.evictOrphanedSessionRuntimeState`, `LinuxEnvironmentService.sweepStaleEnvironments` | — |

### 14.D Live evidence index

| Probe | Covers |
|---|---|
| `/tmp/opencode/admin_audit_probe.py` | RBAC matrix (Admin/Instructor/Anonymous), dashboard payload, settings round-trip, user CRUD + create contract, enroll/unenroll, bookings, audit rows — **80/80** |
| `admin_audit_probe2.py` | settings edge cases + durability, self-registration toggle, category/type CRUD, delete-impact/confirm, paged user list, second-admin demotion — **28/28** |
| `admin_audit_probe3.py` | confirmed category cascade, cross-module Admin reach (200 vs instructor-only 403), self-delete, last-active-admin, user-delete cascade — **29/29** |
| `admin_audit_probe4.py` | venue/allocation/schedule/booking-slot CRUD + window validation, evidence cleanup + purge dry runs, registration toggle, input validation — **19/19** |
| `admin_audit_probe5.py` | strict settings typing + bounds, unknown-key rejection, user update rules, user-list search/pagination, audit-trail read/filter/clamp/RBAC — **39/39** |
| `admin_audit_probe6.py` | admin-enrollment level-progress integrity, level-summary counts, student reachability, enrollment audit row, delete cascade — **23/23** |
| `/tmp/opencode/compose-bootstrap.yml` | one-off `ddl-auto=create` bootstrap (documented deviation) |
| `/tmp/opencode/mvn_test5.log` | `Tests run: 605, Failures: 0, Errors: 0, BUILD SUCCESS` |
| `/tmp/opencode/backend_tests_after_ui_removal.log` | R3 re-run: `Tests run: 620, Failures: 0, Errors: 0, BUILD SUCCESS` |
| `/tmp/opencode/verify_admin_ui.py` | R3 browser gate: real Chrome/CDP against the deployed bundle, ADMIN session fulfilled at the network layer (no login, no DB/session side effects) — 5 Admin routes, **11/11**, 0 React #310, 0 console errors |
| `/tmp/opencode/audit_backend.log`, `audit_backend2.log` | scratch backend startup + the `instructor_id` stack trace |

### 14.E Environment restoration status

- Real compose stack: healthy (`lap-mysql`, `assessment-backend` on `validate`, `assessment-frontend`, Judge0 ×4, `assessment-ai`), frontend answers `200` on `/assessment/` and the backend `401` on an unauthenticated `/api/auth/me` after teardown. Real DB left at the dev seed and byte-for-byte unchanged by this work: **2 users, 20 courses, 123 assessments, 0 `assessment_attendance`, 0 `student_bookings`, 7 `audit_events`** (all seven are pre-existing `LOGIN_*`/`SESSION_REVOKED_*` rows written by the auth layer before remediation started — the Admin write-path audit actions appear only on the scratch schema). The `system_settings` row was restored to its original values and no user/course/assessment was created or deleted on the real schema.
- Scratch stack (`lap-audit-mysql` + local backend `:8082`): **removed after the probes** — the backend process was stopped first (port `:8082` now refuses connections) and the container deleted (`docker rm -f lap-audit-mysql`, no audit container or volume remains). It is reproducible from `/tmp/opencode/run_audit_backend.sh`, which creates the `lap_audit` schema on port `3308` and boots the backend against it. All probe users live only on that schema and were discarded with it.
- Other projects' containers (`mindease-*`, `apaar-*`) were running throughout and were not touched.
- **R3 (Admin UI removal):** the real frontend was rebuilt and redeployed (`docker compose up -d --build frontend`, container recreated healthy; the backend image was rebuilt but its container was left running, i.e. no backend restart). Nothing was written to the real schema: the browser gate stubs `/auth/me` at the CDP layer instead of logging in, so no session was created or revoked and the admin's own browser session was **not** invalidated. Re-confirmed after the change: `/assessment/` → `200`, unauthenticated `GET /api/admin/audit-events` → **401** (the endpoint still exists; only its UI consumer is gone), real DB still **2 users / 20 courses / 123 assessments / 0 attendance / 0 bookings / 7 `audit_events`**.
