import { useState, useMemo } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Plus, File, Download, ChevronRight, BookOpen,
  HelpCircle, ClipboardCheck, Layers, Settings, Upload, Users,
  FileText, Shield, ExternalLink, GraduationCap,
} from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import { downloadCSVTemplate } from '../../lib/utils';
import Badge from '../../components/ui/Badge';
import EmptyState from '../../components/ui/EmptyState';
import QuizModal from '../../components/ui/QuizModal';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import LessonPreviewModal from '../../components/instructor/LessonPreviewModal';
import AddModuleModal from '../../components/instructor/AddModuleModal';
import AddLessonModal from '../../components/instructor/AddLessonModal';
import EditModuleModal from '../../components/instructor/EditModuleModal';
import EditLessonModal from '../../components/instructor/EditLessonModal';
import ModuleAccordion from '../../components/instructor/ModuleAccordion';
import CSVUploadToolbar from '../../components/instructor/CSVUploadToolbar';
import { getCourseLevels, getAssessmentsByCourse, getAssessmentByLevel } from '../../features/instructor/instructorService';
import { ASSESSMENT_STATUS } from '../../features/assessment/assessmentService';

const TABS = [
  { key: 'learning', label: 'Learning', icon: BookOpen, color: 'indigo' },
  { key: 'quiz', label: 'Quiz', icon: HelpCircle, color: 'violet' },
  { key: 'assessment', label: 'Assessment', icon: ClipboardCheck, color: 'emerald' },
];

