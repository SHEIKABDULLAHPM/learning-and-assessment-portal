import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  ClipboardCheck, ChevronRight, Settings, Upload, Users, FileText,
  Shield, Code2, Calendar, Clock, BarChart3,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { getCourse, getCourseLevels, ensureAssessmentForCourse } from '../../features/instructor/instructorService';
import { ASSESSMENT_STATUS } from '../../features/assessment/assessmentService';

const assessmentTabs = [
  { key: 'overview', label: 'Overview', icon: BarChart3 },
  { key: 'questions', label: 'Questions', icon: Upload },
  { key: 'settings', label: 'Settings', icon: Settings },
  { key: 'security', label: 'Security', icon: Shield },
  { key: 'students', label: 'Students', icon: Users },
  { key: 'results', label: 'Results', icon: FileText },
];

export default function InstructorLevelAssessmentPage() {
  const { courseId, levelId } = useParams();
  const [activeTab, setActiveTab] = useState('overview');

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['instructor-course', courseId],
    queryFn: () => getCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['instructor-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  // Try to get assessment for this course
  const { data: assessment, isLoading: loadingAssessment, refetch: refetchAssessment } = useQuery({
    queryKey: ['instructor-assessment-by-course', courseId],
    queryFn: async () => {
      try {
        const res = await import('../../lib/axios').then((mod) =>
          mod.default.get(`/assessments/by-course/${courseId}`).then((r) => r.data)
        );
        return res;
      } catch {
        return null;
      }
    },
  });

  // Auto-create assessment if none exists
  const [creatingAssessment, setCreatingAssessment] = useState(false);

  const handleEnsureAssessment = async () => {
    setCreatingAssessment(true);
    try {
      await ensureAssessmentForCourse(courseId);
      refetchAssessment();
      toast.success('Assessment created');
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to create assessment');
    } finally {
      setCreatingAssessment(false);
    }
  };

  if (loadingCourse || loadingLevels) return <LoadingSpinner message="Loading assessment..." className="h-64" />;
  if (!course || !level) return <div className="p-8 text-center text-red-500">Level not found.</div>;

  const assessmentId = assessment?.assessmentId;

  return (
    <div>
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/instructor/courses" className="hover:text-indigo-600 transition-colors">My Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/instructor/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
          {course.title}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/instructor/courses/${courseId}/levels/${levelId}`} className="hover:text-indigo-600 transition-colors">
          Level {level.levelNumber}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Assessment</span>
      </div>

      <PageHeader
        title={`Level ${level.levelNumber} — Assessment`}
        subtitle={`Assessment management for "${level.title}"`}
        backTo={`/instructor/courses/${courseId}/levels/${levelId}`}
        backLabel="Back to Level"
        icon={ClipboardCheck}
      />

      {/* Assessment Status / Setup */}
      {!assessment && !loadingAssessment && (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center mb-6">
          <ClipboardCheck className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No assessment configured</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Create an assessment for this course to start managing questions, slots, and results.
          </p>
          <Button
            className="mt-4"
            onClick={handleEnsureAssessment}
            loading={creatingAssessment}
          >
            Create Assessment
          </Button>
        </div>
      )}

      {assessment && (
        <>
          {/* Assessment Info Bar */}
          <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-4 mb-6">
            <div className="flex flex-wrap items-center gap-4">
              <div className="flex items-center gap-2">
                <h3 className="text-sm font-semibold text-gray-900">{assessment.title}</h3>
                <Badge variant={
                  assessment.status === 'SCHEDULED' ? 'blue' :
                  assessment.status === 'COMPLETED' ? 'green' :
                  assessment.status === 'IN_PROGRESS' ? 'yellow' :
                  assessment.status === 'DRAFT' ? 'gray' : 'gray'
                }>
                  {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
                </Badge>
              </div>
              {assessment.category && (
                <Badge variant="blue">{assessment.category.name}</Badge>
              )}
              {assessment.type && (
                <Badge variant="indigo">{assessment.type.name}</Badge>
              )}
              {assessment.scheduledAt && (
                <span className="text-xs text-gray-500 flex items-center gap-1">
                  <Calendar className="h-3 w-3" />
                  {new Date(assessment.scheduledAt).toLocaleDateString()}
                </span>
              )}
              {assessment.durationMinutes && (
                <span className="text-xs text-gray-500 flex items-center gap-1">
                  <Clock className="h-3 w-3" />
                  {assessment.durationMinutes} min
                </span>
              )}
              <span className="text-xs text-gray-500 flex items-center gap-1">
                <Code2 className="h-3 w-3" />
                {assessment.questions?.length || 0} questions
              </span>
            </div>
          </div>

          {/* Tabs */}
          <div className="flex items-center gap-1 mb-6 overflow-x-auto pb-1">
            {assessmentTabs.map((tab) => {
              const Icon = tab.icon;
              return (
                <button
                  key={tab.key}
                  onClick={() => setActiveTab(tab.key)}
                  className={`flex items-center gap-1.5 px-4 py-2 text-sm font-medium rounded-xl transition-colors whitespace-nowrap ${
                    activeTab === tab.key
                      ? 'bg-indigo-50 text-indigo-700 border border-indigo-200'
                      : 'text-gray-500 hover:text-gray-700 hover:bg-gray-50 border border-transparent'
                  }`}
                >
                  <Icon className="h-4 w-4" />
                  {tab.label}
                </button>
              );
            })}
          </div>

          {/* Tab Content */}
          {activeTab === 'overview' && (
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 mb-6">
              <div className="bg-white rounded-xl border border-gray-200 p-4 text-center">
                <p className="text-lg font-bold text-gray-900">{assessment.questions?.length || 0}</p>
                <p className="text-xs text-gray-500">Questions</p>
              </div>
              <div className="bg-white rounded-xl border border-gray-200 p-4 text-center">
                <p className="text-lg font-bold text-gray-900">{assessment.durationMinutes || '—'}</p>
                <p className="text-xs text-gray-500">Duration (min)</p>
              </div>
              <div className="bg-white rounded-xl border border-gray-200 p-4 text-center">
                <p className="text-lg font-bold text-gray-900">{assessment.totalSlots || '—'}</p>
                <p className="text-xs text-gray-500">Total Slots</p>
              </div>
              <div className="bg-white rounded-xl border border-gray-200 p-4 text-center">
                <p className="text-lg font-bold text-gray-900">{assessment.bookedSlots || 0}</p>
                <p className="text-xs text-gray-500">Booked</p>
              </div>
            </div>
          )}

          {activeTab === 'questions' && assessmentId && (
            <Link
              to={`/instructor/assessments/${assessmentId}/questions`}
              className="block bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
            >
              <div className="flex items-center gap-3">
                <div className="h-10 w-10 rounded-xl bg-emerald-50 flex items-center justify-center">
                  <Upload className="h-5 w-5 text-emerald-600" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-gray-900">Manage Questions</h3>
                  <p className="text-xs text-gray-500">Add, edit, import, and organize assessment questions</p>
                </div>
                <ChevronRight className="h-5 w-5 text-gray-300 ml-auto" />
              </div>
            </Link>
          )}

          {activeTab === 'settings' && assessmentId && (
            <Link
              to={`/instructor/assessments/${assessmentId}/settings`}
              className="block bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
            >
              <div className="flex items-center gap-3">
                <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center">
                  <Settings className="h-5 w-5 text-indigo-600" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-gray-900">Assessment Settings</h3>
                  <p className="text-xs text-gray-500">Configure schedule, duration, scoring, and result visibility</p>
                </div>
                <ChevronRight className="h-5 w-5 text-gray-300 ml-auto" />
              </div>
            </Link>
          )}

          {activeTab === 'security' && assessmentId && (
            <Link
              to={`/instructor/assessments/${assessmentId}/security`}
              className="block bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
            >
              <div className="flex items-center gap-3">
                <div className="h-10 w-10 rounded-xl bg-violet-50 flex items-center justify-center">
                  <Shield className="h-5 w-5 text-violet-600" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-gray-900">Exam Security</h3>
                  <p className="text-xs text-gray-500">Configure proctoring policy and security settings</p>
                </div>
                <ChevronRight className="h-5 w-5 text-gray-300 ml-auto" />
              </div>
            </Link>
          )}

          {activeTab === 'students' && assessmentId && (
            <Link
              to={`/instructor/assessments/${assessmentId}/students`}
              className="block bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
            >
              <div className="flex items-center gap-3">
                <div className="h-10 w-10 rounded-xl bg-blue-50 flex items-center justify-center">
                  <Users className="h-5 w-5 text-blue-600" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-gray-900">Student Allocations & Bookings</h3>
                  <p className="text-xs text-gray-500">View bookings, manage slots, grant time extensions</p>
                </div>
                <ChevronRight className="h-5 w-5 text-gray-300 ml-auto" />
              </div>
            </Link>
          )}

          {activeTab === 'results' && assessmentId && (
            <Link
              to={`/instructor/assessments/${assessmentId}/results`}
              className="block bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
            >
              <div className="flex items-center gap-3">
                <div className="h-10 w-10 rounded-xl bg-amber-50 flex items-center justify-center">
                  <FileText className="h-5 w-5 text-amber-600" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-gray-900">Assessment Results</h3>
                  <p className="text-xs text-gray-500">View student results, scores, and performance reports</p>
                </div>
                <ChevronRight className="h-5 w-5 text-gray-300 ml-auto" />
              </div>
            </Link>
          )}
        </>
      )}

      {/* Info Banner */}
      <div className="mt-6 bg-emerald-50 border border-emerald-100 rounded-xl p-4">
        <p className="text-sm text-emerald-800">
          <strong>Note:</strong> Assessment configuration, question management, slot scheduling, student bookings,
          monitoring, and result management are handled through the existing assessment management pages.
          This page provides a contextual entry point from the level-wise structure.
        </p>
      </div>
    </div>
  );
}
