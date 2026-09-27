import { useState, useMemo } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Users, Trash2, Search, Code2, BookOpen, Settings, FileText, Upload, Shield,
  Layers, AlertTriangle, RefreshCw, ChevronDown, Plus, ClipboardCheck,
} from 'lucide-react';
import {
  deleteAssessment,
  ASSESSMENT_STATUS,
} from '../../features/assessment/assessmentService';
import { assessmentFormatSummary, distinctSectionFormats } from '../../features/assessment/sectionFormats';
import { getAssessmentByLevel } from '../../features/instructor/instructorService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import PageHeader from '../../components/common/PageHeader';
import Badge from '../../components/ui/Badge';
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
      queryClient.invalidateQueries({ queryKey: ['instructor-assessment-level-map'] });
      queryClient.invalidateQueries({ queryKey: ['instructor-dashboard-stats'] });
      toast.success('Assessment deleted');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Delete failed'),
  });

  // Build assessments grouped by course and level
  const groupedData = useMemo(() => {
    // Build course → level → assessment hierarchy
    const result = [];
    const filteredCourses = courses.filter((c) =>
      c.title.toLowerCase().includes(search.toLowerCase())
    );

    filteredCourses.forEach((course) => {
      const levels = courseLevelsMap[course.courseId] || [];

      // Group levels with their assessment info (fetched per-level via getAssessmentByLevel)
      const levelGroups = levels.map((level) => ({
        level,
        assessment: levelAssessmentMap[level.levelId] || null,
      }));

      result.push({
        course,
        levels: levelGroups,
      });
    });

    return result;
  }, [courses, courseLevelsMap, levelAssessmentMap, search]);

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
  const handleAction = (assessmentId, path) => {
    navigate(`/instructor/assessments/${assessmentId}/${path}`);
  };

  // ─── Loading ────────────────────────────────────────────────
  if (loadingCourses) {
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
  if (coursesError) {
    const error = coursesError;
    return (
      <div className="space-y-6 animate-fadeIn">
        <PageHeader
          variant="hero"
          eyebrow="Evaluations"
          icon={Code2}
          title="My Assessments"
          subtitle="Manage assessments for your courses."
        />
        <div className="text-center py-12 bg-white rounded-2xl border border-red-200">
          <div className="mx-auto h-16 w-16 rounded-2xl bg-red-50 flex items-center justify-center mb-4">
            <AlertTriangle className="h-8 w-8 text-red-400" />
          </div>
          <p className="text-gray-700 font-semibold">Unable to load assessments</p>
          <p className="text-gray-500 text-sm mt-1 max-w-sm mx-auto">
            {error?.response?.data?.message || 'An unexpected error occurred. Please try again.'}
          </p>
          <button
            onClick={() => refetchCourses()}
            className="mt-4 inline-flex items-center gap-2 px-4 py-2 text-sm font-medium text-indigo-600 hover:text-indigo-700 hover:bg-indigo-50 rounded-lg transition-colors"
          >
            <RefreshCw className="h-4 w-4" /> Retry
          </button>
        </div>
      </div>
    );
  }


// A card used to label itself with sections[0]'s category/type, which hid every
// other section's format. This summarises every section instead.
const formatSummaryOf = (a) => assessmentFormatSummary(a)?.label || null;
const formatDetailOf = (a) => distinctSectionFormats(a)
  .map((f) => `${f.label}: ${f.sectionTitles.join(', ')}`)
  .join(' \u00b7 ') || null;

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
        <div className="text-center py-12 bg-white rounded-2xl border border-dashed border-gray-300">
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
        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
          {groupedData.map(({ course, levels }) => {
            const isExpanded = expandedCourses.has(course.courseId);
            const visibleLevels = isExpanded ? levels : levels.slice(0, 2);

            return (
              <div
                key={course.courseId}
                className="group bg-white rounded-2xl border border-gray-200 shadow-sm hover:shadow-md transition-all overflow-hidden flex flex-col"
              >
                {/* Course Header — click to open this course at its corresponding level */}
                <Link
                  to={`/instructor/courses/${course.courseId}/manage?tab=assessment${levels[0]?.level.levelId ? `&levelId=${levels[0].level.levelId}` : ''}`}
                  className="block p-5 pb-3 transition-colors hover:bg-indigo-50/40"
                  title={`Manage ${course.title}`}
                >
                  <div className="flex items-start justify-between gap-2 mb-3">
                    <div className="h-11 w-11 rounded-xl bg-gradient-to-br from-indigo-50 to-violet-100 flex items-center justify-center shrink-0">
                      <BookOpen className="h-5 w-5 text-indigo-600" />
                    </div>
                    <span className="shrink-0 inline-flex items-center gap-1 px-2.5 py-1 text-[11px] font-semibold rounded-full bg-indigo-50 text-indigo-600 border border-indigo-100">
                      <Layers className="h-3 w-3" /> {levels.length} level{levels.length !== 1 ? 's' : ''}
                    </span>
                  </div>
                  <h3 className="font-semibold text-gray-900 line-clamp-1 group-hover:text-indigo-600 transition-colors">{course.title}</h3>
                  {course.category && <p className="text-xs text-gray-400 mt-0.5">{course.category}</p>}
                  <p className="text-[11px] text-gray-400 mt-2">
                    Each level manages its own assessment, questions, security, students, and results.
                  </p>
                </Link>

                {/* Levels Body */}
                <div className="px-5 flex-1">
                  <div className="flex items-center justify-between mb-2">
                    <span className="text-xs font-semibold text-gray-700 flex items-center gap-1">
                      <Layers className="h-3.5 w-3.5 text-indigo-500" /> Levels
                    </span>
                    {levels.length > 2 && (
                      <button
                        type="button"
                        onClick={() => toggleCourseExpand(course.courseId)}
                        className="text-[11px] font-semibold text-indigo-600 hover:text-indigo-700 uppercase tracking-wide"
                      >
                        {isExpanded ? 'Collapse' : 'Show all'}
                      </button>
                    )}
                  </div>

                  {levels.length === 0 ? (
                    <div className="rounded-xl border border-dashed border-gray-300 p-4 text-center">
                      <ClipboardCheck className="h-8 w-8 mx-auto text-gray-300 mb-2" />
                      <p className="text-sm text-gray-500">No levels configured</p>
                      <Link
                        to={`/instructor/courses/${course.courseId}`}
                        className="mt-2 inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-700"
                      >
                        <Plus className="h-3.5 w-3.5" /> Add Levels
                      </Link>
                    </div>
                  ) : (
                    <div className="space-y-2">
                      {visibleLevels.map(({ level, assessment: levelAssessment }) => (
                        <div key={level.levelId} className="rounded-lg border border-gray-100 bg-slate-50/70 p-2.5">
                          <div className="flex items-center justify-between gap-2">
                            <div className="flex items-center gap-2 min-w-0">
                              <span className="h-6 w-6 rounded-md bg-indigo-50 flex items-center justify-center text-[11px] font-bold text-indigo-600 shrink-0">
                                {String(level.levelNumber || 0).padStart(2, '0')}
                              </span>
                              <Link
                                to={`/instructor/courses/${course.courseId}/manage?tab=assessment&levelId=${level.levelId}`}
                                className="min-w-0 group/level"
                                title={`Manage ${level.title} assessment`}
                              >
                                <p className="text-xs font-semibold text-gray-800 truncate transition-colors group-hover/level:text-indigo-600">{level.title}</p>
                                {levelAssessment ? (
                                  <p className="text-[11px] text-gray-400 truncate transition-colors group-hover/level:text-indigo-500">{levelAssessment.title}</p>
                                ) : (
                                  <p className="text-[11px] text-gray-400">No assessment</p>
                                )}
                              </Link>
                            </div>
                            <Link
                              to={`/instructor/courses/${course.courseId}/manage?levelId=${level.levelId}`}
                              className="shrink-0 p-1.5 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                              title="Manage Content"
                            >
                              <Settings className="h-3.5 w-3.5" />
                            </Link>
                          </div>
                          {levelAssessment && (
                            <div className="flex flex-wrap items-center gap-1 mt-2 pt-2 border-t border-gray-100">
                              <Badge variant={
                                levelAssessment.status === 'SCHEDULED' ? 'blue' :
                                levelAssessment.status === 'COMPLETED' ? 'green' :
                                levelAssessment.status === 'DRAFT' ? 'gray' : 'gray'
                              } className="text-[10px]">
                                {ASSESSMENT_STATUS[levelAssessment.status]?.label || levelAssessment.status}
                              </Badge>
                              {levelAssessment.category?.name && (
                                <Badge variant="blue" className="text-[10px]">{levelAssessment.category.name}</Badge>
                              )}
                              {(levelAssessment.type?.name || formatSummaryOf(levelAssessment)) && (
                                <Badge
                                  variant="indigo"
                                  className="text-[10px]"
                                  title={formatDetailOf(levelAssessment)}
                                >
                                  {levelAssessment.type?.name || formatSummaryOf(levelAssessment)}
                                </Badge>
                              )}
                              <span className="text-[11px] text-gray-400">
                                {levelAssessment.questions?.length || 0} Qs
                              </span>
                              <div className="flex items-center gap-0.5 ml-auto">
                                <button
                                  onClick={() => handleAction(levelAssessment.assessmentId, 'questions')}
                                  className="p-1.5 rounded-md text-gray-400 hover:text-emerald-600 hover:bg-emerald-50 transition-colors"
                                  title="Questions"
                                >
                                  <Upload className="h-3.5 w-3.5" />
                                </button>
                                <button
                                  onClick={() => handleAction(levelAssessment.assessmentId, 'settings')}
                                  className="p-1.5 rounded-md text-gray-400 hover:text-gray-600 hover:bg-gray-100 transition-colors"
                                  title="Settings"
                                >
                                  <Settings className="h-3.5 w-3.5" />
                                </button>
                                <button
                                  onClick={() => handleAction(levelAssessment.assessmentId, 'security')}
                                  className="p-1.5 rounded-md text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                                  title="Security"
                                >
                                  <Shield className="h-3.5 w-3.5" />
                                </button>
                                <button
                                  onClick={() => handleAction(levelAssessment.assessmentId, 'students')}
                                  className="p-1.5 rounded-md text-gray-400 hover:text-blue-600 hover:bg-blue-50 transition-colors"
                                  title="Students"
                                >
                                  <Users className="h-3.5 w-3.5" />
                                </button>
                                <button
                                  onClick={() => handleAction(levelAssessment.assessmentId, 'results')}
                                  className="p-1.5 rounded-md text-gray-400 hover:text-violet-600 hover:bg-violet-50 transition-colors"
                                  title="Results"
                                >
                                  <FileText className="h-3.5 w-3.5" />
                                </button>
                                <button
                                  onClick={() => setConfirmDeleteId(levelAssessment.assessmentId)}
                                  className="p-1.5 rounded-md text-gray-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                                  title="Delete assessment"
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                </button>
                              </div>
                            </div>
                          )}
                        </div>
                      ))}
                      {!isExpanded && levels.length > 2 && (
                        <button
                          type="button"
                          onClick={() => toggleCourseExpand(course.courseId)}
                          className="w-full text-xs font-medium text-indigo-600 hover:bg-indigo-50 rounded-lg py-1.5 transition-colors"
                        >
                          +{levels.length - 2} more level{levels.length - 2 !== 1 ? 's' : ''}
                        </button>
                      )}
                    </div>
                  )}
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