export default function CourseManagerPage() {
  const { courseId } = useParams();
  const queryClient = useQueryClient();

  // Modal state
  const [isModuleModalOpen, setModuleModalOpen] = useState(false);
  const [activeModuleId, setActiveModuleId] = useState(null);
  const [lessonModalType, setLessonModalType] = useState(null);
  const [editingModule, setEditingModule] = useState(null);
  const [deletingModule, setDeletingModule] = useState(null);
  const [editingLesson, setEditingLesson] = useState(null);
  const [deletingLesson, setDeletingLesson] = useState(null);
  const [previewLesson, setPreviewLesson] = useState(null);
  const [quizModule, setQuizModule] = useState(null);

  // Tab and level state
  const [activeTab, setActiveTab] = useState('learning');

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['course-details', courseId] });

  // Fetch course + modules + lessons
  const { data: course, isLoading: isLoadingCourse, isError } = useQuery({
    queryKey: ['course-details', courseId],
    queryFn: async () => {
      const courseRes = await api.get(`/courses/${courseId}`);
      const modulesRes = await api.get(`/courses/${courseId}/modules`);
      return { ...courseRes.data, modules: modulesRes.data };
    },
  });

  // Fetch levels
  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['instructor-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  // Selected level from URL search params or default to first level
  const sortedLevels = useMemo(
    () => [...levels].sort((a, b) => (a.levelNumber || 0) - (b.levelNumber || 0)),
    [levels]
  );

  // Use URL search params for selectedLevelId, defaulting to first level
  const urlParams = new URLSearchParams(window.location.search);
  const initialLevelId = urlParams.get('levelId');
  const [selectedLevelId, setSelectedLevelId] = useState(
    initialLevelId ? Number(initialLevelId) : null
  );

  // Set default selected level when levels load
  const effectiveLevelId = selectedLevelId || (sortedLevels.length > 0 ? sortedLevels[0].levelId : null);
  const selectedLevel = sortedLevels.find((l) => l.levelId === effectiveLevelId);

  // Fetch the assessment for the selected level. Level-wise: each level manages
  // its own assessment independently. A level with no assessment shows an empty
  // state — we never fall back to a course-level (or another level's) assessment,
  // which would leak cross-level data and confuse the instructor.
  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['instructor-assessment-by-level', courseId, effectiveLevelId],
    queryFn: async () => {
      if (effectiveLevelId) {
        const levelResult = await getAssessmentByLevel(effectiveLevelId);
        return levelResult && levelResult.assessmentId ? levelResult : { exists: false };
      }
      // Legacy course-level flow (no levels defined): one assessment per course.
      return getAssessmentsByCourse(courseId);
    },
    enabled: activeTab === 'assessment' && !!effectiveLevelId,
  });

  // Filter modules by selected level
  const levelModules = useMemo(() => {
    if (!effectiveLevelId || !course?.modules) return [];
    return course.modules.filter((m) => m.level?.levelId === Number(effectiveLevelId));
  }, [course?.modules, effectiveLevelId]);

  // Modules not linked to any level
  const unlinkedModules = useMemo(() => {
    if (!course?.modules) return [];
    return course.modules.filter((m) => !m.level || !sortedLevels.some((l) => l.levelId === m.level?.levelId));
  }, [course?.modules, sortedLevels]);

  // Total stats
  const totalModules = course?.modules?.length || 0;
  const totalLessons = (course?.modules || []).reduce((sum, m) => sum + (m.lessons?.length || 0), 0);

  // Delete module handler
  const handleDeleteModule = async () => {
    try {
      await api.delete(`/modules/${deletingModule.moduleId}`);
      toast.success('Module deleted!');
      invalidate();
      setDeletingModule(null);
    } catch (error) {
      toast.error(error.response?.data || 'Failed to delete module');
    }
  };

  // Delete lesson handler
  const handleDeleteLesson = async () => {
    try {
      await api.delete(`/modules/${deletingLesson.moduleId}/lessons/${deletingLesson.lessonId}`);
      toast.success('Lesson deleted!');
      invalidate();
      setDeletingLesson(null);
    } catch (error) {
      toast.error(error.response?.data || 'Failed to delete lesson');
    }
  };

  // Link an existing (unlinked) module to the currently selected level so its
  // content appears only under that level. Level-wise: a module linked to a level
  // is scoped strictly to that level and never leaks into another.
  const handleLinkModuleToLevel = async (module) => {
    try {
      await api.put(`/modules/${module.moduleId}`, { levelId: Number(effectiveLevelId) });
      toast.success(`Module linked to ${selectedLevel?.title || 'level'}`);
      invalidate();
    } catch (error) {
      toast.error(error.response?.data?.message || 'Failed to link module to level');
    }
  };

  // Link an existing (course-level / unlinked) assessment to the currently
  // selected level so its data (questions/settings/security/students/results)
  // is managed independently per level.
  const handleLinkAssessmentToLevel = async (assessmentId) => {
    try {
      await api.put(`/assessments/${assessmentId}/settings`, { levelId: Number(effectiveLevelId) });
      toast.success(`Assessment linked to ${selectedLevel?.title || 'level'}`);
      queryClient.invalidateQueries({ queryKey: ['instructor-assessment-by-level', courseId, effectiveLevelId] });
      queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
    } catch (error) {
      toast.error(error.response?.data?.message || 'Failed to link assessment to level');
    }
  };

  if (isLoadingCourse || loadingLevels) {
    return <LoadingSpinner message="Loading curriculum..." className="h-64" />;
  }

  if (isError || !course) {
    return (
      <div className="text-center py-12">
        <p className="text-red-500">Failed to load course details. Please try again.</p>
      </div>
    );
  }

  return (
    <div className="max-w-5xl mx-auto pb-20">
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/instructor/courses" className="hover:text-indigo-600 transition-colors">My Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/instructor/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
          {course.title}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Manage</span>
      </div>

      <PageHeader
        variant="hero"
        eyebrow="Content Management"
        icon={BookOpen}
        title={course.title}
        subtitle={`${totalModules} module${totalModules !== 1 ? 's' : ''} · ${totalLessons} lesson${totalLessons !== 1 ? 's' : ''} · ${sortedLevels.length} level${sortedLevels.length !== 1 ? 's' : ''}`}
        actions={
          <>
            <CSVUploadToolbar courseId={courseId} levelId={effectiveLevelId} levelTitle={selectedLevel?.title} onUploadSuccess={invalidate} />
            <button
              onClick={() => setModuleModalOpen(true)}
              className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-semibold rounded-lg bg-white/15 backdrop-blur-sm ring-1 ring-white/20 hover:bg-white/25 transition-colors text-white"
            >
              <Plus className="h-4 w-4" /> Add Module
            </button>
          </>
        }
      >
        <div className="flex items-center gap-3">
          <Badge variant="blue" className="bg-white/15 text-white ring-white/25 border-0">{course.category}</Badge>
        </div>
      </PageHeader>

      {/* Level Selector */}
      {sortedLevels.length > 0 && (
        <div className="mt-6 mb-4">
          <div className="flex items-center gap-2 mb-2">
            <GraduationCap className="h-4 w-4 text-gray-500" />
            <span className="text-sm font-medium text-gray-700">Select Level</span>
          </div>
          <div className="flex flex-wrap gap-2">
            {sortedLevels.map((level) => {
              const isActive = effectiveLevelId === level.levelId;
              return (
                <button
                  key={level.levelId}
                  onClick={() => setSelectedLevelId(level.levelId)}
                  className={`inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-sm font-medium transition-all border ${
                    isActive
                      ? 'bg-indigo-600 text-white border-indigo-600 shadow-sm shadow-indigo-600/25'
                      : 'bg-white text-gray-700 border-gray-200 hover:border-indigo-200 hover:bg-indigo-50'
                  }`}
                >
                  <span className={`w-6 h-6 rounded-lg text-xs font-bold flex items-center justify-center ${
                    isActive ? 'bg-white/20 text-white' : 'bg-indigo-50 text-indigo-600'
                  }`}>
                    {String(level.levelNumber).padStart(2, '0')}
                  </span>
                  <span>{level.title}</span>
                  {level.status && (
                    <Badge
                      variant={level.status === 'PUBLISHED' ? 'green' : level.status === 'DRAFT' ? 'gray' : 'red'}
                      className={isActive ? 'bg-white/20 text-white border-0' : ''}
                    >
                      {level.status === 'PUBLISHED' ? 'Published' : level.status === 'DRAFT' ? 'Draft' : level.status}
                    </Badge>
                  )}
                </button>
              );
            })}
          </div>
        </div>
      )}

      {sortedLevels.length === 0 && (
        <div className="mt-4 bg-amber-50 border border-amber-200 rounded-xl p-4">
          <p className="text-sm text-amber-800">
            <strong>Note:</strong> No levels are configured for this course. Add levels in the{' '}
            <Link to={`/instructor/courses/${courseId}`} className="text-amber-700 underline font-medium">
              Course Structure
            </Link>{' '}
            to enable level-wise content management.
          </p>
        </div>
      )}

      {/* Tabs */}
      {effectiveLevelId && (
        <div className="mt-6">
          <div className="flex items-center gap-1 overflow-x-auto pb-1 border-b border-gray-200">
            {TABS.map((tab) => {
              const Icon = tab.icon;
              const isActive = activeTab === tab.key;
              return (
                <button
                  key={tab.key}
                  onClick={() => setActiveTab(tab.key)}
                  className={`flex items-center gap-1.5 px-4 py-2.5 text-sm font-medium rounded-t-xl transition-colors whitespace-nowrap border-b-2 -mb-px ${
                    isActive
                      ? `text-${tab.color}-700 border-${tab.color}-500 bg-${tab.color}-50`
                      : 'text-gray-500 hover:text-gray-700 hover:bg-gray-50 border-transparent'
                  }`}
                >
                  <Icon className="h-4 w-4" />
                  {tab.label}
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* Tab Content */}
      {effectiveLevelId && activeTab === 'learning' && (
        <LearningTab
          levelModules={levelModules}
          unlinkedModules={unlinkedModules}
          courseId={courseId}
          levelTitle={selectedLevel?.title}
          onAddModule={() => setModuleModalOpen(true)}
          onAddLesson={(moduleId, type) => { setActiveModuleId(moduleId); setLessonModalType(type); }}
          onQuiz={(module) => setQuizModule(module)}
          onEditModule={(module) => setEditingModule(module)}
          onDeleteModule={(module) => setDeletingModule(module)}
          onPreviewLesson={(lesson, moduleId) => setPreviewLesson({ ...lesson, moduleId })}
          onEditLesson={(lesson, moduleId) => setEditingLesson({ ...lesson, moduleId })}
          onDeleteLesson={(lesson, moduleId) => setDeletingLesson({ ...lesson, moduleId })}
          onDownloadCSV={downloadCSVTemplate}
          onLinkModuleToLevel={handleLinkModuleToLevel}
        />
      )}

      {effectiveLevelId && activeTab === 'quiz' && (
        <QuizTab
          levelModules={levelModules}
          courseId={courseId}
          levelId={effectiveLevelId}
          selectedLevel={selectedLevel}
          onQuiz={(module) => setQuizModule(module)}
        />
      )}

      {effectiveLevelId && activeTab === 'assessment' && (
        <AssessmentTab
          courseId={courseId}
          levelId={effectiveLevelId}
          assessment={assessment}
          isLoading={loadingAssessment}
          selectedLevel={selectedLevel}
          onLinkAssessmentToLevel={handleLinkAssessmentToLevel}
        />
      )}

      {/* ===== MODALS ===== */}
      {isModuleModalOpen && (
        <AddModuleModal courseId={courseId} levelId={effectiveLevelId} onClose={() => setModuleModalOpen(false)} onSuccess={invalidate} />
      )}
      {lessonModalType && (
        <AddLessonModal
          moduleId={activeModuleId}
          type={lessonModalType}
          onClose={() => { setLessonModalType(null); setActiveModuleId(null); }}
          onSuccess={invalidate}
        />
      )}
      {editingModule && (
        <EditModuleModal module={editingModule} onClose={() => setEditingModule(null)} onSuccess={invalidate} />
      )}
      {deletingModule && (
        <ConfirmDialog
          isOpen
          onClose={() => setDeletingModule(null)}
          onConfirm={handleDeleteModule}
          title="Delete Module"
          message={
            <p>
              Are you sure you want to delete &ldquo;<span className="font-semibold">{deletingModule.title}</span>&rdquo;?
              This will also delete all lessons within this module. This action cannot be undone.
            </p>
          }
          confirmLabel="Delete Module"
          confirmingLabel="Deleting..."
          variant="danger"
        />
      )}
      {editingLesson && (
        <EditLessonModal lesson={editingLesson} onClose={() => setEditingLesson(null)} onSuccess={invalidate} />
      )}
      {deletingLesson && (
        <ConfirmDialog
          isOpen
          onClose={() => setDeletingLesson(null)}
          onConfirm={handleDeleteLesson}
          title="Delete Lesson"
          message={
            <p>
              Are you sure you want to delete &ldquo;<span className="font-semibold">{deletingLesson.title}</span>&rdquo;?
              This action cannot be undone.
            </p>
          }
          confirmLabel="Delete Lesson"
          confirmingLabel="Deleting..."
          variant="danger"
        />
      )}
      <LessonPreviewModal lesson={previewLesson} onClose={() => setPreviewLesson(null)} />
      {quizModule && (
        <QuizModal moduleId={quizModule.moduleId} moduleTitle={quizModule.title} onClose={() => setQuizModule(null)} />
      )}
    </div>
  );
}

// ─── Learning Tab ──────────────────────────────────────────────────────────

function LearningTab({
  levelModules, unlinkedModules, courseId, levelTitle, onAddModule, onAddLesson,
  onQuiz, onEditModule, onDeleteModule, onPreviewLesson, onEditLesson,
  onDeleteLesson, onDownloadCSV, onLinkModuleToLevel,
}) {
  return (
    <div className="space-y-4 mt-4">
      {/* Level Modules */}
      {levelModules.length > 0 ? (
        levelModules.map((module, idx) => (
          <ModuleAccordion
            key={module.moduleId}
            module={module}
            index={idx}
            onAddLesson={(type) => onAddLesson(module.moduleId, type)}
            onQuiz={() => onQuiz(module)}
            onEditModule={() => onEditModule(module)}
            onDeleteModule={() => onDeleteModule(module)}
            onPreviewLesson={(lesson) => onPreviewLesson(lesson, module.moduleId)}
            onEditLesson={(lesson) => onEditLesson(lesson, module.moduleId)}
            onDeleteLesson={(lesson) => onDeleteLesson(lesson, module.moduleId)}
          />
        ))
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <BookOpen className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No modules linked to this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Add a module or link existing modules to this level to start building the learning content.
          </p>
          <div className="flex flex-wrap items-center justify-center gap-3 mt-4">
            <button onClick={() => onDownloadCSV(levelTitle)} className="inline-flex items-center px-4 py-2 border border-gray-300 text-gray-700 rounded-lg text-sm hover:bg-gray-50">
              <Download className="h-4 w-4 mr-2" /> Download CSV Template
            </button>
            <button onClick={onAddModule} className="inline-flex items-center px-4 py-2 bg-indigo-600 text-white rounded-lg text-sm hover:bg-indigo-700">
              <Plus className="h-4 w-4 mr-2" /> Add First Module
            </button>
          </div>
        </div>
      )}

      {/* Unlinked Modules Info */}
      {unlinkedModules.length > 0 && (
        <div className="bg-gray-50 rounded-2xl border border-gray-200 p-4">
          <p className="text-sm text-gray-600 mb-3">
            <span className="font-medium">{unlinkedModules.length} other module{unlinkedModules.length !== 1 ? 's' : ''}</span>{' '}
            exist in this course but are not linked to the selected level. Link them to show them under{' '}
            <span className="font-semibold">{levelTitle || 'this level'}</span>.
          </p>
          <div className="flex flex-wrap gap-2">
            {unlinkedModules.map((module) => (
              <div
                key={module.moduleId}
                className="inline-flex items-center gap-2 bg-white border border-gray-200 rounded-lg px-3 py-1.5"
              >
                <BookOpen className="h-3.5 w-3.5 text-gray-400" />
                <span className="text-sm text-gray-700">{module.title}</span>
                <button
                  onClick={() => onLinkModuleToLevel(module)}
                  className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-700 hover:bg-indigo-50 rounded px-1.5 py-0.5 transition-colors"
                >
                  <Plus className="h-3 w-3" /> Link to this level
                </button>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}

// ─── Quiz Tab ──────────────────────────────────────────────────────────────

function QuizTab({ levelModules, courseId, levelId, selectedLevel, onQuiz }) {
  const [moduleQuizData, setModuleQuizData] = useState({});
  const [loadingQuizId, setLoadingQuizId] = useState(null);

  // Fetch quizzes for level-linked modules
  const fetchModuleQuizzes = async (moduleId) => {
    setLoadingQuizId(moduleId);
    try {
      const quizRes = await api.get(`/modules/${moduleId}/quizzes`);
      setModuleQuizData((prev) => ({ ...prev, [moduleId]: quizRes.data || [] }));
    } catch {
      setModuleQuizData((prev) => ({ ...prev, [moduleId]: [] }));
    } finally {
      setLoadingQuizId(null);
    }
  };

  // Auto-fetch quizzes for all level modules on mount
  useMemo(() => {
    if (levelModules.length > 0) {
      levelModules.forEach((m) => {
        if (!moduleQuizData[m.moduleId]) {
          fetchModuleQuizzes(m.moduleId);
        }
      });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [levelModules.map((m) => m.moduleId).join(',')]);

  return (
    <div className="space-y-4 mt-4">
      {levelModules.length === 0 ? (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <HelpCircle className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No modules linked to this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Link modules to this level in the Learning tab to associate quizzes.
          </p>
        </div>
      ) : (
        levelModules.map((module) => {
          const quizzes = moduleQuizData[module.moduleId] || [];
          const isLoading = loadingQuizId === module.moduleId;
          const totalQuestions = quizzes.reduce((acc, q) => acc + (q.questions?.length || 0), 0);

          return (
            <div key={module.moduleId} className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
              <div className="px-5 py-4 border-b border-gray-100 flex items-center justify-between">
                <div className="flex items-center gap-3">
                  <div className="h-9 w-9 rounded-xl bg-violet-50 flex items-center justify-center">
                    <HelpCircle className="h-4.5 w-4.5 text-violet-600" />
                  </div>
                  <div>
                    <h3 className="text-sm font-semibold text-gray-900">{module.title}</h3>
                    <p className="text-xs text-gray-500">
                      {quizzes.length} quiz{quizzes.length !== 1 ? 'zes' : ''} · {totalQuestions} question{totalQuestions !== 1 ? 's' : ''}
                    </p>
                  </div>
                </div>
                <button
                  onClick={() => onQuiz(module)}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold rounded-xl bg-violet-50 text-violet-700 border border-violet-100 hover:bg-violet-100 transition-colors"
                >
                  <HelpCircle className="h-3.5 w-3.5" /> Manage Quiz
                </button>
              </div>

              {isLoading ? (
                <div className="px-5 py-6 text-center text-sm text-gray-400">Loading quizzes...</div>
              ) : quizzes.length > 0 ? (
                <div className="divide-y divide-gray-50">
                  {quizzes.map((quiz) => (
                    <div key={quiz.quizId} className="px-5 py-3.5 flex items-center gap-3 hover:bg-gray-50/50 transition-colors">
                      <div className="h-8 w-8 rounded-lg bg-violet-50 flex items-center justify-center shrink-0">
                        <HelpCircle className="h-4 w-4 text-violet-600" />
                      </div>
                      <div className="flex-1 min-w-0">
                        <p className="text-sm font-medium text-gray-900">{quiz.title}</p>
                        {quiz.description && (
                          <p className="text-xs text-gray-500 mt-0.5 truncate">{quiz.description}</p>
                        )}
                      </div>
                      <Badge variant="indigo">{quiz.questions?.length || 0} questions</Badge>
                    </div>
                  ))}
                </div>
              ) : (
                <div className="px-5 py-6 text-center">
                  <p className="text-sm text-gray-500">No quizzes uploaded for this module.</p>
                  <button
                    onClick={() => onQuiz(module)}
                    className="mt-2 inline-flex items-center text-xs font-medium text-violet-600 hover:text-violet-700"
                  >
                    <Upload className="h-3.5 w-3.5 mr-1" /> Upload Quiz
                  </button>
                </div>
              )}
            </div>
          );
        })
      )}

      {/* Info Banner */}
      <div className="bg-violet-50 border border-violet-100 rounded-xl p-4">
        <p className="text-sm text-violet-800">
          <strong>Note:</strong> Quiz pass mark ({selectedLevel?.quizPassPercent ?? '—'}%) and attempt limit ({selectedLevel?.attemptLimit ?? '∞'}) are configured in the level settings.
        </p>
      </div>
    </div>
  );
}

// ─── Assessment Tab ────────────────────────────────────────────────────────

function AssessmentTab({ courseId, levelId, assessment, isLoading, selectedLevel, onLinkAssessmentToLevel }) {
  const assessmentId = assessment?.assessmentId;
  // The by-level query returns the assessment for exactly this level, so a fetched
  // assessment is always "linked to this level". We intentionally do NOT rely on
  // assessment.level?.levelId (the backend may serialize level as null even when the
  // assessment is level-linked), which would otherwise show the wrong "not linked"
  // banner for correctly-linked assessments.
  const isLinkedToThisLevel = !!assessment && assessment.exists !== false;

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment..." className="h-32" />;
  }

  if (!assessment || assessment.exists === false) {
    return (
      <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center mt-4">
        <ClipboardCheck className="h-12 w-12 mx-auto text-gray-300 mb-3" />
        <h3 className="text-base font-semibold text-gray-700">No assessment for this level</h3>
        <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
          {selectedLevel?.title ? (
            <>
              <span className="font-semibold">{selectedLevel.title}</span> has no assessment yet. Each level manages its
              own assessment independently. Create one and link it to this level to manage questions, slots, and results.
            </>
          ) : (
            'This course has no assessment. Create one and link it to this level to manage questions, slots, and results.'
          )}
        </p>
        <Link
          to={`/instructor/assessments`}
          className="mt-4 inline-flex items-center gap-2 text-sm font-medium text-indigo-600 hover:text-indigo-700"
        >
          <ClipboardCheck className="h-4 w-4" /> Go to My Assessments
        </Link>
      </div>
    );
  }

  const statusVariant =
    assessment.status === 'SCHEDULED' ? 'blue' :
    assessment.status === 'COMPLETED' ? 'green' :
    assessment.status === 'IN_PROGRESS' ? 'yellow' :
    assessment.status === 'DRAFT' ? 'gray' : 'gray';

  return (
    <div className="space-y-4 mt-4">
      {/* Assessment Info Card */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5">
        <div className="flex flex-wrap items-center gap-3 mb-4">
          <h3 className="text-sm font-semibold text-gray-900">{assessment.title}</h3>
          <Badge variant={statusVariant}>
            {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
          </Badge>
          {assessment.category && <Badge variant="blue">{assessment.category.name}</Badge>}
          {assessment.type && <Badge variant="indigo">{assessment.type.name}</Badge>}
        </div>
        <div className="flex flex-wrap items-center gap-4 text-xs text-gray-500">
          <span>{assessment.questions?.length || 0} question{(assessment.questions?.length || 0) !== 1 ? 's' : ''}</span>
          {assessment.durationMinutes && <span>{assessment.durationMinutes} min</span>}
          <span>{assessment.bookedSlots || 0}/{assessment.totalSlots} slots</span>
          {assessment.scheduledAt && assessment.status !== 'DRAFT' && (
            <span>Scheduled: {new Date(assessment.scheduledAt).toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: 'numeric', timeZone: 'Asia/Kolkata' })}</span>
          )}
        </div>
      </div>

      {/* Assessment not yet linked to this level */}
      {assessmentId && !isLinkedToThisLevel && (
        <div className="bg-amber-50 border border-amber-200 rounded-xl p-4 flex flex-wrap items-center gap-3">
          <div className="flex-1 min-w-[200px]">
            <p className="text-sm font-semibold text-amber-800">
              Assessment not linked to this level
            </p>
            <p className="text-xs text-amber-700 mt-0.5">
              This assessment currently lives at the course level. Link it to{' '}
              <span className="font-semibold">{selectedLevel?.title || 'this level'}</span>{' '}
              so its questions, settings, security, students, and results are managed independently for this level.
            </p>
          </div>
          <button
            onClick={() => onLinkAssessmentToLevel(assessmentId)}
            className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-semibold rounded-lg bg-amber-600 hover:bg-amber-700 text-white transition-colors"
          >
            <Plus className="h-3.5 w-3.5" /> Link assessment to this level
          </button>
        </div>
      )}

      {/* Assessment Action Cards */}
      {assessmentId && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
          <Link
            to={`/instructor/assessments/${assessmentId}/questions`}
            className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-5 hover:shadow-md hover:border-emerald-200 transition-all"
          >
            <div className="flex items-start gap-3">
              <div className="h-10 w-10 rounded-xl bg-emerald-50 flex items-center justify-center shrink-0 group-hover:bg-emerald-100 transition-colors">
                <Upload className="h-5 w-5 text-emerald-600" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-gray-900 group-hover:text-emerald-600 transition-colors">Questions</h3>
                <p className="text-xs text-gray-500 mt-0.5">Add, edit, import questions</p>
              </div>
              <ExternalLink className="h-4 w-4 text-gray-300 ml-auto shrink-0 group-hover:text-emerald-500" />
            </div>
          </Link>

          <Link
            to={`/instructor/assessments/${assessmentId}/settings`}
            className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-5 hover:shadow-md hover:border-indigo-200 transition-all"
          >
            <div className="flex items-start gap-3">
              <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
                <Settings className="h-5 w-5 text-indigo-600" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">Settings</h3>
                <p className="text-xs text-gray-500 mt-0.5">Schedule, duration, scoring</p>
              </div>
              <ExternalLink className="h-4 w-4 text-gray-300 ml-auto shrink-0 group-hover:text-indigo-500" />
            </div>
          </Link>

          <Link
            to={`/instructor/assessments/${assessmentId}/security`}
            className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-5 hover:shadow-md hover:border-violet-200 transition-all"
          >
            <div className="flex items-start gap-3">
              <div className="h-10 w-10 rounded-xl bg-violet-50 flex items-center justify-center shrink-0 group-hover:bg-violet-100 transition-colors">
                <Shield className="h-5 w-5 text-violet-600" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-gray-900 group-hover:text-violet-600 transition-colors">Security</h3>
                <p className="text-xs text-gray-500 mt-0.5">Proctoring & exam security</p>
              </div>
              <ExternalLink className="h-4 w-4 text-gray-300 ml-auto shrink-0 group-hover:text-violet-500" />
            </div>
          </Link>

          <Link
            to={`/instructor/assessments/${assessmentId}/students`}
            className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-5 hover:shadow-md hover:border-blue-200 transition-all"
          >
            <div className="flex items-start gap-3">
              <div className="h-10 w-10 rounded-xl bg-blue-50 flex items-center justify-center shrink-0 group-hover:bg-blue-100 transition-colors">
                <Users className="h-5 w-5 text-blue-600" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-gray-900 group-hover:text-blue-600 transition-colors">Students</h3>
                <p className="text-xs text-gray-500 mt-0.5">Bookings, slots, allocations</p>
              </div>
              <ExternalLink className="h-4 w-4 text-gray-300 ml-auto shrink-0 group-hover:text-blue-500" />
            </div>
          </Link>

          <Link
            to={`/instructor/assessments/${assessmentId}/results`}
            className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-5 hover:shadow-md hover:border-amber-200 transition-all"
          >
            <div className="flex items-start gap-3">
              <div className="h-10 w-10 rounded-xl bg-amber-50 flex items-center justify-center shrink-0 group-hover:bg-amber-100 transition-colors">
                <FileText className="h-5 w-5 text-amber-600" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-gray-900 group-hover:text-amber-600 transition-colors">Results</h3>
                <p className="text-xs text-gray-500 mt-0.5">Scores, performance reports</p>
              </div>
              <ExternalLink className="h-4 w-4 text-gray-300 ml-auto shrink-0 group-hover:text-amber-500" />
            </div>
          </Link>

          <Link
            to={`/instructor/assessments/${assessmentId}/configure`}
            className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-5 hover:shadow-md hover:border-gray-300 transition-all"
          >
            <div className="flex items-start gap-3">
              <div className="h-10 w-10 rounded-xl bg-gray-50 flex items-center justify-center shrink-0 group-hover:bg-gray-100 transition-colors">
                <Settings className="h-5 w-5 text-gray-600" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-gray-900 group-hover:text-gray-700 transition-colors">Configure</h3>
                <p className="text-xs text-gray-500 mt-0.5">Assessment type & compilers</p>
              </div>
              <ExternalLink className="h-4 w-4 text-gray-300 ml-auto shrink-0 group-hover:text-gray-500" />
            </div>
          </Link>
        </div>
      )}

      {/* Level Settings Note */}
      <div className="bg-emerald-50 border border-emerald-100 rounded-xl p-4">
        <p className="text-sm text-emerald-800">
          <strong>Level Settings:</strong> Pass marks: {selectedLevel?.passMarks ?? '—'}% · Max attempts: {selectedLevel?.attemptLimit ?? '∞'} · Requires approval: {selectedLevel?.requiresApproval ? 'Yes' : 'No'}
        </p>
      </div>
    </div>
  );
}
