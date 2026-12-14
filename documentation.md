# Learning & Assessment Portal — Current State and Planned OBE/Blueprint Upgrade

**Document status:** source-verified baseline and implementation plan.
**Prepared:** 2026-11-24.
**Repository state:** branch `vengat`, with extensive uncommitted work. This document was prepared without resetting, stashing, switching branches, changing permissions, applying migrations, changing database data, or altering deployment configuration.
**Implementation status:** the upgrade described in Part II is **partially implemented in source**. The OBE schema (`V095`), the tagging/blueprint/snapshot schema (`V096`), the paper-form columns (`V099`), their runtime guards, the backend entities/repositories/DTOs/services/controllers, the course- and assessment-level OBE APIs, the question-objective tagging UI, and the opt-in blueprint draw plus OBE snapshot write in `AssessmentService` are present in the working tree and were verified by source review. Phase 4, the remaining UI portions of Phases 5–7, OBE reporting UI, Phase 8 reporting/release verification, Phase 9, and all live end-to-end verification remain pending. This documentation file is the only file this task changes.

---

## How to read this document

This document is deliberately split into two parts:

1. **Part I — Current State** describes what is present in the working tree today, verified against source rather than inferred from older documentation.
2. **Part II — Planned Upgrade** describes the proposed outcome-based education (OBE) and assessment-blueprint capability, including the database, API, frontend, security, performance, testing, and rollout work required.

Where this document names a frontend page, route, reporting view, or UI surface that is not in source, it remains a **target**, not existing code. The backend described in §9–§10 has since been implemented and is marked as source-verified below: `V095__obe_foundation.sql` plus `V096__obe_tagging_and_blueprint.sql` and `V099__blueprint_and_paper_forms.sql` exist, and scalar Java entities, repositories, DTOs, services, and the `CourseObeController` / `AssessmentObeController` / admin OBE endpoints exist in source. What is still absent is a blueprint frontend page/route, an OBE reporting UI, and live verification; the existing `features/obe/obeService.js` and the question-objective tagging UI in `ManageAssessmentQuestionsPage.jsx` are the only OBE frontend consumers in source.

The current source is authoritative over `document/ARCHITECTURE.md` and other older documents. Those documents contain useful history but are not treated as a reliable description of the present tree.

---

# Part I — Current State

## 1. Executive summary

The repository contains a full-stack learning and assessment platform with three real roles — **ADMIN**, **INSTRUCTOR**, and **STUDENT** — plus a separate Python AI-proctoring engine, self-hosted Judge0 execution services, and per-student Linux assessment containers.

The current product already covers a large operational surface:

- authentication, JWT sessions, refresh tokens, session-epoch invalidation, password-reset links, and profile management;
- admin-created courses and assessments assigned to instructors;
- instructor-managed modules, lessons, quizzes, assessment sections, questions, settings, results, and reports;
- student enrolment, course player, lesson progress, quizzes with server-owned timers and frozen question draws, practice problems, bookings, exams, results, and code review;
- mixed-format assessments containing **coding**, **MCQ**, and **Linux** questions, with per-section configuration and per-category passing criteria;
- server-authoritative scoring, immutable grading snapshots, attempt limits, result visibility controls, instructor verdicts, and level progression;
- slot booking, venue capacity, attendance, reattempt/override, and booking notice windows;
- AI and non-AI proctoring with identity verification, live streams, violations, evidence retention, monitoring, and instructor actions;
- admin operations for users, courses, categories/types, venues, booking slots, settings, evidence cleanup, violation-log purge, and student progression.

The main gap relevant to this upgrade is not a missing exam engine. It is the absence of a complete **academic outcome layer connected to that engine**. V095 creates the first schema for programs, outcomes, topics, CLOs, POs, objectives, and Bloom levels, and V096/V099 add question tagging, blueprints, and immutable OBE snapshots. The backend for that layer now exists in source — entities, repositories, DTOs, services, course- and assessment-level OBE controllers, admin PO/Bloom endpoints, opt-in blueprint draw, and OBE snapshot writing on grade — together with a frontend OBE service module and a question-objective tagging modal. What is still absent is a blueprint frontend page/route, an OBE attainment/compliance reporting UI, and any live verification; the assessment-blueprint feature is therefore backend-implemented but not product-surfaced end to end.

The upgrade should therefore be additive: introduce OBE administration and blueprint-driven assessment design around the existing engine, without rewriting historical results, without changing the role model, and without disturbing current booking, proctoring, scoring, or progression flows.

## 2. Repository and deployment topology

### 2.1 Repository layout

Root-level areas relevant to this document:

| Path | Purpose |
|---|---|
| `backend/` | Spring Boot backend: REST API, security, domain services, repositories, DTOs, scheduled jobs, migration guards. |
| `frontend/` | React SPA: role layouts, routes, pages, shared components, feature service layer. |
| `ai-proctoring-engine/` | Python AI engine for face/frame/audio analysis and proctoring decisions. |
| `judge0/` | Self-hosted code-execution configuration. |
| `linux-env/` | Linux assessment container image and task environment. |
| `sql/migrations/` | Explicit SQL migrations, including the V095 OBE foundation. |
| `scripts/e2e/` | Committed live E2E helpers for lifecycle and race checks. |
| `load-test/` | Production-style load-test artifacts. |
| `document/`, `docs/` | Historical and product documentation; verify against source before relying on it. |
| `AGENTS.md` | Working conventions, completed-work log, ports, API conventions, and cautions. |

### 2.2 Runtime services

The compose topology includes MySQL, backend, frontend/nginx, the AI-proctoring engine, Judge0 services, and Linux assessment environments. Relevant conventions from `AGENTS.md` and compose configuration:

- backend: `8081:8081`;
- frontend: `3000:80`;
- MySQL: host `3307`, container `3306`;
- browser/client API base: `/assessment/api`;
- nginx rewrites `/assessment/api/*` to backend `/api/*`;
- frontend service calls must not add another `/api` prefix;
- timezone is standardized around Asia/Kolkata in the running stack;
- evidence encryption uses an environment-provided key;
- no new infrastructure dependency is required for the planned upgrade.

### 2.3 Working-tree caution

The working tree contains extensive uncommitted work and deleted `frontend/.pnpm-store/v10/**` files. The upgrade must not:

- reset, stash, clean, or switch branches;
- overwrite unrelated uncommitted edits;
- reintroduce deleted store files;
- renumber existing migrations;
- change deployment configuration as a side effect;
- rewrite existing results, student records, attempts, or audit history.

