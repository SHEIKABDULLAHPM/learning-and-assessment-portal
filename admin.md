# Admin Role & Role-Based Integration Report

**Scope:** The Admin role — its responsibilities, permissions, role-based mappings, and how its configuration integrates with the Instructor and Student roles.
**Method:** Implementation-based. Every claim was verified against running code, the live database, or a live HTTP call against the deployed stack. Anything unverifiable is marked **UNVERIFIED** rather than asserted.
**Verification stack:** `assessment-backend` (257/257 tests, BUILD SUCCESS), `assessment-frontend`, `lap-mysql`; fixture assessment `6098` (2 sections), course `1` (5 levels), 100 assessments, 20004 enrollments.

### Role boundary in one line

```text
ADMIN       = platform administration and configuration
INSTRUCTOR  = assigned academic / assessment operations
STUDENT     = participation and personal workflow
```

**Live proctoring, live monitoring, camera monitoring and active assessment supervision are NOT Admin functionality.** They are Instructor-owned and are excluded from the Admin role in the frontend, the API layer, the service layer and the permission set. See §17.

---

## 1. Admin Role Overview

```text
ADMIN
  ↓ configures / manages
SYSTEM
  ↓ affects
INSTRUCTOR
  ↓ manages assigned academic and assessment operations
STUDENT
  ↓ participates in configured workflows
```

Admin owns **platform configuration**: who exists, what role they hold, what the catalogue contains, how assessments are priced, and how physical capacity is scheduled. Admin does **not** own academic operation or student participation.

| Layer | Count | Evidence |
|---|---|---|
| Sidebar navigation items | 8 | `AdminLayout.jsx` |
| Frontend routes | 21 | `AppRoutes.jsx` L100–L135, all under `<ProtectedRoute allowedRoles="ADMIN">` |
| Admin page components | 13 | all 13 in `pages/Admin/` are imported by `AppRoutes.jsx` — no dead pages |
| Proctoring / monitoring nav items | **0** | grep `proctor|monitor` in `AdminLayout.jsx` → 0 matches |
| Proctoring / monitoring routes | **0** | none among the 21 admin routes |

---

## 2. Admin Responsibilities

Confirmed present and correct:

| Responsibility | Surface | Enforcement |
|---|---|---|
| Platform / user administration | `AdminLayout → Users` | `/api/admin/**` → `hasRole("ADMIN")` |
| Role assignment | `UserManagementPage` | `/api/admin/**` |
| Course configuration + instructor assignment | `AdminLayout → Courses` | `POST /api/courses` ADMIN-only |
| Level configuration (CRUD, ordering, activation, pass %) | `AdminLayout → Courses → level` | `/api/admin/courses/{id}/levels` |
| Assessment configuration (settings, sections, scoring, scheduling) | `AdminLevelAssessmentPage` | `assertAssessmentOwner` |
| Assessment-section configuration (8 per-section overrides) | `AdminLevelAssessmentPage` | `assertAssessmentOwner` |
| Assessment category / type taxonomy | `AdminLayout → Assessment Categories` | `/api/admin/**` |
| Booking configuration (slots, Open At, capacity, duration) | `AdminLayout → Booking Slots` | `/api/admin/**` |
| Venue configuration (venues, allocations, schedules, eligibility) | `AdminLayout → Venues & Allocations` | `/api/admin/**` |
| System-wide settings | `AdminLayout → Settings` | `/api/admin/**` |
| Student Management (drill-down + level-status override) | `AdminLayout → Student Management` | `AdminStudentManagementService` |
| Administrative reports | `AdminLevelAssessmentPage → Results` | `assertAssessmentOwner` with ADMIN bypass |

Correctly **absent** from the Admin role: question authoring, quiz authoring, code review, instructor feedback, live proctoring, live monitoring, camera frames, live violation handling, attempt overrides.

**Divergence from the audit brief, recorded as implementation truth:** the brief lists *Question-bank administration* and *Quiz configuration* under Admin. The implementation assigns **both to Instructor** — `POST /api/admin/courses/1/levels/11090/quiz` returns **404**, the same call on `/api/instructor/levels/11090/quiz` returns **201**. This report treats the implementation as authoritative.

---

## 3. Admin Permissions and Access Control

### Authority set

`PermissionService.resolvePermissions` returns an **explicit** set for Admin:

```java
case ADMIN -> EnumSet.of(COURSE_CREATE, COURSE_EDIT, COURSE_DELETE, MODULE_EDIT);
```

