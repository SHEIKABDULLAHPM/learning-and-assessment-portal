import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  ClipboardCheck, ChevronRight,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Badge from '../../components/ui/Badge';
import { getAdminCourse, getCourseLevels } from '../../features/admin/adminService';
import api from '../../lib/axios';

const ASSESSMENT_STATUS_CONFIG = {
  DRAFT: { variant: 'gray', label: 'Draft' },
  VALIDATED: { variant: 'gray', label: 'Validated' },
  PUBLISHED: { variant: 'green', label: 'Published' },
  SCHEDULED: { variant: 'blue', label: 'Scheduled' },
  OPEN: { variant: 'blue', label: 'Open' },
  IN_PROGRESS: { variant: 'yellow', label: 'In Progress' },
  CLOSED: { variant: 'orange', label: 'Closed' },
  COMPLETED: { variant: 'green', label: 'Completed' },
  CANCELLED: { variant: 'red', label: 'Cancelled' },
};

export default function AdminLevelAssessmentPage() {
  const { courseId, levelId } = useParams();

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['admin-course', courseId],
    queryFn: () => getAdminCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['admin-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['admin-level-assessment', levelId],
    queryFn: async () => {
      try {
        const res = await api.get(`/assessments/by-level/${levelId}`);
        return res.data;
      } catch {
        // Fallback: try to find from all assessments
        try {
          const allRes = await api.get('/assessments');
          const assessments = allRes.data || [];
          return assessments.find((a) => a.level?.levelId === Number(levelId)) || null;
        } catch {
          return null;
        }
      }
    },
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  if (loadingCourse || loadingLevels || loadingAssessment) return <LoadingSpinner message="Loading assessment..." className="h-64" />;
  if (!course || !level) return <div className="p-8 text-center text-red-500">Level not found.</div>;

  const statusConfig = assessment
    ? ASSESSMENT_STATUS_CONFIG[assessment.status] || ASSESSMENT_STATUS_CONFIG.DRAFT
    : null;

  return (
    <div>
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/admin/courses" className="hover:text-indigo-600 transition-colors">Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/admin/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
          {course.title}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/admin/courses/${courseId}/levels/${levelId}`} className="hover:text-indigo-600 transition-colors">
          Level {level.levelNumber}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Assessment</span>
      </div>

      <PageHeader
        title={`Level ${level.levelNumber} — Assessment`}
        subtitle={`Assessment configuration for "${level.title}"`}
        backTo={`/admin/courses/${courseId}/levels/${levelId}`}
        backLabel="Back to Level"
        icon={ClipboardCheck}
      />

      {/* Assessment Settings Summary */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
        <h2 className="text-base font-semibold text-gray-900 mb-4">Assessment Settings</h2>
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">{level.passMarks}%</p>
            <p className="text-xs text-gray-500 mt-0.5">Pass Marks</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">{level.attemptLimit ?? '∞'}</p>
            <p className="text-xs text-gray-500 mt-0.5">Max Attempts</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">
              {level.requiresApproval ? 'Yes' : 'No'}
            </p>
            <p className="text-xs text-gray-500 mt-0.5">Requires Approval</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">
              {assessment ? (assessment.durationMinutes || '—') + ' min' : '—'}
            </p>
            <p className="text-xs text-gray-500 mt-0.5">Duration</p>
          </div>
        </div>
      </div>

      {/* Assessment Details */}
      {assessment ? (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <div className="flex items-center justify-between">
              <div>
                <h2 className="text-base font-semibold text-gray-900">{assessment.title}</h2>
                {assessment.description && (
                  <p className="text-xs text-gray-500 mt-0.5">{assessment.description}</p>
                )}
              </div>
              <Badge variant={statusConfig?.variant || 'gray'}>{statusConfig?.label || assessment.status}</Badge>
            </div>
          </div>
          <div className="p-6">
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-4">
              <div>
                <p className="text-xs text-gray-500">Category</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.category?.name || '—'}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Type</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.type?.name || '—'}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Instructor</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.instructor?.fullName || 'Unassigned'}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Total Slots</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.totalSlots ?? '—'}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Booked Slots</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.bookedSlots ?? 0}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Questions</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.questions?.length || 0}
                </p>
              </div>
              {assessment.negativeMarking > 0 && (
                <div>
                  <p className="text-xs text-gray-500">Negative Marking</p>
                  <p className="text-sm font-medium text-amber-600 mt-0.5">
                    {assessment.negativeMarking}%
                  </p>
                </div>
              )}
              {assessment.questionCount && (
                <div>
                  <p className="text-xs text-gray-500">Questions per Attempt</p>
                  <p className="text-sm font-medium text-gray-900 mt-0.5">
                    {assessment.questionCount}
                  </p>
                </div>
              )}
            </div>
          </div>
        </div>
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <ClipboardCheck className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No assessment linked to this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Assessments are created and configured by the assigned instructor through the Instructor workspace.
            The admin configures the level settings that govern assessment behavior.
          </p>
        </div>
      )}

      {/* Info Banner */}
      <div className="mt-6 bg-emerald-50 border border-emerald-100 rounded-xl p-4">
        <p className="text-sm text-emerald-800">
          <strong>Note:</strong> Assessment creation, question management, slot configuration, and monitoring
          are handled by the assigned instructor. Admin controls the level-level settings (pass marks, attempt limits,
          approval requirements) and instructor assignment.
        </p>
      </div>
    </div>
  );
}