## 3. Frontend current state

### 3.1 Application shell and routing

`frontend/src/routes/AppRoutes.jsx` is the authoritative route map. It uses lazy-loaded pages, `Suspense`, `ProtectedRoute`, and role layouts.

The route structure is grouped by public/auth routes and role-specific layouts:

- public/auth: login, forgot password, reset password, register;
- student layout: courses, course player, my courses, course overview, dashboard area, quizzes, practice, assessment/result/proctoring/notification surfaces;
- instructor layout: dashboard, courses, modules, lessons, quizzes, assessments, question management, result/report pages, practice problems, code reviews, live monitoring, reattempt/override, attendances, violation logs, booked students;
- admin layout: dashboard, users, courses/assessments assignment, categories/types, venues, booking slots, settings, student management, assessment results/report entry points, and other admin operations;
- catch-all redirect to login.

`frontend/src/components/common/ProtectedRoute.jsx` enforces role access in the SPA. Backend authorization remains the authoritative boundary; the route guard is user-experience protection only.

### 3.2 Source-verified frontend corrections

These corrections must be preserved in the documentation and future work:

1. `/student/dashboard` redirects to `/student/courses`.
2. There is no active `StudentDashboard.jsx` page in the current route implementation.
3. `frontend/src/pages/Student/AssessmentResultPage.jsx` does **not** import `CategoryBreakdown.jsx` or `SectionBreakdown.jsx`.
4. `frontend/src/pages/Instructor/AssessmentReportPage.jsx` imports and uses both `SectionBreakdown` and `CategoryBreakdown`.

Any claim that the student dashboard renders a dashboard card grid, or that the student result page uses the shared breakdown components, is stale and must not drive implementation.

### 3.3 Student surfaces

Current student-facing areas include:

- course catalogue and enrolment;
- my courses and course overview;
- course player with lessons/modules and server-persisted lesson progress;
- level quiz flow with server-minted timers, frozen question draws, autosave, and submit guards;
- practice entry/session and practice problem execution;
- assessment booking and slot notice surfaces;
- proctoring setup and exam shell;
- assessment result and attempt history;
- code review request and feedback;
- notification bell/inbox.

`SecureAssessmentPage.jsx` is the exam-time shell. It coordinates the question navigator, format-specific answer panels, section clocks, code execution, MCQ/script answers, proctoring state, live section marks, and finish flow. Any future blueprint-aware paper delivery must pass through this existing shell rather than creating a parallel exam UI.

### 3.4 Instructor and admin surfaces

Instructor surfaces relevant to the upgrade:

- `AssessmentSettingsPage.jsx` — assessment settings, category criteria, proctoring policy, result settings;
- `ManageAssessmentQuestionsPage.jsx` and question modal/CSV upload — question authoring and category/type-aware upload;
- `SectionManager.jsx` — section CRUD;
- `AssessmentResultsPage.jsx` and `AssessmentReportPage.jsx` — result list, verdicts, and detailed per-student report;
- monitoring pages — live streams, attendance, violations, booked students, reattempt/override, students report.

Admin surfaces relevant to the upgrade:

- assessment categories/types and compiler allowances;
- course/assessment assignment to instructors;
- user and student management;
- venue, allocation, schedule, and booking-slot administration;
- system settings, evidence retention, and violation-log purge.

The upgrade should attach to these existing pages and service modules rather than introducing a disconnected “OBE app”.

### 3.5 Frontend conventions

The frontend already has reusable design-system elements and patterns:

- `PageHeader`, `StatCard`, `EmptyState`, `Button`, `Badge`, `ConfirmDialog`;
- role layouts with shared sidebar/topbar;
- TanStack Query for cache/invalidation;
- lazy routes;
- feature-specific `assessmentService`, `adminService`, `proctoringService`, `userService`, and notification service modules;
- building via `corepack pnpm lint` and `corepack pnpm build`.

The planned frontend work should reuse these conventions. No new UI framework or test dependency is proposed.

## 4. Backend current state

### 4.1 Core architecture

The backend is Spring Boot with:

- controllers exposing `/api/**`;
- method security plus `SecurityConfig` URL rules;
- JPA entities and Spring Data repositories;
- service-layer business rules;
- DTOs for API payloads;
- scheduled jobs for cleanup, retention, reconciliation, and capacity sweeps;
- `SchemaMigrationConfig` guards that mirror SQL migrations because `ddl-auto=validate` runs before the Java guard chain.

`AssessmentService.java` is the central assessment engine. It owns or coordinates:

- assessment creation/update/delete;
- sections and question assignment;
- question drawing/randomization;
- run/submit scoring paths;
- finish/grading;
- result response building;
- category criteria;
- grading snapshots;
- instructor verdicts;
- reports and scoped monitoring reads.

### 4.2 Security boundaries

Current security boundaries from `SecurityConfig.java` and method-level annotations:

- `/api/admin/**` is ADMIN-only.
- Live proctoring monitor, latest-frame, logs, and related live-monitoring routes are INSTRUCTOR-only by design; ADMIN is deliberately not an operator for live proctoring.
- Student proctoring session routes are STUDENT-only.
- Assessment result/report/students/section-management routes are owner-gated in services, with ADMIN bypass where appropriate.
- `/api/student/**` is STUDENT-only.
- `anyRequest().authenticated()` is the backstop.
- Method security uses `@PreAuthorize` and `AuthorizationPolicyService` for course/assessment/module/question ownership and access.

No new role is needed for the planned upgrade. New OBE/blueprint endpoints must reuse existing role groups and explicit ownership checks.

### 4.3 Assessment formats and sections

The current assessment engine supports:

- **coding** questions with visible/hidden test cases and Judge0 execution;
- **MCQ** questions, including standard and multiple-answer handling;
- **Linux** questions with script/written answers, per-question hidden verifiers, state-based container grading, and separate progress evaluation;
- mixed-format sections inside one assessment;
- per-section fields such as maximum marks, pass marks, negative marking, questions per attempt, time limit, randomization, and availability windows;
- question-to-section foreign keys so section locking and per-section draws work;
- per-section scoring with a shared `SectionScore`/`gradeQuestion` path;
- category-wise scoring with `required` criteria and category-level passing thresholds;
- hidden test cases and verification scripts stripped from student/staff payloads except through the owning instructor’s privileged question route.