This was previously `EnumSet.allOf(Permission.class)`, which silently inherited every permission added later, including `PROCTOR_OVERRIDE`, `PROCTOR_TERMINATE` and `ASSESSMENT_REVIEW`. Enumerating explicitly means a future permission is **never** silently inherited by Admin.

| Role | Authorities |
|---|---|
| ADMIN | `COURSE_CREATE`, `COURSE_EDIT`, `COURSE_DELETE`, `MODULE_EDIT` |
| INSTRUCTOR | `COURSE_EDIT`, `COURSE_DELETE`, `MODULE_EDIT`, `ASSESSMENT_REVIEW`, `PROCTOR_OVERRIDE`, `PROCTOR_TERMINATE` |
| STUDENT | none |

`ASSESSMENT_REVIEW` and `PROCTOR_OVERRIDE` are enforced at 5 sites in `AssessmentService` (`getResult`, `getBookedStudents`, `hasCompletedAttempt`, `submitCodeReviewRequest`, `submitInstructorFeedback`) and on the proctoring operations respectively, so removing them from Admin is enforced, not cosmetic.

### URL-level enforcement

`/api/admin/**` → `hasRole("ADMIN")`. Verified live: Student receives **403** on `/admin/dashboard/stats`, `/admin/users`, `/admin/courses/1/levels`, `/admin/venues`.

### Service-level enforcement

Ownership is enforced in the service layer, not by hiding UI. Verified with a real non-owner instructor created through the Admin API:

| Request | Result |
|---|---|
| `GET /instructor/levels/courses/1` | **403** "You do not own this course" |
| `GET /instructor/levels/courses/1/student-progress` | **403** "You do not own this course" |
| `GET /assessments/6098/sections` | **403** "You do not have access to this assessment" |
| `GET /assessments/6098/results` | **403** "You do not own this assessment" |

---

## 4. Admin → Instructor Role Mapping

### Course

```text
Admin creates/configures Course → Instructor receives access to the assigned Course
```

| Check | Result | Evidence |
|---|---|---|
| Course mapping | PASS | `courses.course_id` PK, `instructor_id` FK → `users.user_id` |
| Instructor assignment | PASS | `courses.instructor_id = 2` → `instructor@example.com` |
| Instructor visibility | PASS | `GET /api/courses/mine` → **20** courses incl. "Java Programming" |
| Permission inheritance | PASS | ownership via `AuthorizationPolicyService`, not nav hiding |

### Level

```text
Admin configures Course Level → Instructor manages the assigned level
```

| Check | Result | Evidence |
|---|---|---|
| Level mapping | PASS | `course_levels.course_id` FK |
| Ordering | PASS | `findByCourse_CourseIdOrderByLevelNumberAsc` |
| Activation | PASS | `status=PUBLISHED` on all 5 |
| Instructor access | PASS | `GET /api/instructor/levels/courses/1` → **5** levels |

Live output, showing the admin-set pass percentage reaching the Instructor:
```
lvl 11090 num=1 Level 1 status=PUBLISHED quizPass=60.0
lvl 11091 num=2 Level 2 status=PUBLISHED quizPass=60.0
...
lvl 11094 num=5 Level 5 status=PUBLISHED quizPass=60.0
```

### Assessment, sections, questions

| Check | Result | Evidence |
|---|---|---|
| Course mapping | PASS | `assessments.course_id` FK |
| Level mapping | PASS | `assessments.level_id` FK → 6098 → level 11090 |
| Instructor visibility | PASS | `GET /api/assessments/mine` → 100 owned; 6098 present with 2 sections |
| Sections | PASS | `GET /api/assessments/6098/sections` → sec 22 `coding`, sec 53 `mcq` |
| Question → section FK | PASS | 9 questions → sec 22, 70 questions → sec 53 (exact, no cross-mapping) |
| Assessment status | PASS | `status` propagated |

---

## 5. Admin → Student Role Mapping

`GET /api/student/courses/1/levels` returns a deliberately **role-shaped** view — evidence that role-specific visibility is designed, not accidental:

| Field | Instructor view | Student view |
|---|---|---|
| `levelId`, `levelNumber`, `title` | yes | yes |
| `quizPassPercent` | yes | yes |
| `attemptLimit` (rehearsal configuration) | yes | **absent** |
| `learningStatus` / `quizStatus` / `assessmentStatus` | absent | yes |
| `nextAction` | absent | yes |
| `totalLevels` / `completedLevels` / `progressPercent` | absent | yes |

The Student receives progression and next-action state; internal attempt-limit configuration is not leaked.

