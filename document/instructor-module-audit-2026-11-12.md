# Instructor Module — Production Audit Report

**Date:** 2026-11-12
**Repository:** `learning-and-assessment-portal` (branch `vengat`, HEAD `f2fd6389 "test changes"`, uncommitted local work preserved)
**Scope:** the complete INSTRUCTOR module — every Instructor page, route, endpoint, service, repository, entity, DTO, table and scheduled job — traced Frontend → API → Controller → Service → Repository → DB → Response.
**Mode:** **audit-only during the review — no product code was modified by the audit.** A separate follow-up pass then fixed every code finding (see §11.4). No branch switch, no commit, no push by either pass. See §2.5.

---

## 0. Document control

| Item | Value |
|---|---|
| Report ID | INS-AUDIT-2026-11-12 |
| Audited surface | **25 Instructor page components** (11,893 LOC across `pages/Instructor/**`, incl. 5 monitoring sub-modules) + **15 `components/instructor` files** (3,053 LOC) + **29 route declarations** over 25 distinct page components + 6 nav items |
| Backend surface | **166 HTTP mappings across 10 controllers** reachable from the instructor UI (§14.A) |
| Static review depth | full read of `AuthorizationPolicyService`, `InstructorController`, `InstructorLevelController`, `AssessmentService` (create / settings / questions / scoring / results / report / monitoring / booked-students), `ProctoringService` instructor paths, `CodeReviewService` + `CodeReviewQueryRepository`, `AssessmentAttendanceService`, `BookingEngine` staff paths, `PracticeProblemController`/`Service`, `QuizService` level-quiz methods, `LevelProgressionService`, `AssessmentSectionService`, `GlobalExceptionHandler`, `SecurityConfig`, `AppRoutes`, `InstructorLayout`, every instructor page and hook |
| Live evidence | 4 probe suites (~70 assertions) + a real-browser route gate (37/37) on the **real compose stack** |
| Findings | 3 HIGH · 3 MEDIUM · 4 LOW · 3 INFORMATIONAL · **0 CRITICAL proven** (13 findings, INS-01 … INS-13) |
| Code changes | **0** during the audit. A follow-up remediation pass then fixed every code finding (INS-01 … INS-12); latest revision **R2** — see §11.4. |
| Deliverable | this document |

**Revision history**

| Rev | Date | Change |
|---|---|---|
| R1 | 2026-11-12 | Audit as performed: 13 findings, audit-only, no code change. |
| R2 | 2026-11-12 | Remediation pass: INS-01 … INS-12 fixed (3 HIGH, 3 MEDIUM, 4 LOW, 2 INFO), INS-13 documented only. Per-finding `Status` rows added; §11.4 is the fix ledger; gates and live probes re-run. Nothing committed. |

This report is the Instructor counterpart to `document/admin-module-audit-2026-11-12.md` and uses the same field contract for every finding so the two registers can be read together.

---

## 1. Executive summary

### 1.1 Verdict

The Instructor module is **broad, well-layered and mostly correctly authorised**. Every instructor page renders, every instructor route resolves (37/37 in a real browser, zero React exceptions), the two most safety-critical areas — **live proctoring actions** and **booking/attendance** — are consistently owner-gated through a single policy service, the obsolete *Proctoring Setup Approval* workflow is **verifiably absent**, and `/instructor/monitoring/slot-booked-students` is **fully correct** including its filters, RBAC and both of its data sources.

It is **not yet production-grade across tenants**, because authorisation is applied *per controller method* rather than *per resource*, and three separate paths skip it entirely:

1. **Code-review items are world-readable and world-writable to any instructor** — the queue endpoint is correctly scoped (`findRelevantForInstructor`), but every per-item endpoint loads by primary key and only checks *role*. An instructor can open, answer, resolve and **re-attribute** another instructor's review (INS-01).
2. **A level can be taken over from another course** — `POST /instructor/levels/courses/{courseId}` asserts ownership of the *destination* course and then rewrites a client-supplied `levelId`'s course FK (INS-02).
3. **A level quiz can be re-parented** — the same mass-assignment shape, and the effect is a **denial of service to the quiz's real owner**, who is then told "You do not own this course" for their own quiz (INS-03).

Each of the three is a one-line guard away from being closed, and each was **reproduced live with a second, ordinary instructor account** — no privilege escalation, no insider knowledge, no crafted payload beyond adding an `id` to a create body.

The remaining MEDIUM findings are a missing course-ownership check on assessment creation (INS-04), a **platform-global practice library with destructive cross-instructor edits that cascade-delete student submissions** (INS-05), and a **level that can never be deleted once it has any dependent row** (INS-07). The LOW/INFO findings are robustness, response-shape and performance observations.

> **Status after R2 (§11.4):** every code finding above is fixed and re-verified live. The tenant-boundary paths now answer 403/400 for a peer instructor, the practice delete archives instead of destroying student work, the level delete answers a named 409, and the settings/dashboard/roster paths are typed and batched. The verdict below describes the module **as audited**, which is why it is kept verbatim.

### 1.2 Severity distribution

| Severity | Count | IDs |
|---|---|---|
| CRITICAL | 0 | — |
| HIGH | 3 | INS-01, INS-02, INS-03 |
| MEDIUM | 3 | INS-04, INS-05, INS-07 |
| LOW | 4 | INS-06, INS-08, INS-09, INS-10 |
| INFORMATIONAL | 3 | INS-11, INS-12, INS-13 |

### 1.3 What was proven live vs. reasoned from code

| Proven live (reproducible) | Reasoned only (static) |
|---|---|
| INS-01 … INS-08 — every one reproduced with real HTTP calls and, where a write was involved, a direct SQL cross-check of the resulting row | INS-09 / INS-10 query shape (the fixture has 2 users and 0 violations; benchmarking that is meaningless — see §12) |
| Full RBAC matrix per feature (owner 200 / non-owner 403 / admin 200-or-403-by-design / student 403 / anon 401) | Behaviour at 10k+ rows for the monitoring lists |
| Obsolete proctoring-approval workflow absent (404 + enum + zero `PENDING_APPROVAL` rows) | Concurrency of two instructors acting on the *same* review/level simultaneously |
| `slot-booked-students`: both `BOOKING` and `ATTEMPT` sources, all 4 scope filters, owner/admin/peer/student RBAC | AI-engine and Linux-container internals (out of module scope) |
| 37/37 instructor routes render in a real browser with zero console errors | Accessibility / mobile layout of instructor pages |

### 1.4 Top risks in business terms

- **An instructor can grade another instructor's student and the record will name them as the author** (INS-01) → appeal or moderation becomes unanswerable, because the only attribution field is mutable by the wrong person.
- **An instructor can dismantle another instructor's course structure** by posting a level or quiz id they do not own (INS-02/INS-03) → the victim's students see a course that lost a level, and the victim cannot repair it from the UI.
- **Deleting a "practice problem" destroys student work** (INS-05) → a misc click removes every student's submission for that problem, with no soft delete and no ownership.
- **A level with any content can never be deleted** (INS-07) → mistakes made while authoring a course are permanent, and the failure message is a MySQL constraint name.

---

## 2. Scope, method and environment

### 2.1 In scope

- Instructor authentication landing, dashboard and stats.
- Course read + course editing + course/level content management (modules, lessons, levels, level quiz).
- Assessment authoring: create, configure, sections, questions (single + CSV bulk), exam security / proctoring policy, result settings.
- Evaluation: results list, per-student report, publish, level correction verdict surface (as reached from instructor pages), code reviews.
- Booking & attendance from the instructor side: staff booking create/reschedule/cancel/remove, roll-call attendance, Slot Booked Students.
- Live Monitoring: hub, live streams, session controls (warn / flag / reject / terminate / override), violation logs, students report, reattempt & override, evidence hold/retention surfaces.
- Practice problems.
- Profile & session (shared page, instructor role).
- Every `/api/**` endpoint the instructor UI calls, plus the endpoints it *could* call with a properly authenticated instructor cookie.

### 2.2 Out of scope (inspected only where instructor integration required it)

AI proctoring engine internals, Judge0 internals, Linux container image and exec semantics, Admin screens and Admin-only endpoints, Student product flows, Nginx/deployment configuration. Cross-role observations are recorded in §8 **without modifying those modules**.

### 2.3 Method

1. **Discovery from the repository, not from a feature list.** Enumerated 25 page components, 29 route declarations, 6 nav items, 15 shared components, and every service call they make; then generated the endpoint inventory from source (`@RequestMapping` + verb annotations) → 166 mappings on 10 controllers.
2. **Static trace** of every instructor page → `instructorService.js` / `assessmentService.js` / `proctoringService.js` → controller mapping → service → repository → entity → table, recording at each hop: authentication, authorization, validation, transaction boundary, response shape.
3. **Live probes** with **two independent instructor accounts** (A = owner of course 9901 / level 99001 / assessment 99002 / review 990001; B = an unrelated instructor owning course 9902), plus admin and student accounts — the only way to prove an IDOR is to be the *wrong* caller. Probes are re-runnable and self-cleaning (`/tmp/opencode/instructor_audit_probes.py`, `…probes2.py`, `…probe_residual.py`).
4. **Negative testing** — unknown ids, foreign ids, wrong types, cross-role calls, boundary values, missing bodies.
5. **Real-browser gate** — headless Chrome over all 37 instructor routes with real cookie auth, asserting render + zero React exceptions (`/tmp/opencode/instructor_routes_browser.py`).
6. **Security mapping** against OWASP Top 10 (2021) and OWASP API Security Top 10 (2023).

### 2.4 Test environment

| Environment | Purpose | Notes |
|---|---|---|
| Real compose stack (`lap-mysql`, `assessment-backend`, `assessment-frontend`, Judge0) | all probes; API via `http://localhost:3000/assessment/api` (nginx → backend) | fixture: 2 users (admin + instructor), 20 courses, 123 assessments, 82 levels, 9 published practice problems |
| Throwaway fixture rows with explicit reserved id ranges (user 99001/99002, course 9901/9902, level 99001/99002, assessment 99002, review 990001, slot/booking 990001) | prove cross-tenant effects without touching real content | every row created by a probe was deleted by the probe; baselines verified afterwards (§14.C) |
| Headless Chrome (CDP) | route/render gate | real login cookies, no stubs |

### 2.5 Constraints honoured

No product code modified · no fix applied · no rewrite · no architecture change · no new dependency · **no deleted historical attempt / submission / violation / result / override** · no role-permission change · no schema change · no global Nginx or deployment change · no branch switch · no commit/push · the user's unrelated uncommitted work left untouched.

Two probes were **deliberately not executed** because they are destructive by definition (practice-problem deletion cascading student submissions; concurrent duplicate booking). They are marked *static* in their findings and listed in §12.

---

## 3. Repository & architecture overview

### 3.1 Layout

```
backend/                Spring Boot 3.5 (Java 21), JWT cookie auth, JPA/Hibernate (ddl-auto=validate)
frontend/               React 19 + Vite + TanStack Query + Tailwind
ai-proctoring-engine/   FastAPI (out of scope)
linux-env/              per-student container image (out of scope)
judge0                  self-hosted code execution
sql/migrations/         ordered, hand-applied migrations
document/               architecture & lifecycle docs
```

### 3.2 Runtime topology (compose)

`assessment-frontend` (nginx :3000, `/assessment/api` → backend) · `assessment-backend` (:8081, single node) · `lap-mysql` (:3307 host / :3306 net) · `assessment-ai` · `judge0-db`/`judge0-redis`/`judge0-server`/`judge0-workers` · per-student Linux containers on demand.

### 3.3 Instructor request path

```
Instructor page (React, <ProtectedRoute allowedRoles="INSTRUCTOR"> + <InstructorLayout>)
  → axios baseURL /assessment/api → nginx → Spring Security chain
  → JwtAuthenticationFilter (cookie access_token) → URL matcher in SecurityConfig
  → method security (@PreAuthorize on selected services)
  → Controller (@AuthenticationPrincipal UserDetails → email)
  → AuthorizationPolicyService.assert*Owner / assertFacultyAccessToAssessment
  → Service → Repository → MySQL
```

Note the **three** authorisation layers and that they are not uniformly applied:

| Layer | Where | Applied to |
|---|---|---|
| URL matcher | `SecurityConfig.java` L92–L275 | route families; coarse (role, occasionally role+verb) |
| Method security | `@PreAuthorize` on a few services | assessment create/update, some review paths |
| **Resource ownership** | `AuthorizationPolicyService` | *most* instructor methods — **this is the layer with the gaps** |

### 3.4 Authorization model (verified)

| Assert | Semantics | Used by |
|---|---|---|
| `assertCourseOwner(courseId, email)` | ADMIN bypass; else `course.instructor.email == caller` → 403 "You do not own this course" | modules, lessons, levels (path course), quizzes, practice n/a |
| `assertAssessmentOwner(assessmentId, email)` | ADMIN bypass; else `assessment.instructor.email == caller` | results, report, sections, booking CRUD, attendance, monitoring scope, evidence hold |
| `assertModuleOwner(moduleId, email)` | resolves module → course owner | module quizzes |
| `assertQuizOwner(quizId, email)` | resolves quiz → level → course owner | level quiz update/toggle/delete, question CRUD |
| `assertLevelOwner(levelId, email)` | **404 first** (level must exist for every role), then ADMIN bypass, then course owner | level quiz create, level create target |
| `assertFacultyAccessToAssessment(assessmentId, email)` | INSTRUCTOR owner or ADMIN; rejects any other role with "Live proctoring and monitoring are not an admin responsibility" for non-admin non-owner | every proctoring action, monitor, logs, latest frame |
| `assertInstructorOrAdmin(user)` | role check only | practice problems, code reviews |

**Verified URL-layer facts that matter for the findings:**