V093 set coding/Linux `question_type` to `NULL`; the planned OBE tagging must not reintroduce MCQ typing for those formats. Format resolution remains section-first and must continue to use the existing resolver semantics.

### 4.4 Scoring, results, and snapshots

Current result model:

- scoring is derived server-side;
- `SectionScore.max()` and `SectionScore.obtained` feed both live section cards and final results;
- category maximum is the sum of that category’s section maxima, so category maxima plus other categories sum to the overall maximum by construction;
- category gating is opt-in: when at least one required category criterion exists for a used category, category rules replace the overall-only rule; otherwise legacy percentage/pass-mark behaviour remains byte-for-byte;
- status precedence handles `NOT_APPLICABLE`, `NOT_REQUIRED`, `PENDING`, `FAILED`, `PASSED`, and `NOT_ATTEMPTED`;
- `assessment_results.grading_snapshot_json` and `snapshot_version` freeze the grading inputs and derived status at finish time;
- reads are snapshot-first, with live derivation only as a fallback for older rows;
- `final_status` remains the durable verdict (`CLEARED`, `NOT_CLEARED`, `PENDING`, `BLOCKED`) used by progression flows;
- instructor verdicts are one-shot and binary for normal use (`CLEARED`/`NOT_CLEARED`); BLOCKED is an admin-level decision.

This snapshot pattern is the right precedent for a future blueprint/attainment snapshot: freeze what was graded, do not recompute historical verdicts from later configuration.

### 4.5 Booking, attendance, and progression

Current booking/progression characteristics:

- admin-managed booking slots with venue allocations, capacities, schedules, and eligibility;
- backend-owned 24-hour notice period using `system_settings.booking_slot_cleanup_hours`;
- student booking gated by enrolment, prerequisites, capacity, overlap, duplicate, active window, and open/close times;
- attendance is the single launch-eligibility source for proctoring;
- per-cycle attempts are capped by `course_levels.attempt_limit`;
- a failed attempt auto-reopens within the cap; failure at the cap resets the level for a new cycle while preserving history;
- exhausted-cycle dead ends self-heal through reconciliation and the booking gate;
- instructor override is a single RESUME of the same in-flight attempt/session with reason and window checks.

The OBE/blueprint upgrade must not change these flows.

### 4.6 Proctoring and evidence

Current proctoring characteristics:

- AI and non-AI sessions with policy-driven webcam/screen/audio monitoring;
- identity verification against profile photos, with live webcam match and continuous re-checking;
- HMAC-authenticated AI frame/audio ingest;
- AI capacity leases limiting concurrent proctored students;
- violation creation, risk/counters, live alerts, evidence screenshots, retention policies, compliance holds, and admin purge;
- instructor actions: warn, flag, terminate, reject candidate, resume/override, mark invalid;
- live feeds, attendance, violation logs, and student report surfaces.

V092 lifecycle states exist in schema but require backend usage verification before any analytics changes. The planned OBE work should not touch proctoring lifecycle or evidence logic.

### 4.7 Current tests and gates

The repository contains backend unit/integration tests, controller tests, service tests, and live probe scripts. `AGENTS.md` records many historical test counts from different points in the uncommitted stack; those numbers are not a reliable current baseline.

Use the commands, not remembered counts, as gates:

```bash
./mvnw -o clean test
corepack pnpm lint
corepack pnpm build
git diff --check
```

If deployment verification is in scope, also check:

```bash
docker compose config --quiet
docker compose ps
docker logs <container> --tail 200
```

For the completed Phase 1 baseline, the backend test gate was run and is recorded in §13. Frontend lint/build was not applicable because no frontend source or docs tooling was touched. No migration or deployment gate was run.

## 5. OBE/blueprint foundation currently present

### 5.1 V095 schema foundation

`sql/migrations/V095__obe_foundation.sql` is explicit about its scope: additive, idempotent, data-model only. It creates:

- `program_outcomes` — program-level outcomes;
- `bloom_levels` — reference taxonomy levels;
- `course_topics` — course/level topics;
- `course_learning_outcomes` — CLOs scoped to a course;
- `clo_po_mappings` — many-to-many CLO-to-PO alignment;
- `learning_objectives` — measurable objectives under topic/CLO with Bloom level;
- `learning_objective_clo_mappings` — many-to-many objective-to-CLO alignment.

It seeds six Bloom levels. It does not modify existing assessment, question, or result rows. It does not change roles or permissions. It is mirrored by a guard in `SchemaMigrationConfig.java`, because `ddl-auto=validate` runs before the guard chain.

V095 itself is a schema foundation only, but it is no longer the whole story in the working tree. The following are present in source and were verified by code review:

- additive migrations beyond V095: `V096__obe_tagging_and_blueprint.sql` (question-objective tagging, assessment blueprints and rows, immutable `assessment_obe_snapshots`) and `V099__blueprint_and_paper_forms.sql` (`assessment_blueprint_rows.target_marks`, `assessment_attempts.form_code`, `assessment_attempts.option_seed`);
- runtime guards for V095, V096, and V099 in `SchemaMigrationConfig.java`;
- scalar Java entities, repositories, DTOs, and services for the OBE taxonomy, plus `AdminObeService`, `CourseObeReadService`, `CourseObeManagementService`, `AssessmentObeManagementService`, `AssessmentObeAttainmentService`, and `BlueprintDrawService`;
- `AdminController` PO/Bloom endpoints and the `CourseObeController` / `AssessmentObeController` APIs;
- opt-in blueprint draw and OBE snapshot write integrated into `AssessmentService`;
- a frontend OBE service module (`features/obe/obeService.js`) and question-objective tagging UI in `ManageAssessmentQuestionsPage.jsx`.

Still absent: OBE-specific `SecurityConfig` matchers (the generic `/api/admin/**` and `/api/instructor/**` role rules cover the endpoints — no OBE matcher was added), blueprint frontend pages/routes, OBE reporting UI, and live end-to-end verification.

### 5.2 Blueprint support — backend implemented, UI absent

A source review found that assessment-blueprint support now exists on the backend but has no dedicated frontend page or route. It is accurate to say in source that:

- blueprint definition, save, validate, activate, archive, and read are implemented under `/api/instructor/assessments/{assessmentId}/obe/blueprints…`;
- the active blueprint is resolved by `BlueprintDrawService` and used by `AssessmentService` only when one is present, so a paper without an active blueprint keeps the legacy behaviour;
- every assessment OBE service method is owner-gated (`assertAssessmentOwner`, with ADMIN bypass);
- no blueprint frontend page/route exists, and there is no live verification of blueprint-driven draws or attainment.

