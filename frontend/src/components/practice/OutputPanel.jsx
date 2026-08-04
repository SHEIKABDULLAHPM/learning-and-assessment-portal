import { useState } from 'react';
import { Terminal, Clipboard, Check, Clock, Cpu, XCircle, CheckCircle2, AlertTriangle, FileInput } from 'lucide-react';
import { cn } from '../../lib/utils';
import { getExecutionStatusColorClass, isExecutionError, isExecutionSuccess } from '../../features/coding/executionStatus';

export default function OutputPanel({
  result,
  error,
  isRunning,
  stdin,
  setStdin,
  problem,
}) {
  const [activeTab, setActiveTab] = useState('testcase');
  const [copied, setCopied] = useState(false);
  const [panelHeight, setPanelHeight] = useState(220);
  const [isDragging, setIsDragging] = useState(false);

  const handleCopy = (text) => {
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
      const newHeight = Math.max(120, Math.min(500, startHeight + diff));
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

  const isSuccess = isExecutionSuccess(result);
  const isError = isExecutionError(result);

  const getStatusIcon = () => {
    if (!result) return null;
    if (isSuccess) return <CheckCircle2 className="h-4 w-4 text-emerald-500" />;
    if (isError) return <XCircle className="h-4 w-4 text-red-500" />;
    return <AlertTriangle className="h-4 w-4 text-amber-500" />;
  };

  const getStatusColor = () => {
    return getExecutionStatusColorClass(result, { empty: 'text-gray-400' });
  };

  const hasOutput = result || error;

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

      {/* Tabs */}
      <div className="flex items-center justify-between px-3 py-2 bg-slate-50 border-b border-gray-200 shrink-0">
        <div className="flex items-center gap-1">
          <button
            onClick={() => setActiveTab('testcase')}
            className={cn(
              'px-3 py-1.5 text-xs font-medium rounded-lg transition-colors',
              activeTab === 'testcase' ? 'bg-white text-indigo-700 shadow-sm' : 'text-gray-500 hover:text-gray-700'
            )}
          >
            Test Cases
          </button>
          <button
            onClick={() => setActiveTab('output')}
            className={cn(
              'px-3 py-1.5 text-xs font-medium rounded-lg transition-colors relative',
              activeTab === 'output' ? 'bg-white text-indigo-700 shadow-sm' : 'text-gray-500 hover:text-gray-700'
            )}
          >
            Output
            {hasOutput && (
              <span className={cn('ml-1.5 inline-block w-1.5 h-1.5 rounded-full', isSuccess ? 'bg-emerald-500' : 'bg-orange-500')} />
            )}
          </button>
        </div>

        {/* Execution stats */}
        <div className="flex items-center gap-3">
          {result && (
            <div className="flex items-center gap-3 text-[10px] font-medium text-gray-400 mr-1">
              {result.cpuTime && (
                <span className="flex items-center gap-1">
                  <Clock className="h-3 w-3" />
                  {result.cpuTime}s
                </span>
              )}
              {result.memory && (
                <span className="flex items-center gap-1">
                  <Cpu className="h-3 w-3" />
                  {result.memory} KB
                </span>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Content */}
      <div className="flex-1 overflow-auto min-h-0">
        {activeTab === 'testcase' ? (
          <div className="p-3 h-full">
            <div className="flex items-center justify-between mb-1.5">
              <label className="text-[11px] font-medium text-gray-500">
                Custom Input (stdin)
              </label>
              {problem?.sampleInput && (
                <button
                  onClick={() => setStdin(problem.sampleInput)}
                  className="inline-flex items-center gap-1 text-[11px] font-semibold text-indigo-600 hover:text-indigo-800 transition-colors"
                  title="Load the sample input defined by the instructor"
                >
                  <FileInput className="h-3 w-3" />
                  Use Sample Input
                </button>
              )}
            </div>
            <textarea
              value={stdin}
              onChange={(e) => setStdin(e.target.value)}
              className="w-full h-[calc(100%-24px)] bg-slate-50 text-gray-700 text-xs font-mono rounded-lg p-3 resize-none focus:outline-none focus:ring-2 focus:ring-indigo-500/30 border border-gray-200 placeholder-gray-400 focus:bg-white transition-all"
              placeholder="Enter test input here...&#10;Each line will be passed as stdin to your program"
              spellCheck={false}
            />
          </div>
        ) : (
          <div className="p-3 h-full">
            {isRunning ? (
              <div className="flex items-center gap-3 text-gray-500 py-4">
                <svg className="animate-spin h-5 w-5 text-indigo-500" viewBox="0 0 24 24">
                  <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
                  <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
                </svg>
                <span className="text-sm font-medium">Executing code...</span>
              </div>
            ) : error ? (
              <div className="bg-red-50 border border-red-200 rounded-xl p-3">
                <div className="flex items-center gap-2 mb-1">
                  <XCircle className="h-4 w-4 text-red-500" />
                  <span className="text-xs font-semibold text-red-600">Error</span>
                </div>
                <pre className="text-xs text-red-600 font-mono whitespace-pre-wrap">{error}</pre>
              </div>
            ) : result ? (
              <div className="space-y-3">
                {/* Status */}
                <div className={cn(
                  'flex items-center gap-2 px-3 py-2.5 rounded-xl border',
                  isSuccess ? 'bg-emerald-50 border-emerald-200' :
                  isError ? 'bg-red-50 border-red-200' :
                  'bg-amber-50 border-amber-200'
                )}>
                  {getStatusIcon()}
                  <span className={cn('text-sm font-semibold', getStatusColor())}>{result.statusDescription}</span>
                </div>

                {/* Output */}
                {result.output && (
                  <div className="bg-slate-50 rounded-xl border border-gray-200 overflow-hidden">
                    <div className="flex items-center justify-between px-3 py-1.5 bg-slate-100 border-b border-gray-200">
                      <span className="text-[11px] font-medium text-gray-500 flex items-center gap-1.5">
                        <Terminal className="h-3 w-3" />
                        Output
                      </span>
                      <button
                        onClick={() => handleCopy(result.output)}
                        className="p-1 rounded-lg hover:bg-white text-gray-400 hover:text-gray-700 transition-colors"
                      >
                        {copied ? <Check className="h-3 w-3 text-emerald-500" /> : <Clipboard className="h-3 w-3" />}
                      </button>
                    </div>
                    <pre className="text-sm text-emerald-700 font-mono p-3 whitespace-pre-wrap max-h-48 overflow-auto bg-white">{result.output}</pre>
                  </div>
                )}

                {/* Error */}
                {result.error && (
                  <div className="bg-white rounded-xl border border-red-200 overflow-hidden">
                    <div className="px-3 py-1.5 bg-red-50 border-b border-red-200">
                      <span className="text-[11px] font-semibold text-red-500">Error</span>
                    </div>
                    <pre className="text-xs text-red-600 font-mono p-3 whitespace-pre-wrap max-h-32 overflow-auto">{result.error}</pre>
                  </div>
                )}
              </div>
            ) : (
              <div className="flex flex-col items-center justify-center h-full text-sm px-6">
                <div className="h-12 w-12 rounded-xl bg-slate-50 flex items-center justify-center mb-3">
                  <Terminal className="h-6 w-6 text-gray-300" />
                </div>
                <p className="text-gray-400 font-medium">Run your code to see output here</p>
                <p className="text-[11px] text-gray-300 mt-1">Press <kbd className="px-1.5 py-0.5 bg-gray-100 border border-gray-200 rounded text-[10px] font-mono">Ctrl+Enter</kbd> to run</p>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
