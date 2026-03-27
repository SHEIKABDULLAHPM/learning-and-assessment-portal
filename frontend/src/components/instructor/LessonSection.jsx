import LessonRow from './LessonRow';

const colorMap = {
  blue: {
    bg: 'bg-blue-50/60',
    border: 'border-blue-100',
    icon: 'text-blue-500',
    heading: 'text-blue-700',
    count: 'text-blue-400',
  },
  green: {
    bg: 'bg-green-50/60',
    border: 'border-green-100',
    icon: 'text-green-500',
    heading: 'text-green-700',
    count: 'text-green-400',
  },
};

/**
 * Groups lessons by type (videos / notes) with a colored header.
 * @param {React.ElementType} icon - Lucide icon component
 * @param {string} label - Section heading (e.g. "Videos", "Notes & Resources")
 * @param {'blue'|'green'} color - Color theme key
 * @param {Array} lessons - Filtered lesson list
 * @param {function} onPreview - (lesson) => void
 * @param {function} onEdit - (lesson) => void
 * @param {function} onDelete - (lesson) => void
 */
export default function LessonSection({ icon: Icon, label, color, lessons, onPreview, onEdit, onDelete }) {
  const c = colorMap[color] || colorMap.blue;

  return (
    <div>
      <div className={`flex items-center gap-2 px-5 py-2.5 ${c.bg} border-b ${c.border}`}>
        {Icon && <Icon className={`h-4 w-4 ${c.icon}`} />}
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
