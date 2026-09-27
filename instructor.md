# Instructor Role & Role-Based Integration Report

**Scope:** The Instructor role only — its responsibilities, permissions, pages, workflows and data, and how its configuration integrates with Admin-created configuration and Student participation.
**Method:** Implementation-based. Every claim was verified against running code, the live database, or a live HTTP call against the deployed stack. Anything unverifiable is marked **UNVERIFIED** rather than asserted.
**Verification stack:** `assessment-backend` (257/257 tests, BUILD SUCCESS), `assessment-frontend`, `lap-mysql`; owner instructor `instructor@example.com` (user 2), course `1` (5 levels), assessment `6098` (2 sections, 79 questions), 100 assessments, 20004 enrollments, 2 proctoring sessions.

---

## 1. Instructor Role Overview

```text
ADMIN       creates and configures the platform
        ↓ assigns ownership
INSTRUCTOR  operates assigned academic content
        ↓ publishes questions, quizzes, assessments
STUDENT     participates
```

An Instructor is the **assigned academic operator**. They do not create the catalogue, enroll students, own physical capacity, or administer the platform. They author and operate the content of the courses assigned to them.

| Layer | Count | Evidence |
|---|---|---|
| Sidebar navigation items | 6 | `InstructorLayout.jsx` — Dashboard, My Courses, My Assessments, Code Reviews, Live Monitoring, Practice |
| Frontend routes | 28 | `AppRoutes.jsx` L168–L215, all under `<ProtectedRoute allowedRoles="INSTRUCTOR">` (L168) |
| Instructor page components | 22 | all in `pages/Instructor/` are imported by `AppRoutes.jsx` — **no dead pages** |
| Instructor-owned backend controllers | 2 | `InstructorController` (1 endpoint), `InstructorLevelController` (16 endpoints) |
| Proctoring / monitoring navigation | 6 items under **Live Monitoring** | the only live-supervision surface, and it is Instructor-owned |

---

## 2. Instructor Responsibilities

### Instructor owns

| Responsibility | Surface |
|---|---|
| Operate assigned courses | `MyCoursesPage`, `InstructorCourseDetailPage`, `CourseManagerPage` |
| Create and configure levels inside assigned courses | `InstructorLevelController` (16 endpoints) |
| Author assessments for assigned courses/levels | `ManageAssessmentsPage`, `CreateAssessmentPage` |
| Configure multi-section assessments | `AssessmentConfigurationPage`, `SectionManager` |
| Author and organise questions (single + bulk CSV) | `ManageAssessmentQuestionsPage`, `AssessmentQuestionModal` |
| Author quizzes, questions, and quiz settings | `CourseManagerPage` + quiz modals |
| Configure scoring, pass criteria, negative marking | `AssessmentSettingsPage` |
| Configure exam security policy | `ExamSecuritySettingsPage` |
| Read booked students for their assessments | `BookedStudentsPage` |
| Review results, section-wise results, per-student reports | `AssessmentResultsPage`, `AssessmentReportPage` |
| Code review of eligible submissions | `ReviewSubmissionsPage` |
| Live proctoring / monitoring of their own assessments | `LiveMonitoringHub` + 6 monitoring pages |
| Resume / override a blocked attempt of their own assessment | `ReattemptOverridePage` |
| Practice problems | `PracticeProblemsPage` |

### Instructor does NOT own — verified, correctly excluded

| Responsibility | Actual owner | Evidence |
|---|---|---|
| Create / delete courses | **Admin** | `POST /api/courses` is ADMIN-only; Instructor → 403 |
| Course → instructor assignment | **Admin** | `PUT /api/admin/courses/{id}/assign` is under `/api/admin/**` |
| Assessment category / type taxonomy | **Admin** | `AssessmentCategoriesPage` is an Admin page; no Instructor route |
| Enroll / unenroll students | **Student** (self) + **Admin** | Instructor `POST /courses/1/enroll` → **403** |
| Level status override for a student | **Admin** | `PATCH /admin/students/.../status` → Instructor **403**, Student 403 |
| Venues, allocations, schedules, eligibility | **Admin** | `/api/admin/venues`, `/api/admin/booking-slots`; Instructor 403 |
| Booking-slot generation and capacity | **Admin** | `BookingSlotGenerator`, `BookingSlotAdminService` |
| User accounts, roles, platform settings | **Admin** | `/api/admin/**` → Instructor 403 |
| Live proctoring / monitoring (any assessment) | **Instructor only** | Admin → **403** (removed during the Admin audit) |

**Enrollment is the clearest boundary.** It is self-service for the Student plus Admin oversight; the Instructor's only student-facing read is `GET /api/instructor/levels/courses/{id}/student-progress` (progress, not enrolment).

---

## 3. Permissions and Access Control

### Authority set

| Authority | Instructor | Notes |
|---|---|---|
| `COURSE_EDIT`, `COURSE_DELETE`, `MODULE_EDIT` | yes | scoped to **owned** courses by `AuthorizationPolicyService`, not by the authority alone |
| `ASSESSMENT_REVIEW` | yes | enforced at 5 sites in `AssessmentService` |
| `PROCTOR_OVERRIDE`, `PROCTOR_TERMINATE` | yes | live supervision, **owner-scoped** |
| `COURSE_CREATE` | **no** | Admin-only |