- `/api/code-reviews/**` is **`authenticated()`** (L257) — the only gate for detail paths is the in-method check.
- `/api/practice-problems/**` has POST / PUT / DELETE role matchers (L105–107) but **no PATCH matcher** (INS-06).
- `/api/proctoring/**` instructor actions are `hasRole("INSTRUCTOR")` — **ADMIN is intentionally rejected** (403), documented in `SecurityConfig`.
- `/api/assessments/monitoring/**` is INSTRUCTOR + ADMIN and additionally service-scoped.

### 3.5 Persistence notes relevant to the findings

- `course_levels` is referenced by **13 inbound `NO ACTION` foreign keys** (assessments, sections, quizzes, eligibility, progress…) — the reason INS-07 is permanent.
- `practice_problems` carries **no owner column** (`instructor_id` / `course_id` absent) — the schema-level root of INS-05.
- `practice_submissions.problem_id` is `NOT NULL` with a cascade delete from the problem side — the reason a problem delete destroys history.
- `code_review_queries` carries `instructor_id`, `course_id`, `assessment_id`, `student_id` — enough identity to authorise on, which is what makes INS-01 a *bug* rather than a missing capability.
- `assessments.instructor_id` is `NOT NULL`; ownership is the only tenancy key for the assessment subtree.
- `level_progress` is keyed `(student_id, level_id)` with no course id — so a level moved between courses (INS-02) leaves progress rows pointing at a level whose course the students are not enrolled in.

---

## 4. Instructor feature inventory

| ID | Feature | Primary route(s) | Primary endpoints |
|---|---|---|---|
| F-01 | Dashboard & stats | `/instructor/dashboard` | `GET /instructor/dashboard/stats` |
| F-02 | My Courses & course detail | `/instructor/courses`, `/courses/:id` | `GET /courses`, `GET /courses/{id}`, `GET /instructor/levels/courses/{id}` |
| F-03 | Course editing | `/instructor/edit-course/:id` | `PUT /courses/{id}` |
| F-04 | Course Manager — modules & lessons | `/instructor/courses/:id/manage` | `POST/PUT/DELETE /courses/{id}/modules*`, `…/lessons*`, `…/quizzes*` |
| F-05 | Level management & level detail | `/instructor/courses/:id/levels/:levelId` | `POST /instructor/levels/courses/{id}`, `PUT/DELETE /instructor/levels/{id}`, `GET /instructor/levels/{id}`, `…/student-progress` |
| F-06 | Level quiz authoring | (inside course manage) | `POST /instructor/levels/{id}/quiz`, `…/quiz/upload`, `…/quiz/{qid}`, `…/quiz/{qid}/publish`, `…/quiz/{qid}/questions*`, `…/preview` |
| F-07 | Assessment management | `/instructor/assessments` | `GET /assessments/mine`, `DELETE /assessments/{id}`, `GET /assessments/{id}` |
| F-08 | Assessment creation | `/instructor/assessments/create` | `POST /assessments`, `GET /assessments/categories/*` |
| F-09 | Assessment settings & result policy | `…/assessments/:id/settings` | `PUT /assessments/{id}`, `GET/PUT /assessments/{id}/result-settings` |
| F-10 | Assessment sections / configuration | `…/assessments/:id/configure` | `GET/POST/PUT/DELETE /assessments/{id}/sections*`, `…/reorder`, `…/availability` |
| F-11 | Question authoring & CSV bulk upload | `…/assessments/:id/questions` | `GET/POST/PUT /assessments/{id}/questions*`, `…/questions/{qid}`, test cases |
| F-12 | Exam security settings | `…/assessments/:id/security` | `GET/PUT /assessments/{id}/proctoring-policy`, `…/proctoring-policy/state`, `…/reset` |
| F-13 | Assessment results | `…/assessments/:id/results` | `GET /assessments/{id}/results`, `POST …/results/{id}/publish`, `POST …/results/{id}/verdict` |
| F-14 | Per-student report | `…/assessments/:id/report/:userId` | `GET /assessments/{id}/report?userId=` |
| F-15 | Code reviews | `/instructor/assessments/reviews` | `GET /code-reviews/instructor`, `GET /code-reviews/{id}`, `POST …/{id}/solution`, `…/{id}/messages`, `PATCH …/{id}/status` |
| F-16 | Practice problems | `/instructor/practice` | `GET/POST/PUT/PATCH/DELETE /practice-problems*` |
| F-17 | Live Monitoring hub | `/instructor/monitoring` | navigation + `GET /assessments/monitoring/booking-filters` |
| F-18 | Live streams & session controls | `…/monitoring/streams` | `GET /proctoring/sessions/monitor`, `…/latest-frame`, `…/warn|flag|reject|terminate|override`, `POST /proctoring/sessions/{id}/analysis-toggle` |
| F-19 | Assessment attendances (roll-call) | `…/monitoring/attendances` | `GET /attendance/overview`, `GET /assessments/{id}/attendance`, `POST /assessments/{id}/attendance` |
| F-20 | Slot booked students + staff bookings | `…/monitoring/slot-booked-students` | `GET /assessments/monitoring/booked-students`, `…/booking-filters`, `POST/PUT/DELETE …/bookings*` |
| F-21 | Violation logs & evidence retention | `…/monitoring/logs` | `GET /proctoring/assessments/all/logs`, `…/all/summary`, `…/sessions/{id}/logs`, `POST …/sessions/{id}/evidence-hold` |
| F-22 | Students report | `…/monitoring/students` | `GET /assessments/monitoring/results` |
| F-23 | Reattempt & override | `…/monitoring/reattempt` | `POST /proctoring/sessions/{id}/override`, `GET …/monitor` |
| F-24 | Profile & session | `/instructor/profile` | `GET/PUT /profile/me`, `…/change-password`, coding profiles, `…/sessions` |

---

## 5. Feature-by-feature verification

### 5.1 Verification matrix

