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
                to={`/instructor/courses/${course.courseId}`}
                className="
                  group
                  overflow-hidden
                  rounded-xl
                  border
                  border-gray-200
                  bg-white
                  shadow-sm
                  transition-all
                  duration-300
                  hover:-translate-y-0.5
                  hover:border-indigo-200
                  hover:shadow-lg
                  hover:shadow-gray-200/50
                  focus:outline-none
                  focus-visible:ring-2
                  focus-visible:ring-indigo-500
                  focus-visible:ring-offset-2
                "
              >
                {/* IMAGE */}
                <div
                  className="
                    relative
                    h-[160px]
                    w-full
                    overflow-hidden
                    bg-gradient-to-br
                    from-indigo-50
                    via-violet-50
                    to-indigo-100
                  "
                >
                  {course.thumbnail ? (
                    <img
                      src={course.thumbnail}
                      alt={course.title}
                      className="
                        block
                        h-full
                        w-full
                        object-cover
                        transition-transform
                        duration-300
                        group-hover:scale-105
                      "
                    />
                  ) : (
                    <div className="flex h-full w-full items-center justify-center">
                      <GraduationCap className="h-11 w-11 text-indigo-200" />
                    </div>
                  )}

                  {course.category && (
                    <div className="absolute right-3 top-3">
                      <span
                        className="
                          inline-flex
                          max-w-[130px]
                          truncate
                          rounded-full
                          border
                          border-white/80
                          bg-white/95
                          px-2.5
                          py-1
                          text-[10px]
                          font-semibold
                          leading-none
                          text-indigo-700
                          shadow-sm
                        "
                      >
                        {course.category}
                      </span>
                    </div>
                  )}
                </div>

                {/* CONTENT */}
                <div className="px-4 pt-3.5 pb-4">
                  {/* TITLE */}
                  <h3
                    className="
                      text-[15px]
                      font-semibold
                      leading-tight
                      text-gray-900
                      transition-colors
                      line-clamp-1
                      group-hover:text-indigo-700
                    "
                    title={course.title}
                  >
                    {course.title}
                  </h3>

                  {/* DESCRIPTION */}
                  <div className="mt-1 h-[32px]">
                    {course.description ? (
                      <p
                        className="
                          line-clamp-2
                          text-[11px]
                          leading-4
                          text-gray-500
                        "
                      >
                        {course.description}
                      </p>
                    ) : (
                      <span className="block h-4" />
                    )}
                  </div>

                  {/* META */}
                  <div
                    className="
                      mt-2.5
                      flex
                      items-center
                      justify-between
                      border-t
                      border-gray-100
                      pt-2.5
                    "
                  >
                    <span
                      className="
                        flex
                        min-w-0
                        items-center
                        gap-1.5
                        truncate
                        text-[11px]
                        font-medium
                        text-gray-600
                      "
                    >
                      <Layers
                        className="
                          h-3.5
                          w-3.5
                          shrink-0
                          text-indigo-500
                        "
                      />
                      <span className="truncate">
                        Levels: {levelCount}
                      </span>
                    </span>

                    <span
                      className="
                        ml-2
                        shrink-0
                        text-[10px]
                        font-medium
                        text-gray-400
                      "
                    >
                      {course.createdAt
                        ? new Date(course.createdAt).toLocaleDateString(
                            'en-US',
                            {
                              month: 'short',
                              day: 'numeric',
                              year: 'numeric',
                              timeZone: 'Asia/Kolkata',
                            }
                          )
                        : '—'}
                    </span>
                  </div>

                  {/* ACTION */}
                  <div
                    className="
                      mt-3
                      flex
                      w-full
                      items-center
                      justify-center
                      gap-2
                      rounded-lg
                      bg-indigo-50
                      px-4
                      py-2
                      text-[11px]
                      font-semibold
                      text-indigo-700
                      transition-colors
                      group-hover:bg-indigo-100
                    "
                  >
                    <Settings className="h-3.5 w-3.5" />
                    Manage Course
                    <ArrowRight className="h-3.5 w-3.5 opacity-0 -translate-x-1 group-hover:opacity-100 group-hover:translate-x-0 transition-all duration-200" />
                  </div>
                </div>
              </Link>
            );
          })}
        </div>
      )}
    </div>
  );
}
