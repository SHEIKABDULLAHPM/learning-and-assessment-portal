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
