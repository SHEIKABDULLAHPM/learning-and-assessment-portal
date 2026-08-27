import { Suspense, lazy } from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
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
const StudentDashboard = lazy(() => import('../pages/Student/StudentDashboard'));
const CourseListPage = lazy(() => import('../pages/Student/CourseListPage'));
const CoursePlayerPage = lazy(() => import('../pages/Student/CoursePlayerPage'));
const InstructorLayout = lazy(() => import('../features/instructor/InstructorLayout'));
const InstructorDashboard = lazy(() => import('../pages/Instructor/InstructorDashboard'));
const MyCoursesPage = lazy(() => import('../pages/Instructor/MyCoursesPage'));
const CourseManagerPage = lazy(() => import('../pages/Instructor/CourseManagerPage'));
const EditCoursePage = lazy(() => import('../pages/Instructor/EditCoursePage'));
const StudentQuizPage = lazy(() => import('../pages/Student/StudentQuizPage'));
const PracticePage = lazy(() => import('../pages/Student/PracticePage'));
const PracticeProblemsPage = lazy(() => import('../pages/Instructor/PracticeProblemsPage'));

// Assessment pages - Student
const AssessmentSlotsPage = lazy(() => import('../pages/Student/AssessmentSlotsPage'));
const AssessmentGuidelinesPage = lazy(() => import('../pages/Student/AssessmentGuidelinesPage'));
const SecureAssessmentPage = lazy(() => import('../pages/Student/SecureAssessmentPage'));
const AssessmentResultPage = lazy(() => import('../pages/Student/AssessmentResultPage'));
const MyResultsPage = lazy(() => import('../pages/Student/MyResultsPage'));

// Assessment pages - Instructor
const ManageAssessmentsPage = lazy(() => import('../pages/Instructor/ManageAssessmentsPage'));
const CreateAssessmentPage = lazy(() => import('../pages/Instructor/CreateAssessmentPage'));
const AssessmentSettingsPage = lazy(() => import('../pages/Instructor/AssessmentSettingsPage'));
const AssessmentConfigurationPage = lazy(() => import('../pages/Instructor/AssessmentConfigurationPage'));
const ExamSecuritySettingsPage = lazy(() => import('../pages/Instructor/ExamSecuritySettingsPage'));
const ManageAssessmentQuestionsPage = lazy(() => import('../pages/Instructor/ManageAssessmentQuestionsPage'));
const StudentAllocationsPage = lazy(() => import('../pages/Instructor/StudentAllocationsPage'));
const AssessmentResultsPage = lazy(() => import('../pages/Instructor/AssessmentResultsPage'));
const AssessmentReportPage = lazy(() => import('../pages/Instructor/AssessmentReportPage'));
const ReviewSubmissionsPage = lazy(() => import('../pages/Instructor/ReviewSubmissionsPage'));

// Proctoring pages
const ProctoringSetupPage = lazy(() => import('../pages/Student/ProctoringSetupPage'));
const InstructorMonitorDashboard = lazy(() => import('../pages/Instructor/InstructorMonitorDashboard'));

// Admin pages
const AdminLayout = lazy(() => import('../features/admin/AdminLayout'));
const AdminDashboard = lazy(() => import('../pages/Admin/AdminDashboard'));
const UserManagementPage = lazy(() => import('../pages/Admin/UserManagementPage'));
const CourseAndAssessmentPage = lazy(() => import('../pages/Admin/CourseAndAssessmentPage'));
const EnrollmentManagementPage = lazy(() => import('../pages/Admin/EnrollmentManagementPage'));
const SystemSettingsPage = lazy(() => import('../pages/Admin/SystemSettingsPage'));
const AssessmentCategoriesPage = lazy(() => import('../pages/Admin/AssessmentCategoriesPage'));
const ProfilePage = lazy(() => import('../pages/ProfilePage'));

