import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router-dom';
import {
  BookOpen, CheckCircle2, ArrowRight, GraduationCap
} from 'lucide-react';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import { cn } from '../../lib/utils';
import { getCourseThumbnail } from '../../lib/courseImages';

function formatRegisteredCourseTitle(course, targetLevel) {
  const levelNum = targetLevel?.levelNumber || course?.currentLevelNumber || 1;
  const rawLevelTitle = targetLevel?.title || '';
  const courseTitle = course?.title || 'Course';

  // 1. If rawLevelTitle matches "Level 1 - Java Programming" -> "Java Programming Level 1"
  const prefixMatch = rawLevelTitle.match(/^Level\s*(\d+)\s*[-:]\s*(.*)$/i);
  if (prefixMatch) {
    const num = prefixMatch[1];
    const name = prefixMatch[2].trim() || courseTitle;
    return `${name} Level ${num}`;
  }

  // 2. If rawLevelTitle matches "Java Programming - Level 1" -> "Java Programming Level 1"
  const suffixMatch = rawLevelTitle.match(/^(.*)\s*[-:]\s*Level\s*(\d+)$/i);
  if (suffixMatch) {
    const name = suffixMatch[1].trim() || courseTitle;
    const num = suffixMatch[2];
    return `${name} Level ${num}`;
  }

  // 3. If rawLevelTitle already contains Level X
  if (/Level\s*\d+/i.test(rawLevelTitle)) {
    return rawLevelTitle;
  }

  // 4. If courseTitle already contains Level X
  if (/Level\s*\d+/i.test(courseTitle)) {
    return courseTitle;
  }

  // 5. Default standard format: "[Course Title] Level [Number]"
  return `${courseTitle} Level ${levelNum}`;
}

export default function MyCoursesPage() {
  const navigate = useNavigate();
  const { data: courses, isLoading, isError, refetch } = useQuery({
    queryKey: ['my-courses'],
    queryFn: () => api.get('/student/my-courses').then(r => r.data),
    // Booking/cancel/expiry/progression change these cards server-side; poll so a
    // completed or expired seat cannot sit here looking actionable indefinitely.
    refetchInterval: 30000,
    refetchOnWindowFocus: true,
  });

  if (isLoading) return <LoadingSpinner message="Loading your courses..." className="h-64" />;
  if (isError) {
    return (
      <div>
        <div className="mb-6">
          <h1 className="text-2xl font-bold text-gray-900">My Courses</h1>
          <p className="text-sm text-gray-500 mt-1">Your enrolled courses and progression.</p>
        </div>
        <EmptyState
          icon={BookOpen}
          title="Unable to load courses"
          description="Something went wrong while loading your enrolled courses."
          action={
            <button
              type="button"
              onClick={() => refetch()}
              className="px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-sm font-semibold shadow-sm transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/40"
            >
              Try again
            </button>
          }
        />
      </div>
    );
  }
  const list = courses ?? [];

  return (
    <div className="animate-fadeIn">
      {/* Header */}
      <div className="mb-6">
        <h1 className="text-2xl font-bold text-gray-900">My Courses</h1>
        <p className="text-sm text-gray-500 mt-1">
          Showing {list.length} of {list.length} courses
        </p>
      </div>

      {list.length === 0 ? (
        <EmptyState
          icon={BookOpen}
          title="No courses enrolled"
          description="Explore available courses and enroll to start your learning journey."
          action={<Link to="/student/courses" className="mt-4 inline-flex items-center gap-2 text-indigo-600 hover:text-indigo-800 font-medium">Browse Courses <ArrowRight className="h-4 w-4" /></Link>}
        />
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-5">
          {list.map(c => {
            const levels = c.levels || [];
            const targetLevel = levels.find(l => l.levelStatus === 'IN_PROGRESS' || l.levelStatus === 'AVAILABLE' || l.levelStatus === 'FAILED') || levels[0] || {};
            const displayTitle = formatRegisteredCourseTitle(c, targetLevel);
            const thumbnail = getCourseThumbnail(c);
            const isCompletedLevel = targetLevel.levelStatus === 'COMPLETED' || c.enrollmentStatus === 'COMPLETED';
            const isBooked = targetLevel.assessmentStatus === 'BOOKED' || levels.some(l => l.assessmentStatus === 'BOOKED');

            return (
              <div
                key={c.courseId}
                onClick={() => {
                  navigate(`/student/my-courses/${c.encryptedId || c.courseId}/learn`);
                }}
                className={cn(
                  "group bg-white rounded-2xl border p-3 sm:p-3.5 shadow-xs hover:shadow-lg hover:shadow-gray-200/50 hover:-translate-y-0.5 transition-all duration-300 cursor-pointer flex flex-col justify-between h-full",
                  isBooked ? "border-blue-200 ring-1 ring-blue-100/80 hover:border-blue-300" : "border-gray-200 hover:border-gray-300"
                )}
              >
                <div className="flex-1 flex flex-col">
                  {/* Photo & Frame - Responsive aspect ratio with max-height clamp for mobile & tablet */}
                  <div className="relative aspect-[16/10] w-full max-h-[220px] bg-slate-100 rounded-xl overflow-hidden mb-3 border border-gray-100/80 shrink-0">
                    {thumbnail ? (
                      <img
                        src={thumbnail}
                        alt={displayTitle}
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

                    {/* Booked / Completed Status Badge on Frame */}
                    {isBooked ? (
                      <div className="absolute top-2.5 left-2.5 z-10">
                        <span className="inline-flex items-center gap-1.5 text-[11px] font-bold text-blue-700 bg-white/95 border border-blue-200/90 px-2.5 py-1 rounded-lg backdrop-blur-sm shadow-xs">
                          <span className="h-1.5 w-1.5 rounded-full bg-blue-500 animate-pulse" />
                          Slot Booked
                        </span>
                      </div>
                    ) : isCompletedLevel ? (
                      <div className="absolute top-2.5 left-2.5 z-10">
                        <span className="inline-flex items-center gap-1.5 text-[11px] font-bold text-emerald-700 bg-white/95 border border-emerald-200/90 px-2.5 py-1 rounded-lg backdrop-blur-sm shadow-xs">
                          <CheckCircle2 className="h-3 w-3 text-emerald-600" />
                          Completed
                        </span>
                      </div>
                    ) : null}
                  </div>

                  {/* Course Title - Fixed min-height ensures cross-card alignment */}
                  <div className="mb-2 min-h-[42px] flex items-start">
                    <h3 className="text-[15px] font-bold text-gray-900 line-clamp-2 leading-snug group-hover:text-indigo-600 transition-colors">
                      {displayTitle}
                    </h3>
                  </div>
                </div>

                {/* Course Metadata Footer - Pinned to bottom */}
                <div className="mt-auto pt-2.5 border-t border-slate-100 flex items-center justify-between text-xs text-gray-600 font-medium">
                  <span className="flex items-center gap-1.5 text-gray-700 font-semibold">
                    <BookOpen className="h-3.5 w-3.5 text-gray-400" /> Levels: {levels.length || c.totalLevels || 1}
                  </span>
                  {c.category && (
                    <span className="text-[10px] font-bold text-gray-500 bg-gray-100/80 px-2 py-0.5 rounded-full uppercase tracking-wider">
                      {c.category}
                    </span>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
