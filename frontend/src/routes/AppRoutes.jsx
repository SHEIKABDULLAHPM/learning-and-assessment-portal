import React, { Suspense, lazy } from 'react';
import { Routes, Route, Navigate, useParams } from 'react-router-dom';
import ProtectedRoute from '../components/common/ProtectedRoute';
import LoadingSpinner from '../components/common/LoadingSpinner';

// Lazy-loaded so each role's page bundle is only fetched when first visited,
// keeping the initial login/dashboard payload small. Heavy pages (Monaco-based
// practice/exam, proctoring) stay out of the critical path entirely.
const LoginPage = lazy(() => import('../pages/Auth/LoginPage'));
const ForgotPasswordPage = lazy(() => import('../pages/Auth/ForgotPasswordPage'));
const ResetPasswordPage = lazy(() => import('../pages/Auth/ResetPasswordPage'));
const RegisterPage = lazy(() => import('../pages/Auth/RegisterPage'));
const StudentLayout = lazy(() => import('../features/student/StudentLayout'));
const CourseListPage = lazy(() => import('../pages/Student/CourseListPage'));
const CoursePlayerPage = lazy(() => import('../pages/Student/CoursePlayerPage'));
const StudentMyCoursesPage = lazy(() => import('../pages/Student/StudentMyCoursesPage'));
const CourseOverviewPage = lazy(() => import('../pages/Student/CourseOverviewPage'));
const LevelQuizPage = lazy(() => import('../pages/Student/LevelQuizPage'));
const InstructorLayout = lazy(() => import('../features/instructor/InstructorLayout'));
const InstructorDashboard = lazy(() => import('../pages/Instructor/InstructorDashboard'));
const MyCoursesPage = lazy(() => import('../pages/Instructor/MyCoursesPage'));
const InstructorCourseDetailPage = lazy(() => import('../pages/Instructor/InstructorCourseDetailPage'));
const InstructorLevelDetailPage = lazy(() => import('../pages/Instructor/InstructorLevelDetailPage'));
const CourseManagerPage = lazy(() => import('../pages/Instructor/CourseManagerPage'));
const EditCoursePage = lazy(() => import('../pages/Instructor/EditCoursePage'));

const PracticePage = lazy(() => import('../pages/Student/PracticePage'));
const PracticeStartPage = lazy(() => import('../pages/Student/PracticeStartPage'));
const PracticeProblemsPage = lazy(() => import('../pages/Instructor/PracticeProblemsPage'));

// Assessment pages - Student
const AssessmentGuidelinesPage = lazy(() => import('../pages/Student/AssessmentGuidelinesPage'));
const SecureAssessmentPage = lazy(() => import('../pages/Student/SecureAssessmentPage'));
const AssessmentResultPage = lazy(() => import('../pages/Student/AssessmentResultPage'));
const StudentCodeReviewsPage = lazy(() => import('../pages/Student/StudentCodeReviewsPage'));

// Assessment pages - Instructor
const ManageAssessmentsPage = lazy(() => import('../pages/Instructor/ManageAssessmentsPage'));
const CreateAssessmentPage = lazy(() => import('../pages/Instructor/CreateAssessmentPage'));
const AssessmentSettingsPage = lazy(() => import('../pages/Instructor/AssessmentSettingsPage'));
const AssessmentConfigurationPage = lazy(() => import('../pages/Instructor/AssessmentConfigurationPage'));
const ExamSecuritySettingsPage = lazy(() => import('../pages/Instructor/ExamSecuritySettingsPage'));
const ManageAssessmentQuestionsPage = lazy(() => import('../pages/Instructor/ManageAssessmentQuestionsPage'));
const AssessmentResultsPage = lazy(() => import('../pages/Instructor/AssessmentResultsPage'));
const AssessmentReportPage = lazy(() => import('../pages/Instructor/AssessmentReportPage'));
const ReviewSubmissionsPage = lazy(() => import('../pages/Instructor/ReviewSubmissionsPage'));

