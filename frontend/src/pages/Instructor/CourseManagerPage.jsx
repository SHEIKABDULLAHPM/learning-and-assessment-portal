import { useState, useRef } from 'react';
import { useParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Plus, UploadCloud, Video, FileText, File, Download, Loader2, HelpCircle, Edit2, Trash2,
} from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import Accordion from '../../components/ui/Accordion';
import Badge from '../../components/ui/Badge';
import EmptyState from '../../components/ui/EmptyState';
import QuizModal from '../../components/ui/QuizModal';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import LessonRow from '../../components/instructor/LessonRow';
import LessonPreviewModal from '../../components/instructor/LessonPreviewModal';
import AddModuleModal from '../../components/instructor/AddModuleModal';
import AddLessonModal from '../../components/instructor/AddLessonModal';
import EditModuleModal from '../../components/instructor/EditModuleModal';
import EditLessonModal from '../../components/instructor/EditLessonModal';

/** Generate & download a sample CSV template */
function downloadCSVTemplate() {
  const headers = 'ModuleTitle,LessonTitle,LessonType,LessonContent';
  const sampleRows = [
    'Introduction to Java,What is Java?,VIDEO,https://www.youtube.com/watch?v=example1',
    'Introduction to Java,Java History,TEXT,Java was developed by Sun Microsystems in 1995.',
    'Introduction to Java,Java Setup Guide,PDF,https://drive.google.com/file/d/xxx/view?usp=sharing',
    'Data Types & Variables,Primitive Types,VIDEO,https://www.youtube.com/watch?v=example2',
    'Data Types & Variables,Type Casting Notes,TEXT,Implicit and explicit type casting in Java.',
  ];
  const csvContent = [headers, ...sampleRows].join('\n');
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = 'course_content_template.csv';
  link.click();
  URL.revokeObjectURL(url);
}