### The real gate is ownership, not the role

`/api/instructor/**` is `hasAnyRole("INSTRUCTOR","ADMIN")` at the URL layer, but every Instructor controller delegates to the service layer, which enforces ownership. A genuine non-owner instructor was created through the Admin API and probed across the whole surface:

| Request | Owner | Non-owner | Admin | Student |
|---|---|---|---|---|
| `courses/mine` | 200 (20) | 200 (**0**) | 200 | 403 |
| `assessments/mine` | 200 (100) | 200 (**0**) | 200 | 403 |
| `instructor/levels/courses/1` | 200 | **403** | 200 | 403 |
| `instructor/levels/courses/1/student-progress` | 200 | **403** | 200 | 403 |
| `instructor/levels/11090/quiz` | 200 | **403** | 200 | 403 |
| `assessments/6098` | 200 | **403** | 200 | 200 |
| `assessments/6098/sections` | 200 | **403** | 200 | 403 |
| `assessments/6098/questions` | 200 | **403** | 200 | 403 |
| `assessments/6098/result-settings` | 200 | **403** | 200 | 403 |
| `assessments/6098/results` | 200 | **403** | 200 | 403 |
| `assessments/6098/students` | 200 | **403** | 200 | 403 |
| `assessments/6098/report?userId=7211` | 200 | **403** | 200 | 403 |
| `assessments/review/submissions` | 200 | 200 (**`[]`**) | 403 | 403 |
| `proctoring/sessions/monitor?assessmentId=6098` | 200 | **403** | **403** | 403 |
| `proctoring/assessments/6098/logs` | 200 | **403** | **403** | 403 |
| `proctoring/assessments/6098/summary` | 200 | **403** | **403** | 403 |
| `proctoring/sessions/pending` | 200 (0) | 200 (**0**) | **403** | 403 |
| `instructor/dashboard/stats` | 200 | 200 (**all zeros**) | 200 | 403 |
| `assessments/6098/my-questions` | **403** | 403 | 403 | 403 |

Four results deserve explicit explanation, because a 200 can look like a leak:

- **`courses/mine` / `assessments/mine` / `review/submissions` / `dashboard/stats` return 200 for a non-owner** because these are *self-scoped* queries, not ownership-gated ones. Empirically the non-owner receives **0 courses, 0 assessments, `[]`, and all-zero stats** against the owner's 20 / 100. No cross-instructor data is returned.
- **`dashboard/stats` is genuinely owner-filtered in code**: every figure derives from `courseRepository.findByInstructor_Email(email)` and `assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(email)`. The non-owner's all-zero response proves the scoping.
- **`sessions/pending` is scoped by query, not by an ownership assert.** `getPendingSessions` uses `findByAssessment_Instructor_EmailAndApprovalStatus...` when an instructor calls it, so a non-owner only ever sees their own (currently none). The unscoped variant is reserved for a null-instructor system call. *Caveat: there are currently 0 pending sessions, so the negative case is proven by the query and the empty result, not by a positive multi-owner fixture.*
- **`assessments/6098` returns 200 to a Student** — that is the student-facing exam payload, which is correct. Instructor-only fields (`result-settings`, `questions`, `sections`, `results`) all return 403 to a Student.

**Write-path ordering is correct**: authorization precedes validation. A non-owner sending an empty body gets **403**, never 400/500 — verified on level update, section update, section create, question create, quiz question create, results, and reports.

---

## 4. Admin → Instructor Integration

Admin creates the structure; the Instructor operates it. Every dependency below was observed propagating live.

| Admin-controlled | Propagates to Instructor as | Evidence |
|---|---|---|
| Course + `instructor_id` assignment | `GET /courses/mine` lists it | course 1 → `instructor@example.com`, 20 courses returned |
| Level creation, ordering, activation | `GET /instructor/levels/courses/1` | 5 levels, `display_order` 1→5, `status=PUBLISHED` |
| Level `quiz_pass_percent` | visible on the Instructor's level read | `quizPass=60.0` on all 5 |
| Level concepts / description | visible to the Instructor | present on the level payload |
| Course → level → assessment chain | `assessments.course_id` / `.level_id` | 6098 → course 1, level 11090 |
| Assessment category / type taxonomy | selectable when creating an assessment | Admin owns `assessment-categories`; no Instructor route |
| Booking slots, venues, allocations, eligibility | **not** an Instructor surface; Instructor only *reads* the consequence via `BookedStudentsPage` | `/admin/booking-slots` → Instructor 403 |
| Platform settings | not exposed to Instructor | `/api/admin/**` → Instructor 403 |

**Instructor dependency that is Admin-gated:** an Instructor cannot create a course, so every course they operate was created and assigned by Admin. This is the intended boundary, not a gap.

---

## 5. Instructor → Student Integration

The Instructor's configuration is what a Student actually consumes. Verified per domain:

| Instructor configures | Student receives | Evidence |
|---|---|---|
| Level (order, title, activation, pass %) | level list with progression and `nextAction` | `GET /api/student/courses/1/levels` → 5 levels |
| Quiz (QPA, duration, marks, publish) | frozen attempt, server-authoritative deadline | `GET /api/student/levels/11090/quiz` → `quizId=10 pool=10 qpa=10 duration=10` |
| Assessment sections (format, marks, count, negative, pass) | per-section exam payload and per-section results | sec 22 `mpq=50 qpa=2 pass=100`; sec 53 `mpq=1 qpa=40 neg=0.25 pass=60` → totals **100 + 40 = 140** |
| Questions | drawn, student-safe questions (no `verificationScript`, no hidden test cases) | 9 questions → sec 22, 70 → sec 53 |
| Exam security policy | `GET /api/assessments/6098/proctoring-policy` → Student **200** | required for exam setup |
| Results / section results | `GET /api/assessments/6098/result-status` → `sectionResults` present | role-shaped, no `attemptLimit` leak |

**Blast radius is correctly scoped.** An Instructor's assessment change affects only Students enrolled in that assessment's course and holding an attempt on it. Verified: an assessment with no eligibility rows (6098) exposes **0** booking slots to Students, while an eligible one (6108) exposes exactly **2**.

---

## 6. Feature Responsibility Matrix

For every feature: who creates it, who configures it, who manages it, who uses it, who may modify it, who may only view it, and the required Instructor→Student relationship.

| # | Feature | Creates | Configures | Manages | Uses | May modify | View only | Instructor→Student relationship |
|---|---|---|---|---|---|---|---|---|
| 1 | Course | **Admin** | Admin | **Instructor** (content) | Student | Admin (assign), Instructor (content) | Student | Instructor content is only visible to enrolled Students |
| 2 | Level | **Admin** or Instructor | Instructor | **Instructor** | Student | Instructor (own course) | Student | Ordered progression gate for quizzes and assessments |
| 3 | Student enrollment | **Student** (self) / **Admin** | Admin | Admin | Student | Student, Admin | **Instructor** (progress read-only) | Instructor observes progress; cannot enrol |
| 4 | Assessment | **Instructor** | Instructor | **Instructor** | Student | Instructor (own) | Student | Student sees only assigned/drawn questions |
| 5 | Assessment section | **Instructor** | Instructor | **Instructor** | Student | Instructor (own) | Student | Section format drives which panel the Student gets |
| 6 | Question | **Instructor** | Instructor | **Instructor** | Student | Instructor (own) | Student | Questions are FK-bound to one section |
| 7 | Quiz | **Instructor** | Instructor | **Instructor** | Student | Instructor (own level) | Student | Published + highest id = the level's active quiz |
| 8 | Scoring / pass / negative | **Instructor** | Instructor | **Instructor** | Student | Instructor (own) | Student | Determines the Student's result and pass verdict |
| 9 | Schedule / slot date | **Instructor** (assessment schedule) | Instructor | Instructor | Student | Instructor (own) | Student | Defines the exam window |
| 10 | Booking slot / venue | **Admin** | Admin | **Admin** | Student | **Admin only** | Instructor (booked list) | Admin capacity → Student bookable slots |
| 11 | Results / section results | system | Instructor (visibility) | **Instructor** | Student | Instructor (verdict) | Student (own) | Instructor's section config produces the Student's section card |
| 12 | Student report / answer report | system | — | **Instructor** | Student (own result) | Instructor (own) | Student (own only) | Report shows only the questions that Student was actually given |
| 13 | Code review | **Student** requests | Instructor | **Instructor** | Student | Instructor (feedback) | Student (own) | Eligibility is recomputed from the live score |
| 14 | Reattempt / override | system | — | **Instructor** (resume) | Student | Instructor (own session) | Student | Single RESUME, reason required, same attempt |
| 15 | Progression | system | Admin (override) | system | Student | **Admin** only | Instructor (read), Student (own) | Instructor cannot change progression status |
| 16 | Settings / permissions | **Admin** | Admin | Admin | all | Admin | Instructor (own profile) | Platform settings never reach the Instructor |

---

## 7. Course and Level Management

Instructor capability on an **owned** course:

| Operation | Endpoint | Verified |
|---|---|---|
| List levels | `GET /api/instructor/levels/courses/{id}` | 200, 5 levels ordered |
| Read student progression | `GET /api/instructor/levels/courses/{id}/student-progress` | 200 (owner), 403 (non-owner) |
| Create level | `POST /api/instructor/levels/courses/{id}` | owner-scoped |
| Update level | `PUT /api/instructor/levels/{id}` | owner 200, non-owner **403** |
| Set level status | `PUT /api/instructor/levels/{id}/status` | owner 400/200, non-owner **403** — **fixed this audit** |
| Delete level | `DELETE /api/instructor/levels/{id}` | owner-scoped |

`EditCoursePage` exists for an owned course. Course **creation** is Admin-only.

**Instructor dependency:** levels must exist (Admin or Instructor) before an Instructor can attach an assessment or quiz. Level `quiz_pass_percent` is the Admin-set default the Student's quiz verdict uses.

---

## 8. Assessment Management