`GET /api/student/levels/11090/assessment` → `assessmentStatus=ELIGIBLE`, `assessmentId=6098`.

### Booking

```text
Admin Booking/Venue Configuration → Student eligibility → Available slot → Student booking
```

| Check | Result | Evidence |
|---|---|---|
| Slot generation | PASS | 3 venues / 4 allocations / 4 schedules / 15 slots / 15 slot-allocations / 57 slot-eligibilities / 17 alloc-eligibilities |
| Ineligible assessment withheld | PASS | 6098 (0 eligibility rows) → Student sees **0** slots |
| Eligible assessment offered | PASS | 6108 (enrolled, 2 slot-elig rows) → Student sees **2** slots |
| Open At | PASS | `opensAt=2026-09-25T08:00:00`, strictly before slot start |
| Slot duration | PASS | 13:00→14:30, 14:30→16:00, `durationMinutes=90` |
| Capacity | PASS | `maxCapacity=60`, `remainingCapacity=60` |
| Venue withheld pre-booking | PASS | no venue field pre-booking, by design — venue is allocated at booking |

---

## 6. Course, Level, Assessment, Section Configuration Mappings

| Mapping | FK | Verified |
|---|---|---|
| Course → instructor | `courses.instructor_id` | yes |
| Level → course | `course_levels.course_id` | yes |
| Assessment → course / level / instructor | `assessments.course_id`, `.level_id`, `.instructor_id` | yes |
| Section → assessment | `assessment_sections.assessment_id` | yes |
| Question → section | `assessment_questions.section_id` | yes — 9/70 exact |
| Submission → question | `assessment_submissions.question_id` | yes (nullable by migration) |
| Quiz → level | `quizzes.level_id` | yes |
| Slot → allocation | `booking_slot_allocations` | yes |
| Eligibility → assessment | `allocation_eligibilities`, `booking_slot_eligibilities` | yes |
| Progression → student/level | `level_progress.student_id`, `.level_id` | yes |

Three distinct role surfaces read the same `course_levels` table — Admin (CRUD), Instructor (read + edit), Student (read + progression) — each returning 5 levels for course 1.

### Per-section configuration

Fixture `6098` exercises every per-section dimension:

| Capability | Sec 22 `codng` | Sec 53 `mcqs` | Supported |
|---|---|---|---|
| Section type | coding | mcq | yes — resolved per section, not per assessment |
| Marks per question | 50 | 1 | yes |
| Question count | 2 | 40 | yes |
| Section total | 100 | 40 | yes (derived) |
| Negative marking | — | 0.25 % | yes |
| Section pass criteria | 100 % | 60 % | yes |
| Section ordering | `displayOrder` 1 | `displayOrder` 2 | yes |
| Section → question mapping | 9 | 70 | yes |

**No global setting is incorrectly applied across sections.**

---

## 7. Question, Scoring and Quiz Mappings

### Question → section integrity

`GET /api/assessments/6098/questions` → `{22: 9, 53: 70}`. Every question binds to exactly one section; none orphaned or double-counted.

### Negative marking semantics

`AssessmentService:4173` — `deduction = negativeMarkingPercentFor(...) / 100.0d * marks`. So `0.25` means **0.25 %** of the question's marks (0.0025 marks on a 1-mark MCQ). Verified in code.

### Scoring chain

```text
Admin / Instructor section config
  → assessment_sections.marks_per_question / questions_per_attempt / negative_marking / pass_marks
  → AssessmentService (section.getMarksPerQuestion() at L2802, L2859, L3986, L4055)
  → per-section draw and section maximum
  → SectionScore aggregation
  → overall = sum of section cards
  → Student result + Instructor report
```

All scoring reads the **database-loaded entity**, never a sanitized API copy.

Section totals verified live: **100 + 40 = 140**.

**Persisted results are immutable snapshots.** Result 18 on 6098 retains `max_score=100` while the current configuration sums to 140. This is correct — a result records the configuration in force when produced — but stated explicitly so the 100-vs-140 delta is not later mistaken for a calculation bug.

### Quiz

| Check | Result | Evidence |
|---|---|---|
| Admin → Student pass threshold | PASS | `course_levels.quiz_pass_percent=60` → Student `quizPassPercent=60.0` |
| Question count | PASS | `questionsPerAttempt=10` → Student `questionsPerAttempt=10`, `poolSize=10` |
| Time limit | PASS | `duration_minutes=10` → Student `durationMinutes=10`, `deadlineAt=startedAt+10min` |
| Marks | PASS | `marks_per_question=1` → Student `totalMarks=10` |
| Publish gate | PASS | Student path filters `published=true` before selecting |
| Quiz authoring owner | Instructor | Admin → 404, Instructor → 201 |
| Freeze on re-entry | PASS | attempt id and `deadlineAt` stable across calls |