function RouteFallback() {
  return (
    <div className="flex min-h-[60vh] items-center justify-center">
      <LoadingSpinner />
    </div>
  );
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
            <Route path="courses-assessments" element={<CourseAndAssessmentPage />} />
            <Route path="assessment-categories" element={<AssessmentCategoriesPage />} />
            <Route path="enrollments" element={<EnrollmentManagementPage />} />
            <Route path="settings" element={<SystemSettingsPage />} />
            <Route path="profile" element={<ProfilePage />} />
          </Route>
        </Route>

        {/* Student routes – only STUDENT role */}
        <Route element={<ProtectedRoute allowedRoles="STUDENT" />}>
          <Route path="/student" element={<StudentLayout />}>
            <Route index element={<Navigate to="dashboard" replace />} />
            <Route path="dashboard" element={<StudentDashboard />} />
            <Route path="courses" element={<CourseListPage />} />
            <Route path="assessments" element={<AssessmentSlotsPage />} />
            <Route path="my-results" element={<MyResultsPage />} />
            <Route path="assessment/:assessmentId/result" element={<AssessmentResultPage />} />
            <Route path="profile" element={<ProfilePage />} />
          </Route>
          {/* CoursePlayerPage uses its own full-screen layout */}
          <Route path="/student/courses/:courseId/learn" element={<CoursePlayerPage />} />
          {/* Student Quiz Page – full-screen quiz experience */}
          <Route path="/student/courses/:courseId/modules/:moduleId/quiz" element={<StudentQuizPage />} />
          {/* Practice – standalone full-screen coding practice */}
          <Route path="/student/practice" element={<PracticePage />} />
          {/* Assessment – guidelines page */}
          <Route path="/student/assessment/:assessmentId/guidelines" element={<AssessmentGuidelinesPage />} />
          {/* Assessment – secure exam (full-screen) */}
          <Route path="/student/assessment/:assessmentId/exam" element={<SecureAssessmentPage />} />
          {/* Proctoring – setup page before exam */}
          <Route path="/student/assessment/:assessmentId/proctoring" element={<ProctoringSetupPage />} />
        </Route>

        {/* Instructor routes – INSTRUCTOR role */}
        <Route element={<ProtectedRoute allowedRoles="INSTRUCTOR" />}>
          <Route path="/instructor" element={<InstructorLayout />}>
            <Route index element={<Navigate to="dashboard" replace />} />
            <Route path="dashboard" element={<InstructorDashboard />} />
            <Route path="courses" element={<MyCoursesPage />} />
            <Route path="courses/:courseId" element={<CourseManagerPage />} />
            <Route path="edit-course/:courseId" element={<EditCoursePage />} />
            <Route path="practice" element={<PracticeProblemsPage />} />
            <Route path="assessments" element={<ManageAssessmentsPage />} />
            <Route path="assessments/create" element={<CreateAssessmentPage />} />
            <Route path="assessments/:assessmentId/settings" element={<AssessmentSettingsPage />} />
            <Route path="assessments/:assessmentId/configure" element={<AssessmentConfigurationPage />} />
            <Route path="assessments/:assessmentId/security" element={<ExamSecuritySettingsPage />} />
            <Route path="assessments/:assessmentId/questions" element={<ManageAssessmentQuestionsPage />} />
            <Route path="assessments/:assessmentId/students" element={<StudentAllocationsPage />} />
            <Route path="assessments/:assessmentId/results" element={<AssessmentResultsPage />} />
            <Route path="assessments/:assessmentId/report/:userId" element={<AssessmentReportPage />} />
            <Route path="assessments/reviews" element={<ReviewSubmissionsPage />} />
            <Route path="monitoring" element={<InstructorMonitorDashboard />} />
            <Route path="monitoring/:assessmentId" element={<InstructorMonitorDashboard />} />
            <Route path="profile" element={<ProfilePage />} />
          </Route>
        </Route>

        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    </Suspense>
  );
}
