import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { getBookingFilterOptions } from '../../../features/assessment/assessmentService';

/**
 * Course/level filter state shared by every Live Monitoring subsection.
 *
 * <p>The options are fetched once (they change only when the instructor's assessments
 * do) and always scoped to what this caller owns. Selecting a course clears the level —
 * a level id from another course would silently match nothing downstream — and the
 * returned ids are the raw numeric values the backend expects.</p>
 */
export default function useCourseLevelFilters({ initialCourseId = '', initialLevelId = '' } = {}) {
  const [courseId, setCourseIdState] = useState(initialCourseId);
  const [levelId, setLevelId] = useState(initialLevelId);

  const { data, isLoading } = useQuery({
    queryKey: ['booking-filter-options'],
    queryFn: () => getBookingFilterOptions(),
    staleTime: 5 * 60 * 1000,
    refetchOnWindowFocus: false,
  });

  const courses = data?.courses ?? [];
  // Levels follow the chosen course; with no course picked, offer every level the caller
  // owns so a level-only filter stays possible (level ids are unique across courses).
  const levels = courseId
    ? courses.find((course) => String(course.courseId) === String(courseId))?.levels ?? []
    : courses.flatMap((course) => course.levels ?? []);

  // Picking a different course invalidates whatever level was selected under the old one.
  const setCourseId = (value) => {
    setCourseIdState(value);
    setLevelId('');
  };

  return { courseId, levelId, setCourseId, setLevelId, courses, levels, isLoading };
}