What remains absent is the product surface and verification: no UI to define a target distribution, no UI to validate/approve a paper, no UI to view blueprint compliance or attainment, and no live proof that frozen blueprint data appears in reports.

### 5.3 Current integration gaps

| Gap | Current reality (source-verified) | Remaining requirement |
|---|---|---|
| OBE entities | Implemented: entities/repositories map the V095 tables and preserve the guard/idempotence pattern. | Live verification. |
| OBE administration | Implemented APIs: `AdminController` PO/Bloom and `CourseObeController` topics/CLOs/objectives/mappings. No dedicated admin or instructor taxonomy UI was confirmed in source. | Admin PO/Bloom change surface, instructor taxonomy management UI, live verification. |
| Question metadata | Implemented: `question_learning_objectives`, `GET/PUT .../questions/{questionId}/objectives`, and a tagging modal in `ManageAssessmentQuestionsPage.jsx`. | Live verification; optional broader tags where not derivable. |
| Blueprint | Backend definition/save/validate/activate/archive implemented and owner-gated; no blueprint frontend page or route. | Blueprint frontend page/route; live verification. |
| Result analytics | Implemented: `AssessmentObeAttainmentService` derives attainment/compliance from graded questions, and `assessment_obe_snapshots` is written on grade (`OBE_SNAPSHOT_VERSION = 1`). | Live verification; report surfacing. |
| Reporting | No OBE/attainment section exists in the instructor report UI; existing report payload defaults are unchanged. | Optional read-only attainment/compliance reporting UI. |
| Student display | Student result payload is unchanged and exposes no OBE fields. | Only expose outcome data if explicitly opted in, published, and privacy-safe. |
| Governance | Blueprint versioning exists in tables and a per-attempt snapshot is frozen; no dedicated audit/evidence UI was confirmed. | Audit evidence surface and live verification. |

## 6. Missing industrial-standard capabilities

The following capabilities are missing or only partially present and motivate the planned upgrade:

1. **Outcome taxonomy management** — POs, CLOs, topics, objectives, and Bloom levels managed through the product rather than direct SQL.
2. **Mapping matrices** — CLO-to-PO and objective-to-CLO alignment with course scope and duplicate prevention.
3. **Question-bank tagging** — measurable objective/CLO/topic/Bloom metadata attached to questions without changing the question’s format semantics.
4. **Assessment blueprint** — a documented target distribution by topic, CLO, Bloom level, difficulty, and section/format constraints.
5. **Blueprint validation** — pre-publish/pre-start checks for insufficient coverage, invalid mappings, duplicate tags, and impossible distributions.
6. **Blueprint-aware drafting** — optional selection/draw advice or enforcement while preserving the existing draw as fallback.
7. **Immutable blueprint snapshot** — per-attempt/result record of the blueprint version actually used.
8. **Attainment analytics** — outcome-level marks/percentage from graded questions, with clear treatment of unanswered, excluded, and ungraded questions.
9. **Reporting/export** — instructor/admin view of blueprint compliance and attainment, suitable for accreditation-style review.
10. **Governance/audit** — who changed outcomes, mappings, blueprints, and when; no silent rewriting of historical results.
11. **Performance discipline** — aggregate queries, pagination, indexes, read-only transactions, and avoidance of N+1 access in mapping/report screens.
12. **Privacy and role safety** — no hidden test cases, answer keys, or unpublished verdicts exposed through new OBE endpoints.

---

# Part II — Planned Upgrade

## 7. Upgrade vision and assumptions

### 7.1 Vision

Add an OBE and assessment-blueprint layer around the existing assessment engine so instructors can design papers against measurable outcomes and instructors/admins can report attainment — without changing how students log in, book, sit, submit, or receive existing results.

The target is **configuration-driven and additive**:

- existing assessments continue to work exactly as today when OBE/blueprint features are off;
- existing results, attempts, grading snapshots, and progression records are never rewritten;
- every new relationship is optional and scoped;
- every new write is owner-checked and auditable;
- every new read is permission-gated and privacy-safe.

### 7.2 Scope assumptions — Phase 1 disposition

The following assumptions were proposed with the plan. Phase 1 disposition, recorded 2026-11-24: **all six accepted, none rejected**. They are now the locked scope constraints for later phases; acceptance does not authorize Phase 2 implementation.

| # | Assumption | Phase 1 decision |
|---|---|---|
| 1 | OBE/blueprint behaviour is **opt-in per assessment or course**. | Accepted |
| 2 | No new roles or permissions are introduced; existing ADMIN/INSTRUCTOR/STUDENT authorities are reused. | Accepted |
| 3 | No deployment-configuration changes, Nginx changes, new infrastructure, or new dependencies are introduced. | Accepted |
| 4 | No destructive or rewriting migrations are used; all schema changes are additive and idempotent. | Accepted |
| 5 | Current source remains authoritative over older architecture documents. | Accepted |
| 6 | Existing booking, proctoring, scoring, verdict, and progression flows stay unchanged unless a defect is found and separately authorized. | Accepted |

#### Phase 1 opt-in decision

The first opt-in surface is **per assessment**. Course-level defaults may be considered later only as an additive convenience; they must not override this per-assessment decision or silently enable OBE/blueprint behaviour for legacy papers.

#### Phase 1 V095 live-status finding

Source and live-state verification produced a split result:

- `sql/migrations/V095__obe_foundation.sql` defines exactly seven additive OBE tables — `program_outcomes`, `bloom_levels`, `course_topics`, `course_learning_outcomes`, `clo_po_mappings`, `learning_objectives`, and `learning_objective_clo_mappings` — plus six Bloom levels.
- Mirrored runtime guards for those objects are present in `backend/src/main/java/com/miniprojects/learnandassessportal/config/SchemaMigrationConfig.java`.
- In the live `learning_and_assessment_portal` database, none of those seven OBE tables was present, no `%blueprint%` table was present, and no `flyway_schema_history` table existed.
- Therefore V095 is **source-guarded but not applied live**. There were no duplicate OBE tables to resolve.

Phase 1 did not apply V095, change data, add a migration runner, or alter deployment configuration. Schema application is a later-phase migration gate: the SQL must be applied before backend startup wherever `ddl-auto=validate` is active, and the Java guard must remain in place as the self-healing mirror.

### 7.3 Non-goals

The first upgrade does not include:

