import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  BookOpen, ChevronRight, FileText, Video, File,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Badge from '../../components/ui/Badge';
import { getAdminCourse, getCourseLevels } from '../../features/admin/adminService';
import api from '../../lib/axios';

const LESSON_TYPE_ICONS = {
  VIDEO: Video,
  TEXT: FileText,
  PDF: File,
};

export default function AdminLevelLearningPage() {
  const { courseId, levelId } = useParams();

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['admin-course', courseId],
    queryFn: () => getAdminCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['admin-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const { data: moduleData, isLoading: loadingModule } = useQuery({
    queryKey: ['admin-level-learning', courseId],
    queryFn: async () => {
      try {
        const res = await api.get(`/courses/${courseId}/modules`);
        return res.data;
      } catch {
        return [];
      }
    },
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  // Find module linked to this level
  const linkedModule = Array.isArray(moduleData)
    ? moduleData.find((m) => m.level?.levelId === Number(levelId))
    : null;

  if (loadingCourse || loadingLevels || loadingModule) return <LoadingSpinner message="Loading learning content..." className="h-64" />;
  if (!course || !level) return (
    <div className="flex flex-col items-center justify-center py-20 text-center">
      <p className="text-sm font-medium text-red-500">Level not found.</p>
    </div>
  );

  const lessons = linkedModule?.lessons || [];

  return (
    <div>
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/admin/courses" className="hover:text-indigo-600 transition-colors">Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/admin/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
          {course.title}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/admin/courses/${courseId}/levels/${levelId}`} className="hover:text-indigo-600 transition-colors">
          Level {level.levelNumber}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Learning</span>
      </div>

      <PageHeader
        title={`Level ${level.levelNumber} — Learning`}
        subtitle={`Learning content configuration for "${level.title}"`}
        backTo={`/admin/courses/${courseId}/levels/${levelId}`}
        backLabel="Back to Level"
        icon={BookOpen}
      />

      {/* Learning Content */}
      {!linkedModule ? (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <BookOpen className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No module linked to this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Link a module to this level through the instructor's course management interface.
            The instructor manages the learning content.
          </p>
        </div>
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-base font-semibold text-gray-900">{linkedModule.title}</h2>
            <p className="text-xs text-gray-500 mt-0.5">
              {lessons.length} lesson{lessons.length !== 1 ? 's' : ''} — configured by instructor
            </p>
          </div>
          <div className="divide-y divide-gray-50">
            {lessons.map((lesson) => {
              const Icon = LESSON_TYPE_ICONS[lesson.contentType] || FileText;
              return (
                <div key={lesson.lessonId} className="px-6 py-3.5 flex items-center gap-3 hover:bg-gray-50/50">
                  <div className="h-8 w-8 rounded-lg bg-gray-100 flex items-center justify-center shrink-0">
                    <Icon className="h-4 w-4 text-gray-500" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-medium text-gray-900 truncate">{lesson.title}</p>
                    <p className="text-xs text-gray-400">{lesson.contentType || 'TEXT'}</p>
                  </div>
                  <Badge variant="gray">{lesson.contentType || 'TEXT'}</Badge>
                </div>
              );
            })}
            {lessons.length === 0 && (
              <div className="px-6 py-8 text-center text-sm text-gray-500">
                No lessons in this module yet.
              </div>
            )}
          </div>
        </div>
      )}

      {/* Info Banner */}
      <div className="mt-6 bg-indigo-50 border border-indigo-100 rounded-xl p-4">
        <p className="text-sm text-indigo-800">
          <strong>Note:</strong> Learning content (modules, lessons, and their order) is managed by the assigned instructor
          through the Instructor workspace. Admin configures the level structure and settings.
        </p>
      </div>
    </div>
  );
}