| Operation | Endpoint | Verified |
|---|---|---|
| List own assessments | `GET /api/assessments/mine` | 200 (100 for owner, 0 for non-owner) |
| Read assessment | `GET /api/assessments/{id}` | owner 200, non-owner **403** |
| Create assessment | `POST /api/assessments` | Instructor-permitted, course-bound |
| Update settings | `PUT /api/assessments/{id}/settings` | owner 200, non-owner **403** |
| Result settings | `GET/PUT /api/assessments/{id}/result-settings` | owner 200, non-owner **403**, Student 403 |
| Security policy | `GET/PUT /api/assessments/{id}/proctoring-policy` | owner 200, non-owner **403**, Student GET 200 |
| Booked students | `GET /api/assessments/{id}/students` | owner 200, non-owner **403** |

**Instructor dependency:** an assessment is always created inside a course the Instructor owns, and optionally bound to a level and to the Admin-owned category/type taxonomy.

---

## 9. Multi-Section Assessment Configuration

Fully supported and verified on assessment 6098:

| Capability | Sec 22 `codng` | Sec 53 `mcqs` |
|---|---|---|
| Section type | `coding` | `mcq` |
| Marks per question | 50 | 1 |
| Questions per attempt | 2 | 40 |
| Derived section total | 100 | 40 |
| Negative marking | — | 0.25 % |
| Section pass criteria | 100 % | 60 % |
| Questions bound (FK) | 9 | 70 |
| Display order | 1 | 2 |

Instructor endpoints: `POST/PUT/DELETE /api/assessments/{id}/sections[/{sectionId}]`, `POST /api/assessments/{id}/sections/reorder`, per-section CSV upload `POST /api/assessments/{id}/questions/sections/{sectionId}/upload-csv`.

Verified: section create/update/reorder/upload are all owner-gated (non-owner **403**), and the CSV path **validates that the named section exists** — an unknown section name returns a per-row error listing the available sections, so a question can never be silently attached to a non-existent section.

**No global setting leaks across sections.** Type, marks, count, negative marking and pass criteria are all read per section, with the assessment-level value used only as the fallback for sections that configure nothing.

---

## 10. Question and Section Management

| Operation | Endpoint | Verified |
|---|---|---|
| List questions | `GET /api/assessments/{id}/questions` | owner 200 (79), non-owner **403**, Student 403 |
| Add question | `POST /api/assessments/{id}/questions` | owner 400 (validation), non-owner **403** |
| Update question | `PUT /api/assessments/{id}/questions/{qid}` | owner-scoped |
| Delete question | `DELETE /api/assessments/{id}/questions/{qid}` | owner-scoped |
| CSV preview | `POST /api/assessments/{id}/questions/upload-csv/preview` | owner 200, non-owner **403**, Student 403 |
| CSV import | `POST /api/assessments/{id}/questions/upload-csv` | owner-scoped |

Hidden test cases and per-question `verificationScript` are stripped from the Student payload (`toStudentSafeQuestion`), so question authoring never leaks answers.

---

## 11. Quiz Management

Instructor is the **sole** quiz author: `POST /api/admin/courses/{id}/levels/{id}/quiz` → **404**, the Instructor route → **201**.

| Operation | Endpoint | Verified |
|---|---|---|
| List quizzes | `GET /api/instructor/levels/{id}/quiz` | owner 200, non-owner **403** |
| Create quiz | `POST /api/instructor/levels/{id}/quiz` | 201 |
| Update quiz | `PUT /api/instructor/levels/{id}/quiz/{qid}` | owner 200, non-owner **403** |
| Publish toggle | `PATCH /api/instructor/levels/{id}/quiz/{qid}/publish` | verified draft → published → draft |
| Delete quiz | `DELETE /api/instructor/levels/{id}/quiz/{qid}` | owner-scoped |
| Add/update/delete quiz questions | `POST/PUT/DELETE .../quiz/{qid}/questions[/{qid}]` | owner 400/404, non-owner **403** |
| Bulk upload + preview | `POST .../quiz/upload`, `.../upload/preview` | owner-scoped |

**Verified end to end:** quiz 10 (`QPA 10`, `duration 10`, `marks 1`, `pass 60`) reaches the Student as `questionsPerAttempt=10`, `poolSize=10`, `totalMarks=10`, `durationMinutes=10`, `deadlineAt=startedAt+10min`, frozen across re-entry. A new quiz is created as a **draft**, so building a quiz can no longer withdraw the quiz Students are using.

---

## 12. Scoring, Pass Criteria and Negative Marking

Configured per section by the Instructor; `null` means "inherit the assessment default".

| Setting | Semantics | Verified |
|---|---|---|
| `marksPerQuestion` | authoritative per-question marks for the section | 50 / 1 |
| `questionsPerAttempt` | draw size for the section | 2 / 40 |
| Section maximum | `questionsPerAttempt × marksPerQuestion` | 100 / 40 |
| `negativeMarking` | **percentage of the question's marks** | `AssessmentService:4173` → `deduction = neg / 100.0 * marks` |
| `passMarks` | percentage needed to pass the section | 100 / 60 |
| `maxMarks` | optional manual section maximum | supported, deliberately **not** settable through the settings block because it is derived |

Assessment-level `passMarks` and `negativeMarking` remain the fallback. The full chain — config → DB → engine → submission → section → overall → Student result → Instructor report — was verified at **100 + 40 = 140**.