| Feature | Frontend | Backend | Database | Security | Workflow | Status |
|---|---|---|---|---|---|---|
| F-01 Dashboard & stats | ✅ renders, 6 stats, loading/empty states | ⚠️ correct values; **N+1 + full-entity loads** (INS-09) | ✅ read-only | ✅ `hasRole` INSTRUCTOR; instructor-scoped | ✅ | **PASS (INS-09)** |
| F-02 My Courses & detail | ✅ | ✅ `getAllAssessmentsFor` scopes by instructor | ✅ | ✅ no foreign data in payload | ✅ | **PASS** |
| F-03 Course editing | ✅ | ✅ `PUT /courses/{id}` owner-gated | ✅ | ✅ `assertCourseOwner` | ✅ | **PASS** |
| F-04 Course Manager (modules/lessons) | ✅ | ✅ owner-gated, ordering preserved | ✅ | ✅ `assertModuleOwner`/`assertCourseOwner` | ✅ | **PASS** |
| F-05 Level management | ⚠️ UI sends the raw entity | ❌ **create takes over a foreign level** (INS-02); ❌ **delete impossible once populated** (INS-07) | ⚠️ level FK rewritten, progress orphaned | ❌ path-course check only | ⚠️ | **FAIL (INS-02, INS-07)** |
| F-06 Level quiz authoring | ✅ | ❌ **create re-parents a foreign quiz** (INS-03); ⚠️ **unchecked cast → 500** (INS-08); update/toggle/delete/questions all owner-gated ✅ | ⚠️ quiz FK rewritten | ⚠️ | ⚠️ | **FAIL (INS-03, INS-08)** |
| F-07 Assessment management | ✅ | ✅ `getAssessmentsByInstructor` scope; `deleteAssessment` FK-safe cascade verified | ✅ | ✅ | ✅ | **PASS** |
| F-08 Assessment creation | ✅ category→type→compiler cascade | ❌ **no `assertCourseOwner`** (INS-04); ✅ range/consistency validation | ✅ level-must-belong-to-course check | ❌ | ⚠️ | **FAIL (INS-04)** |
| F-09 Settings & result policy | ✅ | ✅ pass marks / attempts / visibility / negative / partial validated on create **and** update | ✅ | ✅ `updateResultSettings` owner-gated | ✅ | **PASS** |
| F-10 Sections / configuration | ✅ rebuilt by prior fix (`section.category.name` per row) | ✅ DTO shape (`SectionResponse`), reorder owner-gated, partial PATCH independent | ⚠️ **GET writes a default section** (INS-12) | ✅ | ✅ | **PASS (INS-12)** |
| F-11 Question authoring & bulk upload | ✅ per-kind modal (coding/MCQ/script) | ✅ format enforcement per category/type; hidden test cases stripped from student payloads | ✅ | ✅ owner-gated | ✅ | **PASS** |
| F-12 Exam security settings | ✅ hooks order verified (no #310) | ✅ policy editor lock mid-exam, policyVersion bump | ✅ | ✅ owner-gated | ✅ | **PASS** |
| F-13 Assessment results | ✅ | ✅ verdict one-shot, publish gate, `MANUAL` visibility | ✅ | ✅ owner/ADMIN | ✅ | **PASS** |
| F-14 Per-student report | ✅ section grouping, single Code Review block | ✅ report scoped to the assigned question set | ✅ | ✅ `assertAssessmentOwner` | ✅ | **PASS** |
| F-15 Code reviews | ⚠️ UI shows only the caller's queue, masking the gap | ❌ **detail/solution/message/status are role-only** (INS-01) | ❌ `instructor_id` reassigned, `status` forced RESOLVED | ❌ **IDOR** | ⚠️ | **FAIL (INS-01)** |
| F-16 Practice problems | ✅ | ⚠️ global library, role-only gating; **delete cascades student submissions** (INS-05) | ❌ no owner column | ❌ **no PATCH matcher** (INS-06) | ⚠️ | **FAIL (INS-05, INS-06)** |
| F-17 Live Monitoring hub | ✅ all 6 tiles resolve | ✅ `booking-filters` scoped | ✅ | ✅ INSTRUCTOR | ✅ | **PASS** |
| F-18 Live streams & controls | ✅ feeds render only when connected; alert dedupe | ✅ warn/flag/reject/terminate/override all `assertFacultyAccessToAssessment`; FLAG reaches the student | ✅ | ✅ peer instructor 403 (proven) | ✅ | **PASS** |
| F-19 Assessment attendances | ✅ 15-min window, no client timers | ✅ `inRollCallWindow`, 409 outside window, PRESENT is the single launch gate | ✅ attendance rows materialised for visible seats | ✅ owner-gated | ✅ | **PASS** |
| F-20 Slot booked students + staff bookings | ✅ filters, polling, ConfirmDialog on destructive actions | ✅ both `BOOKING` and `ATTEMPT` sources; create/reschedule/cancel/remove owner-gated; remove 409s on history | ✅ counters recomputed, level reconciled after commit | ✅ peer 403, student 403, admin 200 (proven) | ✅ | **PASS (INS-10 perf)** |
| F-21 Violation logs & retention | ✅ CRITICAL normalised, per-row retention marker, durable totals | ✅ summary from durable counters, not surviving rows | ✅ | ✅ owner-gated; ADMIN deliberately excluded from session logs | ✅ | **PASS** |
| F-22 Students report | ✅ attempt/review columns, role-aware back-crumb | ✅ `getScopedResultSummaries` | ✅ | ✅ instructor-scoped | ✅ | **PASS** |
| F-23 Reattempt & override | ✅ single RESUME, reason required | ✅ window-gated, one-shot, no counter bump | ✅ no attempt/session created | ✅ owner-gated, student 403 | ✅ | **PASS** |
| F-24 Profile & session | ✅ role-aware tabs | ✅ DTO-whitelisted update | ✅ | ✅ self-only | ✅ | **PASS** |

### 5.2 Notes on the matrix

- ✅ = verified working for the specified cell; ⚠️ = works but with a recorded weakness; ❌ = confirmed defect.
- Every **❌ in Security** was proven live with a *second ordinary instructor account*, not by code reading alone.
- Two ❌ cells are **deliberate product contracts** that the audit records rather than condemns: the practice library being platform-global (F-16) is a design choice, but the *destructive delete* is not (INS-05). Live monitoring rejecting ADMIN (F-21) is documented in `SecurityConfig` and is the intended model.
- The matrix is about the instructor's own surfaces. The same endpoints seen from other roles are in §8.
- **R2 (§11.4) closed every ❌ and finding-tagged ⚠️ above.** Concretely: F-01 → aggregate counts; F-05 → create rejects a supplied `levelId`, delete answers a named 409; F-06 → create rejects a supplied `quizId`, settings take a typed body (and reject an empty one); F-08 → `assertCourseOwner` on create; F-10 → section reads are read-only, backfill moved to `V087`; F-15 → participant predicate on every per-item path + attribution rule; F-16 → archive instead of cascade, plus the PATCH matcher; F-20 → batched roster scope. The matrix is left as audited so the report still reads as the review that was performed.

---

## 6. Findings register

> Every finding carries the required fields. Severity reflects **demonstrated** impact; nothing below is hypothetical. Where a live probe could not be run because the action destroys real data, the field explicitly says *static* and §12 records why.

### 6.1 Confirmed security vulnerabilities

---

### INS-01 — Code-review items are readable, answerable and re-attributable by any instructor in the platform

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — participant predicate (`assertReviewParticipant`) + role matchers, write-only resolve; see §11.4 |
| **ID** | INS-01 |
| **Title** | Code-review IDOR: any instructor can read, answer, resolve and take ownership of another instructor's review queue item |
| **Severity** | **HIGH** |
| **Affected feature** | F-15 Code Reviews |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/service/CodeReviewService.java` (L279 `getReviewDetail`, L295 `submitInstructorSolution`, L357 `addMessage`, L410 `updateStatus`); `.../controller/CodeReviewController.java` (L50, L58, L67, L84); `.../config/SecurityConfig.java` L254–L257; `.../repository/CodeReviewQueryRepository.java` L21–L28 |
| **Class / method / endpoint** | `CodeReviewService#getReviewDetail`, `#submitInstructorSolution`, `#addMessage`, `#updateStatus` — `GET /api/code-reviews/{id}`, `POST /api/code-reviews/{id}/solution`, `POST /api/code-reviews/{id}/messages`, `PATCH /api/code-reviews/{id}/status` |
| **Root cause** | Authorisation is **role-only on a resource that has an owner**. The queue endpoint is correctly scoped by `findRelevantForInstructor` (instructor-id OR course-instructor OR assessment-instructor OR admin-owned), but every per-item method resolves the row by primary key (`findById`) and then checks only `user.role == INSTRUCTOR || ADMIN`. The ownership predicate already exists in the repository; it is simply not reused. `/api/code-reviews/**` is `authenticated()` at the URL layer, so nothing else gates these calls. |
| **Explanation** | A `CodeReviewQuery` carries `instructor`, `course`, `assessment` and `student`. Four write paths ignore all of them. Worse, `submitInstructorSolution` executes `query.setInstructor(instructor)` before saving — so the wrong instructor does not merely *answer* the review, they become its recorded author — and it force-sets `status = RESOLVED` and appends an instructor message. `addMessage` independently force-sets `RESOLVED` too. The result is a write that is indistinguishable from the legitimate instructor having done the work. |
| **Repro steps** | 1. As instructor **A** (owner of course 9901) create review query **990001** for A's assessment.<br>2. Log in as instructor **B** (owns only course 9902).<br>3. `GET /assessment/api/code-reviews/990001` → **200**, full detail: student code, test score/max/percentage, course+level name, slot timing, message thread.<br>4. `POST /assessment/api/code-reviews/990001/solution {"comments":"…","solution":"…"}` → **200**; body shows `instructorId` **99001 → 99002** and `status: "RESOLVED"`.<br>5. `POST /assessment/api/code-reviews/990001/messages {"message":"…"}` → **201**.<br>6. `PATCH /assessment/api/code-reviews/990001/status {"status":"OPEN"}` → **200**. |
| **Actual vs expected** | Actual: 200 / 200 / 201 / 200 for a caller with no relationship to the review. Expected: **403** on all four (`"You are not assigned to this review"`), with the row byte-identical afterwards. |
| **Technical impact** | Horizontal privilege escalation (OWASP A01:2021 Broken Access Control). Read of another cohort's student code and scores; write of instructor feedback and solution onto records the caller does not own; **mutation of the only attribution field**, so the audit trail names the wrong person. Student-side says the review is answered, by an instructor who is not their instructor. |
| **Business / security impact** | Academic integrity: a solution can be planted on a peer's paper, or a legitimate review silently overwritten and attributed elsewhere. Moderation and appeals are unanswerable because provenance is mutable. FERPA/GDPR-style exposure: student code and grades cross course boundaries. |
| **Recommended fix** | Add `assertReviewParticipant(CodeReviewQuery q, String email)` to `AuthorizationPolicyService` (or as a private method): **ADMIN** bypass; else caller is `q.instructor`, or `q.course.instructor`, or `q.assessment.instructor` (the exact predicate from `findRelevantForInstructor`); read-only additionally allows `q.student`. Call it at the top of all four methods. Forbid `setInstructor` unless the caller is ADMIN (or only set it when currently null). Remove the force-`RESOLVED` from `addMessage`; resolution should require the explicit status endpoint. Add a URL matcher `hasAnyRole("INSTRUCTOR","ADMIN")` for the instructor verbs, keeping student-only access on `/student`. |
| **Regression tests** | Peer instructor on `getReviewDetail` → **403**; peer on `submitInstructorSolution` → **403** and the row (instructor id, status, comments) unchanged; peer on `addMessage` → **403**; peer on `updateStatus` → **403**; owning instructor → 200 on all four; ADMIN → 200; student on own review → 200 detail, on another student's → 403. |
| **Verification status** | **CONFIRMED LIVE** with instructor A/B on the real stack (probe `instructor_audit_probes.py`, cases CR-1…CR-4). Result row was restored and deleted with the fixture. |

---

### INS-02 — `POST /instructor/levels/courses/{courseId}` lets an instructor take over a level belonging to another course

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — create rejects a supplied `levelId` with 400 before any lookup or save; see §11.4 |
| **ID** | INS-02 |
| **Title** | Cross-course level takeover through the level-create endpoint (mass assignment of `levelId` + `setCourse`) |
| **Severity** | **HIGH** |
| **Affected feature** | F-05 Level management |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/controller/InstructorLevelController.java` L40–L55; `backend/src/main/java/com/miniprojects/learnandassessportal/service/LevelProgressionService.java#createLevel` L67–L105 |
| **Class / method / endpoint** | `InstructorLevelController#createLevel` → `LevelProgressionService#createLevel` — `POST /api/instructor/levels/courses/{courseId}` |
| **Root cause** | The controller authorises **the destination**: `assertCourseOwner(courseId, caller)`. The service then takes the request body as a **raw `CourseLevel` entity**, so the client controls `levelId` and every other column, and calls `level.setCourse(courseEntity); courseLevelRepository.save(level)`. JPA therefore treats a supplied id as an **update/merge**, rewriting that row's `course_id` (and `level_number`, title, everything). Nothing ever asserts that the level being written belongs to the caller. |
| **Explanation** | Two defects compound: (a) mass assignment of a JPA entity directly from the request body; (b) an ownership check on the *path* resource only, with no check on the *body* resource. The duplicate-`levelNumber` guard runs before the merge and compares against the **target** course, so it does not prevent or even notice a foreign level. |
| **Repro steps** | 1. Instructor **A** owns course 9901 with level **99001** (`level_number` 1). Instructor **B** owns course 9902.<br>2. `POST /assessment/api/instructor/levels/courses/9902` as **B** with body `{"levelId":99001,"levelNumber":77,"title":"taken"}` → **201 Created**.<br>3. `SELECT course_id, level_number, title FROM course_levels WHERE level_id=99001` → `9902 | 77 | taken`.<br>4. A's `GET /instructor/levels/99001` still works, but level 99001 no longer exists in course 9901, and A's `DELETE/PUT` against course 9901 routes now diverge.<br>5. Any `level_progress` rows for 99001 now reference a level inside a course those students are not enrolled in. |
| **Actual vs expected** | Actual: **201** and the victim's level is reassigned. Expected: **400** (`levelId` must not be supplied on create) or, if update semantics are intended, **403** for a level the caller does not own. |
| **Technical impact** | Cross-tenant data integrity violation and destructive content mutation. An arbitrary `course_levels` row is rewritten by a caller with no relationship to it. `level_progress` rows are silently orphaned from their course, so sequential unlocking, level dashboards and per-level reports diverge. |
| **Business / security impact** | One instructor can dismantle another's course structure — students lose a level, the victim cannot restore it from the UI (the id is gone from their course), and the audit trail records `COURSE_LEVEL CREATED` for the attacker, indistinguishable from a normal create. |
| **Recommended fix** | Replace the entity body with a `CreateLevelRequest` DTO (no `levelId`, no `course`). In `createLevel`, explicitly reject `level.getLevelId() != null`; if an update path is wanted, route it through `updateLevel` which must call `assertLevelOwner(levelId, email)` **before** applying anything, and must never mutate `course`. Treat `levelNumber` as per-course server-allocated. |
| **Regression tests** | Create with a body `levelId` → **400**, zero writes; create with a foreign `levelId` → **400/403** and the foreign row unchanged; create without an id → 201 with `course_id` = path course; legitimate update of an owned level → 200. |
| **Verification status** | **CONFIRMED LIVE** (probe F-03, 201 observed). Level 99001 was restored to `course_id 9901 / level_number 1` and then deleted with the fixture. |

---

### INS-03 — `POST /instructor/levels/{levelId}/quiz` re-parents an existing quiz and locks out its real owner

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — `saveLevelQuiz` rejects a supplied `quizId` with 400 before re-parenting; see §11.4 |
| **ID** | INS-03 |
| **Title** | Level-quiz reparenting: a create call can steal another level's quiz, and the victim is then denied their own quiz |
| **Severity** | **HIGH** |
| **Affected feature** | F-06 Level quiz authoring |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/controller/InstructorLevelController.java` L189–L197; `backend/src/main/java/com/miniprojects/learnandassessportal/service/QuizService.java#saveLevelQuiz` |
| **Class / method / endpoint** | `InstructorLevelController#saveLevelQuiz` → `QuizService#saveLevelQuiz` — `POST /api/instructor/levels/{levelId}/quiz` |
| **Root cause** | Identical shape to INS-02 on a different aggregate: the body is the raw `Quiz` entity, `assertLevelOwner(levelId)` gates only the path level, and then `quiz.setLevel(level); quiz.setModule(null); quizRepository.save(quiz)` merges a client-supplied `quizId` into a different level. Because `assertQuizOwner` resolves ownership **through** `quiz.level.course`, the stolen quiz immediately becomes "owned" by the attacker and the original owner is refused. |
| **Explanation** | The create path doubles as an upsert without saying so. The knock-on is more severe than the theft itself: the legitimate instructor is **denied access to their own quiz**, with the misleading message "You do not own this course" — the same class of confusing-for-the-victim outcome the admin report recorded for other paths. Questions travel with the quiz (`quiz.questions`), and the original level's `quizPassPercent` linkage is bypassed. |
| **Repro steps** | 1. Instructor **A** owns level 99001 whose overall quiz is `quizId 1`. Instructor **B** owns level 99002.<br>2. `POST /assessment/api/instructor/levels/99002/quiz` as **B** with body `{"quizId":1,"title":"hijacked"}` → **201**.<br>3. `SELECT level_id, title FROM quizzes WHERE quiz_id=1` → `99002 | hijacked`.<br>4. As **A**: `PUT /assessment/api/instructor/levels/99001/quiz/1 {"durationMinutes":10}` → **403 `"You do not own this course"`**. |
| **Actual vs expected** | Actual: **201** + ownership flip, victim **403** on their own quiz. Expected: **400** on a create carrying a `quizId`; **403** for a foreign quiz on any update path. |
| **Technical impact** | Cross-tenant write; denial of service to the owner; question set and pass-percentage linkage move with the stolen quiz; `assertQuizOwner`'s trust anchor (the level) is attacker-mutable, so every quiz-scoped endpoint is affected at once. |
| **Business / security impact** | A cohort's quiz can be silently moved to another course, leaving the original level with no reachable quiz — students then fail the level's quiz gate or see another course's questions. Recovery requires an administrator or DB surgery. |
| **Recommended fix** | Same remedy as INS-02: DTO with no `quizId`; reject a non-null id on create; if update is intended, require `assertQuizOwner(quizId, email)` **and** level match before mutating, and never allow `setLevel` to change level. Consider an explicit `PUT …/quiz/{quizId}` as the only mutation path. |
| **Regression tests** | Create with body `quizId` → 400; create without → 201 bound to the path level; foreign quiz update → 403 and the quiz row unchanged; owner update → 200; `quizPassPercent` on the victim level unchanged after a rejected call. |
| **Verification status** | **CONFIRMED LIVE** (probe F-06, 201 + subsequent 403 by the real owner). Quiz and level restored; fixture deleted. |

---

### 6.2 Confirmed business-logic flaws and functional bugs

---

### INS-04 — Assessment creation does not check course ownership, so an instructor can inject assessments into another instructor's course

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — `assertCourseOwner` on `createAssessment` (body validation first, ADMIN bypass kept); see §11.4 |
| **ID** | INS-04 |
| **Title** | `POST /api/assessments` accepts any `courseId`; an instructor can create assessments inside a course they do not own |
| **Severity** | **MEDIUM** |
| **Affected feature** | F-08 Assessment creation |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentService.java#createAssessment` (L298–L372); `.../controller/AssessmentController.java` (create mapping) |
| **Class / method / endpoint** | `AssessmentService#createAssessment` — `POST /api/assessments` |
| **Root cause** | The method validates the *shape* of the request exhaustively (courseId present, `scheduledAt` present, duration positive, pass marks 0–100, negative marking 0–100, attempt limit ≥ 1, question count ≥ 1, marks ≥ 1, partial credit ≥ 0, level belongs to the course, category/type consistency and enabled state, instructor-type assignment, compiler allow-list) but **never asserts that the caller owns the target course**. `assertCourseOwner` exists in the very same policy service and is used by every neighbouring write path. |
| **Explanation** | Ownership is then *assigned*, not checked: when the caller is not ADMIN, `assessment.setInstructor(caller)` makes the intruder the owner of a record inside another instructor's course. The `levelId` check only proves the level belongs to the same course — which is precisely what makes the injection reach students: attach the assessment to one of the victim's levels and it appears in that level's student flow while being invisible to the victim's own assessment list (which is filtered by instructor). |
| **Repro steps** | 1. Instructor **A** owns course 9901. Instructor **B** owns only course 9902.<br>2. `POST /assessment/api/assessments` as **B** with `{"courseId":9901,"title":"injected","scheduledAt":"2026-12-01T10:00:00","durationMinutes":60}` → **201 Created**, `instructorId = B`, `courseId = 9901`.<br>3. `GET /assessment/api/assessments/mine` as **A** → the new assessment is **not** listed (it is owned by B).<br>4. With `"levelId":<one of A's levels>` the assessment is reachable through that level's student flow. |
| **Actual vs expected** | Actual: **201**. Expected: **403 `"You do not own this course"`** and zero writes (ADMIN keeps the bypass). |
| **Technical impact** | Broken object-level authorisation on the write side (API1/API5). Content injection into a foreign aggregate; ownership split across two instructors for one course; audit events attribute the create to the intruder with no indication it was unauthorised. |
| **Business / security impact** | A course the institution holds A accountable for can contain assessments A did not author, cannot see in their own list, and cannot administer (results, rosters and reports are owner-gated). Students see a paper that belongs to nobody's workflow. |
| **Recommended fix** | `authorizationPolicyService.assertCourseOwner(request.getCourseId(), instructorEmail)` immediately after the course lookup (its ADMIN bypass preserves the admin-on-any-course behaviour). Additionally, force the assessment's instructor to the course owner for non-admins, and reject `levelId` when the level's course differs from `courseId` (already done). |
| **Regression tests** | B on A's course → **403** with zero assessments written; A on own course → **201** with `instructor = A`; ADMIN on any course → **201** with `instructor = course owner`; create with a `levelId` from another course → 400 (existing behaviour, keep). |
| **Verification status** | **CONFIRMED LIVE** (probe F-02, 201). The injected assessment was deleted with the fixture. |

---

### INS-05 — The practice-problem library has no ownership model, and deleting a problem destroys every student's submission for it

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** (product decision: the catalogue stays platform-global) — delete archives, student submissions are never touched, the response reports the preserved count, the action is audited; see §11.4 |
| **ID** | INS-05 |
| **Title** | Platform-global practice library: any instructor can edit, publish/unpublish or delete any problem, and the delete cascades away all student submissions |
| **Severity** | **MEDIUM** (data-loss severity, peer-triggerable) |
| **Affected feature** | F-16 Practice problems |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/controller/PracticeProblemController.java` (create/update/delete/publish L168–L216; `assertInstructorOrAdmin` L252); `backend/src/main/java/com/miniprojects/learnandassessportal/service/PracticeProblemService.java#deleteProblem` / `#bulkDelete…` |
| **Class / method / endpoint** | `PracticeProblemController` → `PracticeProblemService#deleteProblem` — `DELETE /api/practice-problems/{problemId}`; `PATCH /api/practice-problems/{id}/publish`; `POST`/`PUT`/`DELETE /api/practice-problems/**` |
| **Root cause** | There is **no ownership dimension in the schema**: `practice_problems` has no `instructor_id` and no `course_id`. Consequently the controller gates on role alone (`assertInstructorOrAdmin`, L252) and the service has nothing to compare against. `deleteProblem` then executes `testCaseRepository.deleteByProblem_ProblemId(problemId)` **and** `practiceSubmissionRepository.deleteByProblem_ProblemId(problemId)` before deleting the problem. |
| **Explanation** | The UI presents Practice inside an instructor's personal workspace (nav item "Practice" under their own menu) with no indication that the catalogue is shared platform-wide, and the delete action carries no ownership, no soft-delete, no audit event and no confirmation that names the number of student submissions about to be destroyed. `bulkDeleteProblems` repeats the same cascade for a set of ids. Because `PracticeSubmission` stores `sourceCode`, score, passed/total test cases and timing, the cascade destroys **student-owned work product**, not instructor-owned metadata. |
| **Repro steps** | 1. The fixture holds **9 published problems** in the global catalogue.<br>2. As instructor **B** (owns only course 9902): `PATCH /assessment/api/practice-problems/1/publish?published=false` → **200** (restored immediately).<br>3. As **B**: `DELETE /assessment/api/practice-problems/{id}` — statically traced: `testCaseRepository.deleteByProblem_ProblemId` then `practiceSubmissionRepository.deleteByProblem_ProblemId` then `practiceProblemRepository.deleteById`. **Not executed** — it would destroy real student submissions (§12). |
| **Actual vs expected** | Actual: any instructor may publish/unpublish/delete any problem, and the delete removes every student's submissions for it. Expected (minimum): destructive actions limited to an owner or ADMIN, and submissions preserved (soft delete / `SET NULL` / snapshot) so student history survives a catalogue change. |
| **Technical impact** | Cross-instructor content mutation (by design) plus **irreversible cascade delete of student records** (not by design). No audit row, no soft delete, no count in the response. |
| **Business / security impact** | A single mis-click removes platform-wide student practice history for a problem, including source code and scores that a student may need for a portfolio or an appeal. Because the library is global, the blast radius is every cohort, not one course. |
| **Recommended fix** | Minimum, non-architectural: (1) add `archived` (soft delete) and make the DELETE path set it; (2) never cascade-delete `practice_submissions` — keep the rows, or snapshot `problemTitle` and null/keep the FK; (3) return the affected-submission count and require an explicit `?confirm=` / confirmation token; (4) audit the action. Structural (larger): add `instructor_id`/`course_id` to `practice_problems` and scope CRUD to the owner with an ADMIN bypass, which would also let a course's practice set be curated per course. |
| **Regression tests** | Deleting a problem with submissions → submissions still present (or 409 with a count) and the problem archived; publish toggle by ADMIN → 200; non-owner with an owner column added → 403; bulk delete cannot remove submissions; audit row written. |
| **Verification status** | **Partially confirmed live** — publish/unpublish by a peer instructor returned **200** (probe `probe_residual.py`, restored immediately). The destructive cascade is **statically confirmed** from `PracticeProblemService#deleteProblem`; the DELETE call was deliberately not executed. |

---

### INS-07 — A level that has any dependent record can never be deleted, and the failure is a raw FK name

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — dependent pre-check returns a named, counted 409 with zero writes (no raw MySQL FK name); see §11.4 |
| **ID** | INS-07 |
| **Title** | Level deletion is permanently blocked once the level has content; the 409 exposes a MySQL constraint name and gives no remediation |
| **Severity** | **MEDIUM** (functional; no security impact) |
| **Affected feature** | F-05 Level management |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/service/LevelProgressionService.java#deleteLevel` (L152–L157); `controller/InstructorLevelController.java#deleteLevel` (L98–L108) |
| **Class / method / endpoint** | `LevelProgressionService#deleteLevel` — `DELETE /api/instructor/levels/{levelId}` |
| **Root cause** | `deleteLevel` removes `level_progress` rows and then calls `courseLevelRepository.delete(level)`. `course_levels` is the target of **13 inbound `NO ACTION` foreign keys** (assessments, sections, quizzes, eligibility rows, …). No dependent entity is pre-checked or removed, so the database refuses the delete and Hibernate's exception surfaces through `GlobalExceptionHandler` as a 409 carrying the MySQL text. |
| **Explanation** | The result depends on invisible history: a level created moments ago with only progress rows deletes cleanly (green in a hand test), while the *same code* fails forever the moment an assessment, section, quiz or eligibility references the level — which is the normal state after any authoring. Because the guard is the DB and not the service, the failure mode is a database message rather than a product message, and there is no in-product remedy (no cascade, no archive path documented in the UI). |
| **Repro steps** | 1. Instructor **A** creates level 99001 and an assessment on it.<br>2. `DELETE /assessment/api/instructor/levels/99001` as **A** → **409 Conflict**, body carries `Cannot delete or update a parent row: a foreign key constraint fails (... CONSTRAINT ... FOREIGN KEY ...)`.<br>3. Removing the assessment and retrying still fails if sections/quizzes/eligibility rows exist — each retry reveals a different FK. |
| **Actual vs expected** | Actual: **409** with a raw constraint name, forever. Expected: either a documented cascade executed in FK-safe order (the pattern `deleteAssessment`/`deleteCourse` already implement), or a **409 that names the blockers** (`"This level still has 1 assessment, 1 quiz and 2 booking eligibilities. Remove or archive them first."`) with zero writes. |
| **Technical impact** | Authoring mistakes are permanent. Instructors work around it by leaving orphan "test" levels in the course, which students then see as an extra level in the sequential chain. Debugging requires DB access. |
| **Business / security impact** | Courses accumulate junk levels that students must traverse; the "level" concept — the backbone of progression, unlocking and reporting — becomes unreliable. Support load increases because the error text is unactionable for a non-technical user. |
| **Recommended fix** | Pre-check dependents and refuse with a **named, counted** message (mirroring `AdminController#deleteUser`'s 409 and the `delete-impact` pattern used for categories), or implement the cascade in FK-safe order per `deleteAssessment`. Whichever is chosen, never let the driver's message reach the client. |
| **Regression tests** | Level with an assessment → 409 naming the assessment count and zero rows changed; level with only `level_progress` → 200; level with only a quiz → 409 naming the quiz; ADMIN delete → same semantics (ADMIN bypass waives ownership only, never integrity). |
| **Verification status** | **CONFIRMED LIVE** — `DELETE` of a populated level returned 409 with FK 1451 (probe F-05). |

---

### INS-08 — Non-numeric quiz setting returns HTTP 500 (unchecked `Number` cast)

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — typed `LevelQuizSettingsRequest` (non-numeric → 400) plus an all-null body guard (400, not a silent 200); the module-quiz sibling is recorded as a note in §11.4 |
| **ID** | INS-08 |
| **Title** | `PUT /instructor/levels/{levelId}/quiz/{quizId}` throws `ClassCastException` (500) for a non-numeric setting value |
| **Severity** | **LOW** (robustness / error-handling; no data corruption) |
| **Affected feature** | F-06 Level quiz authoring |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/controller/InstructorLevelController.java` L294–L329 |
| **Class / method / endpoint** | `InstructorLevelController#updateLevelQuizSettings` — `PUT /api/instructor/levels/{levelId}/quiz/{quizId}` |
| **Root cause** | The endpoint takes an untyped `Map<String,Object>` and casts each field with `((Number) body.get("questionsPerAttempt")).intValue()` (and the same for `durationMinutes`, `marksPerQuestion`, `passingPercentage`). A JSON string such as `"abc"` deserialises to `String`, the cast throws `ClassCastException`, and `GlobalExceptionHandler` does not map it → 500. `published` is coerced via `toString()` so it cannot throw. |
| **Explanation** | Every other instructor setting endpoint uses a typed DTO. This one is the outlier, and the failure is reported as a server error rather than a client error, which means a simple front-end typo is indistinguishable from an outage in monitoring. No partial write occurs (the cast fails before `quizService` is called), so the impact is noise and lost trust, not corruption. |
| **Repro steps** | 1. `PUT /assessment/api/instructor/levels/99001/quiz/1 {"questionsPerAttempt":"abc"}` → **500** (`Internal Server Error`, log shows `ClassCastException: class java.lang.String cannot be cast to class java.lang.Number`).<br>2. Control: `{"durationMinutes":15}` → **200** and the value is persisted (proves the endpoint otherwise works). |
| **Actual vs expected** | Actual: **500**. Expected: **400** `"questionsPerAttempt must be a number"`. |
| **Technical impact** | 5xx on user input; log/alert noise; a client bug looks like a backend fault. |
| **Business / security impact** | Low. Support time; a broken contract in an endpoint the quiz-authoring UI depends on. |
| **Recommended fix** | Replace the `Map` with a typed `LevelQuizSettingsRequest` DTO (`Integer questionsPerAttempt`, `Integer durationMinutes`, `Boolean published`, `Integer marksPerQuestion`, `Double passingPercentage`), letting Jackson return 400. If the map must stay, use a `parseInt(Object value, String field)` helper that raises `ResponseStatusException(BAD_REQUEST)`. |
| **Regression tests** | `"abc"` → 400; `"5"` → 200 with 5 (or 400, if strict typing is chosen — decide explicitly); absent field → unchanged; boundary values (`durationMinutes = 0`) → existing silent-ignore contract preserved. |
| **Verification status** | **CONFIRMED LIVE** (probe F-06b: 500 with `ClassCastException`; control write 200). |

---

### 6.3 Performance weaknesses

---

### INS-09 — Instructor dashboard stats issue O(courses + 2 × assessments) queries and materialise full entity lists (including encrypted evidence) to compute six integers

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — five aggregate `count…` queries replace the entity scans; see §11.4 |
| **ID** | INS-09 |
| **Title** | Dashboard stats: per-row counts, full `CourseEnrollment` lists and full `AssessmentResult` / `ProctoringViolation` lists loaded only to be `.count()`ed |
| **Severity** | **LOW** (medium at scale) |
| **Affected feature** | F-01 Dashboard & stats |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/controller/InstructorController.java` L30–L72 |
| **Class / method / endpoint** | `InstructorController#getInstructorDashboardStats` — `GET /api/instructor/dashboard/stats` |
| **Root cause** | 1) `totalEnrollments`: one `countByCourse_CourseId` per course.<br>2) `totalStudents`: for each course, `findByCourse_CourseId(...)` loads **every `CourseEnrollment` entity** (each hydrating a `User`), then `.map(ce → ce.getStudent()).distinct().count()` in the JVM.<br>3) `totalResults`: for each assessment, `findByAssessment_AssessmentIdOrderByPercentageDesc(...)` loads **every `AssessmentResult` row** (with ordering work in SQL) and streams it to `.count()`.<br>4) `totalViolations`: for each assessment, `findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(...)` loads **every `ProctoringViolation`** — including the `LONGTEXT screenshot_data` and `details` payloads, both encrypted — and streams to `.count()`. |
| **Explanation** | This is the instructor's landing page and it is called on every dashboard visit. Nothing here is paginated, nothing uses a `COUNT(*)`, and two of the four streams pull the largest columns in the schema purely to discard them. The cost scales with *content volume*, not with the six numbers returned, so it degrades exactly as a course becomes successful. |
| **Repro steps** | Static: read the four streams above. Live: `GET /assessment/api/instructor/dashboard/stats` returns `{totalCourses, totalStudents, totalEnrollments, totalAssessments, totalResults, totalViolations}` correctly (200, instructor-scoped). Benchmark not attempted — the fixture has 2 users and 0 violations, so a measurement would be meaningless (§12). |
| **Actual vs expected** | Actual: correct values at linear entity cost with two large-payload streams. Expected: 4–6 aggregate queries (`COUNT(*)`, `COUNT(DISTINCT student_id)`), no entity hydration, no evidence columns. |
| **Technical impact** | At 20 assessments × 200 results the results stream alone materialises 4,000 rows; the violation stream additionally transfers encrypted `screenshot_data` JPEGs (each captured frame, base64, LONGTEXT) into the JVM heap just to be counted. Connection and heap pressure on the shared backend instance; the dashboard can time out before the numbers appear. |
| **Business / security impact** | Slow first page for every instructor; unnecessary decryption work on evidence payloads (a COGS/heap concern, not a data exposure — nothing is returned to the client). |
| **Recommended fix** | Add `countByAssessment_AssessmentId(Long)`, `countBySession_Assessment_AssessmentId(Long)`, and a `@Query("SELECT COUNT(DISTINCT ce.student.userId) FROM CourseEnrollment ce WHERE ce.course.courseId IN :ids")`. Sum results/violations with one grouped query per family. Delete the four streams. |
| **Regression tests** | Numbers identical to the current implementation for a fixture with courses/results/violations; query count asserted (e.g. Hibernate statistics) to be constant with respect to assessment count. |
| **Verification status** | **STATIC** (query shape from source) + **live correctness** (endpoint 200 with instructor-scoped counts). Not benchmarked — see §12. |

