import { Video, FileText, File, HelpCircle, Edit2, Trash2 } from 'lucide-react';
import Accordion from '../ui/Accordion';
import LessonSection from './LessonSection';

/**
 * Expandable module card with lesson sections and action buttons.
 * @param {object} module - { moduleId, title, lessons }
 * @param {number} index - Zero-based position in the list
 * @param {function} onAddLesson - (type: 'VIDEO'|'PDF'|'TEXT') => void
 * @param {function} onQuiz - () => void
 * @param {function} onEditModule - () => void
 * @param {function} onDeleteModule - () => void
 * @param {function} onPreviewLesson - (lesson) => void
 * @param {function} onEditLesson - (lesson) => void
 * @param {function} onDeleteLesson - (lesson) => void
 */
export default function ModuleAccordion({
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
  const notes = (module.lessons || []).filter((l) => l.contentType === 'PDF' || l.contentType === 'TEXT');

  return (
    <Accordion
      title={`Module ${index + 1}: ${module.title}`}
      badge={`${module.lessons?.length || 0} lessons`}
      defaultOpen={index === 0}
      actions={
        <div className="flex items-center gap-1">
          <button
            onClick={() => onAddLesson('VIDEO')}
            className="inline-flex items-center px-2.5 py-1.5 text-xs bg-white border border-gray-200 rounded-md hover:bg-indigo-50 text-indigo-600 font-medium"
          >
            <Video className="h-3 w-3 mr-1" /> Video
          </button>
          <button
            onClick={() => onAddLesson('PDF')}
            className="inline-flex items-center px-2.5 py-1.5 text-xs bg-white border border-gray-200 rounded-md hover:bg-orange-50 text-orange-600 font-medium"
          >
            <File className="h-3 w-3 mr-1" /> PDF
          </button>
          <button
            onClick={() => onAddLesson('TEXT')}
            className="inline-flex items-center px-2.5 py-1.5 text-xs bg-white border border-gray-200 rounded-md hover:bg-green-50 text-green-600 font-medium"
          >
            <FileText className="h-3 w-3 mr-1" /> Note
          </button>
          <button
            onClick={onQuiz}
            className="inline-flex items-center px-2.5 py-1.5 text-xs bg-white border border-gray-200 rounded-md hover:bg-purple-50 text-purple-600 font-medium"
          >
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
        <div className="p-6 text-center text-sm text-gray-400 italic">
          No lessons yet. Add a video, PDF, or note above.
        </div>
      ) : (
        <div className="divide-y divide-gray-100">
          <LessonSection icon={Video} label="Videos" color="blue" lessons={videos} onPreview={onPreviewLesson} onEdit={onEditLesson} onDelete={onDeleteLesson} />
          <LessonSection icon={FileText} label="Notes & Resources" color="green" lessons={notes} onPreview={onPreviewLesson} onEdit={onEditLesson} onDelete={onDeleteLesson} />
        </div>
      )}
    </Accordion>
  );
}