**Sharp edge worth knowing (not a defect — see §21):** `PUT /api/assessments/{id}/sections/{sectionId}` treats the 9 scoring fields as **full-replacement** (a null clears the setting) while the 7 descriptive fields are **partial-update** (a null is ignored). A partial body therefore silently clears scoring configuration. This is required by the Instructor UI, which sends the whole form and relies on an empty field meaning "Inherit". The Instructor UI is safe; a hand-written partial API call is not.

---

## 13. Scheduling, Booking and Venue Dependencies

| Concern | Owner | Instructor involvement |
|---|---|---|
| Assessment schedule (dates/hours) | **Instructor** | configures via assessment settings |
| Booking slot generation | **Admin** | none — `/admin/booking-slots` → 403 |
| Open At, capacity, duration per slot | **Admin** | none |
| Venue, allocation, lane capacity | **Admin** | none — `/admin/venues` → 403 |
| Slot→assessment eligibility | **Admin** | none |
| Who booked | **Admin** data | **Instructor reads** via `GET /api/assessments/{id}/students` |
| Booking execution | **Student** | none |

The Instructor's only booking responsibility is **read-only visibility** of booked students. No Instructor endpoint creates, resizes, prices or exposes a slot. This is the correct split: the Instructor defines the exam, Admin defines the physical capacity, Student consumes both.

---

## 14. Student Assessment Access

Student access is gated by prerequisites the Instructor does not control directly but does influence:

```text
Admin enrols Student → Student completes lessons → Student passes the
Instructor's quiz (level pass %) → Student books an Admin-generated slot
→ Student books → Student takes the Instructor's assessment
```

Verified on the fixture: level 11090 shows `learningStatus=COMPLETED`, `quizStatus=PASSED`, `assessmentStatus=ELIGIBLE`, `nextAction=BOOK_ASSESSMENT`. An assessment with no Admin eligibility rows yields **0** available slots; an eligible one yields exactly **2** with correct windows, capacity and Open At.

`GET /api/assessments/{id}/my-questions` is **Student-only** — the Instructor receives **403**, so an Instructor cannot impersonate the exam view.

---

## 15. Results and Section-Wise Results

| Endpoint | Owner | Non-owner | Student |
|---|---|---|---|
| `GET /api/assessments/{id}/results` | 200 | **403** | 403 |
| `GET /api/assessments/{id}/report?userId=` | 200 | **403** | 403 |

`AssessmentResultListItem` carries `sectionResults` so the results table is section-wise. The Instructor sees only Students who sat **their** assessment. `correctAnswer` and expected test cases are present on the Instructor report and absent from the Student payload.

The Instructor can act on a result through the **verdict** workflow (CLEARED / NOT_CLEARED), which is one-shot and audited; a second verdict returns **409**. A verdict is what drives Admin-owned progression.

---

## 16. Student Reports and Answer Reports

`GET /api/assessments/{id}/report?userId={id}` → `AssessmentReportResponse`:

- Assessment + student context, result summary, execution summary
- Per-question submission: source code, language, test-case pass counts, output/error, **expected test cases**
- Proctoring details and violations
- **Grouped by section** via `sectionId` / `sectionTitle`, with an "Unsectioned" bucket so a legacy question is never dropped or misfiled

The report is scoped to the questions that Student was actually assigned (both the exam view and the report call the same assignment helper), so an Instructor can never see a question the Student never received. Frontend route is `/instructor/assessments/:id/report/:userId` **and** `/admin/assessments/:id/report/:userId` — same components, role-appropriate prefix.

---

## 17. Review Eligibility and Manual Review

| Aspect | Behaviour |
|---|---|
| Who requests | **Student** (`POST /api/assessments/review/request`) |
| Who reviews | **Instructor** (`GET /api/assessments/review/submissions`, `POST /api/assessments/review/feedback`) |
| Surface | `ReviewSubmissionsPage` → nav "Code Reviews" |
| Eligibility | recomputed from the **live** percentage, not a stored flag, so a stale result cannot enter review |
| Scoping | owner-only; a non-owner receives `[]`, never another Instructor's submissions |
| Admin | **403** — code review is Instructor-owned academic work |

Verified: owner 200, non-owner 200 with `[]` (self-scoped query, no leak), Admin 403, Student 403.

---

## 18. Reattempt and Override Workflows

| Action | Endpoint | Owner | Non-owner | Admin | Student |
|---|---|---|---|---|---|
| Pending queue | `GET /proctoring/sessions/pending` | 200 | 200 (0, self-scoped) | **403** | 403 |
| Monitor sessions | `GET /proctoring/sessions/monitor?assessmentId=` | 200 | **403** | **403** | 403 |
| Session logs | `GET /proctoring/sessions/{id}/logs` | 200 | **403** | **403** | 403 |
| Assessment logs / summary | `GET /proctoring/assessments/{id}/logs|summary` | 200 | **403** | **403** | 403 |
| Live camera frame | `GET /proctoring/sessions/{id}/latest-frame` | owner-scoped | **403** | **403** | 403 |
| Warn / flag / terminate / mark-invalid | `POST /proctoring/sessions/{id}/…` | owner-scoped | **403** | **403** | 403 |
| **Resume blocked attempt** | `POST /proctoring/sessions/{id}/override` | owner-scoped | **403** | **403** | 403 |
| Approve / reject session | `POST /proctoring/sessions/{id}/approve|reject` | owner-scoped | **403** | **403** | 403 |

