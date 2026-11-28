import { useState, useCallback, useEffect, useMemo, useRef } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Code2, Menu, LayoutGrid, ArrowLeft, Maximize2, Minimize2, AlertTriangle, ExternalLink, PanelLeftClose, PanelLeftOpen } from 'lucide-react';
import {
  getPracticeProblems,
  getPracticeProgress,
  getPracticeSession,
  endPracticeSession,
  runPracticeSolution,
} from '../../features/coding/practice';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ProblemSidebar from '../../components/practice/ProblemSidebar';
import ProblemDescription from '../../components/practice/ProblemDescription';
import PracticeEditor from '../../components/practice/PracticeEditor';
import OutputPanel from '../../components/practice/OutputPanel';
import Button from '../../components/ui/Button';
import { cn, enterFullscreen, exitFullscreen } from '../../lib/utils';

export default function PracticePage() {
  const { problemId, language: routeLang } = useParams();
  const navigate = useNavigate();
  const [activeProblem, setActiveProblem] = useState(null);
  const [sidebarOpen, setSidebarOpen] = useState(true);
  const [language, setLanguage] = useState(routeLang || 'java');
  const [code, setCode] = useState('');
  const [isFullscreen, setIsFullscreen] = useState(() =>
    Boolean(typeof document !== 'undefined' && (document.fullscreenElement || document.webkitFullscreenElement))
  );

  // Exit confirmation modal & destination state
  const [showExitModal, setShowExitModal] = useState(false);
  const [exitDestination, setExitDestination] = useState('/student/practice');
  const isExitingRef = useRef(false);

  // Entrance gate is the SERVER's practice session (STU-A10), not a browser flag.
  // `run`/`submit` refuse without a live session, so a direct URL visit is routed back
  // to the start screen instead of into an editor that cannot execute anything.
  const { data: practiceSession, isLoading: sessionLoading } = useQuery({
    queryKey: ['practice-session'],
    queryFn: getPracticeSession,
    staleTime: 30000,
    retry: false,
  });

  useEffect(() => {
    if (sessionLoading || isExitingRef.current) return;
    if (!practiceSession) {
      navigate('/student/practice', { replace: true });
    }
  }, [sessionLoading, practiceSession, navigate]);

  // Exit trigger request (shows warning popup with exit confirmation)
  const handleRequestExit = useCallback((destination = '/student/practice') => {
    setExitDestination(destination);
    setShowExitModal(true);
  }, []);

  // Exit confirmation (exits fullscreen and navigates back to normal website page)
  const handleConfirmExit = useCallback(async () => {
    isExitingRef.current = true;
    setShowExitModal(false);
    sessionStorage.removeItem('practice_started');
    // Close the server-side session. Best-effort and not awaited for navigation: the
    // student is leaving either way, and the server expires an abandoned session itself.
    endPracticeSession().catch(() => {});
    await exitFullscreen();
    navigate(exitDestination, { replace: true });
  }, [exitDestination, navigate]);

  // Keep practicing (closes modal and stays in practice arena)
  const handleCancelExit = useCallback(() => {
    setShowExitModal(false);
  }, []);

  useEffect(() => {
    const handleFsChange = () => {
      setIsFullscreen(Boolean(document.fullscreenElement || document.webkitFullscreenElement));
    };

    document.addEventListener('fullscreenchange', handleFsChange);
    document.addEventListener('webkitfullscreenchange', handleFsChange);
    return () => {
      document.removeEventListener('fullscreenchange', handleFsChange);
      document.removeEventListener('webkitfullscreenchange', handleFsChange);
    };
  }, []);

  // Minimize / Maximize button: allows student to toggle and work in normal windowed page size
  const toggleFullscreen = async () => {
    if (document.fullscreenElement || document.webkitFullscreenElement) {
      await exitFullscreen();
    } else {
      await enterFullscreen();
    }
  };

  // Intercept browser back/forward navigation and tab close to prevent accidental exit
  useEffect(() => {
    window.history.pushState({ inPractice: true }, '');

    const handlePopState = () => {
      if (!isExitingRef.current) {
        window.history.pushState({ inPractice: true }, '');
        handleRequestExit('/student/practice');
      }
    };

    const handleBeforeUnload = (e) => {
      if (!isExitingRef.current) {
        e.preventDefault();
        e.returnValue = 'You have an active practice session. Are you sure you want to exit?';
        return 'You have an active practice session. Are you sure you want to exit?';
      }
    };

    window.addEventListener('popstate', handlePopState);
    window.addEventListener('beforeunload', handleBeforeUnload);

    return () => {
      window.removeEventListener('popstate', handlePopState);
      window.removeEventListener('beforeunload', handleBeforeUnload);
    };
  }, [handleRequestExit]);

  // Execution states
  const [isRunning, setIsRunning] = useState(false);
  const [executionData, setExecutionData] = useState(null);
  const [executionError, setExecutionError] = useState(null);
  const [manualInput, setManualInput] = useState('');

  // Split pane state
  const [leftPanelWidth, setLeftPanelWidth] = useState(40); // percentage
  const [isDraggingSplit, setIsDraggingSplit] = useState(false);

  // Fetch all problems
  const { data: problems = [], isLoading: loadingProblems, isError: isErrorProblems, refetch: refetchProblems } = useQuery({
    queryKey: ['practice-problems'],
    queryFn: () => getPracticeProblems(),
  });

  // Fetch real database progress for the authenticated student
  const { data: progressList = [] } = useQuery({
    queryKey: ['practice-progress'],
    queryFn: () => getPracticeProgress(),
    refetchOnWindowFocus: false,
  });

  // Convert progress array to map by problemId
  const progressMap = useMemo(() => {
    const map = {};
    if (Array.isArray(progressList)) {
      progressList.forEach((prog) => {
        if (prog?.problemId) {
          map[prog.problemId] = prog;
        }
      });
    }
    return map;
  }, [progressList]);

  // Set active problem from URL param or default to first problem
  useEffect(() => {
    if (problems.length > 0) {
      if (problemId) {
        const found = problems.find(
          (p) => String(p.problemId) === String(problemId) || p.slug === problemId
        );
        if (found) {
          setActiveProblem(found);
          return;
        }
      }
      if (!activeProblem) {
        setActiveProblem(problems[0]);
      }
    }
  }, [problems, problemId, activeProblem]);

  // Pre-fill manual input with problem sample input when problem changes
  useEffect(() => {
    if (activeProblem?.sampleInput) {
      setManualInput(activeProblem.sampleInput);
    } else {
      setManualInput('');
    }
  }, [activeProblem]);

  // Switch active problem and update route URL
  const handleSetActiveProblem = useCallback((problem) => {
    setActiveProblem(problem);
    setExecutionData(null);
    setExecutionError(null);
    if (problem?.problemId) {
      navigate(`/student/practice/${language}/${problem.problemId}`, { replace: true });
    }
  }, [navigate, language]);

  // Run solution: compiles & executes program against student's manual input
  const handleRun = useCallback(async (sourceCode, currentLang = language) => {
    if (!activeProblem?.problemId || isRunning) return;

    setIsRunning(true);
    setExecutionError(null);

    try {
      const res = await runPracticeSolution(activeProblem.problemId, sourceCode, currentLang, manualInput);
      setExecutionData({ mode: 'run', data: res });
    } catch (err) {
      const msg = err.response?.data?.message || err.message || 'Run execution failed.';
      setExecutionError(msg);
    } finally {
      setIsRunning(false);
    }
  }, [activeProblem?.problemId, isRunning, language, manualInput]);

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

  if (sessionLoading || !practiceSession) {
    return (
      <div className="h-screen w-full flex items-center justify-center bg-slate-50 animate-fadeIn">
        <LoadingSpinner message="Preparing your practice session..." icon={Code2} />
      </div>
    );
  }

  if (loadingProblems) {
    return (
      <div className="h-screen w-full flex items-center justify-center bg-slate-50 animate-fadeIn">
        <LoadingSpinner
          message="Loading practice problems..."
          icon={Code2}
        />
      </div>
    );
  }

  // A failed fetch must not masquerade as an empty practice list.
  if (isErrorProblems) {
    return (
      <div className="h-screen w-full flex flex-col items-center justify-center gap-3 bg-slate-50 animate-fadeIn px-4 text-center">
        <p className="text-sm font-semibold text-slate-700">Unable to load practice problems</p>
        <p className="text-xs text-slate-500">Something went wrong while fetching the problem list.</p>
        <button
          type="button"
          onClick={() => refetchProblems()}
          className="px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-sm font-semibold shadow-sm transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/40"
        >
          Try again
        </button>
      </div>
    );
  }

  const activeIndex = problems.findIndex((p) => p.problemId === activeProblem?.problemId);

  return (
    <div className="relative flex h-screen w-full bg-white overflow-hidden animate-fadeIn">
      {/* Problem Sidebar with real DB progress */}
      <ProblemSidebar
        problems={problems}
        activeProblem={activeProblem}
        setActiveProblem={handleSetActiveProblem}
        sidebarOpen={sidebarOpen}
        setSidebarOpen={setSidebarOpen}
        progress={progressMap}
        onRequestExit={handleRequestExit}
      />

      {/* Mobile backdrop for sidebar */}
      {sidebarOpen && (
        <div
          onClick={() => setSidebarOpen(false)}
          className="fixed inset-0 bg-slate-900/30 backdrop-blur-xs z-20 md:hidden"
        />
      )}

      {/* Main Coding Area */}
      <main className="flex-1 flex flex-col h-full relative min-w-0">
        {/* Top Navigation Bar */}
        <div className="h-14 bg-white border-b border-gray-200 px-4 flex items-center justify-between gap-3 shrink-0">
          <div className="flex items-center gap-2 min-w-0">
            {/* Sidebar Collapse/Expand Toggle on Top-Left */}
            <button
              onClick={() => setSidebarOpen(!sidebarOpen)}
              type="button"
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-semibold text-slate-700 bg-white hover:bg-slate-100 border border-slate-300 shadow-xs transition-colors shrink-0 cursor-pointer"
              title={sidebarOpen ? 'Collapse sidebar' : 'Expand sidebar'}
              aria-label={sidebarOpen ? 'Collapse sidebar' : 'Expand sidebar'}
            >
              {sidebarOpen ? <PanelLeftClose className="h-4 w-4 text-slate-600" /> : <PanelLeftOpen className="h-4 w-4 text-indigo-600" />}
              <span>{sidebarOpen ? 'Collapse' : 'Sidebar'}</span>
            </button>

            <button
              onClick={() => handleRequestExit('/student/practice')}
              type="button"
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold text-slate-700 bg-slate-100 hover:bg-slate-200 border border-slate-300 transition-colors mr-1 shrink-0 cursor-pointer"
              title="Exit Practice Mode"
            >
              <ArrowLeft className="h-3.5 w-3.5 text-slate-600" />
              <span>Exit Practice</span>
            </button>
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
          <div className="flex items-center gap-3">
            {progressMap[activeProblem?.problemId]?.solved && (
              <span className="hidden sm:inline-flex items-center gap-1 text-[11px] font-semibold text-emerald-700 bg-emerald-50 px-2.5 py-1 rounded-full border border-emerald-200">
                <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" /> Solved
              </span>
            )}
            <span className="hidden md:inline-flex items-center gap-1.5 text-[11px] font-medium text-gray-400">
              <LayoutGrid className="h-3.5 w-3.5" />
              {problems.length} problems
            </span>
            <button
              onClick={toggleFullscreen}
              type="button"
              className="p-1.5 rounded-lg text-slate-600 hover:text-slate-900 hover:bg-slate-100 border border-slate-200 transition-colors cursor-pointer"
              title={isFullscreen ? 'Exit Fullscreen' : 'Enter Fullscreen'}
              aria-label={isFullscreen ? 'Exit Fullscreen' : 'Enter Fullscreen'}
            >
              {isFullscreen ? <Minimize2 className="h-4 w-4" /> : <Maximize2 className="h-4 w-4" />}
            </button>
          </div>
        </div>

        {/* Split Pane: Problem Description | Editor & Output */}
        <div className="flex-1 flex min-h-0">
          {/* Left: Problem Description */}
          <div
            className="h-full overflow-hidden transition-[width] duration-150"
            style={{ width: `${leftPanelWidth}%` }}
          >
            <ProblemDescription problem={activeProblem} />
          </div>

          {/* Drag Handle */}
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

          {/* Right: Manual Coding Editor + Test Case Output */}
          <div
            className="h-full flex flex-col min-w-0"
            style={{ width: `${100 - leftPanelWidth}%` }}
          >
            {/* Editor Area */}
            <div className="flex-1 min-h-0">
              <PracticeEditor
                problem={activeProblem}
                code={code}
                setCode={setCode}
                language={language}
                setLanguage={setLanguage}
                onRun={handleRun}
                isRunning={isRunning}
              />
            </div>

            {/* Output Panel Area */}
            <OutputPanel
              manualInput={manualInput}
              setManualInput={setManualInput}
              executionData={executionData}
              error={executionError}
              isRunning={isRunning}
              problem={activeProblem}
              onRun={handleRun}
              code={code}
            />
          </div>
        </div>
      </main>

      {/* Exit Confirmation Warning Modal */}
      {showExitModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-xs animate-in fade-in duration-200">
          <div className="bg-white rounded-2xl shadow-2xl border border-gray-200/90 max-w-md w-full p-6 text-center animate-in zoom-in-95 duration-200">
            <div className="w-14 h-14 rounded-2xl bg-amber-50 border border-amber-200 text-amber-600 flex items-center justify-center mx-auto mb-4 shadow-xs">
              <AlertTriangle className="h-7 w-7" />
            </div>

            <h3 className="text-lg font-bold text-gray-900 mb-2">
              Exit Practice Mode?
            </h3>

            <p className="text-sm text-gray-600 mb-4 leading-relaxed">
              Are you sure you want to exit the practice arena and return to the main portal?
            </p>

            <div className="mb-6 p-3 bg-slate-50 border border-slate-200 rounded-xl text-left flex items-start gap-2.5">
              <div className="h-5 w-5 rounded-full bg-emerald-100 text-emerald-600 flex items-center justify-center shrink-0 mt-0.5 text-xs font-bold">
                ✓
              </div>
              <div className="text-xs text-slate-600">
                <span className="font-semibold text-slate-800">No work will be lost:</span> All your written code and progress are automatically saved without any changes.
              </div>
            </div>

            <div className="flex flex-col sm:flex-row gap-3">
              <Button
                variant="secondary"
                className="flex-1 order-2 sm:order-1 font-medium text-gray-700 hover:bg-gray-100 cursor-pointer"
                onClick={handleCancelExit}
              >
                Keep Practicing
              </Button>
              <Button
                variant="danger"
                className="flex-1 order-1 sm:order-2 shadow-md shadow-red-600/20 cursor-pointer"
                onClick={handleConfirmExit}
              >
                Yes, Exit Practice
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
