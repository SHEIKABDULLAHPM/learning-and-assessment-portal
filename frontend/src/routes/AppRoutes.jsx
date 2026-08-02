import { Routes, Route, Navigate } from 'react-router-dom';
import LoginPage from '../pages/Auth/LoginPage';
import InstructorLoginPage from '../pages/Auth/InstructorLoginPage';
import FacultyLoginPage from '../pages/Auth/FacultyLoginPage';
import RegisterPage from '../pages/Auth/RegisterPage';
import StudentLayout from '../features/student/StudentLayout';
import StudentDashboard from '../pages/Student/StudentDashboard';
import CourseListPage from '../pages/Student/CourseListPage';
import CoursePlayerPage from '../pages/Student/CoursePlayerPage';
import InstructorLayout from '../features/instructor/InstructorLayout';
import InstructorDashboard from '../pages/Instructor/InstructorDashboard';
import MyCoursesPage from '../pages/Instructor/MyCoursesPage';
import CourseManagerPage from '../pages/Instructor/CourseManagerPage';
import EditCoursePage from '../pages/Instructor/EditCoursePage';
import StudentQuizPage from '../pages/Student/StudentQuizPage';
import PracticePage from '../pages/Student/PracticePage';
import PracticeProblemsPage from '../pages/Instructor/PracticeProblemsPage';
import ProtectedRoute from '../components/common/ProtectedRoute';

// Assessment pages - Student
import AssessmentSlotsPage from '../pages/Student/AssessmentSlotsPage';
import AssessmentGuidelinesPage from '../pages/Student/AssessmentGuidelinesPage';
import SecureAssessmentPage from '../pages/Student/SecureAssessmentPage';
import AssessmentResultPage from '../pages/Student/AssessmentResultPage';

// Assessment pages - Instructor
import ManageAssessmentsPage from '../pages/Instructor/ManageAssessmentsPage';
import CreateAssessmentPage from '../pages/Instructor/CreateAssessmentPage';
import AssessmentSettingsPage from '../pages/Instructor/AssessmentSettingsPage';
import ExamSecuritySettingsPage from '../pages/Instructor/ExamSecuritySettingsPage';
import ManageAssessmentQuestionsPage from '../pages/Instructor/ManageAssessmentQuestionsPage';
import StudentAllocationsPage from '../pages/Instructor/StudentAllocationsPage';
import AssessmentResultsPage from '../pages/Instructor/AssessmentResultsPage';
import AssessmentReportPage from '../pages/Instructor/AssessmentReportPage';
import ReviewSubmissionsPage from '../pages/Instructor/ReviewSubmissionsPage';

// Proctoring pages
import ProctoringSetupPage from '../pages/Student/ProctoringSetupPage';
import InstructorMonitorDashboard from '../pages/Instructor/InstructorMonitorDashboard';

// Admin pages
import AdminLayout from '../features/admin/AdminLayout';
import AdminDashboard from '../pages/Admin/AdminDashboard';
import UserManagementPage from '../pages/Admin/UserManagementPage';
import CourseAndAssessmentPage from '../pages/Admin/CourseAndAssessmentPage';
import EnrollmentManagementPage from '../pages/Admin/EnrollmentManagementPage';
import SystemSettingsPage from '../pages/Admin/SystemSettingsPage';
import ProfilePage from '../pages/ProfilePage';

export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<Navigate to="/login" replace />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/instructor/login" element={<InstructorLoginPage />} />
      <Route path="/faculty/login" element={<FacultyLoginPage />} />
      <Route path="/register" element={<RegisterPage />} />

      {/* Admin routes – only ADMIN role */}
      <Route element={<ProtectedRoute allowedRoles="ADMIN" />}>
        <Route path="/admin" element={<AdminLayout />}>
          <Route index element={<Navigate to="dashboard" replace />} />
          <Route path="dashboard" element={<AdminDashboard />} />
          <Route path="users" element={<UserManagementPage />} />
          <Route path="courses-assessments" element={<CourseAndAssessmentPage />} />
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
  );
}