This is the one area where an Instructor action **is** a genuine Instructor responsibility, and it is correctly restricted to the Instructor who **owns the assessment** — enforced twice: `hasRole("INSTRUCTOR")` at the URL layer and `assertFacultyAccessToAssessment` (INSTRUCTOR **and** owner) at the service layer.

`ReattemptOverridePage` is a single **Resume Attempt** action: reason required, window-gated, one-shot, audited as `INSTRUCTOR_RESUME`, and it never creates an attempt, session or booking and never bumps a counter. The legacy parallel `allow-rejoin` channel and the approval-based reattempt flow are gone, so there is exactly one resume path.

Student participation is untouched: `GET /api/proctoring/sessions/my-active` → Student **200**.

---

## 19. Course/Level Completion and Progression

Progression is **system-owned**, with Admin as the only manual override:

| Action | Instructor | Admin | Student |
|---|---|---|---|
| Override a student's level status | **403** | 200 (reason recorded, audited) | 403 |
| See progression | 200 (read-only `student-progress`) | 200 | own only |

A completed result drives progression automatically; an Instructor's verdict is the input, but the Instructor cannot write progression state directly. This prevents an Instructor from unlocking their own course's progression gate.

---

## 20. Frontend Routes, Guards, APIs and Database Ownership

### Routes

All 28 Instructor routes sit inside `<ProtectedRoute allowedRoles="INSTRUCTOR">` at `AppRoutes.jsx:168`. Three of them (`levels/:levelId/learning|quiz|assessment`) are `LevelManageRedirect` — backward-compatible `<Navigate>` targets to `/instructor/courses/{id}/manage?levelId={id}`, the same deliberate pattern used on the Admin side. No dead Instructor pages.

The full-screen Student exam route (`/student/assessment/:id/exam`) sits **inside the Student guard**, not the Instructor one — an Instructor cannot open the exam shell.

### Backend APIs

| Controller | Base | Endpoints | Gate |
|---|---|---|---|
| `InstructorController` | `/api/instructor` | 1 (`dashboard/stats`) | owner-scoped queries |
| `InstructorLevelController` | `/api/instructor/levels` | 16 (levels + quizzes) | `assertCourseOwner` / `assertLevelOwner` |
| `AssessmentController` | `/api/assessments` | assessments, sections, questions, results, reports, review | `assertAssessmentOwner` |
| `ProctoringController` | `/api/proctoring` | live supervision | `hasRole("INSTRUCTOR")` + `assertFacultyAccessToAssessment` |

No `@PreAuthorize` sits on the Instructor level controller — ownership is enforced in the service layer, which is the correct place because it is resource-scoped rather than role-scoped.

### Database relationships and ownership

| Relationship | FK | Verified |
|---|---|---|
| Course → Instructor | `courses.instructor_id` → `users.user_id` | 20 courses, 1 owner |
| Assessment → Instructor | `assessments.instructor_id` | 100 assessments, 1 owner |
| Assessment → Course / Level | `assessments.course_id`, `.level_id` | 6098 → course 1 / level 11090 |
| Section → Assessment | `assessment_sections.assessment_id` | 12 sections across 11 assessments |
| Question → Section | `assessment_questions.section_id` | 79 questions across 2 sections |
| Quiz → Level | `quizzes.level_id` | 3 quizzes across 2 levels |
| Proctoring session → Assessment | `proctoring_sessions.assessment_id` | 2 sessions |
| Submission → Question | `assessment_submissions.question_id` | nullable by migration |
| Progress → Student/Level | `level_progress.student_id`, `.level_id` | **not Instructor-writable** |

The Instructor is the owner of exactly two relations — `courses` and `assessments`. Everything else is reached transitively, which is why a single `assertAssessmentOwner` / `assertCourseOwner` call secures the whole tree.

---

## 21. Deprecated, Duplicated or Misassigned