export default function CourseManagerPage() {
  const { courseId } = useParams();
  const queryClient = useQueryClient();
  const fileInputRef = useRef(null);
  const [isUploadingCSV, setIsUploadingCSV] = useState(false);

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

  /** CSV bulk upload handler */
  const handleCSVUpload = async (event) => {
    const file = event.target.files[0];
    if (!file) return;
    setIsUploadingCSV(true);
    const formData = new FormData();
    formData.append('file', file);
    try {
      await api.post(`/courses/${courseId}/bulk-upload`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      toast.success('Course content uploaded successfully!');
      invalidate();
    } catch (error) {
      const msg = error.response?.data || 'Failed to upload CSV. Please check the format.';
      toast.error(typeof msg === 'string' ? msg : 'Failed to upload CSV.');
    } finally {
      setIsUploadingCSV(false);
      event.target.value = null;
    }
  };

  // Fetch course + modules + lessons
  const { data: course, isLoading } = useQuery({
    queryKey: ['course-details', courseId],
    queryFn: async () => {
      const courseRes = await api.get(`/courses/${courseId}`);
      const modulesRes = await api.get(`/courses/${courseId}/modules`);
      return { ...courseRes.data, modules: modulesRes.data };
    },
  });

  /** Delete module handler (used by ConfirmDialog) */
  const handleDeleteModule = async () => {
    await api.delete(`/modules/${deletingModule.moduleId}`);
    toast.success('Module deleted!');
    invalidate();
    setDeletingModule(null);
  };

  /** Delete lesson handler (used by ConfirmDialog) */
  const handleDeleteLesson = async () => {
    await api.delete(`/modules/${deletingLesson.moduleId}/lessons/${deletingLesson.lessonId}`);
    toast.success('Lesson deleted!');
    invalidate();
    setDeletingLesson(null);
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading curriculum..." className="h-64" />;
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
            <button
              onClick={downloadCSVTemplate}
              className="inline-flex items-center px-4 py-2.5 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 font-medium text-sm"
            >
              <Download className="h-4 w-4 mr-2" /> CSV Template
            </button>
            <input type="file" accept=".csv" ref={fileInputRef} onChange={handleCSVUpload} className="hidden" />
            <button
              onClick={() => fileInputRef.current.click()}
              disabled={isUploadingCSV}
              className="inline-flex items-center px-4 py-2.5 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 font-medium text-sm shadow-sm"
            >
              {isUploadingCSV ? <Loader2 className="animate-spin h-4 w-4 mr-2" /> : <UploadCloud className="h-4 w-4 mr-2" />}
              {isUploadingCSV ? 'Uploading...' : 'Bulk Upload CSV'}
            </button>
            <button
              onClick={() => setModuleModalOpen(true)}
              className="inline-flex items-center px-5 py-2.5 bg-blue-600 text-white rounded-lg hover:bg-blue-700 font-medium text-sm shadow-sm"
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
              <div className="flex gap-3">
                <button onClick={downloadCSVTemplate} className="inline-flex items-center px-4 py-2 border border-gray-300 text-gray-700 rounded-lg text-sm hover:bg-gray-50">
                  <Download className="h-4 w-4 mr-2" /> Download CSV Template
                </button>
                <button onClick={() => setModuleModalOpen(true)} className="inline-flex items-center px-4 py-2 bg-blue-600 text-white rounded-lg text-sm hover:bg-blue-700">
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

// ─── Module Accordion (local to this page) ──────────────────────────────────

function ModuleAccordion({
  module,
  index,
  onAddLesson,
  onQuiz,
  onEditModule,
  onDeleteModule,
  onPreviewLesson,
  onEditLesson,
  onDeleteLesson,
}) {
  const videos = (module.lessons || []).filter((l) => l.contentType === 'VIDEO');
  const notes  = (module.lessons || []).filter((l) => l.contentType === 'PDF' || l.contentType === 'TEXT');

  return (
    <Accordion
      title={`Module ${index + 1}: ${module.title}`}
      badge={`${module.lessons?.length || 0} lessons`}
      defaultOpen={index === 0}
      actions={
        <div className="flex items-center gap-1">
          <button onClick={() => onAddLesson('VIDEO')} className="inline-flex items-center px-2.5 py-1.5 text-xs bg-white border border-gray-200 rounded-md hover:bg-blue-50 text-blue-600 font-medium">
            <Video className="h-3 w-3 mr-1" /> Video
          </button>
          <button onClick={() => onAddLesson('PDF')} className="inline-flex items-center px-2.5 py-1.5 text-xs bg-white border border-gray-200 rounded-md hover:bg-orange-50 text-orange-600 font-medium">
            <File className="h-3 w-3 mr-1" /> PDF
          </button>
          <button onClick={() => onAddLesson('TEXT')} className="inline-flex items-center px-2.5 py-1.5 text-xs bg-white border border-gray-200 rounded-md hover:bg-green-50 text-green-600 font-medium">
            <FileText className="h-3 w-3 mr-1" /> Note
          </button>
          <button onClick={onQuiz} className="inline-flex items-center px-2.5 py-1.5 text-xs bg-white border border-gray-200 rounded-md hover:bg-purple-50 text-purple-600 font-medium">
            <HelpCircle className="h-3 w-3 mr-1" /> Quiz
          </button>
          <div className="w-px h-6 bg-gray-200 mx-1" />
          <button onClick={onEditModule} className="p-1.5 rounded-md text-gray-400 hover:text-gray-700 hover:bg-gray-100" title="Edit Module">
            <Edit2 className="h-4 w-4" />
          </button>
          <button onClick={onDeleteModule} className="p-1.5 rounded-md text-gray-400 hover:text-red-600 hover:bg-red-50" title="Delete Module">
            <Trash2 className="h-4 w-4" />
          </button>
        </div>
      }
    >
      {videos.length === 0 && notes.length === 0 ? (
        <div className="p-6 text-center text-sm text-gray-400 italic">No lessons yet. Add a video, PDF, or note above.</div>
      ) : (
        <div className="divide-y divide-gray-100">
          <LessonSection icon={Video} label="Videos" color="blue" lessons={videos} onPreview={onPreviewLesson} onEdit={onEditLesson} onDelete={onDeleteLesson} />
          <LessonSection icon={FileText} label="Notes & Resources" color="green" lessons={notes} onPreview={onPreviewLesson} onEdit={onEditLesson} onDelete={onDeleteLesson} />
        </div>
      )}
    </Accordion>
  );
}

// ─── Lesson Section (videos / notes grouping) ───────────────────────────────

function LessonSection({ icon, label, color, lessons, onPreview, onEdit, onDelete }) {
  const colorMap = {
    blue:  { bg: 'bg-blue-50/60', border: 'border-blue-100', icon: 'text-blue-500', heading: 'text-blue-700', count: 'text-blue-400' },
    green: { bg: 'bg-green-50/60', border: 'border-green-100', icon: 'text-green-500', heading: 'text-green-700', count: 'text-green-400' },
  };
  const c = colorMap[color] || colorMap.blue;

  return (
    <div>
      <div className={`flex items-center gap-2 px-5 py-2.5 ${c.bg} border-b ${c.border}`}>
        {icon && icon({ className: `h-4 w-4 ${c.icon}` })}
        <span className={`text-xs font-semibold ${c.heading} uppercase tracking-wide`}>{label}</span>
        <span className={`text-xs ${c.count} ml-auto`}>{lessons.length}</span>
      </div>
      {lessons.length === 0 ? (
        <div className="px-5 py-3 text-xs text-gray-400 italic">No {label.toLowerCase()} added</div>
      ) : (
        <div className="divide-y divide-gray-50">
          {lessons.map((lesson) => (
            <LessonRow
              key={lesson.lessonId}
              lesson={lesson}
              onPreview={() => onPreview(lesson)}
              onEdit={() => onEdit(lesson)}
              onDelete={() => onDelete(lesson)}
            />
          ))}
        </div>
      )}
    </div>
  );
}
