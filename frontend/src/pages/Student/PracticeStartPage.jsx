import { useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQueryClient } from '@tanstack/react-query';
import { Play, Code2 } from 'lucide-react';
import { enterFullscreen } from '../../lib/utils';
import { getPracticeProblems, getPracticeProgress } from '../../features/coding/practice';

export default function PracticeStartPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  useEffect(() => {
    // Reset practice started flag whenever landing on the start page
    sessionStorage.removeItem('practice_started');

    // Preload PracticePage chunk & prefetch queries so navigation is instant
    import('./PracticePage');
    queryClient.prefetchQuery({
      queryKey: ['practice-problems'],
      queryFn: () => getPracticeProblems(),
      staleTime: 60000,
    });
    queryClient.prefetchQuery({
      queryKey: ['practice-progress'],
      queryFn: () => getPracticeProgress(),
      staleTime: 60000,
    });
  }, [queryClient]);

  const handleStartPractice = async () => {
    sessionStorage.setItem('practice_started', 'true');
    await enterFullscreen();
    navigate('/student/practice/java');
  };

  return (
    <div className="flex h-[calc(100dvh-7.5rem)] w-full items-center justify-center bg-white rounded-2xl border border-slate-200/80 shadow-xs p-6">
      <div className="max-w-md w-full text-center flex flex-col items-center">
        {/* Minimalist Icon */}
        <div className="h-16 w-16 rounded-2xl bg-indigo-50 border border-indigo-100 flex items-center justify-center mb-5 text-indigo-600 shadow-xs">
          <Code2 className="h-8 w-8" />
        </div>

        {/* Title & Short Description */}
        <h1 className="text-2xl font-bold text-slate-900 tracking-tight">
          Coding Practice
        </h1>
        <p className="mt-2 text-sm text-slate-500 max-w-sm leading-relaxed mb-8">
          Practice programming concepts, solve coding problems, and improve your problem-solving skills in an interactive coding environment.
        </p>

        {/* Start Practice Button */}
        <button
          onClick={handleStartPractice}
          type="button"
          className="inline-flex items-center justify-center gap-3 px-8 py-3.5 text-sm font-bold tracking-wide text-white bg-indigo-600 hover:bg-indigo-700 active:scale-95 rounded-xl shadow-md hover:shadow-indigo-500/20 transition-all duration-200 cursor-pointer"
        >
          <Play className="h-4 w-4 fill-white" />
          <span>START PRACTICE</span>
        </button>

        <span className="mt-3 text-[11px] text-slate-400">
          Opens in full screen mode
        </span>
      </div>
    </div>
  );
}