- changing the role model;
- replacing the current assessment shell or result flow;
- changing Judge0, Linux verifier, or proctoring engine logic;
- changing booking, attendance, slot cleanup, or reattempt behaviour;
- recalculating historical results;
- adding a new reporting framework or charting dependency;
- adding mail/SMS transports;
- rewriting existing migration numbers;
- changing deployment topology.

## 8. Target capability set

### 8.1 OBE administration

**Admin:**

- create/update/list program outcomes;
- view Bloom levels;
- optionally manage course-level outcome ownership where current admin workflows require it.

**Instructor, within owned courses:**

- manage course topics;
- manage course learning outcomes;
- map CLOs to POs;
- define measurable learning objectives under topics;
- assign Bloom levels to objectives;
- map objectives to CLOs.

All writes must resolve the course through `AuthorizationPolicyService.assertCourseOwner(...)`; ADMIN bypass remains explicit and centralized.

### 8.2 Question tagging

Existing questions remain valid without tags. When a course has OBE configured, instructors may tag questions with:

- one or more learning objectives;
- derived/associated CLOs and topics;
- Bloom level from the objective or an explicit question-level override;
- optional difficulty and blueprint category metadata.

The question’s existing format — coding, MCQ, or Linux — remains the source of execution/rendering behaviour. V093’s `question_type = NULL` convention for coding/Linux must be preserved.

### 8.3 Assessment blueprint

A blueprint is a versioned plan attached to an assessment. It defines target coverage across:

- topics;
- CLOs / learning objectives;
- Bloom levels;
- difficulty bands;
- sections/formats;
- optional marks range or count constraints.

The blueprint must support:

- draft and active states;
- validation before activation;
- per-assessment opt-in;
- immutable snapshot when an attempt is created or when grading finishes;
- clear fallback to the existing draw when disabled or invalid.

### 8.4 Attainment

Attainment is derived from graded, snapshot-safe data:

- question outcome and marks come from the existing scoring engine;
- question-to-objective/CLO mapping comes from the frozen blueprint/question-tag snapshot;
- each outcome report shows maximum, obtained, percentage, question count, and ungraded/excluded treatment;
- historical results are not recalculated when mappings change later.

The calculation policy must be explicit and reviewable. It should not silently invent thresholds. Any pass/attainment threshold should be configurable or clearly documented as derived from existing assessment/category criteria.

## 9. Planned data model changes

### 9.1 Use the V095 foundation

Do not create duplicate outcome tables. Implement JPA entities and repositories over the V095 tables:

- `ProgramOutcome`;
- `BloomLevel`;
- `CourseTopic`;
- `CourseLearningOutcome`;
- `CloPoMapping`;
- `LearningObjective`;
- `LearningObjectiveCloMapping`.

Entity mappings must be null-safe on lazy relations and should avoid recursive serialization by using DTOs for API responses, following the `SectionResponse` precedent.

### 9.2 Additive blueprint/tagging tables

Proposed new tables, to be introduced by a new migration after V095:

- `assessment_blueprints` — assessment, version, status, metadata, timestamps;
- `assessment_blueprint_rows` — target dimension/value/count or percentage constraints;
- `question_learning_objectives` — question-to-objective mapping;
- `question_blueprint_tags` — optional explicit CLO/topic/Bloom/difficulty tags where not derivable;
- `assessment_blueprint_snapshots` — frozen blueprint JSON/version captured for an attempt or result;
- `question_outcome_attainment` or equivalent result-linked snapshot rows/JSON — frozen outcome marks used by reports.

Exact names and columns must be finalized during Phase 2 after entity design. Constraints:

- unique keys on natural mappings to prevent duplicates;
- foreign keys with predictable delete behaviour;
- nullable/additive columns only;
- no rewrite of existing rows;
- no new role/permission columns;
- indexes on assessment, course, question, result, and mapping foreign keys.

### 9.3 Schema guard discipline

Because `ddl-auto=validate` runs before `SchemaMigrationConfig`, any new schema must be present in SQL before backend startup in deployed environments and mirrored in the Java guard chain. Follow the V095 pattern:

- idempotent DDL;
- own try/catch guard block;
- no guarded statement that can abort unrelated later guards;
- no manual destructive operations;
- no migration renumbering.

## 10. Planned API changes

### 10.1 Conventions

- Frontend service paths remain relative to the existing `/assessment/api` base.
- Backend endpoints remain under `/api/**`.
- No service call may add a duplicate `/api` prefix.
- DTOs are used for all new payloads; raw entities are not serialized.
- Ownership checks live in services, not only URL matchers.

### 10.2 Proposed admin endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/admin/obe/program-outcomes` | List POs. |
| POST | `/api/admin/obe/program-outcomes` | Create PO. |
| PUT | `/api/admin/obe/program-outcomes/{id}` | Update PO. |
| DELETE | `/api/admin/obe/program-outcomes/{id}` | Delete unused PO. |
| GET | `/api/admin/obe/bloom-levels` | List Bloom reference levels. |

Admin-only access is already covered by `/api/admin/**`; that must remain unchanged.

### 10.3 Proposed instructor endpoints

| Method | Path | Purpose |
|---|---|---|
| GET/POST | `/api/instructor/courses/{courseId}/obe/topics` | List/create topics. |
| PUT/DELETE | `/api/instructor/courses/{courseId}/obe/topics/{id}` | Update/delete topic. |
| GET/POST | `/api/instructor/courses/{courseId}/obe/clos` | List/create CLOs. |
| PUT/DELETE | `/api/instructor/courses/{courseId}/obe/clos/{id}` | Update/delete CLO. |
| PUT | `/api/instructor/courses/{courseId}/obe/clos/{id}/po-mappings` | Replace CLO-to-PO mappings. |
| GET/POST | `/api/instructor/courses/{courseId}/obe/objectives` | List/create objectives. |
| PUT/DELETE | `/api/instructor/courses/{courseId}/obe/objectives/{id}` | Update/delete objective. |
| PUT | `/api/instructor/courses/{courseId}/obe/objectives/{id}/clo-mappings` | Replace objective-to-CLO mappings. |
| PUT | `/api/instructor/assessments/{id}/questions/{questionId}/objectives` | Replace question objective tags. |
| GET/PUT | `/api/instructor/assessments/{id}/blueprint` | Read/save blueprint draft. |
| POST | `/api/instructor/assessments/{id}/blueprint/validate` | Validate blueprint. |
| POST | `/api/instructor/assessments/{id}/blueprint/activate` | Activate a validated blueprint. |
| GET | `/api/instructor/assessments/{id}/blueprint/attainment` | Outcome attainment report. |
| GET | `/api/instructor/assessments/{id}/blueprint/compliance` | Blueprint coverage/compliance report. |

