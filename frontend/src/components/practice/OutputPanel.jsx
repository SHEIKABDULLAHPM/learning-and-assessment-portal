import { useState, useEffect, useEffectEvent } from 'react';
import {
  Terminal, CheckCircle2, XCircle, AlertTriangle, Clock, Cpu,
  Check, Clipboard, Keyboard, Play, Trash2
} from 'lucide-react';
import { cn } from '../../lib/utils';

export default function OutputPanel({
  manualInput = '',
  setManualInput,
  executionData, // { mode: 'run', data: PracticeRunResponse }
  error,
  isRunning,
  problem,
}) {
  const [activeTab, setActiveTab] = useState('input');
  const [panelHeight, setPanelHeight] = useState(250);
  const [isDragging, setIsDragging] = useState(false);
  const [copied, setCopied] = useState(false);

  const result = executionData?.data;

  // When execution completes, switch to output tab (or compiler if error).
  // The tab update lives in an effect event so the effect itself stays free of
  // synchronous setState calls.
  const selectTabForResult = useEffectEvent((nextResult) => {
    if (
      nextResult.status === 'COMPILATION_ERROR' ||
      nextResult.status === 'COMPILE_ERROR' ||
      ((nextResult.compileOutput || nextResult.error) && nextResult.status !== 'SUCCESS' && nextResult.status !== 'ACCEPTED')
    ) {
      setActiveTab('compiler');
    } else {
      setActiveTab('output');
    }
  });
  useEffect(() => {
    if (result) {
      selectTabForResult(result);
    }
  }, [result]);

  const handleCopy = (text) => {
    if (!text) return;
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  // Drag to resize
  const handleMouseDown = (e) => {
    e.preventDefault();
    setIsDragging(true);
    const startY = e.clientY;
    const startHeight = panelHeight;

    const handleMouseMove = (moveEvent) => {
      const diff = startY - moveEvent.clientY;
      const newHeight = Math.max(140, Math.min(550, startHeight + diff));
      setPanelHeight(newHeight);
    };

    const handleMouseUp = () => {
      setIsDragging(false);
      window.removeEventListener('mousemove', handleMouseMove);
      window.removeEventListener('mouseup', handleMouseUp);
    };

    window.addEventListener('mousemove', handleMouseMove);
    window.addEventListener('mouseup', handleMouseUp);
  };

  const getStatusBadge = (status) => {
    switch (status) {
      case 'SUCCESS':
      case 'ACCEPTED':
        return {
          bg: 'bg-emerald-50 text-emerald-700 border-emerald-200',
          icon: <CheckCircle2 className="h-4 w-4 text-emerald-600" />,
          label: 'Success',
        };
      case 'COMPILATION_ERROR':
      case 'COMPILE_ERROR':
        return {
          bg: 'bg-amber-50 text-amber-700 border-amber-200',
          icon: <AlertTriangle className="h-4 w-4 text-amber-600" />,
          label: 'Compilation Error',
        };
      case 'TIME_LIMIT_EXCEEDED':
        return {
          bg: 'bg-orange-50 text-orange-700 border-orange-200',
          icon: <Clock className="h-4 w-4 text-orange-600" />,
          label: 'Time Limit Exceeded',
        };
      case 'MEMORY_LIMIT_EXCEEDED':
        return {
          bg: 'bg-amber-50 text-amber-700 border-amber-200',
          icon: <AlertTriangle className="h-4 w-4 text-amber-600" />,
          label: 'Memory Limit Exceeded',
        };
      case 'RUNTIME_ERROR':
        return {
          bg: 'bg-red-50 text-red-700 border-red-200',
          icon: <AlertTriangle className="h-4 w-4 text-red-600" />,
          label: 'Runtime Error',
        };
      default:
        return {
          bg: 'bg-gray-50 text-gray-700 border-gray-200',
          icon: <Terminal className="h-4 w-4 text-gray-500" />,
          label: status || 'Executed',
        };
    }
  };

  const currentResult = result?.publicResults?.[0];
  const outputText = currentResult?.actualOutput ?? (result?.error || '');

  return (
    <div className="flex flex-col bg-white border-t border-gray-200" style={{ height: panelHeight }}>
      {/* Resize handle */}
      <div
        className={cn(
          'h-1.5 cursor-row-resize bg-slate-50 hover:bg-indigo-400/50 transition-colors shrink-0 flex items-center justify-center',
          isDragging && 'bg-indigo-500/50'
        )}
        onMouseDown={handleMouseDown}
      >
        <div className={cn('h-0.5 w-10 rounded-full transition-colors', isDragging ? 'bg-indigo-400' : 'bg-gray-300')} />
      </div>

      {/* Panel Navigation Bar */}
      <div className="flex items-center justify-between px-3 py-1.5 bg-slate-50 border-b border-gray-200 shrink-0">
        <div className="flex items-center gap-1.5">
          {/* Custom Input Tab */}
          <button
            onClick={() => setActiveTab('input')}
            type="button"
            className={cn(
              'px-3 py-1 text-xs font-semibold rounded-lg transition-colors flex items-center gap-1.5 cursor-pointer',
              activeTab === 'input'
                ? 'bg-white text-indigo-700 shadow-xs border border-gray-200'
                : 'text-gray-500 hover:text-gray-800'
            )}
          >
            <Keyboard className="h-3.5 w-3.5" />
            <span>Custom Input</span>
          </button>

          {/* Program Output Tab */}
          <button
            onClick={() => setActiveTab('output')}
            type="button"
            className={cn(
              'px-3 py-1 text-xs font-semibold rounded-lg transition-colors flex items-center gap-1.5 cursor-pointer',
              activeTab === 'output'
                ? 'bg-white text-indigo-700 shadow-xs border border-gray-200'
                : 'text-gray-500 hover:text-gray-800'
            )}
          >
            <Terminal className="h-3.5 w-3.5" />
            <span>Output</span>
            {result && (
              <span className={cn(
                'h-2 w-2 rounded-full',
                result.status === 'SUCCESS' || result.status === 'ACCEPTED' ? 'bg-emerald-500' : 'bg-rose-500'
              )} />
            )}
          </button>

          {/* Compiler / Log Tab (if errors exist) */}
          {(result?.compileOutput || result?.error || error) && (
            <button
              onClick={() => setActiveTab('compiler')}
              type="button"
              className={cn(
                'px-3 py-1 text-xs font-semibold rounded-lg transition-colors flex items-center gap-1.5 cursor-pointer',
                activeTab === 'compiler' ? 'bg-white text-rose-700 shadow-xs border border-gray-200' : 'text-rose-600 hover:text-rose-700'
              )}
            >
              <AlertTriangle className="h-3 w-3" />
              <span>Compiler / Error</span>
            </button>
          )}
        </div>

        {/* Execution Metrics */}
        <div className="flex items-center gap-3">
          {result && (
            <div className="flex items-center gap-3 text-[11px] font-medium text-gray-500">
              {result.executionTime != null && (
                <span className="flex items-center gap-1">
                  <Clock className="h-3 w-3 text-gray-400" />
                  {Number(result.executionTime).toFixed(3)}s
                </span>
              )}
              {result.memoryUsage != null && (
                <span className="flex items-center gap-1">
                  <Cpu className="h-3 w-3 text-gray-400" />
                  {Math.round(result.memoryUsage / 1024)} MB
                </span>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Main Panel Content */}
      <div className="flex-1 overflow-auto min-h-0 bg-white">
        {isRunning ? (
          <div className="flex flex-col items-center justify-center h-full py-8 text-gray-500 animate-fadeIn">
            <svg className="animate-spin h-6 w-6 text-indigo-600 mb-2" viewBox="0 0 24 24">
              <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
              <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
            </svg>
            <p className="text-xs font-semibold text-gray-700">Compiling and running code with your manual input...</p>
            <p className="text-[11px] text-gray-400 mt-1">Executing in Judge0 secure isolated environment</p>
          </div>
        ) : activeTab === 'input' ? (
          /* Manual Input View */
          <div className="flex flex-col h-full p-3 space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold text-gray-700 flex items-center gap-1.5">
                <span>Program Input (stdin)</span>
                <span className="text-[11px] font-normal text-gray-400">
                  Passed to System.in / Scanner
                </span>
              </span>
              <div className="flex items-center gap-2">
                {problem?.sampleInput && (
                  <button
                    type="button"
                    onClick={() => setManualInput?.(problem.sampleInput)}
                    className="text-[11px] font-medium text-indigo-600 hover:text-indigo-800 bg-indigo-50 hover:bg-indigo-100 px-2 py-0.5 rounded border border-indigo-200 transition-colors cursor-pointer"
                    title="Load problem sample input into input box"
                  >
                    Load Sample Input
                  </button>
                )}
                {manualInput && (
                  <button
                    type="button"
                    onClick={() => setManualInput?.('')}
                    className="text-[11px] font-medium text-gray-400 hover:text-gray-700 p-1 rounded hover:bg-gray-100 transition-colors cursor-pointer"
                    title="Clear input"
                  >
                    <Trash2 className="h-3 w-3" />
                  </button>
                )}
              </div>
            </div>

            <textarea
              value={manualInput}
              onChange={(e) => setManualInput?.(e.target.value)}
              placeholder="Enter input here (e.g. numbers, strings, arrays separated by spaces or newlines)..."
              rows={4}
              className="flex-1 w-full bg-slate-50 border border-gray-200 rounded-lg p-3 font-mono text-xs text-gray-800 placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 resize-none transition-all leading-relaxed"
            />
          </div>
        ) : activeTab === 'output' ? (
          /* Output View */
          result ? (
            <div className="flex flex-col h-full animate-fadeIn">
              {/* Status Header Bar */}
              <div className="px-4 py-2 bg-slate-50 border-b border-gray-200 flex items-center justify-between">
                <div className="flex items-center gap-2">
                  {getStatusBadge(result.status).icon}
                  <span className={cn('text-xs font-bold px-2 py-0.5 rounded border', getStatusBadge(result.status).bg)}>
                    {getStatusBadge(result.status).label}
                  </span>
                </div>
                {result.executionTime != null && (
                  <span className="text-[11px] text-gray-500 font-mono">
                    Time: {Number(result.executionTime).toFixed(3)}s
                  </span>
                )}
              </div>

              {/* Output Content */}
              <div className="flex-1 p-3 overflow-y-auto space-y-3">
                {/* Input Used */}
                <div>
                  <span className="text-[11px] font-semibold text-gray-500 uppercase tracking-wide block mb-1">
                    Input Provided
                  </span>
                  <pre className="bg-slate-50 border border-gray-200 rounded-lg p-2.5 font-mono text-xs text-gray-800 overflow-x-auto whitespace-pre-wrap">
                    {currentResult?.input != null && currentResult.input !== '' ? currentResult.input : (manualInput || '<Empty Input>')}
                  </pre>
                </div>

                {/* Standard Output */}
                <div>
                  <div className="flex items-center justify-between mb-1">
                    <span className="text-[11px] font-semibold text-gray-500 uppercase tracking-wide">
                      Program Output (stdout)
                    </span>
                    <button
                      type="button"
                      onClick={() => handleCopy(outputText)}
                      className="p-1 rounded text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors cursor-pointer"
                      title="Copy output"
                    >
                      {copied ? <Check className="h-3.5 w-3.5 text-emerald-600" /> : <Clipboard className="h-3.5 w-3.5" />}
                    </button>
                  </div>
                  <pre className="bg-slate-900 border border-slate-800 rounded-lg p-3 font-mono text-xs text-slate-100 overflow-x-auto whitespace-pre-wrap leading-relaxed select-text">
                    {outputText || '<No output produced>'}
                  </pre>
                </div>
              </div>
            </div>
          ) : (
            <div className="flex flex-col items-center justify-center h-full text-xs text-gray-400 py-6">
              <div className="h-10 w-10 rounded-xl bg-slate-50 border border-gray-200 flex items-center justify-center mb-2 shadow-xs">
                <Terminal className="h-5 w-5 text-gray-400" />
              </div>
              <p className="font-medium text-gray-600">No output yet</p>
              <p className="text-[11px] text-gray-400 mt-0.5">
                Enter your input in the <span className="font-semibold text-indigo-600">Custom Input</span> tab and click <span className="font-semibold text-emerald-600">Run</span> to see the output
              </p>
            </div>
          )
        ) : (
          /* Compiler / Error Log Tab */
          <div className="p-3 h-full animate-fadeIn">
            <div className="bg-slate-900 rounded-xl overflow-hidden border border-slate-800 h-full flex flex-col">
              <div className="px-3 py-2 bg-slate-800/80 flex items-center justify-between">
                <span className="text-xs font-mono text-slate-300">Compilation & Execution Log</span>
                <button
                  type="button"
                  onClick={() => handleCopy(result?.compileOutput || result?.error || error || '')}
                  className="p-1 rounded text-slate-400 hover:text-white cursor-pointer"
                >
                  {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Clipboard className="h-3.5 w-3.5" />}
                </button>
              </div>
              <pre className="p-3 text-xs font-mono text-rose-400 overflow-auto flex-1 whitespace-pre-wrap leading-relaxed">
                {result?.compileOutput || result?.error || error || 'No compiler output reported.'}
              </pre>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