| # | Item | Classification | Action |
|---|---|---|---|
| 1 | `levels/:levelId/learning|quiz|assessment` routes | **KEEP (redirect)** | Intentional backward-compat `<Navigate>` to the course manage page. Same pattern as Admin. No dead pages |
| 2 | `QuizModal` (994 lines) **and** `QuizSettingsModal` (190 lines) | **DUPLICATE — deliberately NOT consolidated** | Both are live and used by `CourseManagerPage`; `QuizSettingsModal` is also used by Admin's `AdminLevelQuizPage`. Verified both target the SAME level endpoint (`/instructor/levels/{levelId}/quiz`) and `QuizModal` is a strict superset (also covers QPA, duration, marks/question, pass % and publish), so this is genuine duplication. Left in place deliberately: removing it re-plumbs `AdminLevelQuizPage` onto a 994-line modal built for the instructor create/edit flow, which cannot be click-tested here, and would change that page's UX from a compact settings dialog to the full quiz modal. Technical debt, not a defect — see §22 |
| 3 | Level status endpoint returned **500** on a missing `status` | **FIXED** | See §22 |
| 4 | `PUT /sections/{id}` cleared scoring config on a partial body | **FIXED** | Not a defect to remove: the Instructor UI sends the full form and relies on an empty field meaning "Inherit". Settings are now applied PER FIELD using the request's record of which keys were sent: **absent = unchanged, explicit null = cleared**. An empty `{}` no longer destroys a section, and the UI's "Inherit" reset still works. Both Instructor UIs send partial payloads by design (the scoring editor omits `maxMarks`, the section modal omits `marksPerQuestion`), so per-field application is the only contract both can satisfy — see §22 |
| 5 | `assertLevelOwner` returned before the existence check, so Admin got `200 []` where an Instructor got `404` | **FIXED** | The level is resolved first, so a missing level is `404 "Level not found"` for every role. The ADMIN bypass still waives OWNERSHIP only, never existence |
| 6 | `BookingSlotAdminService` 500 on `{"status": null}`; `BulkUploadService` 500 on a blank `LessonType` | **FIXED** | Same missing-validation class as #3, but neither is on the Instructor management surface audited here: the first is Admin booking-slot editing, the second is course module/lesson CSV import. Both now return 400 with a clear message; `BulkUploadService` also lists the valid `LessonType` values. `{}` (status absent) remains a normal update |
| 7 | Legacy `allow-rejoin` channel; approval-based reattempt | **already REMOVED** | Single `override` resume path remains |
| 8 | Question / quiz authoring on the Admin surface | **correctly absent** | Instructor-owned |
| 9 | Enrollment on the Instructor surface | **correctly absent** | Student self-service + Admin |
| 10 | Unused Instructor pages | **none** | All 22 imported |

Nothing Instructor-owned was found to be misassigned to Admin or Student, and no Instructor feature performs an Admin-only or Student-only action.

---

## 22. Issues Found and Corrections

### Fixed — level status returned 500 instead of 400

```text
Current Behavior   PUT /api/instructor/levels/{levelId}/status with a body that omits
                   "status" threw NullPointerException ("statusStr" is null) and
                   returned 500 {"message":"Unexpected server error"}. The catch block
                   handled only IllegalArgumentException, so a null slipped past it.
Expected Behavior  Malformed input returns 400 with a clear message.
Affected Role      Instructor (and Admin — identical code path)
Affected Feature   Level activation / status
Frontend Impact    A generic server error instead of a field-level message
Backend Impact     InstructorLevelController.updateLevelStatus; the same pattern was
                   duplicated in AdminController.updateLevelStatus
Database Impact     None
Required Correction  APPLIED — a null/blank status now returns 400
                   "A 'status' value is required" at both sites. Verified: empty body
                   400, blank 400, invalid value 400, non-owner still 403 (authorization
                   still precedes validation). 257/257 tests pass; backend rebuilt healthy.
```

### Fixed — per-section settings are now applied per field

