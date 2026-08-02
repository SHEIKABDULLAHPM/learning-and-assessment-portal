import { Image, PlayCircle, Clock } from 'lucide-react';
import Badge from '../ui/Badge';

/**
 * Reusable course card with thumbnail, metadata, and action footer.
 * @param {object} course - course object with title, description, thumbnail, category
 * @param {React.ReactNode} meta - extra metadata line (e.g. instructor name, date)
 * @param {React.ReactNode} footer - action buttons in the footer area
 * @param {number} progress - 0-100 course progress percentage (optional)
 */
export default function CourseCard({ course, meta, footer, progress }) {
  const pct = progress != null ? Math.max(0, Math.min(100, progress)) : null;

  return (
    <div className="group bg-white rounded-2xl border border-gray-200 overflow-hidden hover:shadow-xl hover:shadow-gray-200/60 hover:-translate-y-1 hover:border-gray-300 transition-all duration-300 flex flex-col">
      {/* Thumbnail */}
      <div className="relative h-44 bg-gradient-to-br from-indigo-50 via-violet-50 to-indigo-100 overflow-hidden">
        {course.thumbnail ? (
          <img
            src={course.thumbnail}
            alt={course.title}
            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500"
          />
        ) : (
          <div className="flex flex-col items-center justify-center h-full text-indigo-300">
            <div className="h-14 w-14 rounded-2xl bg-white/70 backdrop-blur-sm flex items-center justify-center shadow-sm">
              <Image className="h-7 w-7" />
            </div>
            <span className="text-xs mt-2 font-medium text-indigo-400">Course Image</span>
          </div>
        )}
        <div className="absolute top-3 left-3">
          <Badge variant="purple">{course.category || 'General'}</Badge>
        </div>
      </div>

      {/* Body */}
      <div className="p-5 flex-1 flex flex-col">
        <h3 className="text-lg font-semibold text-gray-900 group-hover:text-indigo-700 transition-colors line-clamp-1">
          {course.title}
        </h3>
        <p className="mt-2 text-sm text-gray-500 line-clamp-2 leading-relaxed flex-1">
          {course.description}
        </p>
        {meta && <div className="mt-4">{meta}</div>}

        {/* Progress */}
        {pct != null && (
          <div className="mt-4">
            <div className="flex items-center justify-between text-xs mb-1.5">
              <span className="font-medium text-gray-500 flex items-center gap-1">
                <PlayCircle className="h-3.5 w-3.5 text-indigo-500" />
                Course Progress
              </span>
              <span className="font-semibold text-indigo-600">{pct}%</span>
            </div>
            <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
              <div
                className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-700"
                style={{ width: `${pct}%` }}
              />
            </div>
          </div>
        )}
      </div>

      {/* Footer */}
      {footer && (
        <div className="px-5 py-4 border-t border-gray-100 bg-gradient-to-b from-gray-50/80 to-white">
          {footer}
        </div>
      )}
    </div>
  );
}
