import { useState } from 'react';
import { useParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, File, Download } from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import { downloadCSVTemplate } from '../../lib/utils';
import Badge from '../../components/ui/Badge';
import EmptyState from '../../components/ui/EmptyState';
import QuizModal from '../../components/ui/QuizModal';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import LessonPreviewModal from '../../components/instructor/LessonPreviewModal';
import AddModuleModal from '../../components/instructor/AddModuleModal';
import AddLessonModal from '../../components/instructor/AddLessonModal';
import EditModuleModal from '../../components/instructor/EditModuleModal';
import EditLessonModal from '../../components/instructor/EditLessonModal';
import ModuleAccordion from '../../components/instructor/ModuleAccordion';
import CSVUploadToolbar from '../../components/instructor/CSVUploadToolbar';
import PracticeProblemsSection from '../../components/instructor/PracticeProblemsSection';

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

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['course-details', courseId] });

  // Fetch course + modules + lessons
  const { data: course, isLoading, isError } = useQuery({
    queryKey: ['course-details', courseId],
    queryFn: async () => {
      const courseRes = await api.get(`/courses/${courseId}`);
      const modulesRes = await api.get(`/courses/${courseId}/modules`);
      return { ...courseRes.data, modules: modulesRes.data };
    },
  });

  /** Delete module handler (used by ConfirmDialog) */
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

  /** Delete lesson handler (used by ConfirmDialog) */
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

  if (isLoading) {
    return <LoadingSpinner message="Loading curriculum..." className="h-64" />;
  }

  if (isError || !course) {
    return (
      <div className="text-center py-12">
        <p className="text-red-500">Failed to load course details. Please try again.</p>
      </div>
    );
  }

  const totalLessons = course.modules.reduce((sum, m) => sum + (m.lessons?.length || 0), 0);

  return (
    <div className="max-w-5xl mx-auto pb-20">
      <PageHeader
        title={course.title}
        backTo="/instructor/courses"
        backLabel="Back to Courses"
        actions={
          <>
            <CSVUploadToolbar courseId={courseId} onUploadSuccess={invalidate} />
            <button
              onClick={() => setModuleModalOpen(true)}
              className="inline-flex items-center px-5 py-2.5 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 font-medium text-sm shadow-sm"
            >
              <Plus className="h-4 w-4 mr-2" /> Add Module
            </button>
          </>
        }
      >
        <div className="flex items-center gap-3 mt-2">
          <Badge variant="blue">{course.category}</Badge>
          <span className="text-sm text-gray-400">
            {course.modules.length} module{course.modules.length !== 1 ? 's' : ''} &middot; {totalLessons} lesson{totalLessons !== 1 ? 's' : ''}
          </span>
        </div>
      </PageHeader>

      {/* Modules (Accordion) */}
      <div className="space-y-4">
        {course.modules.length === 0 ? (
          <EmptyState
            icon={File}
            title="No modules yet"
            description="Start building your curriculum by adding a module or uploading a CSV file."
            action={
              <div className="flex flex-wrap gap-3">
                <button onClick={downloadCSVTemplate} className="inline-flex items-center px-4 py-2 border border-gray-300 text-gray-700 rounded-lg text-sm hover:bg-gray-50">
                  <Download className="h-4 w-4 mr-2" /> Download CSV Template
                </button>
                <button onClick={() => setModuleModalOpen(true)} className="inline-flex items-center px-4 py-2 bg-indigo-600 text-white rounded-lg text-sm hover:bg-indigo-700">
                  <Plus className="h-4 w-4 mr-2" /> Add First Module
                </button>
              </div>
            }
          />
        ) : (
          course.modules.map((module, idx) => (
            <ModuleAccordion
              key={module.moduleId}
              module={module}
              index={idx}
              onAddLesson={(type) => { setActiveModuleId(module.moduleId); setLessonModalType(type); }}
              onQuiz={() => setQuizModule(module)}
              onEditModule={() => setEditingModule(module)}
              onDeleteModule={() => setDeletingModule(module)}
              onPreviewLesson={(lesson) => setPreviewLesson({ ...lesson, moduleId: module.moduleId })}
              onEditLesson={(lesson) => setEditingLesson({ ...lesson, moduleId: module.moduleId })}
              onDeleteLesson={(lesson) => setDeletingLesson({ ...lesson, moduleId: module.moduleId })}
            />
          ))
        )}
      </div>

      {/* Practice Problems Section */}
      <div className="mt-8">
        <PracticeProblemsSection />
      </div>

      {/* ===== MODALS ===== */}
      {isModuleModalOpen && (
        <AddModuleModal courseId={courseId} onClose={() => setModuleModalOpen(false)} onSuccess={invalidate} />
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