Exact route placement may be adjusted to fit existing controller organization, but every route must be owner-gated.

### 10.4 Proposed student/read-only endpoints

Student-specific endpoints should be avoided unless a product decision requires outcome data in student results. If added:

- only published results are readable;
- only the student’s own result is readable;
- hidden test cases, verification scripts, correct answers, instructor notes, and unpublished verdicts are never returned;
- the response is opt-in and absent by default for legacy papers.

## 11. Planned frontend changes

### 11.1 Admin

Add OBE management under the existing admin layout:

- Program Outcomes page: list, create, edit, delete with `ConfirmDialog`;
- Bloom Levels view: reference list, read-only;
- optional course-level assignment surfaced where courses are managed.

Use existing admin service wrappers and route conventions. No new role gate is needed.

### 11.2 Instructor

Attach OBE/blueprint UI to existing instructor workflows:

- course detail/manage page: topics, CLOs, PO mappings, objectives;
- assessment settings: enable/disable blueprint, show validation state, link to blueprint editor;
- question management: tag question with objectives/CLOs/topics/Bloom;
- blueprint editor: versioned rows, target counts/percentages, validation summary;
- assessment report: optional outcome/attainment section using existing report layout;
- analytics page or card: attainment and compliance summary using `StatCard`, `Badge`, and tables.

The instructor report page already imports `SectionBreakdown` and `CategoryBreakdown`; any new attainment block must be additive and must not change those existing components’ contracts.

### 11.3 Student

No broad student navigation change is planned. If outcome data is explicitly enabled for a paper:

- show a published, privacy-safe attainment summary on the result page;
- do not expose blueprint internals, hidden test cases, or instructor-only analytics;
- continue to rely on `getStudentResultStatus` and existing result status gating.

Do not add imports of `SectionBreakdown`/`CategoryBreakdown` to the student result page as part of this upgrade unless a separate, source-verified requirement calls for it; current source intentionally does not import them there.

## 12. Security and performance plan

### 12.1 Security

- Reuse existing role groups; add no new permission string.
- Add explicit `SecurityConfig` matchers only if a proposed route does not already fall under a safe role-group matcher.
- Enforce course/assessment ownership in services using `AuthorizationPolicyService`.
- Validate all cross-resource relationships:
  - topic belongs to course;
  - CLO belongs to course;
  - objective belongs to topic/CLO;
  - question belongs to assessment;
  - blueprint row references valid dimensions;
  - mappings are unique.
- Use DTOs for all new responses; never serialize lazy JPA graphs directly.
- Keep hidden test cases, correct answers, verification scripts, evidence payloads, and unpublished results out of all new endpoints.
- Record audit events for outcome/mapping/blueprint changes using existing audit conventions where available.

### 12.2 Performance

- Use read-only transactions for list/report queries that do not write.
- Use aggregate/count queries rather than loading full tables for analytics.
- Add indexes for high-cardinality foreign keys in new tables.
- Paginate admin/instructor list endpoints where growth is expected.
- Avoid N+1 access in mapping screens; fetch course/topic/CLO references in batches or through projections.
- Freeze attainment as snapshot data rather than recomputing across all historical attempts on every read.
- Keep blueprint validation synchronous but bounded; avoid large unbounded scans over the whole question bank.
- Preserve current lazy-proxy and serialization safeguards.

## 13. Phase 1–9 implementation sequence

### Phase 1 — Baseline, decisions, and non-registration — COMPLETE

**Status:** complete on 2026-11-24. Phase 1 was explicitly authorized; Phase 2–9 remain **not authorized**.

Goal: lock scope without touching behaviour. This phase changed only this documentation file. It did not add behavioural code, entities, APIs, UI consumers, roles, permissions, dependencies, deployment configuration, migrations, or data changes.

Completed:

- Source baseline and uncommitted-work preservation rules were confirmed. The existing uncommitted work on branch `vengat` was left intact; no reset, stash, clean, branch switch, or push was performed.
- All six §7.2 scope assumptions were accepted and none rejected. They are now locked scope constraints for later phases; acceptance does not authorize implementation.
- The first opt-in surface was fixed as **per assessment**. Course-level defaults may only be additive later and must never silently enable OBE/blueprint behaviour for legacy papers.
- V095 was verified at source and runtime level: the SQL defines seven additive OBE tables plus six Bloom levels, and `SchemaMigrationConfig` contains mirrored guards. Live-state verification found none of those seven OBE tables, no `%blueprint%` table, and no `flyway_schema_history` table. V095 is therefore **source-guarded but not applied live**, with no duplicate OBE tables to resolve. Phase 1 did not apply it or add a migration runner.
- Backend OBE/blueprint absence was re-confirmed: there are no Java entities, repositories, services, controllers, DTOs, APIs, or tests for the V095 objects, and no frontend OBE/blueprint/attainment consumers.
- Migration, deployment, duplicate-environment-key, schema-guard-order, and process-local proctoring-state findings were accepted as risks/inputs for later phases, not Phase 1 changes.

Phase 1 gates:

- `./mvnw -o clean test`: **BUILD SUCCESS** — Tests run: **775**, Failures: **0**, Errors: **0**, Skipped: **0**. The log contains expected concurrency-test unique-index `WARN`/`ERROR` rows, but the final suite result is green.
- `git diff --check`: reports only the two pre-existing user edits (`AuthController.java:49` and `CourseManagerPage.jsx:118`); this documentation edit introduces no tracked whitespace defect. A strict check of untracked `documentation.md` is clean, including UTF-8 decoding and final newline.
- Frontend `lint`/`build`: **not applicable** — no frontend source or docs tooling was touched. These gates remain mandatory when a later phase changes frontend code or tooling.
- No migration, deployment, live probe, destructive SQL, or historical-result rewrite was run.

Exit criteria satisfied: no functional change, source/live baseline recorded, and scope decisions locked. Explicit authorization is required before Phase 2 begins.

### Phase 2 — Backend OBE foundation (source-verified)

**Status:** implemented in source and covered by focused tests; full clean test and live verification remain required before claiming a completed gate.

