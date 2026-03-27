<<<<<<< Updated upstream
import { PlayCircle, File, FileText, Eye, Edit2, Trash2, GripVertical } from 'lucide-react';
import { cn } from '../../lib/utils';
import Badge from '../ui/Badge';
import { getYouTubeThumbnail } from '../ui/youtubeUtils';

const typeConfig = {
  VIDEO: { icon: PlayCircle, bg: 'bg-blue-50', text: 'text-blue-600', label: 'Video' },
  PDF:   { icon: File,       bg: 'bg-orange-50', text: 'text-orange-600', label: 'PDF' },
  TEXT:  { icon: FileText,   bg: 'bg-green-50', text: 'text-green-600', label: 'Note' },
};

/**
 * A single lesson row inside a module accordion.
 * @param {object} lesson
 * @param {function} onPreview
 * @param {function} onEdit
 * @param {function} onDelete
 */
export default function LessonRow({ lesson, onPreview, onEdit, onDelete }) {
  const config = typeConfig[lesson.contentType] || typeConfig.TEXT;
  const Icon = config.icon;

  return (
    <div className="flex items-center gap-4 px-5 py-3.5 hover:bg-gray-50/80 transition-colors group">
      <GripVertical className="h-4 w-4 text-gray-300 shrink-0 opacity-0 group-hover:opacity-100 cursor-grab" />

      <div className={cn('p-2 rounded-lg shrink-0', config.bg, config.text)}>
        <Icon className="h-4 w-4" />
      </div>

      <div className="flex-1 min-w-0">
        <span className="text-sm font-medium text-gray-800 truncate block">{lesson.title}</span>
        {lesson.contentType === 'VIDEO' && lesson.videoPath && (
          <span className="text-xs text-gray-400 truncate block mt-0.5">{lesson.videoPath}</span>
        )}
        {lesson.contentType === 'PDF' && lesson.pdfPath && (
          <span className="text-xs text-gray-400 truncate block mt-0.5">Google Drive link</span>
        )}
      </div>

      {lesson.contentType === 'VIDEO' && lesson.videoPath && (
        <img
          src={getYouTubeThumbnail(lesson.videoPath)}
          alt=""
          className="h-10 w-16 rounded object-cover shrink-0 border border-gray-200"
        />
      )}

      <Badge variant={lesson.contentType === 'VIDEO' ? 'blue' : lesson.contentType === 'PDF' ? 'orange' : 'green'}>
        {config.label}
      </Badge>

      <div className="flex items-center gap-1 shrink-0 opacity-0 group-hover:opacity-100 transition-opacity">
        <button onClick={onPreview} className="p-1.5 rounded-md hover:bg-blue-50 text-gray-400 hover:text-blue-600" title="Preview">
          <Eye className="h-4 w-4" />
        </button>
        <button onClick={onEdit} className="p-1.5 rounded-md hover:bg-gray-100 text-gray-400 hover:text-gray-700" title="Edit">
          <Edit2 className="h-4 w-4" />
        </button>
        <button onClick={onDelete} className="p-1.5 rounded-md hover:bg-red-50 text-gray-400 hover:text-red-600" title="Delete">
          <Trash2 className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
}
=======
import { PlayCircle, File, FileText, Eye, Edit2, Trash2, GripVertical } from 'lucide-react';
import { cn } from '../../lib/utils';
import Badge from '../ui/Badge';
import { getYouTubeThumbnail } from '../ui/youtubeUtils';

const typeConfig = {
  VIDEO: { icon: PlayCircle, bg: 'bg-blue-50', text: 'text-blue-600', label: 'Video' },
  PDF:   { icon: File,       bg: 'bg-orange-50', text: 'text-orange-600', label: 'PDF' },
  TEXT:  { icon: FileText,   bg: 'bg-green-50', text: 'text-green-600', label: 'Note' },
};

/**
 * A single lesson row inside a module accordion.
 * @param {object} lesson
 * @param {function} onPreview
 * @param {function} onEdit
 * @param {function} onDelete
 */
export default function LessonRow({ lesson, onPreview, onEdit, onDelete }) {
  const config = typeConfig[lesson.contentType] || typeConfig.TEXT;
  const Icon = config.icon;

  return (
    <div className="flex items-center gap-4 px-5 py-3.5 hover:bg-gray-50/80 transition-colors group">
      <GripVertical className="h-4 w-4 text-gray-300 shrink-0 opacity-0 group-hover:opacity-100 cursor-grab" />

      <div className={cn('p-2 rounded-lg shrink-0', config.bg, config.text)}>
        <Icon className="h-4 w-4" />
      </div>

      <div className="flex-1 min-w-0">
        <span className="text-sm font-medium text-gray-800 truncate block">{lesson.title}</span>
        {lesson.contentType === 'VIDEO' && lesson.videoPath && (
          <span className="text-xs text-gray-400 truncate block mt-0.5">{lesson.videoPath}</span>
        )}
        {lesson.contentType === 'PDF' && lesson.pdfPath && (
          <span className="text-xs text-gray-400 truncate block mt-0.5">Google Drive link</span>
        )}
      </div>

      {lesson.contentType === 'VIDEO' && lesson.videoPath && (
        <img
          src={getYouTubeThumbnail(lesson.videoPath)}
          alt=""
          className="h-10 w-16 rounded object-cover shrink-0 border border-gray-200"
        />
      )}

      <Badge variant={lesson.contentType === 'VIDEO' ? 'blue' : lesson.contentType === 'PDF' ? 'orange' : 'green'}>
        {config.label}
      </Badge>

      <div className="flex items-center gap-1 shrink-0 opacity-0 group-hover:opacity-100 transition-opacity">
        <button onClick={onPreview} className="p-1.5 rounded-md hover:bg-blue-50 text-gray-400 hover:text-blue-600" title="Preview">
          <Eye className="h-4 w-4" />
        </button>
        <button onClick={onEdit} className="p-1.5 rounded-md hover:bg-gray-100 text-gray-400 hover:text-gray-700" title="Edit">
          <Edit2 className="h-4 w-4" />
        </button>
        <button onClick={onDelete} className="p-1.5 rounded-md hover:bg-red-50 text-gray-400 hover:text-red-600" title="Delete">
          <Trash2 className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
}
>>>>>>> Stashed changes