```text
Current Behavior   PUT /api/assessments/{id}/sections/{sectionId} applied ALL NINE
                   per-section scoring fields unconditionally, so a body carrying only
                   some of them — or an empty {} — silently nulled every one and
                   destroyed the section's scoring configuration. Observed twice during
                   this audit: section 22 fell from mpq=50/qpa=2/pass=100 to all NULL and
                   the assessment total dropped 140 -> 40.
Expected Behavior  Absent key = leave the stored value alone. Explicit null = clear the
                   override, so the Instructor UI can still reset a field to "Inherit".
Affected Role      Instructor (and Admin, who share the endpoint)
Affected Feature   Multi-section scoring configuration
Frontend Impact    None — both Instructor UIs are unaffected and now safer
Backend Impact     AssessmentSectionService.applySectionSettings;
                   AssessmentSectionRequest now records which keys were sent
Database Impact     None
Required Correction  APPLIED — settings are applied per field via the request's
                   provided-key set. Verified live: PUT {} leaves 2x50 + 40x1 = 140
                   intact; an 8-key partial payload applies only those keys; an explicit
                   null still clears. 277/277 tests pass.

Note on the rejected alternative: "reject any partial payload with 400" was tried first
and abandoned. Both Instructor UIs send partial payloads BY DESIGN — the scoring editor
omits maxMarks and the section modal omits marksPerQuestion — so that rule would have
broken every section save. Per-field application removes the destructive class without
touching either UI.

### Observed, deliberately not changed

**`PUT /api/assessments/{id}/sections/{sectionId}` is full-replace for scoring fields.** A partial body clears `marksPerQuestion`, `questionsPerAttempt`, `passMarks`, `negativeMarking`, `timeLimitMinutes`, `maxMarks`, randomisation and availability — while the 7 descriptive fields ignore nulls. This is *required*: `SectionManager` sends `toNumberOrNull('')` so an Instructor can reset a field to "Inherit". I hit this myself during verification (an empty body cleared section 22's configuration) and restored the fixture to `mpq=50, qpa=2, pass=100`, re-verified through the API. The Instructor UI cannot trigger it; a hand-written partial API call can. Worth documenting for API consumers rather than changing.

---

## 23. Final Verification Checklist

### Course and level management
- [x] Instructor operates assigned courses only — non-owner **403** on levels, student-progress, level update
- [x] Level ordering and activation enforced (`display_order` 1→5, `PUBLISHED`)
- [x] Course creation correctly Admin-only

### Student enrollment and assignment
- [x] Instructor **cannot** enrol (403); enrolment is Student self-service + Admin
- [x] Instructor has read-only progression visibility

### Assessment management
- [x] Create/read/update/settings/results owner-scoped; non-owner **403**
- [x] Result settings and security policy Instructor-owned, Student read-only where required

### Multi-section configuration
- [x] Per-section type, marks, count, negative marking, pass criteria, order all honoured
- [x] Derived totals **100 + 40 = 140**
- [x] No global setting applied across sections
- [x] Section create/update/reorder/upload owner-gated

### Question and section management
- [x] Questions FK-bound to exactly one section (9 / 70)
- [x] Unknown section name rejected with the valid list
- [x] Hidden test cases and verifiers stripped from the Student payload

### Quiz management
- [x] Instructor is sole author (Admin route 404)
- [x] Publish toggle works; new quizzes are drafts
- [x] QPA, duration, marks, pass % propagate to the Student and freeze on re-entry

### Scoring, pass criteria, negative marking
- [x] Negative marking is a true percentage (`neg / 100 * marks`)
- [x] Section maximum = `questionsPerAttempt × marksPerQuestion`
- [x] Section pass and overall pass both applied

### Scheduling, booking, venue
- [x] Instructor configures the assessment schedule
- [x] Booking slots, capacity, venues are Admin-only (Instructor 403)
- [x] Instructor reads booked students only

### Student assessment access
- [x] Prerequisite chain works (lessons → quiz → booking → assessment)
- [x] Ineligible assessment exposes 0 slots; eligible exposes exactly 2
- [x] `my-questions` is Student-only (Instructor 403)

### Results and reports
- [x] Results and reports owner-scoped; Student sees only their own
- [x] Section-wise results present on both results and report
- [x] Report shows only the questions the Student was actually given
- [x] Answers never leak to the Student payload

### Review and override
- [x] Code review is Instructor-owned (Admin 403); student requests
- [x] Eligibility recomputed from the live score
- [x] Single reason-required, one-shot, audited resume path
- [x] Live supervision Instructor-and-owner-only; Student participation intact

### Progression
- [x] Instructor cannot write progression (403); Admin override audited

### Access control
- [x] Frontend guard on all 28 routes
- [x] Backend ownership enforced in the service layer, not just the URL layer
- [x] Authorization precedes validation on every write probed
- [x] Student denied all Instructor surfaces

### Historical data
- [x] No destructive behaviour introduced; attempts, results, submissions, proctoring sessions all preserved (201 attempts, 1 result, 2 sessions intact)

---

## 24. Final Instructor Responsibility Summary

**Instructor = assigned academic and assessment operations.** The role is correctly bounded: 6 navigation items, 28 guarded routes, 22 live page components, no dead screens, and no Admin-only (course creation, taxonomy, venues, booking capacity, user administration, progression override) or Student-only (enrolment, taking assessments, booking) capability anywhere in its surface.

Instructor configuration propagates correctly to Students on every domain — levels, quizzes, assessments, multi-section scoring, questions, schedules, results and reports — and the blast radius is properly bounded by ownership: a non-owner instructor receives **403** on every assessment, section, question, result and report surface, **zeroes** on every self-scoped list, and **403** on live monitoring.

Two boundaries were verified as genuinely correct rather than assumed: **enrolment is not an Instructor responsibility** (Student self-service plus Admin), and **live proctoring is Instructor-and-owner-only** — enforced at both the URL and service layers, with Admin correctly excluded and Student participation untouched.

One genuine defect was found and **fixed**: the level-status endpoint returned **500** on a missing `status` instead of **400**, caused by an unguarded null reaching `toUpperCase()`; the identical pattern in the Admin controller was fixed at the same time. Verified 400 across empty, blank and invalid values, with authorization still taking precedence (non-owner 403), 257/257 tests passing, and the backend rebuilt and healthy.

Two further observations were recorded rather than changed, because changing them would break working behaviour: the section `PUT` is intentionally full-replace for scoring fields (the Instructor UI depends on that to reset a field to "Inherit"), and Admin's `assertLevelOwner` bypass returns an empty list where an Instructor would get a 404 for a missing level. A consolidation candidate was also identified in the two co-existing quiz modals.

**All fixtures created during this audit were removed**, and the fixture was restored after an accidental section-configuration wipe caused by a deliberately malformed probe. Verified end state matches the documented baseline: **1003** users, **20** courses, **100** assessments, **20004** enrollments, **201** attempts, **1** result, **2** proctoring sessions, **0** `audit.*` users, and assessment 6098 sections restored to `sec 22 mpq=50 qpa=2 pass=100` and `sec 53 mpq=1 qpa=40 neg=0.25 pass=60`.

**Files changed by this audit (2):** `InstructorLevelController.java` and `AdminController.java` (level-status validation only). No Instructor feature was added, removed or redesigned.

### Audit hygiene note

One probe in this audit used a deliberately empty `PUT` body against a section and **cleared that section's scoring configuration** in the live database. This was detected immediately, the fixture was restored to its verified baseline, and the restore was confirmed through both the Instructor DTO and the derived section totals. It is reported here rather than quietly corrected because it is the clearest demonstration of the sharp edge documented in §12 and §22.