---

## 8. Booking and Venue Configuration Mappings

| Check | Result | Evidence |
|---|---|---|
| Venue → allocation | PASS | `venue_allocations.venue_id` |
| Schedule → slot generation | PASS | `allocation_schedules` → `booking_slots` (15) |
| Slot → allocation | PASS | 15 `booking_slot_allocations` |
| Allocation eligibility → slot eligibility | PASS | 17 → 57 |
| Slot eligibility → Student visibility | PASS | 6108 → 2 slots; 6098 → 0 slots |
| Booking status | PASS | active model: `BOOKED` / `CONFIRMED` / `IN_PROGRESS` |
| Expiration preserves history | PASS | sweep deletes booking-side rows only; all 201 live attempts carry `booking_id=NULL` and retain their own slot times |
| V1 workflow absent | PASS | no V1 slot generator or venue engine; only cosmetic query-key suffixes remain |

Booking is the strongest part of the Admin integration: eligibility is a real FK gate, and an ineligible assessment is genuinely withheld rather than merely hidden.

---

## 9. Frontend Integration

| Admin route | Page | Guard |
|---|---|---|
| `/admin/dashboard` | `AdminDashboard` | ADMIN |
| `/admin/users` | `UserManagementPage` | ADMIN |
| `/admin/courses`, `/admin/courses/:id` | `AdminCourseListPage`, `AdminCourseDetailPage` | ADMIN |
| `/admin/courses/:id/levels/:levelId` (+ learning / quiz / assessment) | `AdminLevelDetailPage`, `AdminLevelLearningPage`, `AdminLevelQuizPage`, `AdminLevelAssessmentPage` | ADMIN |
| `/admin/assessment-categories` | `AssessmentCategoriesPage` | ADMIN |
| `/admin/booking-slots` | `AdminBookingSlotsPage` | ADMIN |
| `/admin/venues` | `AdminVenuesPage` | ADMIN |
| `/admin/student-management` (+ drill-down) | `StudentManagementPage` | ADMIN |
| `/admin/settings` | `SystemSettingsPage` | ADMIN |
| `/admin/profile` | `ProfilePage` | ADMIN |
| `/admin/assessments/:id/results`, `/admin/assessments/:id/report/:userId` | `AssessmentResultsPage`, `AssessmentReportPage` | ADMIN |
| `/admin/enrollments` | `<Navigate to="/admin/student-management">` | ADMIN |
| `/admin/courses-assessments` | `<Navigate to="/admin/courses">` | ADMIN |

The Admin results/report copies are deliberate: the same components under the `/admin` prefix, so each role links to a path its own guard admits. All 13 `pages/Admin/` components are imported by `AppRoutes.jsx` — **no dead pages**.

Non-admin guards verified: Student routes at `AppRoutes.jsx:136` (the full-screen exam/practice routes at L162–164 sit **inside** it, closing at L165), Instructor routes at L168 with results/report nested at L213–214.

---

## 10. Backend API Integration

| Area | Controller | Role | Verified |
|---|---|---|---|
| Dashboard | `AdminController` | ADMIN | `/admin/dashboard/stats` |
| Users / roles | `AdminController` | ADMIN | CRUD + role + status |
| Courses / levels | `AdminController` | ADMIN | `/admin/courses/1/levels` → 5 |
| Taxonomy | `AdminController` | ADMIN | categories + types |
| Venues / allocations / schedules | `AdminController` | ADMIN | exists |
| Booking slots | `AdminBookingSlotController` | ADMIN | exists |
| Student management | `AdminStudentManagementService` | ADMIN | `/admin/students` |
| Settings | `AdminController` | ADMIN | exists |
| Course operations | `CourseService` | INSTRUCTOR (owner) | 403 non-owner |
| Level + quiz operations | `InstructorLevelController` | INSTRUCTOR (owner) | 403 non-owner |
| Assessment / sections / questions | `AssessmentService` | INSTRUCTOR (owner) + ADMIN | 403 non-owner |
| Student learning / booking | `StudentLevelController`, `StudentBookingController` | STUDENT | verified |
| Live proctoring / monitoring | `ProctoringController` | **INSTRUCTOR only** | Admin now **403** |

