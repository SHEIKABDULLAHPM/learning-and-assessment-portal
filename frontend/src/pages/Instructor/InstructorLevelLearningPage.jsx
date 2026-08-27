import { useParams, Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  BookOpen, ChevronRight, ExternalLink, Layers, Plus,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import { getCourse, getCourseLevels, getCourseModules } from '../../features/instructor/instructorService';

export default function InstructorLevelLearningPage() {
  const { courseId, levelId } = useParams();

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['instructor-course', courseId],
    queryFn: () => getCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['instructor-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const { data: modules = [], isLoading: loadingModules } = useQuery({
    queryKey: ['instructor-course-modules', courseId],
    queryFn: () => getCourseModules(courseId),
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  // Find modules linked to this level
  const linkedModules = modules.filter((m) => m.level?.levelId === Number(levelId));
  const unlinkedModules = modules.filter((m) => !m.level || m.level?.levelId !== Number(levelId));

  if (loadingCourse || loadingLevels || loadingModules) return <LoadingSpinner message="Loading learning content..." className="h-64" />;
  if (!course || !level) return <div className="p-8 text-center text-red-500">Level not found.</div>;

  return (
    <div>
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/instructor/courses" className="hover:text-indigo-600 transition-colors">My Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/instructor/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
          {course.title}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/instructor/courses/${courseId}/levels/${levelId}`} className="hover:text-indigo-600 transition-colors">
          Level {level.levelNumber}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Learning</span>
      </div>

      <PageHeader
        title={`Level ${level.levelNumber} — Learning`}
        subtitle={`Learning content for "${level.title}"`}
        backTo={`/instructor/courses/${courseId}/levels/${levelId}`}
        backLabel="Back to Level"
        icon={BookOpen}
        actions={
          <Link to={`/instructor/courses/${courseId}/manage`}>
            <Button size="sm">
              <ExternalLink className="h-3.5 w-3.5" /> Manage All Content
            </Button>
          </Link>
        }
      />

      {/* Linked Modules */}
      {linkedModules.length > 0 ? (
        <div className="space-y-3 mb-6">
          <h3 className="text-sm font-semibold text-gray-700 flex items-center gap-2">
            <Layers className="h-4 w-4 text-indigo-500" /> Modules Linked to This Level
          </h3>
          {linkedModules.map((module) => (
            <div key={module.moduleId} className="bg-white rounded-2xl border border-gray-200 shadow-sm p-4">
              <div className="flex items-center justify-between">
                <div>
                  <h4 className="text-sm font-semibold text-gray-900">{module.title}</h4>
                  <p className="text-xs text-gray-500 mt-0.5">
                    {module.lessons?.length || 0} lesson{(module.lessons?.length || 0) !== 1 ? 's' : ''}
                  </p>
                </div>
                <Badge variant="indigo">Linked</Badge>
              </div>
              {module.lessons && module.lessons.length > 0 && (
                <div className="mt-3 space-y-1">
                  {module.lessons.map((lesson) => (
                    <div key={lesson.lessonId} className="flex items-center gap-2 text-xs text-gray-600 px-3 py-1.5 rounded-lg bg-gray-50">
                      <span className="w-1.5 h-1.5 rounded-full bg-indigo-400 shrink-0" />
                      <span className="truncate">{lesson.title}</span>
                      {lesson.contentType && (
                        <Badge variant="gray" className="ml-auto">{lesson.contentType}</Badge>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          ))}
        </div>
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 p-8 text-center mb-6">
          <BookOpen className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No modules linked to this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Link modules to this level through the course content manager. Modules contain the lessons students will complete.
          </p>
          <Link to={`/instructor/courses/${courseId}/manage`} className="mt-4 inline-flex items-center gap-2">
            <Button size="sm">
              <Plus className="h-3.5 w-3.5" /> Manage Course Content
            </Button>
          </Link>
        </div>
      )}

      {/* Unlinked Modules Info */}
      {unlinkedModules.length > 0 && (
        <div className="bg-gray-50 rounded-2xl border border-gray-200 p-4">
          <p className="text-sm text-gray-600">
            <span className="font-medium">{unlinkedModules.length} other module{unlinkedModules.length !== 1 ? 's' : ''}</span> exist in this course but are not linked to this level.
          </p>
        </div>
      )}

      {/* Info Banner */}
      <div className="mt-6 bg-indigo-50 border border-indigo-100 rounded-xl p-4">
        <p className="text-sm text-indigo-800">
          <strong>Note:</strong> Learning content (modules, lessons, and their order) is managed through the course content manager.
          Link modules to this level to associate them with the level-wise student progression.
        </p>
      </div>
    </div>
  );
}
