## API Path Convention
- Axios `baseURL` is `/assessment/api` (nginx rewrites `/assessment/api/*` → `/api/*`).
- Service calls must use paths **without** an extra `/api` prefix (e.g. `/admin/users` not `/api/admin/users`).

## Ports
- Backend `8081:8081`, Frontend `3000:80`, MySQL `3307:3306`.

## Admin Credentials
- `admin@example.com` / `Admin123` — 15 min access token; re-login if 403 appears (login uses email, not authId).

## Completed Work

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

### Course/Assessment Creation Restricted to ADMIN
- `PermissionService.java` — removed `COURSE_CREATE` from INSTRUCTOR permissions.
- `SecurityConfig.java` — `POST /api/courses` requires ADMIN; assessment creation endpoints changed from `hasAnyRole("INSTRUCTOR","ADMIN")` to `hasRole("ADMIN")`.

### Admin CRUD Pages
- `AdminCourseManagementPage.jsx` — table + modal create/edit/delete at `/admin/courses/manage`.
- `AdminAssessmentManagementPage.jsx` — table + modal create/edit/delete at `/admin/assessments/manage`.
- `AdminLayout.jsx` — nav split into manage/assign pairs.
- `AdminDashboard.jsx` — quick actions reorganized.
- `AppRoutes.jsx` — added routes for manage pages.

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

## Pending
- Verify user deletion via `GET /api/admin/users` then `DELETE /api/admin/users/{id}`.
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
  ```
  Or temporarily switch `SPRING_JPA_HIBERNATE_DDL_AUTO=update` to auto-create them.