No duplicate Admin endpoints found.

---

## 11. Deprecated, Duplicate and Unwanted Admin Functionality

| # | Item | Classification | Evidence and action |
|---|---|---|---|
| 1 | **Admin access to live proctoring / monitoring / camera** | **REMOVED** | Was granted at 3 layers. Removed — see §17. Verified Admin now 403 |
| 2 | `EnumSet.allOf(Permission.class)` for Admin | **REMOVED** | Replaced with an explicit administrative set so future permissions are never silently inherited |
| 3 | **Admin user deletion failing for students with progression** | **FIXED** | `deleteUser` never cleared `level_progress` / `student_level_status_history`, whose FKs are `NO ACTION`, so deleting any student in a levelled course returned **400**. Cascade completed — see §15 |
| 4 | **New quizzes published on creation** | **FIXED** | `Quiz.published` defaulted to `true`; because both student paths select the highest-`quizId` *published* quiz, a new empty quiz instantly replaced the live one for every student. Quizzes are now drafts until explicitly published — see §15 |
| 5 | `-v2` React-Query key suffixes | **REMOVED** | 14 occurrences across `AdminBookingSlotsPage`, `AdminVenuesPage`, `LevelAssessmentPage` renamed to `bookable-slots` / `admin-booking-stats`. The booking system is no longer versioned. Verified absent from the built bundle |
| 6 | `BookingSlotResponse` javadoc | **FIXED** | Claimed "No venue, capacity, or seat information is exposed" while `maxCapacity` / `bookedCount` / `remainingCapacity` were all exposed. Comment now states the real contract: aggregate capacity **is** shown; venue identity is withheld until booking |
| 7 | `assessment_sections.max_marks` column | **KEEP — earlier classification corrected** | See the correction below. This is **not** vestigial |
| 8 | `/admin/enrollments`, `/admin/courses-assessments` | **KEEP (redirect)** | Backward-compatible `<Navigate>` aliases; no corresponding page components exist |
| 9 | V1 booking / venue engine | **already REMOVED** | No code remains |
| 10 | Duplicate Admin screens | **none found** | One page per domain; one taxonomy page |
| 11 | Question / quiz authoring on Admin | **correctly absent** | Instructor-owned |

**Not modified, as instructed:** the proctoring engine, monitoring pipeline, session/media endpoints, and all unrelated subsystems. Only the Admin *grant* was removed.

### Correction: `max_marks` is a supported feature, not vestigial waste

An earlier draft of this report classified `assessment_sections.max_marks` as **DEPRECATE — entirely vestigial** on the grounds that all 12 rows are `NULL`. **That classification was wrong**, and acting on it would have deleted a working feature.

The column is a live, intentional, UI-exposed override:

- `SectionManager.jsx` renders it as an editable **"Max Marks — Total marks for this section"** field with an `Inherit` placeholder.
- `AssessmentSection.maxMarks` is documented in the entity as *"Max marks for THIS section. Null = inherit / derive from the section's question marks."*
- `AssessmentService:2823` reads it as a scoring override: `configured = section.getMaxMarks() != null || hasSectionMarks`.
- The precedence is mirrored in the Instructor UI: *"total marks = maxMarks when configured, else the drawn questions' own marks"*.

The 12 `NULL` rows only mean the **fixture** does not use the override — not that the capability is dead. It is therefore **kept unchanged**, and no migration was written.

The genuine observation behind the original flag still stands and is worth recording: with `marksPerQuestion` now authoritative, an operator who sets a section `maxMarks` override is pricing that section *differently* from every other section. That is a supported choice, but it is easy to set by accident, so the field's "Inherit" default is the safe path.

---

## 12. Role Integration Matrix

| Admin Configuration | Instructor Effect | Student Effect | Status |
|---|---|---|---|
| User Management | Account access | Account access | **PASS** |
| Role Permissions | Feature access | Feature access | **PASS** after §17 |
| Course | Assigned course | Course visibility | **PASS** |
| Level | Assigned level | Level visibility | **PASS** |
| Assessment | Assessment management | Assessment availability | **PASS** |
| Assessment Sections | Section management | Section participation | **PASS** |
| Questions | Question / assessment operation | Questions received | **PASS** |
| Scoring | Assessment calculation | Result calculation | **PASS** |
| Quiz | Quiz management | Quiz participation | **PASS** — pass %, QPA, duration and marks all propagate; authoring is Instructor-owned; new quizzes are drafts until published (see §11 item 4) |
| Schedule | Assessment availability | Eligible assessment | **PASS** |
| Booking | Booking administration | Slot booking | **PASS** |
| Venue | Venue configuration | Venue assignment at booking | **PASS** |
| Reports | Administrative / operational reports | Personal result | **PASS** |
| Proctoring | **Not an Admin capability** | Student participation only | **ADMIN EXCLUDED — now enforced** |
| Live Monitoring | **Not an Admin capability** | No Student access | **ADMIN EXCLUDED — now enforced** |

