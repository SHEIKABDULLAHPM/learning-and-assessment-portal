import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  BookOpen,
  Layers,
  Settings,
  GraduationCap,
  ArrowRight,
} from 'lucide-react';

import api from '../../lib/axios';
import EmptyState from '../../components/ui/EmptyState';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import { getCourseThumbnail } from '../../lib/courseImages';

export default function MyCoursesPage() {
  const {
    data: courses,
    isLoading,
    isError,
  } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: async () => {
      const response = await api.get('/courses/mine');
      return response.data;
    },
  });

  const { data: levelCounts = {} } = useQuery({
    queryKey: [
      'instructor-course-level-counts',
      courses?.map((course) => course.courseId).join(','),
    ],
    queryFn: async () => {
      const counts = {};

      if (!courses) {
        return counts;
      }

      await Promise.all(
        courses.map(async (course) => {
          try {
            const response = await api.get(
              `/instructor/levels/courses/${course.courseId}`
            );

            counts[course.courseId] = Array.isArray(response.data)
              ? response.data.length
              : 0;
          } catch {
            counts[course.courseId] = 0;
          }
        })
      );

      return counts;
    },
    enabled: !!courses && courses.length > 0,
  });

  if (isLoading) {
    return (
      <div className="flex min-h-[240px] items-center justify-center">
        <LoadingSpinner />
      </div>
    );
  }

  if (isError) {
    return (
      <div className="w-full">
        <PageHeader
          title="My Courses"
          description="Manage the courses assigned to you."
        />
        <div className="rounded-xl border border-red-200 bg-red-50 px-5 py-4 text-sm text-red-700">
          Failed to load courses. Please try again.
        </div>
      </div>
    );
  }

  return (
    <div className="w-full">
      <PageHeader
        title="My Courses"
        description="Manage the courses assigned to you."
      />

      {courses?.length === 0 ? (
        <EmptyState
          icon={BookOpen}
          title="No courses assigned yet"
          description="Courses are created and assigned to you by an administrator. Once assigned, you can manage their content here."
        />
      ) : (
        <div
          className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4"
        >
          {courses?.map((course) => {
            const levelCount = levelCounts[course.courseId] ?? 0;

            return (
              <Link
                key={course.courseId}
                to={`/instructor/courses/${course.encryptedId || course.courseId}`}
                className="group bg-white rounded-2xl border border-gray-200 p-3 sm:p-3.5 shadow-xs hover:shadow-lg hover:shadow-gray-200/50 hover:-translate-y-0.5 transition-all duration-300 flex flex-col justify-between h-full"
              >
                <div className="flex-1 flex flex-col">
                  {/* Photo & Frame */}
                  <div className="relative aspect-[16/10] w-full max-h-[220px] bg-slate-100 rounded-xl overflow-hidden mb-3 border border-gray-100/80 shrink-0">
                    {getCourseThumbnail(course) ? (
                      <img
                        src={getCourseThumbnail(course)}
                        alt={course.title}
                        onError={(e) => {
                          e.currentTarget.onerror = null;
                          e.currentTarget.src = '/courses/backend-architecture.svg';
                        }}
                        className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500 rounded-xl"
                      />
                    ) : (
                      <div className="flex items-center justify-center h-full w-full bg-gradient-to-br from-indigo-50 via-slate-50 to-indigo-100 rounded-xl">
                        <GraduationCap className="h-14 w-14 sm:h-16 sm:w-16 text-indigo-300" />
                      </div>
                    )}
                    {course.category && (
                      <div className="absolute top-2.5 right-2.5 z-10">
                        <span className="inline-flex max-w-[130px] truncate rounded-full border border-white/80 bg-white/90 px-2 py-0.5 text-[10px] font-semibold text-indigo-700 backdrop-blur-sm shadow-xs">
                          {course.category}
                        </span>
                      </div>
                    )}
                  </div>

                  {/* Course Title */}
                  <div className="mb-2 min-h-[42px] flex items-start">
                    <h3 className="text-[15px] font-bold text-gray-900 line-clamp-2 leading-snug group-hover:text-indigo-600 transition-colors">
                      {course.title}
                    </h3>
                  </div>
                </div>

                {/* Stats Row */}
                <div className="mt-auto pt-2.5 border-t border-slate-100 flex items-center justify-between text-xs text-gray-600 font-medium">
                  <span className="flex items-center gap-1.5 text-gray-700 font-semibold truncate">
                    <BookOpen className="h-3.5 w-3.5 text-gray-400 shrink-0" /> Levels: {levelCount}
                  </span>
                  <span className="flex items-center gap-1 text-[10px] font-bold text-gray-500 bg-gray-100/80 px-2 py-0.5 rounded-full uppercase tracking-wider shrink-0 ml-2">
                    {course.category || 'General Skill'}
                  </span>
                </div>
              </Link>
            );
          })}
        </div>
      )}
    </div>
  );
}
