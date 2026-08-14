import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Calendar, Clock, MapPin, Users, Trash2, Search, Code2, Eye, BookOpen, Settings, FileText, Upload, Shield,
  Layers, Tag,
} from 'lucide-react';
import {
  getMyAssessments, deleteAssessment, ensureAssessmentForCourse,
  ASSESSMENT_STATUS,
} from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import PageHeader from '../../components/common/PageHeader';
import Badge from '../../components/ui/Badge';
import { cn } from '../../lib/utils';
import toast from 'react-hot-toast';

const actionButtons = [
  { key: 'questions', label: 'Questions', icon: Upload, classes: 'text-emerald-700 bg-emerald-50 hover:bg-emerald-100 border-emerald-100' },
  { key: 'settings', label: 'Settings', icon: Settings, classes: 'text-gray-600 bg-gray-100 hover:bg-gray-200 border-gray-200' },
  { key: 'security', label: 'Security', icon: Shield, classes: 'text-indigo-700 bg-indigo-50 hover:bg-indigo-100 border-indigo-100' },
  { key: 'students', label: 'Students', icon: Eye, classes: 'text-blue-600 bg-blue-50 hover:bg-blue-100 border-blue-100' },
  { key: 'results', label: 'Results', icon: FileText, classes: 'text-violet-600 bg-violet-50 hover:bg-violet-100 border-violet-100' },
];