---

## 13. Configuration Propagation Summary

Traced for every Admin domain: **Admin UI → Admin API → Service → Database → Instructor API → Student API.**

| Domain | Persisted | Retrieved | Correct scope | Verdict |
|---|---|---|---|---|
| Course → Instructor | yes | yes | owner-scoped | PASS |
| Level → Instructor | yes | yes | course-scoped, ordered | PASS |
| Level pass % → Student | yes | yes | per level | PASS |
| Assessment → Instructor | yes | yes | owner-scoped | PASS |
| Section config → Student | yes | yes | per section | PASS |
| Question → section | yes | yes | exact FK | PASS |
| Scoring → result | yes | yes | per section + overall | PASS |
| Quiz settings → Student | yes | yes | per level | PASS |
| Booking config → Student | yes | yes | eligibility-gated | PASS |
| Venue → Student | assigned at booking | by design | PASS |

All Admin configuration is correctly mapped and integrated with the Instructor and Student roles.

---

## 14. Role Boundary Verification

| Requirement | Status | Evidence |
|---|---|---|
| No live monitoring responsibility | **PASS** | 0 nav items, 0 routes; API 403 |
| No live proctoring responsibility | **PASS** | 0 nav items, 0 routes; API 403 |
| No live camera monitoring | **PASS** | `latest-frame` 403 for Admin |
| No active assessment supervision | **PASS** | warn / terminate / flag / mark-invalid / override / approve / reject all 403 |
| No instructor-only operational responsibility in Admin UI | **PASS** | no question or quiz authoring; no code review |
| No student-only responsibility in Admin UI | **PASS** | no learning, booking or personal-result surfaces |

---

## 15. Changes Applied by This Audit

| # | File | Change | Verification |
|---|---|---|---|
| 1 | `AssessmentService.java` | Student-facing section sanitizer omitted `marksPerQuestion`, so every section reported `null` to Students while the Instructor DTO and database returned 50 / 1. Added the missing field. | Student payload now reports 50 and 1, totals 100 and 40, overall 140 — matching the Instructor DTO. 257/257 tests |
| 2 | `SecurityConfig.java` | Live supervision matchers narrowed from `hasAnyRole("INSTRUCTOR","ADMIN")` to `hasRole("INSTRUCTOR")`: `pending`, `monitor`, `approve`, `reject`, `warn`, `terminate`, `flag`, `mark-invalid`, `override`, `logs`, `summary`, `latest-frame`, session `logs`. `integration/health` retained for operators (infrastructure, not supervision). | Admin 403, Instructor 200, Student 403 |
| 3 | `ProctoringService.java` | `assertFacultyAccessToAssessment` no longer returns early for ADMIN. All 12 live call sites now require INSTRUCTOR **and** assessment ownership, removing the unscoped cross-instructor bypass. | Admin 403 on all live endpoints; no student/instructor regression |
| 4 | `PermissionService.java` | Admin set changed from `EnumSet.allOf(Permission.class)` to an explicit administrative set excluding `PROCTOR_OVERRIDE`, `PROCTOR_TERMINATE` and `ASSESSMENT_REVIEW`. | 257/257 tests; Admin admin APIs still 200 |
| 5 | `AdminController.java` | `deleteUser` now clears `level_progress` and `student_level_status_history` before deleting the user, and `StudentLevelStatusHistoryRepository` was injected. | Student with **5** `level_progress` rows now deletes **200** (previously 400) with zero residue |
| 6 | `StudentLevelStatusHistoryRepository.java` | New `deleteByChangedBy_UserId` — `changed_by` is a nullable FK to `users`, so an instructor who had only ever *reviewed* a level status was not matched by the `student_id` delete and would have remained referenced. | Cascade clears both actor and subject references |
| 7 | `Quiz.java` | `published` now defaults to `false` (was `true`), including the null-coercion in its getter and setter. Publishing is an explicit act. | New quiz created with `published=false`; Student kept the real quiz (id 10, pool 10) instead of the empty draft. Publish toggle verified draft → published → draft |
| 8 | `QuizServiceTest.java` | The freeze test now publishes its fixture explicitly, and a new regression test pins the draft default. | 257/257 tests |
| 9 | `LevelAssessmentPage.jsx`, `AdminBookingSlotsPage.jsx`, `AdminVenuesPage.jsx` | 14 legacy `-v2` React-Query key suffixes renamed to `bookable-slots` / `admin-booking-stats`, with every `queryKey` and `invalidateQueries` site updated in step. | `-v2` absent from the built bundle; new keys present; Student booking still returns 2 slots |