---

### INS-10 — `slot-booked-students` performs per-row session and attendance lookups, and loads every session for a pair to read the first

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — one scope query + two batch lookups build a per-page roster lifecycle; per-row queries removed; see §11.4 |
| **ID** | INS-10 |
| **Title** | Booked-students roster: N+1 per-row session/attendance lookups and `findAll`-then-`get(0)` in `putSessionState` |
| **Severity** | **LOW** |
| **Affected feature** | F-20 Slot booked students |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentService.java#putSessionState` (called from `bookingEntryFor` L5648 and `attemptEntryFor` L5671); scope selection in `#getBookedStudents` L5510–L5535; `repository/ProctoringSessionRepository`, `repository/AssessmentAttendanceRepository` |
| **Class / method / endpoint** | `AssessmentService#getBookedStudents` → `#putSessionState` — `GET /api/assessments/monitoring/booked-students` |
| **Root cause** | The roster's two **data** queries are correctly batched (`findBookingsVisibleForAssessments`, `findLatestPerStudentForAssessments`) — this is *not* a naive N+1 design. The per-row cost is added afterwards when every entry asks for its lifecycle: one `findByAssessment_AssessmentIdAndStudent_UserIdOrderByStartedAtDesc` (all sessions for the pair, `LIMIT`-less, then `sessions.get(0)`), plus, when no session exists and a booking is present, one `attendanceRepository.findByBooking_BookingId`. |
| **Explanation** | The correctness reason for the per-row state is sound (three monitoring views must agree about one student), but the mechanism is the expensive one. The unscoped path also loads *all* assessments for the caller (`findAllByOrderByScheduledAtDesc` for ADMIN) before in-memory course/level filtering, each assessment hydrating its `course` and `level`. |
| **Repro steps** | Live correctness proof (the reason this is LOW, not a functional finding): with a throwaway booking, `GET /assessment/api/assessments/monitoring/booked-students` returned the row with `source:"BOOKING"`, full student/assessment/course/level identity, slot window, `venueName`, `status` and a derived `sessionState:"AWAITING_ATTENDANCE"`; `source:"ATTEMPT"` returned `attemptId/attemptNumber/attemptStatus` plus the slot-window snapshot; unscoped / course / level / course+level filters each returned exactly 1 row and a bogus filter returned 0; peer instructor unscoped returned `[]`; admin unscoped returned the row with `assessmentCount 125`. Query count was not instrumented. |
| **Actual vs expected** | Actual: `1 + 1 + 2 × rows` queries, and a full session list per pair. Expected: `1 + 1 + 2` (batch latest-session-per-pair and attendance-per-booking, then join in memory) and `LIMIT 1` semantics. |
| **Technical impact** | A 200-seat roster costs ~400 extra round trips. On a slow link this is felt as a sluggish roster; during a live exam window the monitoring page polls, multiplying it. |
| **Business / security impact** | Slow monitoring exactly when instructors are watching a running exam. No security impact. |
| **Recommended fix** | Add `findLatestPerStudentForAssessments(ids)` (window function or `NOT EXISTS` shape, mirroring `findLatestPerStudentForAssessments` for attempts) and `findByBooking_BookingIdIn(ids)`, resolve both once before the entry loop, pass the resolved state into `putSessionState`. Replace the session finder with `findTop1…` / `LIMIT 1`. For the unscoped path, push the course/level filter into the query instead of hydrating all assessments. |
| **Regression tests** | Roster output byte-identical for a fixture with mixed BOOKING/ATTEMPT rows; query count asserted constant with roster size; `sessionState` still agrees with `/monitoring/streams` and the roll-call for the same student (the property this code exists for). |
| **Verification status** | **STATIC** (query shape) + **live functional proof** (all filters, both sources, all four roles correct). Not benchmarked — see §12. |

