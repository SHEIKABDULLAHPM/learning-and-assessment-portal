import { useState, useMemo } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Clock, Users, Trash2, Search, Code2, BookOpen, Settings, FileText, Upload, Shield,
  Layers, AlertTriangle, RefreshCw, ChevronRight, ChevronDown, Plus, ClipboardCheck,
} from 'lucide-react';
import {
  getMyAssessments, deleteAssessment, ensureAssessmentForCourse,
  ASSESSMENT_STATUS,
} from '../../features/assessment/assessmentService';
import { getAssessmentByLevel } from '../../features/instructor/instructorService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import PageHeader from '../../components/common/PageHeader';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';
import toast from 'react-hot-toast';

export default function ManageAssessmentsPage() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [search, setSearch] = useState('');
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [expandedCourses, setExpandedCourses] = useState(new Set());

  // Fetch instructor's courses
  const { data: courses = [], isLoading: loadingCourses, error: coursesError, refetch: refetchCourses } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: async () => {
      const res = await api.get('/courses/mine');
      return res.data;
    },
  });

  // Fetch existing assessments
  const { data: assessments = [], isLoading: loadingAssessments, error: assessmentsError, refetch: refetchAssessments } = useQuery({
    queryKey: ['instructor-assessments'],
    queryFn: getMyAssessments,
  });

  // Fetch levels for each course to build the course→level hierarchy
  const { data: courseLevelsMap = {} } = useQuery({
    queryKey: ['instructor-assessment-course-levels', courses.map((c) => c.courseId).join(',')],
    queryFn: async () => {
      const map = {};
      await Promise.all(
        courses.map(async (c) => {
          try {
            const res = await api.get(`/instructor/levels/courses/${c.courseId}`);
            map[c.courseId] = (Array.isArray(res.data) ? res.data : []).sort(
              (a, b) => (a.levelNumber || 0) - (b.levelNumber || 0)
            );
          } catch {
            map[c.courseId] = [];
          }
        })
      );
      return map;
    },
    enabled: courses.length > 0,
  });

  // Fetch each level's assessment via the per-level endpoint so every level shows its own
  // assessment (not only the single last assessment per course, and independent of the
  // backend's `level` serialization which may come back null).
  const { data: levelAssessmentMap = {} } = useQuery({
    queryKey: ['instructor-assessment-level-map', Object.values(courseLevelsMap).flat().map((l) => l.levelId).join(',')],
    queryFn: async () => {
      const map = {};
      const levels = Object.values(courseLevelsMap).flat();
      await Promise.all(
        levels.map(async (level) => {
          try {
            const res = await getAssessmentByLevel(level.levelId);
            map[level.levelId] = res && res.assessmentId ? res : null;
          } catch {
            map[level.levelId] = null;
          }
        })
      );
      return map;
    },
    enabled: Object.keys(courseLevelsMap).length > 0,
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

  // Build assessments grouped by course and level
  const groupedData = useMemo(() => {
    // Create assessment lookup by course
    const assessmentByCourse = {};
    assessments.forEach((a) => {
      if (a.course?.courseId) {
        assessmentByCourse[a.course.courseId] = a;
      }
    });

    // Build course → level → assessment hierarchy
    const result = [];
    const filteredCourses = courses.filter((c) =>
      c.title.toLowerCase().includes(search.toLowerCase())
    );

    filteredCourses.forEach((course) => {
      const levels = courseLevelsMap[course.courseId] || [];
      const assessment = assessmentByCourse[course.courseId];

      // Group levels with their assessment info (fetched per-level via getAssessmentByLevel)
      const levelGroups = levels.map((level) => ({
        level,
        assessment: levelAssessmentMap[level.levelId] || null,
      }));

      // If an assessment exists but no level references one, show it at course level
      const hasLevelAssessments = levels.some((l) => levelAssessmentMap[l.levelId]);
      const courseLevelAssessment = assessment && !hasLevelAssessments ? assessment : null;

      result.push({
        course,
        assessment,
        levels: levelGroups,
        courseLevelAssessment,
      });
    });

    return result;
  }, [courses, assessments, courseLevelsMap, levelAssessmentMap, search]);

  const toggleCourseExpand = (courseId) => {
    setExpandedCourses((prev) => {
      const next = new Set(prev);
      if (next.has(courseId)) {
        next.delete(courseId);
      } else {
        next.add(courseId);
      }
      return next;
    });
  };

  const expandAll = () => {
    setExpandedCourses(new Set(courses.map((c) => c.courseId)));
  };

  // Navigate to assessment sub-page
  const handleAction = async (courseId, assessmentId, path) => {
    let targetAssessmentId = assessmentId;
    if (!targetAssessmentId) {
      try {
        const created = await ensureAssessmentForCourse(courseId);
        targetAssessmentId = created.assessmentId;
        queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
      } catch (err) {
        toast.error(err.response?.data?.message || 'Failed to set up assessment');
        return;
      }
    }
    navigate(`/instructor/assessments/${targetAssessmentId}/${path}`);
  };

  // ─── Loading ────────────────────────────────────────────────
  if (loadingCourses || loadingAssessments) {
    return (
      <div className="space-y-6 animate-fadeIn">
        <PageHeader
          variant="hero"
          eyebrow="Evaluations"
          icon={Code2}
          title="My Assessments"
          subtitle="Manage assessments for your courses."
        />
        <LoadingSpinner message="Loading assessments..." className="h-64" />
      </div>
    );
  }

  // ─── Error ──────────────────────────────────────────────────
  if (coursesError || assessmentsError) {
    const error = coursesError || assessmentsError;
    return (
      <div className="space-y-6 animate-fadeIn">
        <PageHeader
          variant="hero"
          eyebrow="Evaluations"
          icon={Code2}
          title="My Assessments"
          subtitle="Manage assessments for your courses."
        />
        <div className="text-center py-16 bg-white rounded-2xl border border-red-200">
          <div className="mx-auto h-16 w-16 rounded-2xl bg-red-50 flex items-center justify-center mb-4">
            <AlertTriangle className="h-8 w-8 text-red-400" />
          </div>
          <p className="text-gray-700 font-semibold">Unable to load assessments</p>
          <p className="text-gray-500 text-sm mt-1 max-w-sm mx-auto">
            {error?.response?.data?.message || 'An unexpected error occurred. Please try again.'}
          </p>
          <button
            onClick={() => { refetchCourses(); refetchAssessments(); }}
            className="mt-4 inline-flex items-center gap-2 px-4 py-2 text-sm font-medium text-indigo-600 hover:text-indigo-700 hover:bg-indigo-50 rounded-lg transition-colors"
          >
            <RefreshCw className="h-4 w-4" /> Retry
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-6 animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Evaluations"
        icon={Code2}
        title="My Assessments"
        subtitle="Manage assessments organized by course and level."
        actions={
          <button
            onClick={expandAll}
            className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium text-white/80 hover:text-white bg-white/10 hover:bg-white/20 rounded-lg transition-colors"
          >
            <ChevronDown className="h-4 w-4" /> Expand All
          </button>
        }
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

      {/* Course-wise and Level-wise Assessment List */}
      {groupedData.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-2xl border border-dashed border-gray-300">
          <div className="mx-auto h-16 w-16 rounded-2xl bg-indigo-50 flex items-center justify-center mb-4">
            <BookOpen className="h-8 w-8 text-indigo-300" />
          </div>
          <p className="text-gray-500 font-medium">No courses found</p>
          <p className="text-gray-400 text-sm mt-1">
            {search
              ? `No courses match "${search}".`
              : <>Courses are assigned to you by an administrator. Manage your courses in{' '}
              <Link to="/instructor/courses" className="text-indigo-600 hover:underline font-medium">
                My Courses
              </Link>{' '}
              to set up assessments.</>}
          </p>
        </div>
      ) : (
        <div className="space-y-4">
          {groupedData.map(({ course, assessment, levels, courseLevelAssessment }) => {
            const isExpanded = expandedCourses.has(course.courseId);
            const hasAssessment = !!assessment;
            const questionCount = assessment?.questions?.length || 0;

            return (
              <div
                key={course.courseId}
                className="bg-white rounded-2xl border border-gray-200 shadow-sm hover:shadow-md transition-all overflow-hidden"
              >
                {/* Course Header */}
                <button
                  onClick={() => toggleCourseExpand(course.courseId)}
                  className="w-full flex items-center gap-4 p-5 text-left hover:bg-gray-50/50 transition-colors"
                >
                  <div className="h-11 w-11 rounded-xl bg-gradient-to-br from-indigo-50 to-violet-100 flex items-center justify-center shrink-0">
                    <BookOpen className="h-5 w-5 text-indigo-600" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-3 flex-wrap">
                      <h3 className="font-semibold text-gray-900 truncate text-lg">{course.title}</h3>
                      {hasAssessment ? (
                        <Badge variant={
                          assessment.status === 'SCHEDULED' ? 'blue' :
                          assessment.status === 'COMPLETED' ? 'green' :
                          assessment.status === 'IN_PROGRESS' ? 'yellow' :
                          assessment.status === 'DRAFT' ? 'gray' :
                          assessment.status === 'PUBLISHED' ? 'indigo' : 'gray'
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
                      <p className="text-xs text-gray-400 mt-1">{course.category}</p>
                    )}
                    {assessment && (
                      <div className="flex flex-wrap items-center gap-3 mt-1.5 text-xs text-gray-500">
                        <span className="inline-flex items-center gap-1">
                          <Code2 className="h-3.5 w-3.5 text-gray-400" />
                          {questionCount} question{questionCount !== 1 ? 's' : ''}
                        </span>
                        {assessment.level && (
                          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-100 text-[11px] font-semibold">
                            <Layers className="h-3 w-3" /> Level {assessment.level.levelNumber} — {assessment.level.title}
                          </span>
                        )}
                        {assessment.durationMinutes && (
                          <span className="inline-flex items-center gap-1">
                            <Clock className="h-3.5 w-3.5 text-gray-400" /> {assessment.durationMinutes} min
                          </span>
                        )}
                        <span className="inline-flex items-center gap-1">
                          <Users className="h-3.5 w-3.5 text-gray-400" />
                          {assessment.bookedSlots || 0}/{assessment.totalSlots} slots
                        </span>
                      </div>
                    )}
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    {assessment && (
                      <button
                        onClick={(e) => {
                          e.stopPropagation();
                          handleAction(course.courseId, assessment.assessmentId, 'questions');
                        }}
                        className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-bold rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white shadow-sm shadow-indigo-600/25 transition-all hover:-translate-y-0.5"
                      >
                        <Upload className="h-3.5 w-3.5" /> Questions
                      </button>
                    )}
                    <ChevronDown
                      className={cn(
                        'h-5 w-5 text-gray-400 transition-transform duration-200',
                        isExpanded && 'rotate-180'
                      )}
                    />
                  </div>
                </button>

                {/* Expanded Level-wise Content */}
                {isExpanded && (
                  <div className="border-t border-gray-100 bg-gray-50/30">
                    {levels.length > 0 ? (
                      <div className="divide-y divide-gray-100">
                        {levels.map(({ level, assessment: levelAssessment }) => (
                          <div key={level.levelId} className="px-5 py-4">
                            <div className="flex items-center justify-between mb-2">
                              <div className="flex items-center gap-2">
                                <span className="h-7 w-7 rounded-lg bg-indigo-50 flex items-center justify-center text-xs font-bold text-indigo-600">
                                  {String(level.levelNumber).padStart(2, '0')}
                                </span>
                                <h4 className="text-sm font-semibold text-gray-900">
                                  Level {level.levelNumber} — {level.title}
                                </h4>
                                {level.status && (
                                  <Badge variant={level.status === 'PUBLISHED' ? 'green' : 'gray'}>
                                    {level.status}
                                  </Badge>
                                )}
                              </div>
                              <Link
                                to={`/instructor/courses/${course.courseId}/manage?levelId=${level.levelId}`}
                                className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-700"
                              >
                                Manage Content <ChevronRight className="h-3.5 w-3.5" />
                              </Link>
                            </div>

                            {levelAssessment ? (
                              <div className="bg-white rounded-xl border border-gray-200 p-4 mt-2">
                                <div className="flex items-center justify-between">
                                  <div className="flex items-center gap-3">
                                    <div className="h-9 w-9 rounded-lg bg-emerald-50 flex items-center justify-center">
                                      <ClipboardCheck className="h-4.5 w-4.5 text-emerald-600" />
                                    </div>
                                    <div>
                                      <p className="text-sm font-semibold text-gray-900">{levelAssessment.title}</p>
                                      <div className="flex items-center gap-2 mt-0.5">
                                        <Badge variant={
                                          levelAssessment.status === 'SCHEDULED' ? 'blue' :
                                          levelAssessment.status === 'COMPLETED' ? 'green' :
                                          levelAssessment.status === 'DRAFT' ? 'gray' : 'gray'
                                        } className="text-[10px]">
                                          {ASSESSMENT_STATUS[levelAssessment.status]?.label || levelAssessment.status}
                                        </Badge>
                                        {levelAssessment.category && (
                                          <Badge variant="blue" className="text-[10px]">{levelAssessment.category.name}</Badge>
                                        )}
                                        {levelAssessment.type && (
                                          <Badge variant="indigo" className="text-[10px]">{levelAssessment.type.name}</Badge>
                                        )}
                                      </div>
                                    </div>
                                  </div>
                                  <div className="flex items-center gap-2">
                                    <span className="text-xs text-gray-500">
                                      {levelAssessment.questions?.length || 0} questions
                                    </span>
                                  </div>
                                </div>

                                {/* Level Assessment Actions */}
                                <div className="flex flex-wrap items-center gap-2 mt-3 pt-3 border-t border-gray-100">
                                  <button
                                    onClick={() => handleAction(course.courseId, levelAssessment.assessmentId, 'questions')}
                                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold rounded-lg text-emerald-700 bg-emerald-50 hover:bg-emerald-100 border border-emerald-100 transition-colors"
                                  >
                                    <Upload className="h-3.5 w-3.5" /> Questions
                                  </button>
                                  <button
                                    onClick={() => handleAction(course.courseId, levelAssessment.assessmentId, 'settings')}
                                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold rounded-lg text-gray-600 bg-gray-100 hover:bg-gray-200 border border-gray-200 transition-colors"
                                  >
                                    <Settings className="h-3.5 w-3.5" /> Settings
                                  </button>
                                  <button
                                    onClick={() => handleAction(course.courseId, levelAssessment.assessmentId, 'security')}
                                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold rounded-lg text-indigo-700 bg-indigo-50 hover:bg-indigo-100 border border-indigo-100 transition-colors"
                                  >
                                    <Shield className="h-3.5 w-3.5" /> Security
                                  </button>
                                  <button
                                    onClick={() => handleAction(course.courseId, levelAssessment.assessmentId, 'students')}
                                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold rounded-lg text-blue-600 bg-blue-50 hover:bg-blue-100 border border-blue-100 transition-colors"
                                  >
                                    <Users className="h-3.5 w-3.5" /> Students
                                  </button>
                                  <button
                                    onClick={() => handleAction(course.courseId, levelAssessment.assessmentId, 'results')}
                                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold rounded-lg text-violet-600 bg-violet-50 hover:bg-violet-100 border border-violet-100 transition-colors"
                                  >
                                    <FileText className="h-3.5 w-3.5" /> Results
                                  </button>
                                  <button
                                    onClick={() => setConfirmDeleteId(levelAssessment.assessmentId)}
                                    className="p-1.5 text-red-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors ml-auto"
                                    title="Delete assessment"
                                  >
                                    <Trash2 className="h-3.5 w-3.5" />
                                  </button>
                                </div>
                              </div>
                            ) : (
                              <div className="bg-white rounded-xl border border-dashed border-gray-300 p-4 mt-2 text-center">
                                <ClipboardCheck className="h-8 w-8 mx-auto text-gray-300 mb-2" />
                                <p className="text-sm text-gray-500">No assessment configured for this level</p>
                                <p className="text-xs text-gray-400 mt-0.5">
                                  Assessment is associated with the course. Select a level in Manage to configure level-specific settings.
                                </p>
                              </div>
                            )}
                          </div>
                        ))}
                      </div>
                    ) : (
                      <div className="px-5 py-4 text-center">
                        <p className="text-sm text-gray-500">No levels configured for this course.</p>
                        <Link
                          to={`/instructor/courses/${course.courseId}`}
                          className="mt-2 inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-700"
                        >
                          <Plus className="h-3.5 w-3.5" /> Add Levels
                        </Link>
                      </div>
                    )}
                  </div>
                )}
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


