import { Image } from 'lucide-react';
import Badge from '../ui/Badge';

/**
 * Reusable course card with thumbnail, metadata, and action footer.
 * @param {object} course - course object with title, description, thumbnail, category
 * @param {React.ReactNode} meta - extra metadata line (e.g. instructor name, date)
 * @param {React.ReactNode} footer - action buttons in the footer area
 */
export default function CourseCard({ course, meta, footer }) {
  return (
    <div className="group bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden hover:shadow-lg hover:border-gray-300 transition-all duration-200 flex flex-col">
      {/* Thumbnail */}
      <div className="relative h-48 bg-gradient-to-br from-indigo-50 to-blue-100 overflow-hidden">
        {course.thumbnail ? (
          <img
            src={course.thumbnail}
            alt={course.title}
            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
          />
        ) : (
          <div className="flex flex-col items-center justify-center h-full text-gray-400">
            <Image className="h-12 w-12 mb-1" />
            <span className="text-xs">Course Image</span>
          </div>
        )}
        <div className="absolute top-3 left-3">
          <Badge variant="purple">{course.category || 'General'}</Badge>
        </div>
      </div>

      {/* Body */}
      <div className="p-5 flex-1 flex flex-col">
        <h3 className="text-lg font-semibold text-gray-900 group-hover:text-blue-600 transition-colors line-clamp-1">
          {course.title}
        </h3>
        <p className="mt-2 text-sm text-gray-500 line-clamp-3 leading-relaxed flex-1">
          {course.description}
        </p>
        {meta && <div className="mt-4">{meta}</div>}
      </div>

      {/* Footer */}
      {footer && (
        <div className="px-5 py-4 border-t border-gray-100 bg-gray-50/50">
          {footer}
        </div>
      )}
    </div>
  );
}