---

### 6.4 Missing validations and missing functionality

---

### INS-06 — `PATCH /api/practice-problems/**` has no URL matcher, so the only thing gating it is the controller's role check

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — explicit `PATCH /api/practice-problems/**` matcher (defence in depth, not a behaviour change); see §11.4 |
| **ID** | INS-06 |
| **Title** | Missing `PATCH` matcher for the practice-problem family — the publish/unpublish verb is protected by controller code alone |
| **Severity** | **LOW** (defence-in-depth gap; no exploit demonstrated because the controller check holds today) |
| **Affected feature** | F-16 Practice problems |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/config/SecurityConfig.java` L104–L107; `backend/src/main/java/com/miniprojects/learnandassessportal/controller/PracticeProblemController.java` (publish mapping, `assertInstructorOrAdmin` L252) |
| **Class / method / endpoint** | `SecurityConfig#filterChain` matcher list — `PATCH /api/practice-problems/{id}/publish` |
| **Root cause** | The family is enumerated by verb: `POST /submit`, `POST /run` (student+instructor+admin), then `POST /**`, `PUT /**`, `DELETE /**` (instructor+admin). There is **no `PATCH /**` rule**, so a PATCH falls through to `.anyRequest().authenticated()` — any authenticated account, including a STUDENT, reaches the controller. |
| **Explanation** | Two layers are supposed to be independent: the URL matcher (coarse, role-based) and the controller/service check (fine). For this one verb only the second layer exists, so a future refactor of `assertInstructorOrAdmin`, or a new PATCH mapping added without remembering the call, would immediately become a student-writable endpoint with no test or matcher to catch it. The three sibling verbs are all guarded; this is an omission in an otherwise complete list. |
| **Repro steps** | 1. As a **student**: `PATCH /assessment/api/practice-problems/1/publish?published=false` → **403** — but from the **controller** (`"Only instructors and admins can manage practice problems"`), not the security chain.<br>2. As a **student**: `POST /assessment/api/practice-problems` → **403** — from **`SecurityConfig`**, before the controller is entered.<br>3. The differing rejection origins for two calls of the same family is the observable evidence of the gap. As a peer **instructor**: `PATCH …/1/publish` → **200** (this is INS-05's cross-instructor issue, restored immediately). |
| **Actual vs expected** | Actual: the PATCH verb is authorised only in application code. Expected: `requestMatchers(HttpMethod.PATCH, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR","ADMIN")` alongside the POST/PUT/DELETE rules. |
| **Technical impact** | Single-layer protection on a state-changing verb; no runtime backup if the controller check is ever moved, renamed or bypassed by a new mapping. |
| **Business / security impact** | Low today (the controller check is present and correct). The risk is regression: the module's own convention is two layers, and this verb has one. |
| **Recommended fix** | Add the missing matcher. Optionally move the publish mapping from `PATCH` to `PUT` so it is covered by the existing rule, but adding the rule is the smaller change and keeps the client contract. Add a matcher-completeness test that reflects over every controller mapping verb and asserts a rule exists for it (see §11.3). |
| **Regression tests** | Student `PATCH …/publish` → **403 from the security chain** (assert the response body is the framework default, not the controller message); student `POST`/`PUT`/`DELETE` unchanged 403; instructor/ADMIN 200; anonymous 401. |
| **Verification status** | **CONFIRMED LIVE** (probe `probe_residual.py`): student PATCH → 403 with the *controller* message, student POST → 403 with the *framework* response — proving the URL layer is absent for PATCH only. |

---

No *additional* missing-validation findings were confirmed beyond INS-06 (unmatched verb), INS-08 (untyped body) and the ownership checks of INS-01…INS-04. The following were explicitly **tested and found present**, and are recorded so a future reader does not "re-fix" them:

- Assessment create **and** update validate pass marks (0–100), negative marking (0–100), attempt limit (≥1), question count (≥1), marks per question (≥1), partial credit (≥ 0), duration (> 0), category/type enabled state, type-belongs-to-category, and the per-type compiler allow-list (§5 F-09).
- Level quiz settings **silently ignore** invalid values rather than persisting them (see INS-13).
- Question authoring validates format per assessment kind (coding rejects `options`; MCQ requires ≥2 options and a correct answer; Linux rejects options and test cases) and strips hidden test cases from every student-facing payload.
- Level-quiz question CRUD, quiz update, publish toggle and delete all pass `assertQuizOwner` **plus** a level-match 400.
- Sections: reorder and every mutation pass `getOwnedAssessment`; partial category/type PATCHes are independent; ordering uses temporary values to respect the unique index.

### 6.5 Missing or incomplete functionality

None confirmed as *missing* relative to the documented product. Two functional **defects** rather than gaps are recorded above (INS-07 delete blocked; INS-08 500). One informational read/write asymmetry is recorded below (INS-12).

---

### 6.6 Potential vulnerabilities / contracts needing a product decision

---

### INS-11 — ADMIN bypass is evaluated before existence in `assertCourseOwner` / `assertAssessmentOwner`, but after it in `assertLevelOwner` (INFORMATIONAL)

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — existence (404) is resolved before the ADMIN bypass in `assertCourseOwner`/`assertAssessmentOwner`; see §11.4 |
| **ID** | INS-11 |
| **Title** | Inconsistent ordering of "does it exist" vs "are you allowed" across the three owner asserts |
| **Severity** | **INFORMATIONAL** |
| **Affected feature** | Cross-cutting authorisation |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/security/AuthorizationPolicyService.java` (`assertCourseOwner`, `assertAssessmentOwner`, `assertLevelOwner`) |
| **Root cause** | `assertLevelOwner` deliberately resolves the level **first** (with a comment explaining that an ADMIN previously got a 200/empty list where an instructor correctly got 404) and then applies the ADMIN bypass. `assertCourseOwner` and `assertAssessmentOwner` return early for ADMIN *before* resolving the entity. |
| **Explanation** | The audit attempted to observe a divergence through the endpoints that use them: `GET /assessments/999999/result-settings`, `GET /assessments/999999/results`, `GET /courses/999999` — **admin and instructor both returned 404**, because the *service* resolves the entity before the assert on every current path. So the ordering difference is **not exploitable today**; it is a latent inconsistency in the contract, and `assertLevelOwner` is the shape the other two should adopt. |
| **Repro steps** | `GET /assessment/api/assessments/999999/result-settings` → 404 as admin **and** as instructor; `/assessments/999999/results` → 404/404; `/courses/999999` → 404/404. No endpoint was found where an ADMIN sees a 200 for a non-existent resource *because of* the ordering. |
| **Actual vs expected** | Actual: uniform 404 at the API surface; inconsistent internal ordering. Expected: one documented contract — 404 for a missing resource, 403 for a foreign one, for every role. |
| **Technical impact** | None today. A future caller that asserts *before* resolving would leak "this id does not exist" vs "this id exists but is not yours" to ADMIN only, and could return a mis-shaped empty payload. |
| **Business / security impact** | None demonstrated. Maintainability only. |
| **Recommended fix** | Align `assertCourseOwner`/`assertAssessmentOwner` on the `assertLevelOwner` shape (resolve → 404 → ADMIN bypass → ownership), or explicitly document that existence is the *caller's* responsibility for the first two. |
| **Regression tests** | Missing id → 404 for ADMIN, INSTRUCTOR and STUDENT on every assert-backed endpoint; foreign id → 403 for INSTRUCTOR, 200 for ADMIN. |
| **Verification status** | **CONFIRMED LIVE** that no divergence is observable (probe `probe_residual.py`, 9/9). Recorded as INFO, not as a vulnerability. |

---

### INS-12 — `GET /assessments/{id}/sections` writes a default section on read (INFORMATIONAL)

| Field | Detail |
|---|---|
| **Status** | ✅ **Fixed** — the section reads are `readOnly`; the default section is created on the write path and backfilled once by `V087`; see §11.4 |
| **ID** | INS-12 |
| **Title** | A read endpoint lazily inserts a row, so a GET is not side-effect free |
| **Severity** | **INFORMATIONAL** (documented, intentional backfill) |
| **Affected feature** | F-10 Assessment sections |
| **Exact file path** | `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentSectionService.java#getSections` (and `getEnabledSections`) |
| **Root cause** | If `countByAssessment_AssessmentId(id) == 0`, the method calls `ensureDefaultSection(assessmentId)` before returning the list, so legacy assessments created before the multi-section model gain a row the first time anyone opens the configuration page. The class comment states the intent (avoid a phantom "no sections" state). |
| **Explanation** | A GET that writes has consequences beyond style: it forbids `@Transactional(readOnly = true)` (which these methods correctly no longer declare), it fails against a read-only replica, it produces a write on a reporting/crawl pass, and it is invisible in any audit trail. The behaviour is deliberate and was validated live earlier (assessment 5003 gained its default section on first read), so this is recorded rather than condemned. |
| **Repro steps** | Create an assessment by a path that does not call `ensureDefaultSection` (or use a legacy row), then `GET /api/assessments/{id}/sections` → 200 with one section; `SELECT COUNT(*) FROM assessment_sections WHERE assessment_id={id}` goes 0 → 1. |
| **Actual vs expected** | Actual: GET performs an INSERT. Expected (preferred): the default section is created on the write path plus a one-off data migration for legacy rows, leaving GET pure. |
| **Technical impact** | Read-only replicas / read-only transactions unusable; a GET can fail with a write error where a read would have succeeded. |
| **Business / security impact** | Low. No authorisation impact (the caller must already own the assessment). |
| **Recommended fix** | Keep the backfill as a **one-off migration** for legacy assessments; create the default section only in `createAssessment` and in any import path. If the lazy backfill must stay, annotate and document it, and exclude it from any read-only routing. |
| **Regression tests** | GET twice → exactly one section; GET does not change the count on a fresh assessment that already has a section; a read-only-transaction caller can list sections. |
| **Verification status** | **Static + prior live observation**. Reading the configuration page created the row during earlier verification work; behaviour re-confirmed by code. |

---

### INS-13 — Deliberate contracts confirmed (do **not** "fix" these)

| Field | Detail |
|---|---|
| **Status** | 📄 **Documented, deliberately not changed** — each item is a product contract; §11.4 records them so they are not re-reported |
| **ID** | INS-13 |
| **Severity** | **INFORMATIONAL** |
| **Theme** | Three behaviours that read like defects but are intentional; changing them would break the product |

| # | Contract | Evidence | Guidance |
|---|---|---|---|
| 13.1 | **Live monitoring is INSTRUCTOR-only.** `/api/proctoring/**` requires `hasRole("INSTRUCTOR")`, so ADMIN receives **403** on `sessions/pending`, `sessions/monitor`, `assessments/*/logs`, `assessments/*/summary` while *admitting* `monitoring/results`, the scope policy GET/PUT and `attendance/overview`. The `SecurityConfig` comment states live proctoring is "not an admin responsibility". | Live: admin 403 on monitor/logs/summary; admin 200 on results/scope/attendance. | Preserve. Do not "fix" the admin 403. |
| 13.2 | **The practice-problem catalogue is platform-global** (no owner column). This is the design; the *destructive delete* is the defect (INS-05). | `practice_problems` has no `instructor_id`/`course_id`; 9 shared published problems. | Preserve the shared library if that is the product; fix only the data-loss path. |
| 13.3 | **Invalid level-quiz settings are silently ignored, not rejected.** `marksPerQuestion < 1`, `passingPercentage` outside 0–100, `durationMinutes <= 0` and an out-of-range `questionsPerAttempt` are normalised to `null`/clamped instead of raising 400. Also `normalizeQuestionsPerAttempt` → `null` for a quiz with no questions is correct (there is nothing to draw). | `QuizService#updateLevelQuizSettings` branch-by-branch; `normalizeQuestionsPerAttempt`. | Preserve. The UI cannot produce these values and no partial write results. |

---

## 7. End-to-end workflow verification

Five workflows were traced from the instructor UI through every hop and exercised where the action is non-destructive.

### 7.1 W1 — Course & assessment authoring

| Step | Actor | Result |
|---|---|---|
| Course creation | ADMIN only (by design) | Not instructor-reachable — `POST /api/courses` is ADMIN-only. Confirmed instructor 403. |
| Course edit / modules / lessons | Instructor owner | ✅ 200, ordering and content preserved; `assertCourseOwner`/`assertModuleOwner` enforced; non-owner 403 |
| Level create / update | Instructor owner | ⚠️ create **takes over a foreign level** (INS-02); update is whitelisted ✅; delete blocked once populated (INS-07) |
| Level quiz create / update / toggle / delete / questions | Instructor owner | ⚠️ create **re-parents a foreign quiz** (INS-03); ⚠️ untyped body can 500 (INS-08); update/toggle/delete/questions ✅ owner-gated + level-match |
| Assessment create | Instructor | ❌ **any courseId accepted** (INS-04); all field validation present ✅ |
| Sections / navigation mode | Instructor owner | ✅ CRUD + reorder + partial PATCH; GET lazily backfills (INS-12) |
| Questions (single + CSV) | Instructor owner | ✅ format-per-kind enforcement, hidden test cases stripped |
| Exam security / result settings | Instructor owner | ✅ policy lock mid-exam, version bump, pass/attempt/visibility validation |
| **Verdict** | | Authoring works end to end; **three tenant-boundary defects** block a production sign-off on this workflow (INS-02, INS-03, INS-04). |

### 7.2 W2 — Slot booking & attendance

| Step | Result |
|---|---|
| Available-slot discovery for a student | ✅ capacity, window, opens/closes-at gates |
| Staff booking create for a student (`POST /assessments/{id}/bookings`) | ✅ owner-gated (`assertAssessmentOwner`), reuses `BookingEngine.bookSlot`, so eligibility/enrollment/duplicate/overlap/capacity/window gates are **not** bypassed; peer instructor **403**; student **403** |
| Staff reschedule / cancel | ✅ owner-gated; cancel refuses once an attempt is STARTED+; level reconciled after commit (`REQUIRES_NEW`) |
| Staff remove | ✅ owner-gated; **409 as soon as any attempt exists** (`"This booking has assessment history (N attempts); cancel it instead"`); history-free removal is 200 and resets the level |
| Roll-call attendance | ✅ 15-minute lead computed server-side (Asia/Kolkata); marking outside the window → 409; PRESENT is the **single** launch gate; materialising ABSENT rows for visible seats on read is intentional |
| Launch gating | ✅ attendance ABSENT → student `POST /sessions/start` 403 "Attendance pending…"; PRESENT → 201. The obsolete second approval does not exist (§7.6) |
| Slot Booked Students roster | ✅ both `BOOKING` and `ATTEMPT` sources, all four scope filters, peer instructor unscoped `[]`, admin unscoped visible, student 403; performance INS-10 |
| **Verdict** | **Fully correct** — the strongest area of the module. |

### 7.3 W3 — Proctoring

| Step | Result |
|---|---|
| Monitor list scoped to the caller's assessments | ✅ `assertFacultyAccessToAssessment`; peer instructor 403; student 403 |
| Latest frame | ✅ owner-gated (the isolation gap the prior RBAC pass closed is still closed) |
| Warn / flag / reject / terminate | ✅ all owner-gated; FLAG publishes to the student's live banner; terminate frees the AI lease and ends the engine session |
| Override (single RESUME) | ✅ reason required, window-gated, one-shot, **creates no attempt/session and bumps no counter**; second attempt 400 |
| Violation logs | ✅ durable counters drive the counts, not surviving rows; retention-stripped rows marked; CRITICAL normalised |
| Evidence hold / retention | ✅ hold set/clear, LIVE and held sessions protected, idempotent sweep |
| Attendance ↔ proctoring separation | ✅ the two-person approval pseudo-status is unrelated to session approval; no `PENDING_APPROVAL` sessions exist |
| **Verdict** | **Correct**, and the obsolete approval workflow is confirmed absent (§7.6). |

### 7.4 W4 — Evaluation

| Step | Result |
|---|---|
| Results list scoped to the assessment | ✅ owner/ADMIN |
| Publish / unpublish under `MANUAL` visibility | ✅ gated; `IMMEDIATE` results are already published |
| One-shot verdict (CLEARED / NOT_CLEARED) | ✅ second verdict 409 "Verdicts are one-shot"; BLOCKED rejected (Admin-only) |
| Per-student report | ✅ section-grouped, marks + correct answer for staff, hidden cases never exposed |
| Code review | ❌ **IDOR + attribution takeover** (INS-01) |
| **Verdict** | Evaluation and reporting are correct; the **code-review surface is the one broken link**. |

### 7.5 W5 — Reports

| Step | Result |
|---|---|
| Dashboard stats | ✅ correct values; performance INS-09 |
| Students report (scoped results) | ✅ attempt/review columns, role-aware navigation |
| Violation logs + assessment summary | ✅ durable totals, retention notice, scope filters |
| Booked-students roster | ✅ (see W2) |
| **Verdict** | All instructor reports render and are correctly scoped. |

### 7.6 Obsolete "Proctoring Setup Approval" workflow — **confirmed NOT reintroduced**

| Check | Evidence |
|---|---|
| `GET /api/proctoring/sessions/pending` | **404** for an authenticated instructor |
| `POST /api/proctoring/sessions/{id}/approve` | **404** for an authenticated instructor |
| `proctoring_sessions.status` enum | `APPROVED, COMPLETED, ENDED, INVALIDATED, IN_PROGRESS, RECONNECTED, REJECTED, TERMINATED` — **no `PENDING_APPROVAL`** |
| Rows in the retired state | **0** |
| Remaining `PENDING_APPROVAL` strings in the codebase | Only the **unrelated two-person-approval** pseudo-status (`proctoring_action_approvals`), a legacy-row mapping in `SchemaMigrationConfig` (migrating `PENDING_APPROVAL` → `APPROVED`), and tests that **assert the removal** |
| Frontend consumers | None — no page, hook or service call requests a pending queue or an approve action |
| Live monitoring still healthy | `GET /proctoring/sessions/monitor`, `/assessments/{id}/attendance` and `/attendance/overview` all **200** |
| **Conclusion** | **The approval step is gone and has not come back.** Attendance (PRESENT) is the only launch authorisation. |

---

## 8. Cross-role integration issues

| ID | Observation | Evidence | Severity | Owning module |
|---|---|---|---|---|
| X-01 | INS-01 lets an instructor write into **another instructor's** record; the student on the other side then sees a review answered by someone who is not their instructor. The student has no way to tell. | live (INS-01) | HIGH (via INS-01) | Instructor / Code Review |
| X-02 | INS-02/INS-03 mutate content that **students are consuming right now**: a moved level disappears from a student's course chain, and a moved quiz changes which questions gate their level. `level_progress` rows for a moved level point at a course the student is not enrolled in. | live + schema (`level_progress` has no course id) | HIGH (via INS-02/03) | Instructor / Student progression |
| X-03 | INS-04 can place an assessment in a course whose owner cannot administer it: results, rosters, reports and attendance are all owner-gated, so the injected assessment's students appear in **no** instructor's workflow. | live + authz model | MEDIUM (via INS-04) | Instructor / Admin |
| X-04 | INS-05 destroys **student-owned** practice submissions when an instructor edits the shared catalogue. The student's own `GET /practice-problems/my-submissions` simply loses rows with no trace. | static (deliberate) | MEDIUM | Instructor / Student |
| X-05 | Live monitoring is INSTRUCTOR-only, so ADMIN cannot see a live exam even when asked to intervene; ADMIN *can* see the results/scope/attendance endpoints. This is documented and intentional (INS-13.1) — recorded so the boundary is not mistaken for a bug during support. | live (admin 403 vs 200) | — (contract) | Policy |
| X-06 | Admin can open the **section-wise results and per-student report** pages for any instructor's assessment (dedicated `/admin/...` routes, `assertAssessmentOwner` ADMIN bypass) — verified 200. No over-exposure: the pages are read-only by design. | live (admin 200) | — (positive) | Admin |
| X-07 | Deleted/expired bookings leave the student's attendance and attempt history intact (`SET NULL`), and the roster reads both, so an instructor never loses a seat's history when the sweep runs. | live (`source:"ATTEMPT"`) + prior E2E notes | — (positive) | Booking |
| X-08 | The `slot-booked-students` view and the roll-call and live streams agree about one student's lifecycle because all three derive it from the same helper — verified by comparing `sessionState` values for the same seat. | live + code | — (positive) | Monitoring |

---

## 9. Security assessment

### 9.1 OWASP Top 10 (2021)

| Category | Verdict | Notes |
|---|---|---|
| A01 Broken Access Control | **FAIL** | INS-01 (IDOR, 4 endpoints), INS-02, INS-03 (mass assignment + missing body-object authorisation), INS-04 (no course-owner check), INS-05 (no ownership model on a destructive path), INS-06 (missing PATCH matcher). Everything else verified **PASS** — proctoring actions, bookings, attendance, results, reports, sections, questions, monitoring, evidence hold are all owner-gated. |
| A02 Cryptographic Failures | PASS | bcrypt passwords, JWT cookie auth with session epoch, encrypted violation `details`/`screenshot_data` (AES converter). No finding. |
| A03 Injection | PASS | All data access is JPA/JPQL or parameterised; no string-built SQL in instructor paths. The mass-assignment findings are authorisation, not injection. |
| A04 Insecure Design | **PARTIAL** | INS-05 is a design gap (no ownership dimension on a mutable global catalogue with cascading delete). INS-09/INS-10 are design-level query shapes. |
| A05 Security Misconfiguration | **PARTIAL** | INS-06 (one verb missing from the matcher list). CORS/cookies were verified in the admin audit and are unchanged. |
| A06 Vulnerable Components | Not assessed | Dependency CVE scanning is out of module scope. |
| A07 AuthN Failures | PASS | Login/RBAC/session epoch verified; role checks are server-side; no instructor path trusts a client-supplied identity (`@AuthenticationPrincipal` throughout). |
| A08 Integrity Failures | **PARTIAL** | INS-01's mutable attribution field is an integrity failure in the audit trail. |
| A09 Logging/Monitoring Failures | **PARTIAL** | Instructor mutations are largely unaudited: level create logs `COURSE_LEVEL`, but level **update/delete**, quiz changes, section changes and code-review actions have no audit rows (the admin report's ADM-03 covers the broader gap). |
| A10 SSRF | PASS | No instructor-reachable server-side fetch of a caller-supplied URL. |

### 9.2 OWASP API Security Top 10 (2023)

| Category | Verdict | Notes |
|---|---|---|
| API1 BOLA | **FAIL** | INS-01, INS-02, INS-03, INS-04 — the defining theme of this report. |
| API2 Broken Authentication | PASS | — |
| API3 BOPLA (property-level) | **FAIL** | INS-02/INS-03 are exactly this: raw entities accepted as bodies, so `levelId`/`quizId`/`course` are caller-controlled. |
| API4 Unrestricted Resource Consumption | **PARTIAL** | INS-09 loads unbounded result and violation (evidence) lists per dashboard call; no page-size limits on the monitoring reads. |
| API5 BFLA (function-level) | **PARTIAL** | INS-06 (one verb unguarded at the URL layer). Function-level gating is otherwise strong. |
| API6 Unrestricted Access to Sensitive Business Flows | **PARTIAL** | INS-05's destructive catalogue delete has no confirmation, no rate limit and no soft delete. |
| API7 SSRF | PASS | — |
| API8 Security Misconfiguration | **PARTIAL** | INS-06. |
| API9 Improper Inventory Management | **PASS** | The obsolete approval endpoints are gone (404), and no shadow endpoints were found in the instructor catalogue. |
| API10 Unsafe Consumption of Third-Party APIs | PASS (out of scope) | Judge0/AI gateway calls are server-side and validated elsewhere. |

### 9.3 Security positives worth preserving

1. **Resource-level authorisation is the norm, not the exception.** Every proctoring action, every booking mutation, every attendance mark, every result/report/section/question endpoint and every monitoring read goes through `AuthorizationPolicyService` with an ADMIN bypass that waives *ownership only, never existence*.
2. **No trust in client-supplied identity.** Every instructor endpoint derives the caller from `@AuthenticationPrincipal`; no endpoint accepts a `userId`/`instructorId` from the body for authorisation purposes.
3. **The student-facing side of every instructor surface is correctly closed.** Student calls to results, results-settings, sections, report, monitor, logs, latest-frame, bookings and the monitoring families all return **403** (proven per endpoint, not sampled).
4. **Live-frame isolation is intact** — the owner check on `latest-frame` that a previous RBAC pass added is still present and effective.
5. **Mass-assignment is confined to three endpoints** (level create, level-quiz create, quiz settings map). Every other instructor write uses a typed DTO or an explicit field whitelist (`updateLevel` is whitelisted field by field).
6. **Attendance is the single launch gate** and the retired approval workflow cannot be reached (404) nor resurrected by a stale row (`PENDING_APPROVAL` mapped to `APPROVED`).
7. **Deletes that must cascade are FK-safe** (`deleteAssessment` deletes children in dependency order and finishes with a bulk delete; `deleteCourse` and the slot sweep likewise). INS-07 is the exception, and it fails *closed* (409) rather than corrupting data.

---

## 10. Performance & scalability observations

| # | Observation | Where | Severity | Shape |
|---|---|---|---|---|
| P-1 | Dashboard stats: per-course counts + full enrollment lists, per-assessment full result lists, per-assessment full violation lists **including encrypted `screenshot_data` LONGTEXT** | INS-09 | LOW→MEDIUM at scale | O(courses + 2 × assessments) queries; payload proportional to content volume |
| P-2 | Booked-students roster: two batch queries then per-row session + attendance lookups; `get(0)` on an unbounded session list | INS-10 | LOW | 1 + 1 + 2 × rows |
| P-3 | Unscoped monitoring reads hydrate every assessment (and its course/level) before filtering in memory | `getBookedStudents`, `getAllAssessmentsFor` consumers | LOW | O(assessments) entities per request |
| P-4 | Violation-log and summary endpoints carry evidence-sized columns when the UI only needs counts/counters | `getAllAssessmentLogs`, `getAllAssessmentSummary` | LOW | mitigated by the durable-counter design (counts no longer require the rows) |
| P-5 | Monitoring pages poll (2.5 s streams, 10 s logs) so P-2/P-3 repeat continuously during a live exam | monitoring hooks | INFO | sustained, not burst |

No load test was run against the instructor surfaces: the fixture has 2 users, 0 bookings and 0 violations, so measurements would be meaningless, and seeding a realistic volume would be a destructive data change on the shared stack (recorded in §12).

---

## 11. Prioritized issue register & remediation order

### 11.1 Register

| Rank | ID | Severity | Title | Fix size | Blocks production? |
|---|---|---|---|---|---|
| 1 | INS-01 | **HIGH** | Code-review IDOR + attribution takeover | ~30 lines + tests | **Yes** |
| 2 | INS-02 | **HIGH** | Cross-course level takeover | DTO + 1 guard | **Yes** |
| 3 | INS-03 | **HIGH** | Level-quiz reparenting / owner lockout | DTO + 1 guard | **Yes** |
| 4 | INS-04 | MEDIUM | Assessment create without course-owner check | 1 line | **Yes** |
| 5 | INS-05 | MEDIUM | Practice catalogue: destructive cross-instructor delete | soft delete + keep submissions | No (needs a product decision) |
| 6 | INS-07 | MEDIUM | Level delete permanently blocked; raw FK in 409 | pre-check + named 409 | No (functional) |
| 7 | INS-06 | LOW | Missing `PATCH /practice-problems/**` matcher | 1 line | No |
| 8 | INS-08 | LOW | Unchecked cast → 500 on quiz settings | typed DTO | No |
| 9 | INS-09 | LOW | Dashboard stats N+1 + entity over-fetch | 4 count queries | No |
| 10 | INS-10 | LOW | Roster per-row lookups | 2 batch queries | No |
| 11 | INS-11 | INFO | Assert ordering inconsistency (not exploitable) | align 2 asserts | No |
| 12 | INS-12 | INFO | GET writes a default section | move to migration | No |
| 13 | INS-13 | INFO | Deliberate contracts (do not change) | — | — |

**All twelve code findings above are closed** — see §11.4 for the per-finding change, test and live-verification ledger. The register is left in its original priority order so the report still reads as the audit that was performed, not as the fix log.

### 11.2 Recommended remediation order

**Phase 1 — tenant boundaries (must precede any instructor rollout).** INS-04 → INS-02 → INS-03 → INS-01. INS-04 first because it is one line and unblocks nothing else; then the two mass-assignment paths together (same remedy, same test class); INS-01 last because it is the largest change and needs the participant predicate written once. After Phase 1, re-run §7.1–§7.4 and the two-instructor probe suite unchanged — every "200 for B" case must become 403/400.

**Phase 2 — data-destruction and functional blockers.** INS-05 (soft delete + preserve submissions; needs the product decision on whether the catalogue stays global — recommend keeping it global and fixing only the delete) and INS-07 (pre-check + named 409, or the FK-safe cascade if the product wants deletion to work).

**Phase 3 — robustness and performance.** INS-06, INS-08, INS-09, INS-10 — independent, low-risk, each shippable alone with a query-count or status-code assertion.

**Phase 4 — documentation/consistency.** INS-11, INS-12, INS-13 — codify the contracts so they are not re-reported.

### 11.3 Suggested test additions (coverage the module lacks today)

| Area | Missing test | Would have caught |
|---|---|---|
| Cross-instructor authorisation | a peer-instructor 403 matrix over every instructor write endpoint | INS-01, INS-02, INS-03, INS-04 |
| Mass assignment | create endpoints reject an id in the body | INS-02, INS-03 |
| Destructive-path data preservation | delete problem/level/course keeps student records | INS-05, INS-07 |
| Request-body typing | non-numeric/typed-wrong values → 400 | INS-08 |
| Query-count assertions | dashboard stats and roster are constant-query | INS-09, INS-10 |
| URL-matcher completeness | every verb used by a controller family is covered by a matcher | INS-06 |

### 11.4 Remediation ledger — every code finding closed (follow-up pass, uncommitted on `vengat`)

All twelve code findings were fixed in a dedicated follow-up pass; INS-13 is documentation only by instruction. Nothing was committed. Gates at close: backend `./mvnw -o clean test` → **626/626 BUILD SUCCESS** (620 audit baseline + 4 INS-12 + 2 INS-08), `corepack pnpm lint` and `corepack pnpm build` → 0, `git diff --check` clean except the pre-existing `CourseManagerPage.jsx` trailing space (the user's edit — deliberately not touched), backend redeployed healthy with **0 `ERROR`** in the log, and the live probe suite `/tmp/opencode/instructor_fix_probes.py` → **65/65 PASS with zero fixture residue**.

| ID | Severity | Change | Verification |
|---|---|---|---|
| INS-01 | HIGH | `AuthorizationPolicyService#assertReviewParticipant(CodeReviewQuery, String, boolean readOnly)` (+ private `sameEmail`, mirroring `findRelevantForInstructor`) is now called by every per-item code-review path — `getReviewDetail` (read), `submitInstructorSolution`, `addMessage`, `updateStatus` (write). Attribution rule: `setInstructor` only when the caller is ADMIN or the field is still null, so an existing owner is never overwritten. `addMessage` no longer force-resolves; resolution is the explicit status endpoint. `AssessmentResult.reviewStatus=REVIEWED` sync is gated on the query actually being `RESOLVED`. `SecurityConfig` gained `POST /api/code-reviews/solution`, `POST|PATCH` on `*/solution`, `*/messages`, `*/status` → `hasAnyRole("INSTRUCTOR","ADMIN")`; `GET /api/code-reviews/**` stays `authenticated()` (the student author still reads their own item). | Live: peer instructor → 403 on read/solution/message/status; owner → 200/201; student author → 200 read, 403 write; admin → 200 read. `OPEN` stays `OPEN` after a message; a solution resolves; the explicit PATCH also resolves. |
| INS-02 | HIGH | `LevelProgressionService#createLevel` rejects a non-null `level.getLevelId()` → `400 "levelId must not be supplied when creating a level"`, **before** any lookup or save. | Live: 400; the other instructor's level 99001 keeps `course_id=9901`. |
| INS-03 | HIGH | `QuizService#saveLevelQuiz` rejects a non-null `quiz.getQuizId()` → `400 "quizId must not be supplied when creating a level quiz"`, before `setLevel`/`setModule`/save. | Live: 400; quiz 3 stays on level 99001. |
| INS-04 | MEDIUM | `AssessmentService#createAssessment` calls `authorizationPolicyService.assertCourseOwner(course.getCourseId(), instructorEmail)` right after resolving the course — body validation still runs first and the ADMIN bypass is preserved. | Live: peer 403 `"You do not own this course"` with no row written; owner 201 with `instructor_id=99001` in the DB **and** `response.instructor.userId=99001`. |
| INS-05 | MEDIUM | Product decision: the catalogue stays platform-global (INS-13.2). The destructive path is gone — `PracticeProblem.archived` (`BIT(1)`), archived-aware finders, and `archiveProblem`/`archiveProblems` return `ArchiveResult(problemIds, archivedCount, preservedSubmissionCount)`. `practice_submissions` are **never** deleted; an archived problem is invisible in the catalogue, unreadable by id (`getProblemById` 404, also for students) and excluded from the duplicate check, which is product-equivalent to delete without the data loss. `PracticeProblemController` writes a `PRACTICE_PROBLEM_ARCHIVED` audit event with the actor, the ids and the preserved count. | Live: single + bulk delete answer 200 with counts; the problem row survives flagged archived; the student submission survives; the catalogue drops it (9 shown); reads are 404; audit rows written. |
| INS-07 | MEDIUM | `LevelProgressionService#deleteLevel` runs `assertLevelHasNoDependents(levelId)` (counts over modules, quizzes, quiz attempts, assessments, bookings, allocation/booking-slot eligibilities, status history) before touching `level_progress`, and answers a named, counted **409** — e.g. `"This level still has 1 quiz and 1 assessment. Remove or archive them first."` — assembled by `joinWithAnd`, so no raw MySQL FK name is ever exposed and nothing is written. | Live: 409 with the real dependents named (no `FK…` token anywhere in the body); the level is still there. |
| INS-06 | LOW | `SecurityConfig` gained `.requestMatchers(HttpMethod.PATCH, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR","ADMIN")` beside the existing PUT/DELETE rules — defence in depth; the controller's own role check is unchanged. | Live: student PATCH → 403; instructor publish toggle still works. |
| INS-08 | LOW | `Map<String,Object>` replaced by the typed `dto/LevelQuizSettingsRequest` (non-numeric → `400 "Malformed request body"` instead of a `ClassCastException` 500), **plus** an all-null guard in `QuizService#updateLevelQuizSettings` → `400 "No quiz settings were supplied"` so an empty/wrongly-shaped body cannot look like a successful save. **Not changed:** the module-quiz sibling `PUT /modules/{moduleId}/quizzes/{quizId}` still takes a `Map` with unchecked casts — no UI consumer calls it (the instructor UI uses the level path only), so it is recorded here rather than refactored in this pass. | Live: `"abc"` → 400; numeric body persists (`duration_minutes=15`); `{}` → 400 with no write. Two new `QuizServiceTest` cases pin the guard and that a partial body still saves. |
| INS-09 | LOW | `InstructorController#getInstructorDashboardStats` now issues five aggregate queries — `CourseRepository.countByInstructor_Email`, `CourseEnrollmentRepository.countByCourseIds` + `countDistinctStudentsByCourseIds`, `AssessmentRepository.countByInstructor_EmailAndLevelIsNotNull`, `AssessmentResultRepository.countByAssessment_Instructor_EmailAndAssessment_LevelIsNotNull`, `ProctoringViolationRepository.countBySession_Assessment_Instructor_EmailAndSession_Assessment_LevelIsNotNull` — instead of materialising entity lists (encrypted evidence included). | Live: the six integers match direct SQL for the owner, a video-less instructor returns zeros rather than erroring, and a non-owner sees only their own (empty) scope. |
| INS-10 | LOW | `slot-booked-students` no longer issues per-row lookups: `AssessmentRepository.findMonitoringScope(...)` (`@EntityGraph({"course","level"}))`, `ProctoringSessionRepository.findAllForAssessmentsLatestFirst(...)` and `AssessmentAttendanceRepository.findBookingIdsByStatus(...)` build a `RosterLifecycle` holder once per page. The old finders stay (roll call, `BookingEngine`, `LevelProgressionService` still use them). | Live: roster rows carry the lifecycle fields; course/level filters resolve in SQL and out-of-scope ids yield an empty scope; a non-owner sees only their own scope; admin sees the platform scope; student 403. |
| INS-11 | INFO | `assertCourseOwner`/`assertAssessmentOwner` now resolve the entity **first** (404 for a bad id for every role, including ADMIN), then `requireUser`, then the ADMIN bypass, then ownership → 403. Existence and ownership are two distinct answers. | Live: admin and instructor both get 404 for a nonexistent assessment; admin creating on a nonexistent course gets 404. **Behaviour change to re-baseline:** older probes that expected 200 for an ADMIN on a missing id now see 404. |
| INS-12 | INFO | The write is out of the read path: `AssessmentSectionService#getSections`/`getEnabledSections` are `@Transactional(readOnly = true)` and never insert. The default section is created on the write path (`createAssessment` → `ensureDefaultSection`) and legacy rows are backfilled once by `sql/migrations/V087__backfill_default_assessment_sections.sql` + an own-try/catch guard in `SchemaMigrationConfig` (unconditional `INSERT … WHERE NOT EXISTS`). | Live: `assessment_sections` 0 → **123**, 0 assessments without a section, 0 duplicate `(assessment_id, display_order)`; two consecutive GETs are byte-identical and the count does not move; an API-created assessment still has exactly one section. `AssessmentSectionReadOnlyTest` (4) pins the read purity. |
| INS-13 | INFO | Documented, not changed: **(13.1)** live monitoring is INSTRUCTOR-only — `/api/proctoring/**` answers ADMIN 403 by design while `monitoring/results`, the scope policy and `attendance/overview` admit ADMIN; **(13.2)** the practice catalogue is platform-global — INS-05 fixed only the data-loss path and kept the shared library; **(13.3)** invalid level-quiz setting values are normalised/clamped rather than rejected (`marksPerQuestion < 1`, `passingPercentage` out of 0–100, `durationMinutes <= 0`, out-of-range `questionsPerAttempt`), and `normalizeQuestionsPerAttempt → null` for a question-less quiz is correct. | Re-verified live during the fix pass: admin 403 on monitor/logs; 9 published problems shared with no owner column; `questionsPerAttempt=3` on a question-less quiz persisted as `NULL` while `duration_minutes=15` applied. |

**Subject of the fix pass, not scored above:** `submitInstructorSolution` deliberately keeps its resolve (the audit asked only to remove the implicit resolve from `addMessage`) and the UI has an explicit Resolve/Reopen control in `CodeReviewThread`, so both write paths remain available. The earlier probe assertion that a solution must not resolve was a harness over-reach and was corrected.

---

## 12. Coverage gaps and unverified items

| # | Not verified | Why | How to close |
|---|---|---|---|
| 1 | Practice-problem **deletion** against real submissions | Destructive by definition — it would delete real student submissions on the shared stack | Disposable DB; assert submissions survive / 409-with-count |
| 2 | Performance benchmarks for F-01, F-17…F-22 | Fixture has 2 users, 0 bookings, 0 violations; seeding realistic volume is a destructive data change | Dedicated load environment with 1k+ enrollments and a violation history |
| 3 | Concurrent duplicate booking / concurrent staff booking on the same seat | Destructive fixture churn on the shared DB | Two simultaneous POSTs on a disposable slot → one 201 + one 409, slots counters exact |
| 4 | Judge0 execution from an instructor surface | `runCode`/`submitCode` are student-slot-gated flows; the instructor reaches them only through a student's exam | Out of module scope; covered by the student audit |
| 5 | AI-engine behaviour behind the instructor actions (warn/terminate/override side effects on the engine session) | Engine internals are out of scope; the backend release path was verified (lease released, no 5xx) | AI-engine integration suite |
| 6 | Linux-container lifecycle (`start`/`exec`/`stop`) | Out of module scope | Linux E2E harness |
| 7 | Two instructors acting on the **same** review/level **simultaneously** | Would need a concurrency harness against shared rows; the single-actor defect is already proven | Concurrency test on a disposable DB |
| 8 | Mobile / tablet layout and keyboard accessibility of instructor pages | No a11y tooling in this pass | axe-core + manual viewport pass |
| 9 | CSV bulk-upload malformed-file matrix (wrong columns, huge files, formula injection) | Not exercised this pass; the upload path is shared with the module quiz uploader | Dedicated upload suite |
| 10 | Google OAuth / SMTP / external integrations | Not instructor-module functionality | — |

**Unverifiable features:** none in the instructor module were found unreachable or dead. All 29 route declarations resolve (37/37 browser gate), all 6 nav items resolve, and no instructor page depends on an endpoint that does not exist.

---

## 13. Overall quality & security assessment

**Functional quality: good.** The module is large (≈15k LOC of page/component code over 166 endpoints) yet coherent: one layout, one design language, one data-fetching convention, one authorisation service. Every page renders, the hooks are clean (a full hook-order scan found **no** premature-return hook-count bug — the class that broke the admin audit twice), and the two most recently reworked areas (attendance, booked-students) are the strongest in the module, including their RBAC and their agreement with the two sibling monitoring views.

**Security quality: uneven — strong centre, weak edges.** The authorisation *service* is well designed (resource-level, ADMIN bypass that waives ownership but not existence, one predicate per aggregate). The failure is **adoption**: three write endpoints accept a raw JPA entity and authorise only the path resource, one create endpoint never checks the course at all, and one aggregate (code reviews) has a scoped list endpoint next to unscoped detail endpoints. These are not architectural problems — they are four missing calls to a helper that already exists, plus three bodies that should be DTOs.

**Data integrity: good, with two exceptions.** Cascades for assessment/course/slot deletion are FK-safe and preserve student history. The exceptions are a destructive practice-catalogue delete that removes student submissions, and a level delete that fails closed and permanently.

**Operability: adequate.** The public API is well validated and the error surface is mostly typed. Two rough edges: a 500 where a 400 belongs (INS-08), and a 409 that leaks a MySQL constraint name (INS-07). Instructor-side auditing is thin (level create is logged; level update/delete, quiz and section changes and code-review actions are not).

**Recommendation.** Treat the **three HIGH findings as release blockers** and INS-04 alongside them — together they are a single afternoon of work (three DTOs, four guard calls, one predicate helper) plus a cross-instructor 403 test class, and they close the only paths by which one instructor can affect another instructor's course, quiz or review. INS-05 needs a product decision (keep the shared catalogue, fix only the delete) and INS-07 needs a decision between "refuse with a reason" and "cascade". Everything else is polish that can ship independently.

**No CRITICAL finding was demonstrated.** No path allows a student to reach instructor functionality, no path allows an anonymous caller, no credential or PII is exposed, and no privilege escalation to ADMIN exists.

**Post-remediation posture (R2, §11.4).** The assessment above describes the module as audited. After the fix pass the "weak edges" it names are closed: authorisation is now applied per resource on the code-review aggregate as well, the three mass-assignment paths reject a client-supplied id, assessment creation asserts course ownership, the practice delete preserves student work, the level delete explains itself, and the two rough error surfaces are a 400 and a named 409. The structural strengths called out here — one policy service, FK-safe cascades, owner-gated proctoring and booking paths, no hook-order defects — are unchanged, and the fix pass added the cross-tenant 403 matrix, the mass-assignment and destructive-path assertions §11.3 asked for.

---

## 14. Appendices

### 14.A Instructor endpoint inventory (166 mappings, 10 controllers)

| Controller | Mappings | LOC | Instructor-facing role |
|---|---|---|---|
| `AssessmentController` | 73 | 1,299 | assessment CRUD, results, report, sections, questions, bookings, monitoring reads, student exam |
| `ProctoringController` | 27 | 417 | monitor, live frames, warn/flag/reject/terminate/override, logs, summary, evidence hold |
| `InstructorLevelController` | 16 | 411 | level CRUD, level quiz, upload, preview, student progress |
| `PracticeProblemController` | 15 | 323 | practice catalogue + run/submit/progress |
| `QuizController` | 14 | 387 | module quizzes (instructor + student) |
| `CodeReviewController` | 9 | 92 | review queue, detail, solution, messages, status |
| `BookingSlotController` | 7 | 153 | slot read/availability (admin owns CRUD) |
| `AssessmentAttendanceController` | 3 | 66 | roll-call sheet + mark |
| `InstructorController` | 1 | 72 | dashboard stats |
| `AttendanceOverviewController` | 1 | 51 | cross-course attendance overview |
| **Total** | **166** | **3,271** | |

Route surface: **29 declarations under `/instructor`** over **25 distinct page components** (plus `/instructor/profile` on the shared `ProfilePage`), grouped into **6 nav entries**.

### 14.B Live evidence index

| Artefact | Purpose | Result |
|---|---|---|
| `/tmp/opencode/instructor_audit_probes.py` | cross-tenant RBAC + the confirmed findings (code reviews, level takeover, quiz reparenting, assessment injection, cast 500, level delete 409, booked-students RBAC, staff booking RBAC) | 24/27 pass; the 3 "failures" were harness expectation errors, each re-verified individually |
| `/tmp/opencode/instructor_audit_probes2.py` | follow-up on the redirected cases (booked-students filters, both sources, session-state derivation) | 5/6 pass; the 1 mismatch was a harness path error, re-verified |
| `/tmp/opencode/instructor_routes_browser.py` | real-browser gate over every instructor route with real cookies | **37/37 PASS**, zero React exceptions, no `/login` redirect, no #310 |
| `/tmp/opencode/probe_residual.py` | practice-publish by a peer, missing PATCH matcher, admin bypass-before-existence | **9/9 PASS** |
| `/tmp/opencode/instructor_fix_probes.py` | regression suite for the remediation pass: INS-01 … INS-12 (IDOR matrix, mass assignment, practice archive, level 409, typed settings + empty body, dashboard aggregates, batched roster, existence-before-bypass, read-only sections) | **65/65 PASS**, zero fixture residue |

### 14.C Environment restoration

All throwaway rows created by the probes were deleted and the baseline re-verified:

| Table | Baseline |
|---|---|
| `users` | **2** (admin, instructor) |
| `courses` / `assessments` / `course_levels` | **20** / **123** / **82** |
| `assessment_sections` / `quizzes` / `course_modules` | **123** / **0** / **0** (sections: 0 before the INS-12 backfill) |
| `practice_problems` | **9**, all published (`is_published = 9`), **0** archived |
| `student_bookings` / `booking_slots` / `assessment_attendance` | **0** / **0** / **0** |
| `assessment_attempts` / `assessment_results` | **0** / **0** |
| `code_review_queries` / `course_enrollments` | **0** / **0** |
| `proctoring_sessions` / `proctoring_violations` | **0** / **0** |
| `AUDIT%` rows / ids `99001+` | **none** |

Two fixture rows were mutated during proof and restored byte-for-byte before deletion: level 99001 (`course_id 9901`, `level_number 1`) and quiz 1 (ownership returned to level 99001). `practice_problems.is_published` was restored to `1` for problem 1 after the peer-publish probe. No real user, course, assessment, level, attempt, submission, result, violation or override was altered.

**R2 remediation pass** — the same baseline was re-verified after the fix suite ran: `practice_problems` 9 (0 archived, problem 1 still published), 0 `practice_submissions`/`practice_progress`, `assessment_sections` **123** (the backfill, unchanged by the read-only GETs), 0 `AUDIT%` problems, courses, levels, assessments, users, reviews and audit rows, and `is_published` restored. The only persistent DB effects of the pass are the two applied migrations (the `archived` column and the 123 default sections).

### 14.D Uncommitted-work note

Nothing in this audit was committed. `git status` on `vengat` still carries the user's unrelated work exactly as found (`RecruitCRM-*`, a SWOT PDF, a deleted migration `V084__assessment_attendance_expiry.sql`, the deleted `AssessmentAttendanceQueueTest.java`, a staged `InstructorMonitorDashboard.jsx`, a user `AuthController` refactor, `frontend/.pnpm-store` noise, and a pre-existing trailing space in `CourseManagerPage.jsx`). **This report was the only file added by the audit**, and the trailing-space warning was deliberately **not** "fixed" — it is the user's edit, not a defect found by this review.

The R2 remediation pass added (all uncommitted): `sql/migrations/V086__practice_problem_soft_delete.sql` (applied live), `sql/migrations/V087__backfill_default_assessment_sections.sql` (applied live), `dto/LevelQuizSettingsRequest.java`, `AssessmentSectionReadOnlyTest.java`, the probe harness `/tmp/opencode/instructor_fix_probes.py`, and the edits listed in §11.4. The `practice_problems.archived` column and the `assessment_sections` backfill are already applied to the live DB, so a reset DB needs both migrations (the `SchemaMigrationConfig` guards re-apply them on boot).

To reproduce the evidence: run the scripts in §14.B against the running stack (`http://localhost:3000/assessment/api`); each is self-cleaning and asserts the baseline it found. The R2 suite needs the two throwaway instructors/student/admin it seeds (`audit.*@example.com`, `Testpass1`) — it creates and removes them itself, and it does not touch the two real accounts whose stored password hashes are unknown.
