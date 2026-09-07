import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  BookOpen, CheckCircle2, Circle, ArrowRight, FileText, Video,
  File, Play, ExternalLink, ChevronRight, FileImage
} from 'lucide-react';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';
import { toast } from 'react-hot-toast';

const ICONS = { VIDEO: Video, PDF: File, TEXT: FileText, IMAGE: FileImage };

function Lesson({ lesson, done, toggle }) {
  const Ic = ICONS[lesson.contentType] || FileText;
  return (
    <div className={cn(
      'flex items-center gap-3 p-3 rounded-lg border transition-all',
      done ? 'border-emerald-200 bg-emerald-50/30' : 'border-gray-100 bg-white hover:border-gray-200'
    )}>
      <button onClick={() => toggle(lesson.lessonId, !done)} className="shrink-0 focus:outline-none">
        {done ? <CheckCircle2 className="h-5 w-5 text-emerald-500" /> : <Circle className="h-5 w-5 text-gray-300 hover:text-indigo-500 transition-colors" />}
      </button>
      <div className="flex-1 min-w-0">
        <div className="flex items-center gap-2">
          <Ic className="h-3.5 w-3.5 text-gray-400 shrink-0" />
          <p className={cn('text-sm font-medium truncate', done ? 'text-emerald-700' : 'text-gray-900')}>{lesson.title}</p>
        </div>
        {lesson.contentType && <span className="text-[11px] text-gray-400 ml-5.5">{lesson.contentType}</span>}
      </div>
      {lesson.contentType === 'VIDEO' && lesson.videoPath && (
        <a href={lesson.videoPath} target="_blank" rel="noopener noreferrer" className="text-[11px] text-indigo-600 hover:text-indigo-800 flex items-center gap-1 shrink-0">
          <Play className="h-3 w-3" /> Watch
        </a>
      )}
      {lesson.contentType === 'PDF' && lesson.pdfPath && (
        <a href={lesson.pdfPath} target="_blank" rel="noopener noreferrer" className="text-[11px] text-indigo-600 hover:text-indigo-800 flex items-center gap-1 shrink-0">
          <ExternalLink className="h-3 w-3" /> Open
        </a>
      )}
    </div>
  );
}

export default function LevelLearningPage() {
  const { courseId, levelId } = useParams();
  const nav = useNavigate();
  const qc = useQueryClient();

  const { data, isLoading, isError } = useQuery({
    queryKey: ['level-learning', levelId],
    queryFn: () => api.get(`/student/levels/${levelId}/learning`).then(r => r.data),
  });

  const toggle = useMutation({
    mutationFn: ({ lessonId, completed }) => api.put(`/lessons/${lessonId}/progress`, { completed }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['level-learning', levelId] }),
  });

  const complete = useMutation({
    mutationFn: () => api.post(`/student/levels/${levelId}/learning/complete`).then(r => r.data),
    onSuccess: (d) => {
      toast.success(d.message || 'Learning completed!');
      qc.invalidateQueries({ queryKey: ['level-dashboard', levelId] });
      nav(`/student/courses/${courseId}/levels/${levelId}`);
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Failed to complete'),
  });

  if (isLoading) return <LoadingSpinner message="Loading learning content..." className="h-64" />;
  if (isError) return (
    <div className="p-8 text-center">
      <div className="text-red-500 font-medium">Unable to load learning content.</div>
      <p className="text-sm text-gray-500 mt-1">Please try again later.</p>
    </div>
  );
  if (!data) return <div className="p-8 text-center text-red-500">Learning content not found.</div>;

  const lessons = data.lessons ?? [];
  const total = data.totalLessons || 0;
  const done = data.completedLessons || 0;
  const allDone = total > 0 && done >= total;
  const completed = data.learningStatus === 'COMPLETED';
  const pct = total > 0 ? Math.round((done / total) * 100) : 0;

  return (
    <div className="animate-fadeIn">
      <Link to={`/student/courses/${courseId}/levels/${levelId}`} className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors">
        <ArrowRight className="h-4 w-4 rotate-180 mr-1.5" /> Level Dashboard
      </Link>

      <div className="mb-5">
        <span className="text-xs font-semibold text-indigo-600 uppercase tracking-wide">Learning</span>
        <h1 className="text-xl font-bold text-gray-900 mt-0.5">Learning Content</h1>
        <p className="text-sm text-gray-500 mt-0.5">{done}/{total} lessons completed</p>
      </div>

      <div className="mb-5">
        <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
          <div className="h-full bg-gradient-to-r from-emerald-500 to-teal-500 rounded-full transition-all duration-500" style={{ width: `${pct}%` }} />
        </div>
        <p className="text-[11px] text-gray-500 mt-1 text-right">{done} of {total} lessons completed ({pct}%)</p>
      </div>

      {lessons.length === 0 ? (
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <BookOpen className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500 font-medium text-sm">No lessons in this level yet.</p>
        </div>
      ) : (
        <div className="space-y-2">
          {lessons.map(l => (
            <Lesson key={l.lessonId} lesson={l} done={l.completed} toggle={(id, c) => toggle.mutate({ lessonId: id, completed: c })} />
          ))}
        </div>
      )}

      {lessons.length > 0 && !completed && (
        <div className="mt-5 flex justify-end">
          <Button variant={allDone ? 'success' : 'secondary'} onClick={() => complete.mutate()} loading={complete.isPending} disabled={!allDone}>
            {allDone ? <><CheckCircle2 className="h-4 w-4" /> Mark Learning Complete</> : 'Complete all lessons to continue'}
          </Button>
        </div>
      )}

      {completed && (
        <div className="mt-5 bg-emerald-50 border border-emerald-200 rounded-xl p-4 flex items-center gap-3">
          <CheckCircle2 className="h-5 w-5 text-emerald-500 shrink-0" />
          <div className="flex-1">
            <p className="text-sm font-medium text-emerald-800">Learning Completed</p>
            <p className="text-xs text-emerald-600">You're ready to take the level quiz.</p>
          </div>
          <Link to={`/student/courses/${courseId}/levels/${levelId}`}>
            <Button variant="primary" size="sm">Take Quiz <ChevronRight className="h-3.5 w-3.5" /></Button>
          </Link>
        </div>
      )}
    </div>
  );
}