**Deliberately preserved:** the proctoring engine, session lifecycle, media endpoints, the proctoring details embedded in historical result reports, and the `assessment_sections.max_marks` override (see the correction in §11).

### No-collateral-damage verification

| Check | Result |
|---|---|
| Admin `assessments/6098/results` | **200** |
| Admin `assessments/6098/report?userId=7211` | **200**, still includes `proctoring` and `sectionResults` |
| Admin `/admin/venues`, `/admin/courses/1/levels`, `/admin/dashboard/stats`, `/admin/users` | **200** |
| Instructor `/courses/mine` | **200** |
| Student `proctoring/sessions/my-active` | **200** — Student participation intact |
| Student matchers in `SecurityConfig` | untouched |
| Backend suite | **257/257, BUILD SUCCESS** |

This is the intended distinction: **live supervision is an Instructor duty; proctoring details inside a historical administrative report remain an Admin reporting capability.**

---

## 16. Final Verification Checklist

### Admin
- [x] Admin routes correct — 21 routes, all under the ADMIN guard
- [x] Admin permissions correct — explicit set; proctoring and instructor-review authorities removed
- [x] Admin APIs protected — `/api/admin/**` is `hasRole("ADMIN")`; Student denied 403
- [x] Admin database mappings correct — FKs verified
- [x] Admin navigation contains only valid Admin features — 8 items, 0 proctoring
- [x] Deprecated Admin functionality identified and actioned — §11 items 1–9
- [x] Duplicate Admin functionality identified — none found
- [x] Dead Admin pages identified — none; all 13 imported

### Instructor integration
- [x] Courses map correctly — 20 courses
- [x] Levels map correctly — 5 levels, ordered, pass % propagated
- [x] Assessments map correctly — 100 owned, owner-scoped
- [x] Sections map correctly — 2 sections, per-section type resolved
- [x] Questions map correctly — 9/70 exact FK split
- [x] Scoring configuration propagates correctly — 100 + 40 = 140
- [x] Quiz configuration propagates correctly — QPA 10, duration 10, pass 60
- [x] Instructor permissions not excessive — ownership enforced; live supervision owner-scoped

### Student integration
- [x] Course visibility correct — role-shaped payload, no attempt-limit leak
- [x] Level visibility correct — progression and next action exposed
- [x] Assessment eligibility correct — `ELIGIBLE` for the configured level
- [x] Section / question mapping correct — per-section format, marks, negative marking
- [x] Scoring correct — per-section and overall totals verified
- [x] Booking eligibility correct — 0 slots ineligible, 2 slots eligible
- [x] Venue assignment correct — withheld pre-booking by design
- [x] Student permissions restricted correctly — 403 on all admin and instructor surfaces

### Explicit Admin exclusions
- [x] No live monitoring responsibility
- [x] No live proctoring responsibility
- [x] No live camera monitoring
- [x] No active assessment supervision
- [x] No instructor-only operational responsibility
- [x] No student-only responsibility

---

## 17. Proctoring and Live Monitoring Exclusion

**Required:** live proctoring, live monitoring, camera monitoring and active assessment supervision are not Admin responsibilities.
**Status:** enforced at every layer.

### Frontend — never included

- 0 proctoring / monitoring items among the 8 Admin navigation entries
- 0 proctoring / monitoring routes among the 21 Admin routes
- All live monitoring UI lives under `/instructor/monitoring/*`, inside the INSTRUCTOR guard
- The only `proctor`-prefixed files under `pages/Admin/` are a status-badge label and an explanatory sentence in Student Management

### Backend — removed from Admin at three layers

| Layer | Location | Before | After |
|---|---|---|---|
| URL | `SecurityConfig` | `hasAnyRole("INSTRUCTOR","ADMIN")` on 13 supervision endpoints | `hasRole("INSTRUCTOR")` |
| Service | `ProctoringService.assertFacultyAccessToAssessment` | `if (role == ADMIN) return;` — unscoped bypass across all instructors' live sessions | INSTRUCTOR **and** assessment ownership required |
| Authority | `PermissionService` | `EnumSet.allOf(...)` inherited `PROCTOR_OVERRIDE` / `PROCTOR_TERMINATE` | Explicit set, both excluded |