export default function ManageAssessmentsPage() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [search, setSearch] = useState('');
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);

  // Fetch instructor's courses — the primary entities
  const { data: courses = [], isLoading: loadingCourses } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: async () => {
      const res = await api.get('/courses/mine');
      return res.data;
    },
  });

  // Fetch existing assessments to overlay status on course cards
  const { data: assessments = [], isLoading: loadingAssessments } = useQuery({
    queryKey: ['instructor-assessments'],
    queryFn: getMyAssessments,
  });

  const deleteMutation = useMutation({
    mutationFn: (id) => deleteAssessment(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
      queryClient.invalidateQueries({ queryKey: ['instructor-dashboard-stats'] });
      toast.success('Assessment deleted');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Delete failed'),
  });

  // Create a lookup: courseId → assessment
  const assessmentByCourse = {};
  assessments.forEach((a) => {
    if (a.course?.courseId) {
      assessmentByCourse[a.course.courseId] = a;
    }
  });

  const filtered = courses.filter((c) =>
    c.title.toLowerCase().includes(search.toLowerCase())
  );

  // Navigate to assessment sub-page, auto-creating assessment if needed
  const handleAction = async (courseId, path) => {
    let assessment = assessmentByCourse[courseId];
    if (!assessment) {
      try {
        assessment = await ensureAssessmentForCourse(courseId);
        queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
      } catch (err) {
        toast.error(err.response?.data?.message || 'Failed to set up assessment');
        return;
      }
    }
    navigate(`/instructor/assessments/${assessment.assessmentId}/${path}`);
  };

  if (loadingCourses || loadingAssessments) {
    return <LoadingSpinner message="Loading courses..." className="h-64" />;
  }

  return (
    <div className="space-y-6 animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Evaluations"
        icon={Code2}
        title="Assessments"
        subtitle="Manage coding assessments for your courses."
      />

      {/* Search */}
      <div className="relative max-w-md">
        <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
        <input
          type="text"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="w-full pl-10 pr-4 py-2.5 text-sm border border-gray-300 rounded-xl focus:ring-2 focus:ring-indigo-500/30 focus:border-indigo-500 outline-none transition-all bg-white shadow-sm"
          placeholder="Search courses..."
        />
      </div>

      {/* Course List */}
      {filtered.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-2xl border border-dashed border-gray-300">
          <div className="mx-auto h-16 w-16 rounded-2xl bg-indigo-50 flex items-center justify-center mb-4">
            <BookOpen className="h-8 w-8 text-indigo-300" />
          </div>
          <p className="text-gray-500 font-medium">No courses found</p>
          <p className="text-gray-400 text-sm mt-1">
            Courses are assigned to you by an administrator. Manage your courses in{' '}
            <Link to="/instructor/courses" className="text-indigo-600 hover:underline font-medium">
              My Courses
            </Link>{' '}
            to set up assessments.
          </p>
        </div>
      ) : (
        <div className="space-y-4">
          {filtered.map((course) => {
            const assessment = assessmentByCourse[course.courseId];
            const questionCount = assessment?.questions?.length || 0;

            return (
              <div
                key={course.courseId}
                className="bg-white rounded-2xl border border-gray-200 shadow-sm hover:shadow-lg hover:-translate-y-0.5 transition-all duration-300"
              >
                <div className="p-5 space-y-4">
                  {/* Course title & assessment status */}
                  <div className="flex items-start justify-between">
                    <div className="flex-1 min-w-0">
                      <div className="flex items-center gap-3 flex-wrap">
                        <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-indigo-50 to-violet-100 flex items-center justify-center shrink-0">
                          <BookOpen className="h-5 w-5 text-indigo-600" />
                        </div>
                        <h3 className="font-semibold text-gray-900 truncate text-lg">{course.title}</h3>
                        {assessment ? (
                          <Badge variant={
                            assessment.status === 'SCHEDULED' ? 'blue' :
                            assessment.status === 'COMPLETED' ? 'green' :
                            assessment.status === 'IN_PROGRESS' ? 'yellow' :
                            assessment.status === 'CANCELLED' ? 'red' : 'gray'
                          }>
                            {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
                          </Badge>
                        ) : (
                          <span className="px-2.5 py-1 text-xs font-semibold rounded-full bg-gray-50 text-gray-400 border border-gray-200">
                            No Assessment
                          </span>
                        )}
                      </div>
                      {course.category && (
                        <p className="text-xs text-gray-400 mt-1 ml-12">{course.category}</p>
                      )}
                      {assessment && (assessment.category || assessment.type) && (
                        <div className="flex flex-wrap items-center gap-2 mt-2 ml-12">
                          {assessment.category && (
                            <span className="inline-flex items-center gap-1 px-2.5 py-0.5 text-[11px] font-semibold bg-blue-50 text-blue-700 rounded-full border border-blue-100">
                              <Layers className="h-3 w-3" /> {assessment.category.name}
                            </span>
                          )}
                          {assessment.type && (
                            <span className="inline-flex items-center gap-1 px-2.5 py-0.5 text-[11px] font-semibold bg-indigo-50 text-indigo-700 rounded-full border border-indigo-100">
                              <Tag className="h-3 w-3" /> {assessment.type.name}
                            </span>
                          )}
                          <span className="text-[11px] text-gray-400">Assigned by Admin</span>
                        </div>
                      )}
                    </div>
                  </div>

                  {/* Assessment details (if exists) */}
                  {assessment && (
                    <div className="flex flex-wrap items-center gap-4 text-xs text-gray-500 ml-12">
                      <span className="inline-flex items-center gap-1.5 font-medium">
                        <Code2 className="h-3.5 w-3.5 text-gray-400" />
                        {questionCount} question{questionCount !== 1 ? 's' : ''}
                      </span>
                      {assessment.scheduledAt && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1.5 font-medium">
                          <Calendar className="h-3.5 w-3.5 text-gray-400" />
                          {new Date(assessment.scheduledAt).toLocaleString()}
                        </span>
                      )}
                      {assessment.durationMinutes && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1.5 font-medium">
                          <Clock className="h-3.5 w-3.5 text-gray-400" /> {assessment.durationMinutes} mins
                        </span>
                      )}
                      {assessment.venue && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1.5 font-medium">
                          <MapPin className="h-3.5 w-3.5 text-gray-400" /> {assessment.venue}
                        </span>
                      )}
                      <span className="inline-flex items-center gap-1.5 font-medium">
                        <Users className="h-3.5 w-3.5 text-gray-400" />
                        {assessment.bookedSlots || 0}/{assessment.totalSlots} slots
                      </span>
                    </div>
                  )}

                  {/* Actions */}
                  <div className="flex flex-wrap items-center gap-2 ml-12 pt-2">
                    {assessment && (
                      <button
                        onClick={() => handleAction(course.courseId, 'configure')}
                        className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-bold rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white shadow-sm shadow-indigo-600/25 transition-all hover:-translate-y-0.5"
                        title="Configure this assessment (assigned type and permitted compilers)"
                      >
                        <Settings className="h-3.5 w-3.5" /> Configure
                      </button>
                    )}
                    {actionButtons.map(({ key, label, icon: Icon, classes }) => (
                      <button
                        key={key}
                        onClick={() => handleAction(course.courseId, key)}
                        className={cn(
                          'inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold rounded-xl border transition-all hover:-translate-y-0.5',
                          classes
                        )}
                      >
                        <Icon className="h-3.5 w-3.5" /> {label}
                      </button>
                    ))}
                    {assessment && (
                      <button
                        onClick={() => setConfirmDeleteId(assessment.assessmentId)}
                        className="p-2 text-red-400 hover:text-red-600 hover:bg-red-50 rounded-xl transition-colors ml-auto"
                        aria-label="Delete assessment"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      <ConfirmDialog
        isOpen={!!confirmDeleteId}
        onClose={() => setConfirmDeleteId(null)}
        onConfirm={async () => {
          const id = confirmDeleteId;
          setConfirmDeleteId(null);
          deleteMutation.mutate(id);
        }}
        title="Delete Assessment"
        message="Delete this assessment? All questions, submissions, and results will be removed."
        confirmLabel="Delete"
        variant="danger"
      />
    </div>
  );
}
