import { BookOpen, ChevronDown, Layers } from 'lucide-react';
import { cn } from '../../lib/utils';

const selectClass =
  'w-full appearance-none rounded-lg border border-gray-300 bg-white py-2 pl-3.5 pr-9 text-sm text-gray-800 focus:border-indigo-500 focus:outline-none focus:ring-1 focus:ring-indigo-500';

/**
 * Shared Course + Level filter for every Live Monitoring subsection.
 *
 * <p>Accepts the object returned by {@code useCourseLevelFilters()} (or its individual
 * props, for a page that keeps the ids elsewhere — Slot Booked Students mirrors them into
 * the URL for deep links). Options come from
 * {@code GET /assessments/monitoring/booking-filters}, which is scoped with the same rule
 * that scopes the rows these views render, so an instructor is only ever offered courses
 * and levels holding assessments they own.</p>
 *
 * <p>The values are NUMERIC ids passed straight into the query, never an option's label:
 * matching a user-visible title against an id is how this filter used to return a 400 or
 * an empty list while every option looked correctly selected.</p>
 */
export default function CourseLevelFilter({
  filters,
  courses,
  levels,
  courseId,
  levelId,
  onCourseChange,
  onLevelChange,
  isLoading,
  className,
}) {
  const resolvedCourses = courses ?? filters?.courses ?? [];
  const resolvedCourseId = courseId ?? filters?.courseId ?? '';
  const resolvedLevelId = levelId ?? filters?.levelId ?? '';
  const resolvedLoading = isLoading ?? filters?.isLoading ?? false;
  const resolvedLevels =
    levels ??
    filters?.levels ??
    resolvedCourses.find((c) => String(c.courseId) === String(resolvedCourseId))?.levels ??
    [];

  const changeCourse = onCourseChange ?? filters?.setCourseId;
  const changeLevel = onLevelChange ?? filters?.setLevelId;

  return (
    <div className={cn('grid grid-cols-1 gap-4 sm:grid-cols-2', className)}>
      <div>
        <label
          htmlFor="course-level-filter-course"
          className="mb-1 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-gray-500"
        >
          <BookOpen className="h-3.5 w-3.5 text-indigo-500" />
          Course
        </label>
        <div className="relative">
          <select
            id="course-level-filter-course"
            className={selectClass}
            value={String(resolvedCourseId)}
            onChange={(e) => changeCourse?.(e.target.value)}
            disabled={resolvedLoading}
          >
            <option value="">{resolvedLoading ? 'Loading courses…' : 'All courses'}</option>
            {resolvedCourses.map((course) => (
              <option key={course.courseId} value={String(course.courseId)}>
                {course.courseTitle || `Course ${course.courseId}`}
              </option>
            ))}
          </select>
          <ChevronDown className="pointer-events-none absolute right-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
        </div>
      </div>

      <div>
        <label
          htmlFor="course-level-filter-level"
          className="mb-1 flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-gray-500"
        >
          <Layers className="h-3.5 w-3.5 text-indigo-500" />
          Level
        </label>
        <div className="relative">
          <select
            id="course-level-filter-level"
            className={selectClass}
            value={String(resolvedLevelId)}
            onChange={(e) => changeLevel?.(e.target.value)}
            disabled={resolvedLoading}
          >
            <option value="">{resolvedLoading ? 'Loading levels…' : 'All levels'}</option>
            {resolvedLevels.map((level) => (
              <option key={level.levelId} value={String(level.levelId)}>
                {level.levelNumber != null ? `L${level.levelNumber} · ` : ''}
                {level.levelTitle || `Level ${level.levelId}`}
              </option>
            ))}
          </select>
          <ChevronDown className="pointer-events-none absolute right-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
        </div>
        {!resolvedLoading && resolvedLevelId && resolvedLevels.length === 0 ? (
          <p className="mt-1 text-xs text-amber-600">
            Pick a course to see its levels — level options follow the selected course.
          </p>
        ) : null}
      </div>
    </div>
  );
}
