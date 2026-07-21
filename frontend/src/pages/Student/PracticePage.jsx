import { useState, useCallback, useEffect } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Code2, Menu } from 'lucide-react';
import { getPracticeProblems } from '../../features/coding/practice';
import { POPULAR_LANGUAGES } from '../../features/coding/codeService';
import { useCodeExecution } from '../../hooks/useCodeExecution';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ProblemSidebar from '../../components/practice/ProblemSidebar';
import ProblemDescription from '../../components/practice/ProblemDescription';
import PracticeEditor from '../../components/practice/PracticeEditor';
import OutputPanel from '../../components/practice/OutputPanel';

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
  }, [runCode, stdin]);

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
    return <LoadingSpinner message="Loading practice problems..." className="h-screen bg-[#1e1e1e]" icon={Code2} />;
  }

  return (
    <div className="flex h-screen bg-[#1e1e1e] overflow-hidden">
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
        {/* Mobile menu button */}
        <button
          onClick={() => setSidebarOpen(!sidebarOpen)}
          className="absolute top-2 left-2 z-20 bg-[#333] p-1.5 rounded-md shadow-lg md:hidden"
        >
          <Menu className="h-4 w-4 text-gray-300" />
        </button>

        {/* Split pane: problem description | code editor */}
        <div className="flex-1 flex min-h-0">
          {/* Left: Problem Description */}
          <div
            className="h-full overflow-hidden"
            style={{ width: `${leftPanelWidth}%` }}
          >
            <ProblemDescription problem={activeProblem} />
          </div>

          {/* Drag handle */}
          <div
            className={`w-1 cursor-col-resize shrink-0 transition-colors ${
              isDraggingSplit ? 'bg-blue-500' : 'bg-[#333] hover:bg-blue-500/50'
            }`}
            onMouseDown={handleSplitDragStart}
          />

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