// Proctoring pages
const ProctoringSetupPage = lazy(() => import('../pages/Student/ProctoringSetupPage'));
const InstructorMonitorDashboard = lazy(() => import('../pages/Instructor/InstructorMonitorDashboard'));
const LiveMonitoringHub = lazy(() => import('../pages/Instructor/LiveMonitoringHub'));
const AssessmentAttendancesPage = lazy(() => import('../pages/Instructor/monitoring/AssessmentAttendancesPage'));
const ReattemptOverridePage = lazy(() => import('../pages/Instructor/monitoring/ReattemptOverridePage'));
const ViolationLogsPage = lazy(() => import('../pages/Instructor/monitoring/ViolationLogsPage'));
const StudentsReportPage = lazy(() => import('../pages/Instructor/monitoring/StudentsReportPage'));
const SlotBookedStudentsPage = lazy(() => import('../pages/Instructor/monitoring/SlotBookedStudentsPage'));

// Admin pages
const AdminLayout = lazy(() => import('../features/admin/AdminLayout'));
const AdminDashboard = lazy(() => import('../pages/Admin/AdminDashboard'));
const UserManagementPage = lazy(() => import('../pages/Admin/UserManagementPage'));
const AdminCourseListPage = lazy(() => import('../pages/Admin/AdminCourseListPage'));
const AdminCourseDetailPage = lazy(() => import('../pages/Admin/AdminCourseDetailPage'));
const AdminLevelDetailPage = lazy(() => import('../pages/Admin/AdminLevelDetailPage'));
const AdminLevelLearningPage = lazy(() => import('../pages/Admin/AdminLevelLearningPage'));
const AdminLevelQuizPage = lazy(() => import('../pages/Admin/AdminLevelQuizPage'));
const AdminLevelAssessmentPage = lazy(() => import('../pages/Admin/AdminLevelAssessmentPage'));
const StudentManagementPage = lazy(() => import('../pages/Admin/StudentManagementPage'));
const SystemSettingsPage = lazy(() => import('../pages/Admin/SystemSettingsPage'));
const AssessmentCategoriesPage = lazy(() => import('../pages/Admin/AssessmentCategoriesPage'));
const AdminVenuesPage = lazy(() => import('../pages/Admin/AdminVenuesPage'));
const AdminBookingSlotsPage = lazy(() => import('../pages/Admin/AdminBookingSlotsPage'));
const AdminBookingsPage = lazy(() => import('../pages/Admin/AdminBookingsPage'));
const ProfilePage = lazy(() => import('../pages/ProfilePage'));

function RouteFallback() {
  return (
    <div className="flex min-h-[60vh] items-center justify-center">
      <LoadingSpinner />
    </div>
  );
}

/** Redirects legacy level-specific routes to the new course manage page with levelId in the query */
function LevelManageRedirect() {
  const { courseId, levelId } = useParams();
  return <Navigate to={`/instructor/courses/${courseId}/manage?levelId=${levelId}`} replace />;
}

