## API Path Convention
- Axios `baseURL` is `/assessment/api` (nginx rewrites `/assessment/api/*` → `/api/*`).
- Service calls must use paths **without** an extra `/api` prefix (e.g. `/admin/users` not `/api/admin/users`).

## Ports
- Backend `8081:8081`, Frontend `3000:80`, MySQL `3307:3306`.

## Admin Credentials
- `ADMIN001` / `admin123` — 15 min access token; re-login if 403 appears.

## Completed Work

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

## Pending
- Verify user deletion via `GET /api/admin/users` then `DELETE /api/admin/users/{id}`.
- Frontend rebuild already done — no additional build unless more code changes.