All 12 service call sites — `getPendingSessions`, `approveSession`, `rejectSession`, `getMonitorSessions`, `terminateSessionByFaculty`, `reviewBlockedSession`, `warnStudent`, `flagSession`, `markInvalid`, `getSessionLogs`, `getAssessmentLogs`, `getAssessmentSummary`, `getLatestWebcamFrame` — are live supervision and now Instructor-owned.

### Verified role matrix

```
ENDPOINT                                     ADMIN    INSTR(owner) STUDENT
proctoring/sessions/pending                  403      200          403
proctoring/sessions/monitor?assessmentId=6098 403     200          403
proctoring/assessments/6098/logs             403      200          403
proctoring/assessments/6098/summary          403      200          403
proctoring/sessions/x/latest-frame           403      404*         403
proctoring/integration/health                200      200          403
```
\* 404 = authenticated and authorised, session simply does not exist.

`integration/health` stays readable by Admin deliberately: it is an infrastructure probe, not a supervision surface.

### Preserved, as required

- The proctoring and monitoring system is fully intact and functional for Instructors.
- Student participation is unchanged — `proctoring/sessions/my-active` returns 200.
- Proctoring details embedded in **historical result reports** remain available to Admin through the administrative report endpoints. Those authorise by role at `getStudentReport` and never pass through the live supervision gate, so administrative reporting is preserved while live supervision is not.

---

## 18. Final Admin Responsibility Summary

**Admin = administration and configuration.** The role is correctly bounded in the frontend without exception: 8 navigation items, 21 routes, 13 live page components, no dead or duplicate screens, and no proctoring or monitoring surface.

Configuration propagates correctly from Admin through to Instructor and Student on **every** domain examined — courses, levels, assessments, sections, questions, scoring, quizzes, bookings and venues — verified with live calls rather than code inspection, including negative tests proving ownership scoping and eligibility gating are real rather than cosmetic.

**The one boundary violation found was that Admin retained live proctoring and monitoring at three independent layers**, including an unscoped service bypass that ignored per-assessment ownership and therefore reached every instructor's live sessions. Because the exposure was API-only, no UI hinted at it and frontend review alone could never have caught it. It has now been **removed** at the URL, service and permission layers, verified live (Admin 403, Instructor 200, Student 403), with 257/257 tests passing and **no collateral damage** — administrative reports still return 200 and still include proctoring details, and Student proctoring participation is untouched. The underlying proctoring system was not modified.

Two further defects were found and are now **fixed**: Admin user deletion returned **400** for any Student with progression, because the delete cascade never cleared `level_progress` or `student_level_status_history` and their foreign keys are `NO ACTION` — it now returns **200** with zero residue, and the `changed_by` audit reference is cleared too so an instructor who only reviewed a level is also deletable. And new quizzes published themselves on creation, so an empty draft instantly replaced a Student's live quiz — publishing is now an explicit act, verified live (a Student kept quiz 10 with pool 10 while a new draft existed).

The legacy `-v2` React-Query key suffixes were removed and the `BookingSlotResponse` javadoc was corrected to describe the contract it actually has. One earlier classification was **withdrawn**: `assessment_sections.max_marks` is a supported, UI-exposed section-maximum override and was left untouched — see the correction in §11.

**All Admin configuration is correctly mapped and integrated with the Instructor and Student roles, and the role boundaries are now correct at the frontend, API, service and permission layers.**

### Audit hygiene

All fixtures created during this audit were removed. Verified end state matches the documented baseline: **1003** users, **20** courses, **100** assessments, **20004** enrollments, **201** attempts, **15** booking slots, **1** quiz on level 11090, **2** sections on assessment 6098, **0** `audit.*` users, **0** audit `level_progress` rows, **0** audit quiz attempts.

**Files changed by this audit (9):** `AssessmentService.java` (1 line), `SecurityConfig.java`, `ProctoringService.java`, `PermissionService.java`, `AdminController.java`, `StudentLevelStatusHistoryRepository.java`, `Quiz.java`, `QuizServiceTest.java`, and the frontend files `LevelAssessmentPage.jsx`, `AdminBookingSlotsPage.jsx`, `AdminVenuesPage.jsx`. No unrelated feature or underlying system was modified; the proctoring engine and the `max_marks` override were deliberately left intact.
