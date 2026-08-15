import { useState, useCallback, useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Code2, Menu, ArrowLeft, LayoutGrid } from 'lucide-react';
import { Link } from 'react-router-dom';
import { getPracticeProblems, submitPracticeSolution } from '../../features/coding/practice';
import { POPULAR_LANGUAGES } from '../../features/coding/codeService';
import { useCodeExecution } from '../../hooks/useCodeExecution';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ProblemSidebar from '../../components/practice/ProblemSidebar';
import ProblemDescription from '../../components/practice/ProblemDescription';
import PracticeEditor from '../../components/practice/PracticeEditor';
import OutputPanel from '../../components/practice/OutputPanel';
import { cn } from '../../lib/utils';

export default function PracticePage() {
  const [activeProblem, setActiveProblem] = useState(null);
  const [sidebarOpen, setSidebarOpen] = useState(true);
  const [selectedLanguage, setSelectedLanguage] = useState(POPULAR_LANGUAGES[0]);
  const [stdin, setStdin] = useState('');
  const { runCode, isRunning, result, error, reset } = useCodeExecution();

  // Split pane state (horizontal split between description and editor)
  const [leftPanelWidth, setLeftPanelWidth] = useState(40); // percentage
  const [isDraggingSplit, setIsDraggingSplit] = useState(false);

  // Fetch all practice problems (standalone)
  const { data: problems = [], isLoading } = useQuery({
    queryKey: ['practice-problems'],
    queryFn: () => getPracticeProblems(),
  });

  useEffect(() => {
    if (problems.length > 0 && !activeProblem) {
      setActiveProblem(problems[0]);
    }
  }, [problems, activeProblem]);

  // Update active on data load
  const handleSetActiveProblem = useCallback((problem) => {
    setActiveProblem(problem);
    reset(); // Clear previous results
    setStdin('');
  }, [reset]);

  const handleRunCode = useCallback(async (code, languageId) => {
    await runCode(code, languageId, stdin);
    // Persist the attempt (best-effort — never blocks the run UX).
    if (activeProblem?.problemId) {
      try {
        const lang = POPULAR_LANGUAGES.find((l) => l.id === languageId);
        await submitPracticeSolution(
          activeProblem.problemId,
          code,
          lang?.monacoId || lang?.id || 'java',
        );
      } catch {
        // Submission recording is non-critical; ignore failures.
      }
    }
  }, [runCode, stdin, activeProblem?.problemId]);

  // Drag handler for split pane
  const handleSplitDragStart = (e) => {
    e.preventDefault();
    setIsDraggingSplit(true);
    const container = e.currentTarget.parentElement;
    const containerRect = container.getBoundingClientRect();

    const handleMouseMove = (moveEvent) => {
      const x = moveEvent.clientX - containerRect.left;
      const pct = (x / containerRect.width) * 100;
      setLeftPanelWidth(Math.max(25, Math.min(65, pct)));
    };

    const handleMouseUp = () => {
      setIsDraggingSplit(false);
      window.removeEventListener('mousemove', handleMouseMove);
      window.removeEventListener('mouseup', handleMouseUp);
    };

    window.addEventListener('mousemove', handleMouseMove);
    window.addEventListener('mouseup', handleMouseUp);
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading practice problems..." className="h-screen bg-slate-50" icon={Code2} />;
  }

  const activeIndex = problems.findIndex((p) => p.problemId === activeProblem?.problemId);

  return (
    <div className="flex h-screen bg-white overflow-hidden">
      {/* Problem Sidebar */}
      <ProblemSidebar
        problems={problems}
        activeProblem={activeProblem}
        setActiveProblem={handleSetActiveProblem}
        sidebarOpen={sidebarOpen}
        setSidebarOpen={setSidebarOpen}
      />

      {/* Main content */}
      <main className="flex-1 flex flex-col h-full relative min-w-0">
        {/* Top bar */}
        <div className="h-14 bg-white border-b border-gray-200 px-4 flex items-center justify-between gap-3 shrink-0">
          <div className="flex items-center gap-2 min-w-0">
            <button
              onClick={() => setSidebarOpen(!sidebarOpen)}
              className="p-2 rounded-lg hover:bg-gray-100 text-gray-500 lg:hidden -ml-1"
              aria-label="Toggle problem list"
            >
              <Menu className="h-4 w-4" />
            </button>
            <Link
              to="/student/dashboard"
              className="hidden sm:inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 transition-colors"
            >
              <ArrowLeft className="h-4 w-4 mr-1.5" /> Dashboard
            </Link>
            <div className="hidden sm:block h-5 w-px bg-gray-200" />
            <div className="min-w-0">
              {activeProblem && (
                <span className="block text-[10px] font-semibold text-indigo-600 uppercase tracking-wide leading-none">
                  {problems.length > 0 ? `Problem ${activeIndex + 1} of ${problems.length}` : 'Practice'}
                </span>
              )}
              <h1 className="text-sm font-semibold text-gray-900 truncate leading-tight mt-0.5">
                {activeProblem?.title || 'Practice'}
              </h1>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <span className="hidden md:inline-flex items-center gap-1.5 text-[11px] font-medium text-gray-400">
              <LayoutGrid className="h-3.5 w-3.5" />
              {problems.length} problems available
            </span>
          </div>
        </div>

        {/* Split pane: problem description | code editor */}
        <div className="flex-1 flex min-h-0">
          {/* Left: Problem Description */}
          <div
            className="h-full overflow-hidden transition-[width] duration-150"
            style={{ width: `${leftPanelWidth}%` }}
          >
            <ProblemDescription problem={activeProblem} />
          </div>

          {/* Drag handle */}
          <div
            className={cn(
              'w-1 cursor-col-resize shrink-0 transition-colors group',
              isDraggingSplit ? 'bg-indigo-500' : 'bg-gray-200 hover:bg-indigo-400/60'
            )}
            onMouseDown={handleSplitDragStart}
          >
            <div className="hidden lg:flex h-full items-center justify-center">
              <div className="h-8 w-px border-l border-dashed border-gray-300 group-hover:border-indigo-400 transition-colors" />
            </div>
          </div>

          {/* Right: Code Editor + Output */}
          <div
            className="h-full flex flex-col min-w-0"
            style={{ width: `${100 - leftPanelWidth}%` }}
          >
            {/* Code Editor */}
            <div className="flex-1 min-h-0">
              <PracticeEditor
                problem={activeProblem}
                onRun={handleRunCode}
                isRunning={isRunning}
                selectedLanguage={selectedLanguage}
                setSelectedLanguage={setSelectedLanguage}
              />
            </div>

            {/* Output Panel */}
            <OutputPanel
              result={result}
              error={error}
              isRunning={isRunning}
              stdin={stdin}
              setStdin={setStdin}
              problem={activeProblem}
            />
          </div>
        </div>
      </main>
    </div>
  );
}