- Scalar Java entities/repositories for the V095 tables are present.
- DTOs and read services avoid recursive/lazy serialization (`CourseObeReadService` returns DTOs).
- Course-scoped OBE reads are owner-gated (`assertCourseOwner`, ADMIN bypass centralized in `AuthorizationPolicyService`).
- Focused tests exist: `CourseObeReadServiceTest`.

Exit criteria (source): backend can read V095 data through services/DTOs with no UI behaviour changes. Live DB and full-gate evidence are still pending.

### Phase 3 — Admin OBE API (source-verified)

**Status:** implemented in source and covered by focused service tests; RBAC live probe remains pending.

- `AdminController` exposes `/api/admin/obe/program-outcomes` (GET/POST/PUT/DELETE) and `/api/admin/obe/bloom-levels` (GET).
- `CourseObeController` exposes course-scoped topic/CLO/objective/mapping management endpoints under `/api/instructor/courses/{courseId}/obe/...`.
- Writes use complete-set replacement/validation before delete where applicable; ownership checks are enforced in services.
- Focused tests exist: `AdminObeServiceTest`, `CourseObeManagementServiceTest`.
- Endpoints sit under existing `/api/admin/**` and `/api/instructor/**` role groups; no new OBE-specific SecurityConfig matcher or permission string was added.

Exit criteria (source): OBE data is manageable through API code paths. Live RBAC probe and full regression remain pending.

### Phase 4 — OBE management UI

Goal: expose Phase 3 through existing layouts.

- Admin Program Outcomes/Bloom page.
- Instructor course OBE setup page/cards.
- Reuse shared design system and confirm dialogs.
- React Query invalidation on every write.
- Gate: `corepack pnpm lint`, `corepack pnpm build`, browser route smoke check.

Exit criteria: a user can create mappings through UI; no route/role regression.

### Phase 5 — Question metadata and tagging UI (backend implemented, UI present in source, live regression pending)

**Status:** backend and question-tagging UI are present in source; upload/manage regression probe remains pending.

- Additive mapping schema exists (`question_learning_objectives` in V096) with runtime guard.
- `AssessmentObeController` provides `GET/PUT /api/instructor/assessments/{assessmentId}/questions/{questionId}/objectives` (owner-gated).
- `AssessmentObeManagementService` validates inputs before delete/replace and uses complete-set replacement; question reads are protected by the privacy choke point.
- `ManageAssessmentQuestionsPage.jsx` includes question-objective tagging UI using `features/obe/obeService.js`.
- Coding/MCQ/Linux format resolution and existing question flows remain unchanged by design; live regression is still required.

Exit criteria (source): tagging code paths exist. Exit criteria not met: live upload/manage regression proof.

### Phase 6 — Assessment blueprint feature (backend implemented, UI pending)

**Status:** backend blueprint definition/validation/activation and opt-in draw integration are present in source; no blueprint frontend page/route and no live API round-trip proof.

- Blueprint schema/entities/DTOs/services exist (`assessment_blueprints`, `assessment_blueprint_rows`, V099 paper-form columns, `AssessmentObeManagementService`, `BlueprintDrawService`).
- Draft/save/validate/activate/archive/read endpoints exist under `/api/instructor/assessments/{assessmentId}/obe/blueprints...` (owner-gated).
- Validation covers row inputs and bank coverage; activate validates before demoting the current active blueprint.
- `AssessmentService.computeDraw` short-circuits to `BlueprintDrawService.resolveDraw(...)` only when an active blueprint resolves questions; otherwise the legacy draw path remains.
- No blueprint frontend page/route is present in source (`AssessmentBlueprintPage.jsx` missing; no OBE route in `AppRoutes.jsx`).

Exit criteria (source): backend blueprint can be defined/validated/activated and draw integration is wired. Exit criteria not met: UI and live round-trip/exam proof.

### Phase 7 — Outcome attainment analytics (backend implemented, reporting pending)

**Status:** attainment/snapshot backend is present in source; reporting UI and live exam smoke remain pending.

- `AssessmentObeAttainmentService` derives attainment/compliance payloads and freezes an immutable OBE snapshot (`assessment_obe_snapshots`, `OBE_SNAPSHOT_VERSION = 1`).
- `AssessmentService.finishAssessment` captures OBE inputs and calls `snapshotOnGrade(...)` after the attempt link is saved (try/catch, no historical rewrite).
- Snapshot is opt-in/idempotent: no snapshot for non-OBE attempts or existing snapshot rows.
- Attainment is analytics-only in code (no pass/fail, marks, verdict, or progression dependency); student/result privacy choke points remain in place.
- No OBE attainment/compliance section exists in instructor report UI.

Exit criteria (source): backend attainment/snapshot code paths exist. Exit criteria not met: reporting UI, live exam smoke, and historical-result safety proof beyond source review.

### Phase 8 — Attainment analytics and reporting (pending)

Goal: derive outcome attainment from frozen data and surface it safely.

- Backend attainment computation and read endpoints exist in source (Phase 7 source-verified); reporting UI is still absent.
- Add instructor/admin report endpoints/UI as needed for safe read-only surfacing.
- Optional student display only if explicitly enabled and published.
- Add empty states for untagged/legacy papers.
- Gate: analytics tests, report payload tests, privacy tests, frontend build.

Exit criteria: outcome attainment is visible for opted-in papers and absent/empty for legacy papers. Not met.

### Phase 9 — Hardening, full regression, and release review

Goal: prove no regression and document operations.

- Run all gates.
- Run regression matrix from §15.
- Verify migration guards and idempotence.
- Check RBAC matrix.
- Check performance-sensitive queries with representative data.
- Update this document’s implementation status from “planned” to “implemented” only after verification.
- Gate: all tests/lint/build/diff checks green; live probes zero residue; no new ERROR logs.

Exit criteria: ready for release review, with rollback path documented. No phase should be treated as complete or released until live verification passes.

## 14. Validation gates and test strategy

### 14.1 Mandatory gates

```bash
./mvnw -o clean test
corepack pnpm lint
corepack pnpm build
git diff --check
docker compose config --quiet   # only when deployment config is in scope
```

Backend tests must be run with a clean build so generated/Lombok sources and migrations are validated properly. Do not trust a quiet compile alone.

### 14.2 Migration gate

- Confirm the SQL migration is applied or guarded before backend startup.
- Re-run the guard idempotence check.
- Confirm `ddl-auto=validate` succeeds.
- Confirm no existing row was rewritten or deleted.
- Confirm duplicate runs do not create duplicate tables, indexes, or seed rows.

### 14.3 RBAC gate

Probe at minimum:

- ADMIN allowed on admin OBE endpoints; INSTRUCTOR/STUDENT denied.
- Owner instructor allowed on owned course/assessment OBE operations; non-owner instructor denied.
- STUDENT denied on all instructor/admin OBE endpoints.
- Any student-facing result endpoint exposes only the caller’s own published result.
- Live proctoring boundaries remain INSTRUCTOR-only; ADMIN behaviour remains unchanged by design.

### 14.4 Functional gate

- Create PO, topic, CLO, objective, mappings.
- Tag a question.
- Create and validate a blueprint.
- Activate it on a throwaway assessment.
- Start an attempt; confirm frozen blueprint.
- Submit and finish; confirm result and attainment snapshot.
- Change the blueprint afterwards; confirm historical snapshot and result do not change.
- Disable the blueprint; confirm legacy draw and result path.

### 14.5 Security/privacy gate

- No correct answers, hidden test cases, verification scripts, evidence payloads, or unpublished verdicts in any new payload.
- No raw lazy JPA relations serialized.
- No cross-course/cross-assessment reads by non-owners.
- No new role or permission introduced.
- No new endpoint falls through to an overly permissive matcher.

## 15. Regression strategy

The upgrade must be proven additive. Regression coverage should include:

1. **Auth/session** — login, `/auth/me`, stale session epoch, password reset link, user logout.
2. **Admin operations** — users, courses, categories/types, venues, slots, settings, student management.
3. **Instructor ownership** — course/assessment/module/question/report/proctoring owner checks.
4. **Course learning** — enrolment, lesson progress, module unlock, quizzes, QPA/timer, level progression.
5. **Assessment configuration** — create/update, sections, question upload, category criteria, settings, policy.
6. **Exam execution** — coding run/submit, MCQ answer, Linux script/verifier, autosave, finish, attempt limits.
7. **Scoring/results** — section/category totals, snapshot immutability, verdicts, result status, report breakdowns.
8. **Booking/attendance** — availability, capacity, duplicate/overlap, notice window, attendance launch gate.
9. **Proctoring** — AI/non-AI start, identity, heartbeat, frames, violations, evidence, monitor actions, retention.
10. **Notifications/practice/code review** — existing surfaces continue to load and write correctly.
11. **OBE opt-out** — assessments without blueprints produce no new fields that alter current UI behaviour.
12. **OBE opt-in** — full Phase 8 flow works on a throwaway assessment.
13. **Historical data** — existing results and snapshots remain byte-identical.
14. **Performance** — mapping/report screens use bounded queries and do not materialize entire tables.
15. **Working-tree safety** — no staged/reset/branch/deletion side effects from scripts or build steps.

Live probes must use explicit fixture IDs, snapshot and restore any shared fixture rows they mutate, and assert zero residue. Do not bulk-delete results, attempts, attendance, or historical outcome rows.

## 16. Risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Treating V095 as implemented | Wasted work, duplicate entities/tables | Start Phase 2 with source verification and DTO/entity tests over existing tables. |
| Blueprint enabled by default | Existing assessments break | Opt-in per assessment; fallback path tested byte-for-byte. |
| Permission widening | Cross-course/cross-assessment data leak | Service-level owner checks; RBAC tests; no new role. |
| Raw entity serialization | Lazy-proxy 500s and recursive JSON | DTOs with explicit nested refs; test response shape, not just status. |
| Historical result recalculation | Invalid verdicts and lost trust | Snapshot-first reads; never recompute old rows from new mappings. |
| Outcome math ambiguity | Incorrect attainment claims | Document formula; configurable/explicit thresholds; faculty review before activation. |
| N+1 mapping/report reads | Slow pages under growth | Batch/projection queries, indexes, pagination, aggregate queries. |
| Hidden answer leakage | Academic integrity failure | Reuse hidden-case stripping; privacy tests on every new payload. |
| Migration guard abort | Missing schema after restart | Small independent try/catch blocks; SQL applied before `ddl-auto=validate`. |
| Large uncommitted tree | Accidental overwrite/conflict | No reset/stash/switch; create only new files; targeted edits; inspect before overwriting. |
| Stale frontend bundle | UI appears unchanged | Rebuild and verify served chunk markers; hard-refresh checks. |
| Proctoring/booking regression | Core exam flow breaks | Strict non-goals; full regression matrix; stop if unrelated failures appear. |

## 17. Rollback posture

Because the proposed upgrade is additive:

1. Disable blueprint on affected assessments first; fallback restores current behaviour.
2. Hide/remove new UI entries if a page is unstable; no existing route needs rewriting.
3. Leave additive tables/columns in place; older code can coexist with them.
4. Revert code commits or working-tree changes per normal git workflow only after confirming no data was rewritten.
5. Do not delete historical audit, result, attempt, or outcome snapshot data as rollback.
6. If deployment rollback is needed, redeploy the prior image; additive schema is harmless to older code.

---

## 18. Authoritative source checklist

Use these files as the source of truth when implementing or revising this plan:

- `frontend/src/routes/AppRoutes.jsx` — route map and role groups;
- `frontend/src/components/common/ProtectedRoute.jsx` — SPA role gate;
- `frontend/src/pages/Student/CourseListPage.jsx` — current student landing surface;
- `frontend/src/pages/Student/AssessmentResultPage.jsx` — current student result surface;
- `frontend/src/pages/Instructor/AssessmentReportPage.jsx` — instructor/admin report and breakdown imports;
- `frontend/src/pages/Instructor/AssessmentSettingsPage.jsx` — settings integration point;
- `frontend/src/pages/Instructor/ManageAssessmentQuestionsPage.jsx` — question-tagging integration point;
- `frontend/src/pages/Student/SecureAssessmentPage.jsx` — exam shell and attempt-time integration point;
- `backend/src/main/java/com/miniprojects/learnandassessportal/config/SecurityConfig.java` — backend authorization boundary;
- `backend/src/main/java/com/miniprojects/learnandassessportal/config/SchemaMigrationConfig.java` — migration guard chain;
- `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentService.java` — assessment/result/grading engine;
- `sql/migrations/V095__obe_foundation.sql` — OBE schema foundation;
- `sql/migrations/V092__*.sql`, `V093__*.sql`, `V094__*.sql` — recent schema context;
- `AGENTS.md` — conventions, ports, API path rule, and working-tree cautions.

`document/ARCHITECTURE.md` and other historical documents may be consulted for intent, but must be re-verified against source before use.