export default function AppRoutes() {
  return (
    <Suspense fallback={<RouteFallback />}>
      <Routes>
        <Route path="/" element={<Navigate to="/login" replace />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/register" element={<RegisterPage />} />

        {/* Admin routes – only ADMIN role */}
        <Route element={<ProtectedRoute allowedRoles="ADMIN" />}>
          <Route path="/admin" element={<AdminLayout />}>
            <Route index element={<Navigate to="dashboard" replace />} />
            <Route path="dashboard" element={<AdminDashboard />} />
            <Route path="users" element={<UserManagementPage />} />
            <Route path="courses" element={<AdminCourseListPage />} />
            <Route path="courses/:courseId" element={<AdminCourseDetailPage />} />
            <Route path="courses/:courseId/levels/:levelId" element={<AdminLevelDetailPage />} />
            <Route path="courses/:courseId/levels/:levelId/learning" element={<AdminLevelLearningPage />} />
            <Route path="courses/:courseId/levels/:levelId/quiz" element={<AdminLevelQuizPage />} />
            <Route path="courses/:courseId/levels/:levelId/assessment" element={<AdminLevelAssessmentPage />} />
            <Route path="assessment-categories" element={<AssessmentCategoriesPage />} />
            <Route path="booking-slots" element={<AdminBookingSlotsPage />} />
            <Route path="bookings" element={<AdminBookingsPage />} />
            <Route path="venues" element={<AdminVenuesPage />} />
            <Route path="student-management" element={<StudentManagementPage />} />
            <Route path="student-management/:studentId" element={<StudentManagementPage />} />
            <Route path="student-management/:studentId/courses/:courseId" element={<StudentManagementPage />} />
            {/* Legacy route redirect */}
            <Route path="enrollments" element={<Navigate to="/admin/student-management" replace />} />
            <Route path="settings" element={<SystemSettingsPage />} />
            <Route path="profile" element={<ProfilePage />} />
            {/* Legacy route redirect */}
            <Route path="courses-assessments" element={<Navigate to="/admin/courses" replace />} />

            {/* Admin equivalents of the instructor's section-wise results and student
                report. Declared under the admin layout so an admin opens them in the
                admin chrome instead of being bounced into /instructor/... (which the
                outer INSTRUCTOR-only gate would reject, redirecting to the instructor's
                own dashboard). Same pages, same backend authorization — only the shell
                and the URL differ, so each role links to a path it actually owns. */}
            <Route path="assessments/:assessmentId/results" element={<AssessmentResultsPage />} />
            <Route path="assessments/:assessmentId/report/:userId" element={<AssessmentReportPage />} />
          </Route>
        </Route>

        {/* Student routes – only STUDENT role */}
        <Route element={<ProtectedRoute allowedRoles="STUDENT" />}>
          <Route path="/student" element={<StudentLayout />}>
            <Route index element={<Navigate to="courses" replace />} />
            <Route path="dashboard" element={<Navigate to="/student/courses" replace />} />
            <Route path="courses" element={<CourseListPage />} />
            <Route path="my-courses" element={<StudentMyCoursesPage />} />
            <Route path="assessment/:assessmentId/result" element={<AssessmentResultPage />} />
            <Route path="profile" element={<ProfilePage />} />
            {/* Course & level routes — inside layout for sidebar */}
            <Route path="courses/:courseId" element={<CourseOverviewPage />} />
            <Route path="courses/:courseId/levels/:levelId/quiz" element={<LevelQuizPage />} />
            <Route path="courses/:courseId/levels/:levelId/assessment" element={<Navigate to="/student/courses" replace />} />
            {/* Alias routes for My Courses to keep sidebar active */}
            <Route path="my-courses/:courseId" element={<CourseOverviewPage />} />
            <Route path="my-courses/:courseId/levels/:levelId/quiz" element={<LevelQuizPage />} />
            <Route path="my-courses/:courseId/levels/:levelId/assessment" element={<Navigate to="/student/my-courses" replace />} />
            {/* Course player (Learning Phase) — inside layout so main sidebar displays */}
            <Route path="courses/:courseId/learn" element={<CoursePlayerPage />} />
            <Route path="my-courses/:courseId/learn" element={<CoursePlayerPage />} />
            {/* Code Review Routes */}
            <Route path="code-reviews" element={<StudentCodeReviewsPage />} />
            <Route path="code-reviews/:reviewId" element={<StudentCodeReviewsPage />} />
            {/* Practice Mode Start Page */}
            <Route path="practice" element={<PracticeStartPage />} />
          </Route>
          {/* Full-screen pages — NO sidebar (intentionally immersive) */}
          <Route path="/student/quiz/:quizId" element={<LevelQuizPage />} />
          <Route path="/student/assessment/:assessmentId/guidelines" element={<AssessmentGuidelinesPage />} />
          <Route path="/student/assessment/:assessmentId/proctoring" element={<ProctoringSetupPage />} />
          <Route path="/student/assessment/:assessmentId/exam" element={<SecureAssessmentPage />} />
          <Route path="/student/practice/java" element={<PracticePage />} />
          <Route path="/student/practice/java/:problemId" element={<PracticePage />} />
          <Route path="/student/practice/:language" element={<PracticePage />} />
          <Route path="/student/practice/:language/:problemId" element={<PracticePage />} />
        </Route>

        {/* Instructor routes – INSTRUCTOR role */}
        <Route element={<ProtectedRoute allowedRoles="INSTRUCTOR" />}>
          <Route path="/instructor" element={<InstructorLayout />}>
            <Route index element={<Navigate to="dashboard" replace />} />
            <Route path="dashboard" element={<InstructorDashboard />} />
            <Route path="courses" element={<MyCoursesPage />} />
            <Route path="courses/:courseId" element={<InstructorCourseDetailPage />} />
            <Route path="courses/:courseId/manage" element={<CourseManagerPage />} />
            <Route path="courses/:courseId/levels/:levelId" element={<InstructorLevelDetailPage />} />
            {/* Legacy level-specific routes redirect to course manage page */}
            <Route path="courses/:courseId/levels/:levelId/learning" element={<LevelManageRedirect />} />
            <Route path="courses/:courseId/levels/:levelId/quiz" element={<LevelManageRedirect />} />
            <Route path="courses/:courseId/levels/:levelId/assessment" element={<LevelManageRedirect />} />
            <Route path="edit-course/:courseId" element={<EditCoursePage />} />
            <Route path="practice" element={<PracticeProblemsPage />} />
            <Route path="assessments" element={<ManageAssessmentsPage />} />
            <Route path="assessments/create" element={<CreateAssessmentPage />} />
            <Route path="assessments/:assessmentId/settings" element={<AssessmentSettingsPage />} />
            <Route path="assessments/:assessmentId/configure" element={<AssessmentConfigurationPage />} />
            <Route path="assessments/:assessmentId/security" element={<ExamSecuritySettingsPage />} />
            <Route path="assessments/:assessmentId/questions" element={<ManageAssessmentQuestionsPage />} />
            {/* Roll-call attendance lives under Live Monitoring → Assessment Attendances
                (monitoring/attendances), where an instructor already goes to start a
                cohort. There is no second, per-assessment attendance route: two entrances to
                one authoritative record is how the two drift apart. */}
            <Route path="assessments/reviews" element={<ReviewSubmissionsPage />} />
            <Route path="code-reviews" element={<ReviewSubmissionsPage />} />
            <Route path="code-reviews/:reviewId" element={<ReviewSubmissionsPage />} />
            <Route path="monitoring" element={<LiveMonitoringHub />} />
            <Route path="monitoring/streams" element={<InstructorMonitorDashboard />} />
            <Route path="monitoring/attendances" element={<AssessmentAttendancesPage />} />
            <Route path="monitoring/reattempt" element={<ReattemptOverridePage />} />
            <Route path="monitoring/logs" element={<ViolationLogsPage />} />
            <Route path="monitoring/students" element={<StudentsReportPage />} />
            <Route path="monitoring/slot-booked-students" element={<SlotBookedStudentsPage />} />
            <Route path="monitoring/:assessmentId" element={<InstructorMonitorDashboard />} />
            <Route path="profile" element={<ProfilePage />} />

            {/* Section-wise results + per-student report. Declared INSIDE the
                path="/instructor" element above, so they resolve to
                /instructor/assessments/:id/results and /instructor/assessments/:id/report/:userId
                — the exact URLs the Manage Assessments "Results" button and every report
                link navigate to.

                They previously sat OUTSIDE that element as a sibling. A sibling route
                cannot extend a sibling's path, so these two resolved to
                /assessments/:id/results instead, matched nothing, fell through to the
                catch-all and were rewritten to /login — which is exactly the reported
                symptom: clicking "Result" in Instructor Assessment Management dumped the
                instructor on the login screen. Same for the admin, who is additionally
                rejected by the outer INSTRUCTOR-only gate, so admin-scoped copies of these
                routes are declared under /admin below. */}
            <Route path="assessments/:assessmentId/results" element={<AssessmentResultsPage />} />
            <Route path="assessments/:assessmentId/report/:userId" element={<AssessmentReportPage />} />
          </Route>
        </Route>

        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    </Suspense>
  );
}
