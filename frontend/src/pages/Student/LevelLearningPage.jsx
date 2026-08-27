import { useState } from 'react';
import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  BookOpen, CheckCircle2, Circle, ArrowRight, FileText, Video,
  File, Play, ExternalLink
} from 'lucide-react';
import api from '../../lib/axios';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';
import { toast } from 'react-hot-toast';

const CONTENT_ICONS = {
  VIDEO: Video,
  PDF: File,
  TEXT: FileText,
};

function LessonItem({ lesson, isCompleted, onToggle }) {
  const Icon = CONTENT_ICONS[lesson.contentType] || FileText;

  return (
    <div className={cn(
      'flex items-center gap-4 p-4 rounded-xl border transition-all',
      isCompleted ? 'border-emerald-200 bg-emerald-50/30' : 'border-gray-100 bg-white hover:border-gray-200'
    )}>
      <button
        onClick={() => onToggle(lesson.lessonId, !isCompleted)}
        className="shrink-0 focus:outline-none"
      >
        {isCompleted ? (
          <CheckCircle2 className="h-6 w-6 text-emerald-500" />
        ) : (
          <Circle className="h-6 w-6 text-gray-300 hover:text-indigo-500 transition-colors" />
        )}
      </button>
      <div className="flex-1 min-w-0">
        <div className="flex items-center gap-2">
          <Icon className="h-4 w-4 text-gray-400 shrink-0" />
          <p className={cn(
            'text-sm font-medium truncate',
            isCompleted ? 'text-emerald-700' : 'text-gray-900'
          )}>
            {lesson.title}
          </p>
        </div>
        {lesson.contentType && (
          <span className="text-xs text-gray-400 ml-6">{lesson.contentType}</span>
        )}
      </div>
      {lesson.contentType === 'VIDEO' && (
        <a
          href={lesson.videoPath || '#'}
          target="_blank"
          rel="noopener noreferrer"
          className="text-xs text-indigo-600 hover:text-indigo-800 flex items-center gap-1"
          onClick={(e) => {
            if (!lesson.videoPath) e.preventDefault();
          }}
        >
          <Play className="h-3.5 w-3.5" /> Watch
        </a>
      )}
      {lesson.contentType === 'PDF' && lesson.pdfPath && (
        <a
          href={lesson.pdfPath}
          target="_blank"
          rel="noopener noreferrer"
          className="text-xs text-indigo-600 hover:text-indigo-800 flex items-center gap-1"
        >
          <ExternalLink className="h-3.5 w-3.5" /> Open
        </a>
      )}
    </div>
  );
}

export default function LevelLearningPage() {
  const { courseId, levelId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const { data: learningData, isLoading } = useQuery({
    queryKey: ['level-learning', levelId],
    queryFn: async () => {
      const res = await api.get(`/student/levels/${levelId}/learning`);
      return res.data;
    },
  });

  const toggleLesson = useMutation({
    mutationFn: async ({ lessonId, completed }) => {
      await api.put(`/lessons/${lessonId}/progress`, { completed });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['level-learning', levelId] });
    },
  });

  const completeLearning = useMutation({
    mutationFn: async () => {
      const res = await api.post(`/student/levels/${levelId}/learning/complete`);
      return res.data;
    },
    onSuccess: (data) => {
      toast.success(data.message || 'Learning completed!');
      queryClient.invalidateQueries({ queryKey: ['level-dashboard', levelId] });
      navigate(`/student/courses/${courseId}/levels/${levelId}`);
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to mark learning as complete');
    },
  });

  if (isLoading) return <LoadingSpinner message="Loading learning content..." className="h-64" />;
  if (!learningData) return <div className="p-8 text-center text-red-500">Learning content not found.</div>;

  const lessons = learningData.lessons ?? [];
  const totalLessons = learningData.totalLessons || 0;
  const completedLessons = learningData.completedLessons || 0;
  const allCompleted = totalLessons > 0 && completedLessons >= totalLessons;
  const isLearningCompleted = learningData.learningStatus === 'COMPLETED';

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Learning"
        icon={BookOpen}
        title="Learning Content"
        subtitle={`${completedLessons}/${totalLessons} lessons completed`}
        backTo={`/student/courses/${courseId}/levels/${levelId}`}
        backLabel="Level Dashboard"
      />

      {/* Progress bar */}
      <div className="mb-6">
        <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
          <div
            className="h-full bg-gradient-to-r from-emerald-500 to-teal-500 rounded-full transition-all duration-500"
            style={{ width: `${totalLessons > 0 ? (completedLessons / totalLessons * 100) : 0}%` }}
          />
        </div>
        <p className="text-xs text-gray-500 mt-1.5 text-right">
          {completedLessons} of {totalLessons} lessons completed
        </p>
      </div>

      {/* Lessons list */}
      {lessons.length === 0 ? (
        <div className="bg-white rounded-xl border border-gray-200 p-8 text-center">
          <BookOpen className="h-10 w-10 mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500 font-medium">No lessons in this level yet.</p>
        </div>
      ) : (
        <div className="space-y-2">
          {lessons.map(lesson => (
            <LessonItem
              key={lesson.lessonId}
              lesson={lesson}
              isCompleted={lesson.completed}
              onToggle={(id, completed) => toggleLesson.mutate({ lessonId: id, completed })}
            />
          ))}
        </div>
      )}

      {/* Complete learning button */}
      {lessons.length > 0 && !isLearningCompleted && (
        <div className="mt-6 flex justify-end">
          <Button
            variant={allCompleted ? 'success' : 'secondary'}
            onClick={() => completeLearning.mutate()}
            loading={completeLearning.isPending}
            disabled={!allCompleted}
          >
            {allCompleted ? (
              <>
                <CheckCircle2 className="h-4 w-4" /> Mark Learning Complete
              </>
            ) : (
              'Complete all lessons to continue'
            )}
          </Button>
        </div>
      )}

      {/* Already completed */}
      {isLearningCompleted && (
        <div className="mt-6 bg-emerald-50 border border-emerald-200 rounded-xl p-4 flex items-center gap-3">
          <CheckCircle2 className="h-5 w-5 text-emerald-500 shrink-0" />
          <div className="flex-1">
            <p className="text-sm font-medium text-emerald-800">Learning Completed</p>
            <p className="text-xs text-emerald-600">You're ready to take the level quiz.</p>
          </div>
          <Link to={`/student/courses/${courseId}/levels/${levelId}`}>
            <Button variant="primary" size="sm">
              Take Quiz <ArrowRight className="h-3.5 w-3.5" />
            </Button>
          </Link>
        </div>
      )}
    </div>
  );
}
