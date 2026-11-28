import { useState, useMemo } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Plus, ChevronRight, BookOpen,
  HelpCircle, ClipboardCheck, Layers, Settings, Upload,
  FileText, Shield, ExternalLink, GraduationCap, Settings2,
  Globe, EyeOff, Trash2,
} from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import Badge from '../../components/ui/Badge';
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
import { getCourseLevels, getAssessmentByLevel } from '../../features/instructor/instructorService';
import QuizQuestionsManager from '../../components/quiz/QuizQuestionsManager';
import QuizSettingsModal from '../../components/quiz/QuizSettingsModal';
import { ASSESSMENT_STATUS } from '../../features/assessment/assessmentService';
import { assessmentFormatSummary, distinctSectionFormats } from '../../features/assessment/sectionFormats';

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
  const [quizDialogOpen, setQuizDialogOpen] = useState(false);
  const [quizVersion, setQuizVersion] = useState(0);

  // URL search params drive the initial level + tab so deep links (e.g. "My Assessments"
  // → course → level) land on the correct course-level view.
  const urlParams = new URLSearchParams(window.location.search);

  // Tab and level state
  const [activeTab, setActiveTab] = useState(() => urlParams.get('tab') || 'learning');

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
  const initialLevelId = urlParams.get('levelId');
  const [selectedLevelId, setSelectedLevelId] = useState(
    initialLevelId ? Number(initialLevelId) : null
  );

  // Set default selected level when levels load
  const effectiveLevelId = selectedLevelId || (sortedLevels.length > 0 ? sortedLevels[0].levelId : null);
  const selectedLevel = sortedLevels.find((l) => l.levelId === effectiveLevelId);

  // Keep the URL query in sync so refresh/back preserves the selected level + tab.
  const syncQueryParams = (nextLevelId, nextTab) => {
    const params = new URLSearchParams(window.location.search);
    if (nextLevelId) params.set('levelId', String(nextLevelId));
    else params.delete('levelId');
    if (nextTab) params.set('tab', nextTab);
    else params.delete('tab');
    const qs = params.toString();
    window.history.replaceState(null, '', `${window.location.pathname}${qs ? `?${qs}` : ''}`);
  };

  // Fetch the assessment for the selected level. Level-wise: each level manages
  // its own assessment independently. A level with no assessment shows an empty
  // state — we never fall back to a course-level (or another level's) assessment,
  // which would leak cross-level data and confuse the instructor.
  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['instructor-assessment-by-level', courseId, effectiveLevelId],
    queryFn: async () => {
      if (!effectiveLevelId) return { exists: false };
      const levelResult = await getAssessmentByLevel(effectiveLevelId);
      return levelResult && levelResult.assessmentId ? levelResult : { exists: false };
    },
    enabled: activeTab === 'assessment' && !!effectiveLevelId,
  });
  
  // Hoisted so the memos below can depend on the stable array identity instead of
  // an optional chain (which the React Compiler cannot preserve as a dep).
  const courseModules = course?.modules;

  // Filter modules by selected level
  const levelModules = useMemo(() => {
    if (!effectiveLevelId || !courseModules) return [];
    return courseModules.filter((m) => m.level?.levelId === Number(effectiveLevelId));
  }, [courseModules, effectiveLevelId]);

  // Modules not linked to any level
  const unlinkedModules = useMemo(() => {
    if (!courseModules) return [];
    return courseModules.filter((m) => !m.level || !sortedLevels.some((l) => l.levelId === m.level?.levelId));
  }, [courseModules, sortedLevels]);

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
    <div className="pb-8">
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/instructor/courses" className="hover:text-indigo-600 transition-colors">My Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/instructor/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
          {course.title}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link
          to={`/instructor/courses/${courseId}/levels/${selectedLevel?.levelId}`}
          className="hover:text-indigo-600 transition-colors truncate max-w-[220px]"
        >
          {selectedLevel ? `Level ${selectedLevel.levelNumber} · ${selectedLevel.title}` : 'Levels'}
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
        backTo={selectedLevel ? `/instructor/courses/${courseId}/levels/${selectedLevel.levelId}` : `/instructor/courses/${courseId}`}
        backLabel={selectedLevel ? 'Back to Level' : 'Back to Course'}
      >
        <div className="flex items-center gap-3">
          <Badge variant="blue" className="bg-white/15 text-white ring-white/25 border-0">{course.category}</Badge>
        </div>
      </PageHeader>

      {/* Level Selector */}
      {sortedLevels.length > 0 && (
        <div className="mt-5 mb-4">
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
                  onClick={() => { setSelectedLevelId(level.levelId); syncQueryParams(level.levelId, activeTab); }}
                  className={`inline-flex items-center gap-2 px-3.5 py-2 rounded-xl text-sm font-medium transition-all border ${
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
        <div className="mt-5">
          <div className="flex items-center gap-1 overflow-x-auto pb-1 border-b border-gray-200">
            {TABS.map((tab) => {
              const Icon = tab.icon;
              const isActive = activeTab === tab.key;
              return (
                <button
                  key={tab.key}
                  onClick={() => { setActiveTab(tab.key); syncQueryParams(effectiveLevelId, tab.key); }}
                  className={`flex items-center gap-1.5 px-3.5 py-2 text-sm font-medium rounded-t-xl transition-colors whitespace-nowrap border-b-2 -mb-px ${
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
          levelId={effectiveLevelId}
          levelTitle={selectedLevel?.title}
          levelNumber={selectedLevel?.levelNumber}
          onUploadSuccess={invalidate}
          onAddModule={() => setModuleModalOpen(true)}
          onAddLesson={(moduleId, type) => { setActiveModuleId(moduleId); setLessonModalType(type); }}
          onEditModule={(module) => setEditingModule(module)}
          onDeleteModule={(module) => setDeletingModule(module)}
          onPreviewLesson={(lesson, moduleId) => setPreviewLesson({ ...lesson, moduleId })}
          onEditLesson={(lesson, moduleId) => setEditingLesson({ ...lesson, moduleId })}
          onDeleteLesson={(lesson, moduleId) => setDeletingLesson({ ...lesson, moduleId })}
          onLinkModuleToLevel={handleLinkModuleToLevel}
        />
      )}

      {effectiveLevelId && activeTab === 'quiz' && (
        <QuizTab
          key={quizVersion}
          courseId={courseId}
          levelId={effectiveLevelId}
          selectedLevel={selectedLevel}
          onOpenQuizManager={() => setQuizDialogOpen(true)}
          onChanged={() => {
            invalidate();
            setQuizVersion((v) => v + 1);
          }}
        />
      )}

      {effectiveLevelId && activeTab === 'assessment' && (
        <AssessmentTab
          courseId={courseId}
          levelId={effectiveLevelId}
          assessment={assessment}
          isLoading={loadingAssessment}
          selectedLevel={selectedLevel}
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
      {quizDialogOpen && (
        <QuizModal
          levelId={effectiveLevelId}
          levelTitle={selectedLevel?.title || 'Overall Quiz'}
          levelPassPercent={selectedLevel?.quizPassPercent}
          onClose={() => setQuizDialogOpen(false)}
          onChanged={() => {
            invalidate();
            setQuizVersion((v) => v + 1);
          }}
        />
      )}
    </div>
  );
}

// ─── Learning Tab ──────────────────────────────────────────────────────────

function LearningTab({
  levelModules, unlinkedModules, courseId, levelId, levelTitle, levelNumber,
  onUploadSuccess, onAddModule, onAddLesson, onEditModule, onDeleteModule,
  onPreviewLesson, onEditLesson, onDeleteLesson, onLinkModuleToLevel,
}) {
  const levelLabel = `${levelNumber != null ? `Level ${levelNumber} · ` : ''}${levelTitle || 'Selected Level'}`;

  return (
    <div className="space-y-4 mt-4">
      {/* Level-scoped content toolbar — CSV template/bulk upload and Add Module
          act on the SELECTED level only, so the level is always explicit. */}
      <div className="flex flex-wrap items-center justify-between gap-3 bg-white rounded-2xl border border-gray-200 shadow-sm px-4 py-3">
        <div className="flex items-center gap-3 min-w-0">
          <div className="h-9 w-9 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0">
            <GraduationCap className="h-4.5 w-4.5 text-indigo-600" />
          </div>
          <div className="min-w-0">
            <p className="text-sm font-semibold text-gray-900 truncate">{levelLabel}</p>
            <p className="text-xs text-gray-500">CSV template, bulk upload, and new modules apply to this level only</p>
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2.5">
          <CSVUploadToolbar courseId={courseId} levelId={levelId} levelTitle={levelTitle} onUploadSuccess={onUploadSuccess} />
          <button
            onClick={onAddModule}
            className="inline-flex items-center gap-1.5 px-4 py-2.5 bg-indigo-600 text-white rounded-lg text-sm font-medium hover:bg-indigo-700 shadow-sm transition-colors"
          >
            <Plus className="h-4 w-4" /> Add Module
          </button>
        </div>
      </div>

      {/* Level Modules */}
      {levelModules.length > 0 ? (
        levelModules.map((module, idx) => (
          <ModuleAccordion
            key={module.moduleId}
            module={module}
            index={idx}
            onAddLesson={(type) => onAddLesson(module.moduleId, type)}
            onEditModule={() => onEditModule(module)}
            onDeleteModule={() => onDeleteModule(module)}
            onPreviewLesson={(lesson) => onPreviewLesson(lesson, module.moduleId)}
            onEditLesson={(lesson) => onEditLesson(lesson, module.moduleId)}
            onDeleteLesson={(lesson) => onDeleteLesson(lesson, module.moduleId)}
          />
        ))
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 p-10 text-center">
          <BookOpen className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No modules linked to this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Add a module or upload a CSV using the toolbar above to start building the learning content
            for this level.
          </p>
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

function QuizTab({ courseId, levelId, selectedLevel, onOpenQuizManager, onChanged }) {
  const queryClient = useQueryClient();
  const [deletingQuiz, setDeletingQuiz] = useState(null);
  const [editingQuiz, setEditingQuiz] = useState(null);

  const { data: quizzes = [], isLoading } = useQuery({
    queryKey: ['instructor-level-quiz', courseId, levelId],
    queryFn: () => api.get(`/instructor/levels/${levelId}/quiz`).then((res) => res.data || []),
    enabled: !!levelId,
  });

  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['instructor-level-quiz'] });
    queryClient.invalidateQueries({ queryKey: ['student-quiz-start'] });
    queryClient.invalidateQueries({ queryKey: ['course-player'] });
    queryClient.invalidateQueries({ queryKey: ['level-quiz'] });
    queryClient.invalidateQueries({ queryKey: ['admin-level-quiz'] });
    queryClient.invalidateQueries({ queryKey: ['course-levels'] });
    queryClient.invalidateQueries({ queryKey: ['assessment-unlock'] });
    onChanged?.();
  };

  const togglePublishQuiz = async (quiz) => {
    try {
      const newStatus = !(quiz.published !== false);
      await api.patch(`/instructor/levels/${levelId}/quiz/${quiz.quizId}/publish`, null, {
        params: { published: newStatus },
      });
      toast.success(newStatus ? 'Quiz published! Visible in Student Portal.' : 'Quiz unpublished (draft mode).');
      await queryClient.invalidateQueries({ queryKey: ['instructor-level-quiz', courseId, levelId] });
      invalidateAll();
    } catch (err) {
      console.error('Failed to toggle publish:', err);
      toast.error('Failed to update quiz publish status.');
    }
  };

  const handleDeleteQuiz = async () => {
    try {
      await api.delete(`/instructor/levels/${levelId}/quiz/${deletingQuiz.quizId}`);
      toast.success('Overall quiz deleted.');
      await queryClient.invalidateQueries({ queryKey: ['instructor-level-quiz', courseId, levelId] });
      invalidateAll();
      setDeletingQuiz(null);
    } catch {
      toast.error('Failed to delete overall quiz.');
    }
  };

  const totalQuestions = quizzes.reduce((acc, q) => acc + (q.questions?.length || 0), 0);

  return (
    <div className="space-y-4 mt-4">
      {/* Level-scoped Overall Quiz toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-3 bg-white rounded-2xl border border-gray-200 shadow-sm px-4 py-3">
        <div className="flex items-center gap-3 min-w-0">
          <div className="h-9 w-9 rounded-xl bg-violet-50 flex items-center justify-center shrink-0">
            <HelpCircle className="h-4.5 w-4.5 text-violet-600" />
          </div>
          <div className="min-w-0">
            <p className="text-sm font-semibold text-gray-900 truncate">
              {selectedLevel ? `Level ${selectedLevel.levelNumber} · ${selectedLevel.title}` : 'Selected Level'} — Overall Quiz
            </p>
            <p className="text-xs text-gray-500">
              Pass threshold: {selectedLevel?.quizPassPercent ?? '—'}% · Students take this once ALL modules in the level are completed
            </p>
          </div>
        </div>
        <button
          onClick={onOpenQuizManager}
          className="inline-flex items-center gap-1.5 px-4 py-2.5 bg-violet-600 text-white rounded-lg text-sm font-medium hover:bg-violet-700 shadow-sm transition-colors"
        >
          <Upload className="h-4 w-4" /> Configure Overall Quiz
        </button>
      </div>

      {isLoading ? (
        <div className="bg-white rounded-2xl border border-gray-200 p-10 text-center">
          <LoadingSpinner message="Loading overall quiz..." className="h-24" />
        </div>
      ) : quizzes.length === 0 ? (
        <div className="bg-white rounded-2xl border border-gray-200 p-10 text-center">
          <HelpCircle className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No Overall Quiz for this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-md mx-auto">
            Configure the level&rsquo;s overall quiz. Students must pass it (at the threshold above) after
            completing all modules to unlock Slot Booking for the level assessment.
          </p>
          <button
            onClick={onOpenQuizManager}
            className="mt-4 inline-flex items-center gap-2 text-sm font-medium text-violet-600 hover:text-violet-700"
          >
            <Upload className="h-4 w-4" /> Configure Overall Quiz
          </button>
        </div>
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-5 py-4 border-b border-gray-100 flex items-center justify-between">
            <div className="flex items-center gap-3">
              <div className="h-9 w-9 rounded-xl bg-violet-50 flex items-center justify-center">
                <HelpCircle className="h-4.5 w-4.5 text-violet-600" />
              </div>
              <div>
                <h3 className="text-sm font-semibold text-gray-900">Overall Quiz</h3>
                <p className="text-xs text-gray-500">
                  {quizzes.length} quiz{quizzes.length !== 1 ? 'zes' : ''} · {totalQuestions} question{totalQuestions !== 1 ? 's' : ''} in pool
                </p>
              </div>
            </div>
          </div>
          <div className="divide-y divide-gray-50">
            {quizzes.map((quiz) => {
              const isPub = quiz.published !== false;
              return (
                <div key={quiz.quizId}>
                  <div className="px-5 py-3.5 flex flex-wrap items-center justify-between gap-3 hover:bg-gray-50/50 transition-colors">
                  <div className="flex items-center gap-3 min-w-[200px] flex-1">
                    <div className="h-8 w-8 rounded-lg bg-violet-50 flex items-center justify-center shrink-0">
                      <HelpCircle className="h-4 w-4 text-violet-600" />
                    </div>
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <p className="text-sm font-semibold text-gray-900">{quiz.title}</p>
                        <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border ${
                          isPub
                            ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                            : 'bg-amber-50 text-amber-700 border-amber-200'
                        }`}>
                          {isPub ? (
                            <><Globe className="h-3 w-3" /> Published</>
                          ) : (
                            <><EyeOff className="h-3 w-3" /> Draft (Hidden)</>
                          )}
                        </span>
                      </div>
                      {quiz.description && (
                        <p className="text-xs text-gray-500 mt-0.5 truncate">{quiz.description}</p>
                      )}
                    </div>
                  </div>

                  <div className="flex items-center gap-2 flex-wrap">
                    <Badge variant="indigo">{quiz.questions?.length || 0} questions</Badge>
                    <Badge variant="gray">{quiz.marksPerQuestion || 1} mark/q</Badge>
                    <Badge variant="purple" title="Level Quiz Pass % — the authoritative pass threshold for progression">
                      {selectedLevel?.quizPassPercent ?? quiz.passingPercentage ?? 50}% pass
                    </Badge>
                    {quiz.questionsPerAttempt ? (
                      <Badge variant="purple">{quiz.questionsPerAttempt} per attempt</Badge>
                    ) : (
                      <Badge variant="gray">All per attempt</Badge>
                    )}
                    {quiz.durationMinutes > 0 && (
                      <Badge variant="yellow">{quiz.durationMinutes} min</Badge>
                    )}
                    <button
                      type="button"
                      onClick={() => setEditingQuiz(quiz)}
                      className="ml-2 p-1.5 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50"
                      title="Edit quiz settings (title, QPA, marks, pass %, duration, publish status)"
                    >
                      <Settings2 className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => togglePublishQuiz(quiz)}
                      className={`ml-2 px-2.5 py-1 text-xs font-semibold rounded-lg border transition-colors ${
                        isPub
                          ? 'text-amber-700 bg-amber-50 hover:bg-amber-100 border-amber-200'
                          : 'text-emerald-700 bg-emerald-50 hover:bg-emerald-100 border-emerald-200'
                      }`}
                      title={isPub ? 'Unpublish quiz (hide from students)' : 'Publish quiz (visible to students)'}
                    >
                      {isPub ? 'Unpublish' : 'Publish'}
                    </button>
                    <button
                      type="button"
                      onClick={() => setDeletingQuiz(quiz)}
                      className="p-1.5 rounded-lg text-gray-400 hover:text-red-500 hover:bg-red-50"
                      title="Delete overall quiz"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                  </div>
                  <QuizQuestionsManager levelId={levelId} quiz={quiz} onChanged={invalidateAll} />
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Info Banner */}
      <div className="bg-violet-50 border border-violet-100 rounded-xl p-4">
        <p className="text-sm text-violet-800">
          <strong>Note:</strong> The Overall Quiz is the single quiz for this level. Quiz questions, timing,
          marks, and passing criteria are saved directly in the quiz and synchronized with the Student Portal.
          Students can take it only after completing every module in the level, and passing it unlocks Slot
          Booking for the level&rsquo;s assessment.
        </p>
      </div>

      {editingQuiz && (
        <QuizSettingsModal
          levelId={levelId}
          quiz={editingQuiz}
          levelPassPercent={selectedLevel?.quizPassPercent}
          onClose={() => setEditingQuiz(null)}
          onChanged={() => {
            queryClient.invalidateQueries({ queryKey: ['instructor-level-quiz', courseId, levelId] });
            invalidateAll();
          }}
        />
      )}

      <ConfirmDialog
        isOpen={!!deletingQuiz}
        onClose={() => setDeletingQuiz(null)}
        onConfirm={handleDeleteQuiz}
        title="Delete Overall Quiz"
        message={
          <p>
            Are you sure you want to delete &ldquo;<span className="font-semibold">{deletingQuiz?.title}</span>&rdquo;
            and all its questions? This cannot be undone.
          </p>
        }
        confirmLabel="Delete"
        variant="danger"
      />
    </div>
  );
}

// ─── Assessment Tab ────────────────────────────────────────────────────────

function AssessmentTab({ assessment, isLoading, selectedLevel }) {
  const assessmentId = assessment?.assessmentId;

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment..." className="h-32" />;
  }

  if (!assessment || assessment.exists === false) {
    return (
      <div className="bg-white rounded-2xl border border-gray-200 p-10 text-center mt-4">
        <ClipboardCheck className="h-12 w-12 mx-auto text-gray-300 mb-3" />
        <h3 className="text-base font-semibold text-gray-700">No assessment for this level</h3>
        <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
          {selectedLevel?.title ? (
            <>
              <span className="font-semibold">{selectedLevel.title}</span> has no assessment yet.
              Each level manages its own assessment independently — questions, settings, security,
              students, and results are scoped to this level.
            </>
          ) : (
            'This course has no assessment. Each level manages its own assessment independently.'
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


// A card used to label itself with sections[0]'s category/type, which hid every
// other section's format. This summarises every section instead.
const formatSummaryOf = (a) => assessmentFormatSummary(a)?.label || null;
const formatDetailOf = (a) => distinctSectionFormats(a)
  .map((f) => `${f.label}: ${f.sectionTitles.join(', ')}`)
  .join(' \u00b7 ') || null;

  const statusVariant =
    assessment.status === 'SCHEDULED' ? 'blue' :
    assessment.status === 'COMPLETED' ? 'green' :
    assessment.status === 'IN_PROGRESS' ? 'yellow' :
    assessment.status === 'DRAFT' ? 'gray' : 'gray';

  return (
    <div className="space-y-4 mt-4">
      {/* Assessment Info Card */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-4">
        <div className="flex flex-wrap items-center gap-3 mb-3">
          <h3 className="text-sm font-semibold text-gray-900">{assessment.title}</h3>
          <Badge variant={statusVariant}>
            {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
          </Badge>
          {assessment.category?.name && <Badge variant="blue">{assessment.category.name}</Badge>}
          {(assessment.type?.name || formatSummaryOf(assessment)) && (
            <Badge variant="indigo" title={formatDetailOf(assessment)}>
              {assessment.type?.name || formatSummaryOf(assessment)}
            </Badge>
          )}
        </div>
        <div className="flex flex-wrap items-center gap-4 text-xs text-gray-500">
          <span>{assessment.questions?.length || 0} question{(assessment.questions?.length || 0) !== 1 ? 's' : ''}</span>
          {assessment.durationMinutes && <span>{assessment.durationMinutes} min</span>}
          {assessment.scheduledAt && assessment.status !== 'DRAFT' && (
            <span>Scheduled: {new Date(assessment.scheduledAt).toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: 'numeric', timeZone: 'Asia/Kolkata' })}</span>
          )}
        </div>
</div>

      {/* Assessment Action Cards */}
      {assessmentId && (
        <>
          <div className="flex items-center gap-2 pt-1">
            <Layers className="h-4 w-4 text-gray-500" />
            <h2 className="text-sm font-semibold text-gray-900">Assessment Management</h2>
          </div>
          <div className="grid grid-cols-2 md:grid-cols-3 xl:grid-cols-6 gap-3">
            {[
              { to: `/instructor/assessments/${assessmentId}/questions`, label: 'Questions', sub: 'Add, edit, import', icon: Upload, tile: 'bg-emerald-50 group-hover:bg-emerald-100', text: 'text-emerald-600', hover: 'hover:border-emerald-200', titleHover: 'group-hover:text-emerald-600' },
              { to: `/instructor/assessments/${assessmentId}/settings`, label: 'Settings', sub: 'Schedule, scoring', icon: Settings, tile: 'bg-indigo-50 group-hover:bg-indigo-100', text: 'text-indigo-600', hover: 'hover:border-indigo-200', titleHover: 'group-hover:text-indigo-600' },
              { to: `/instructor/assessments/${assessmentId}/security`, label: 'Security', sub: 'Proctoring controls', icon: Shield, tile: 'bg-violet-50 group-hover:bg-violet-100', text: 'text-violet-600', hover: 'hover:border-violet-200', titleHover: 'group-hover:text-violet-600' },
              /* No roll-call tile here. Marking present is a cross-cohort action, so it lives
                 once under Live Monitoring → Assessment Attendances, which shows every course
                 at once. A per-assessment copy here meant two entrances to one record. */
              { to: `/instructor/assessments/${assessmentId}/results`, label: 'Results', sub: 'Scores, reports', icon: FileText, tile: 'bg-amber-50 group-hover:bg-amber-100', text: 'text-amber-600', hover: 'hover:border-amber-200', titleHover: 'group-hover:text-amber-600' },
              { to: `/instructor/assessments/${assessmentId}/configure`, label: 'Configure', sub: 'Type & compilers', icon: Settings2, tile: 'bg-gray-100 group-hover:bg-gray-200', text: 'text-gray-600', hover: 'hover:border-gray-300', titleHover: 'group-hover:text-gray-800' },
            ].map((item) => {
              const Icon = item.icon;
              return (
                <Link
                  key={item.label}
                  to={item.to}
                  className={`group bg-white rounded-xl border border-gray-200 shadow-sm p-3.5 hover:shadow-md ${item.hover} transition-all`}
                >
                  <div className="flex items-center gap-2.5">
                    <div className={`h-9 w-9 rounded-lg ${item.tile} flex items-center justify-center shrink-0 transition-colors`}>
                      <Icon className={`h-4.5 w-4.5 ${item.text}`} />
                    </div>
                    <div className="min-w-0">
                      <h3 className={`text-sm font-semibold text-gray-900 transition-colors ${item.titleHover}`}>{item.label}</h3>
                      <p className="text-xs text-gray-500 truncate">{item.sub}</p>
                    </div>
                  </div>
                </Link>
              );
            })}
          </div>
        </>
      )}

      {/* Level Settings Note */}
      <div className="bg-emerald-50 border border-emerald-100 rounded-xl p-4">
        <p className="text-sm text-emerald-800">
          <strong>Level Settings:</strong> Pass marks: {selectedLevel?.passMarks ?? '—'}% · Max attempts: {selectedLevel?.attemptLimit ?? '∞'}
        </p>
      </div>
    </div>
  );
}
