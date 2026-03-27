import { useState } from 'react';
import { Terminal, ChevronDown, ChevronUp, Clipboard, Check, Clock, Cpu, XCircle, CheckCircle2, AlertTriangle, FileInput } from 'lucide-react';
import { cn } from '../../lib/utils';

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

  const isSuccess = result?.statusCode === 200 && result?.statusDescription === 'Success';
  const isError = result?.error || result?.statusDescription === 'Error' || result?.statusDescription === 'Compilation Error';

  const getStatusIcon = () => {
    if (!result) return null;
    if (isSuccess) return <CheckCircle2 className="h-4 w-4 text-green-400" />;
    if (isError) return <XCircle className="h-4 w-4 text-red-400" />;
    return <AlertTriangle className="h-4 w-4 text-yellow-400" />;
  };

  const getStatusColor = () => {
    if (!result) return 'text-gray-400';
    if (isSuccess) return 'text-green-400';
    if (isError) return 'text-red-400';
    return 'text-yellow-400';
  };

  const hasOutput = result || error;

  return (
    <div className="flex flex-col bg-[#1e1e1e] border-t border-[#333]" style={{ height: panelHeight }}>
      {/* Resize handle */}
      <div
        className={cn(
          'h-1 cursor-row-resize bg-[#333] hover:bg-blue-500/50 transition-colors shrink-0',
          isDragging && 'bg-blue-500/50'
        )}
        onMouseDown={handleMouseDown}
      />

      {/* Tabs */}
      <div className="flex items-center justify-between px-3 py-1 bg-[#252526] border-b border-[#333] shrink-0">
        <div className="flex items-center gap-1">
          <button
            onClick={() => setActiveTab('testcase')}
            className={cn(
              'px-3 py-1 text-xs font-medium rounded-md transition-colors',
              activeTab === 'testcase' ? 'bg-[#333] text-white' : 'text-gray-400 hover:text-white'
            )}
          >
            Test Cases
          </button>
          <button
            onClick={() => setActiveTab('output')}
            className={cn(
              'px-3 py-1 text-xs font-medium rounded-md transition-colors relative',
              activeTab === 'output' ? 'bg-[#333] text-white' : 'text-gray-400 hover:text-white'
            )}
          >
            Output
            {hasOutput && (
              <span className={cn('ml-1.5 inline-block w-1.5 h-1.5 rounded-full', isSuccess ? 'bg-green-500' : 'bg-orange-500')} />
            )}
          </button>
        </div>

        {/* Execution stats */}
        {result && (
          <div className="flex items-center gap-3 text-[10px] text-gray-500">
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

      {/* Content */}
      <div className="flex-1 overflow-auto min-h-0 custom-scrollbar">
        {activeTab === 'testcase' ? (
          <div className="p-3 h-full">
            <div className="flex items-center justify-between mb-1.5">
              <label className="text-[11px] text-gray-500 font-medium">
                Custom Input (stdin)
              </label>
              {problem?.sampleInput && (
                <button
                  onClick={() => setStdin(problem.sampleInput)}
                  className="inline-flex items-center gap-1 text-[11px] text-blue-400 hover:text-blue-300 font-medium transition-colors"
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
              className="w-full h-[calc(100%-24px)] bg-[#2d2d2d] text-gray-200 text-xs font-mono rounded-md p-3 resize-none focus:outline-none focus:ring-1 focus:ring-blue-500 border border-[#3a3a3a] placeholder-gray-600"
              placeholder="Enter test input here...&#10;Each line will be passed as stdin to your program"
              spellCheck={false}
            />
          </div>
        ) : (
          <div className="p-3 h-full">
            {isRunning ? (
              <div className="flex items-center gap-3 text-gray-400 py-4">
                <svg className="animate-spin h-5 w-5 text-blue-400" viewBox="0 0 24 24">
                  <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
                  <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
                </svg>
                <span className="text-sm">Executing code...</span>
              </div>
            ) : error ? (
              <div className="bg-red-500/10 border border-red-500/20 rounded-lg p-3">
                <div className="flex items-center gap-2 mb-1">
                  <XCircle className="h-4 w-4 text-red-400" />
                  <span className="text-xs font-semibold text-red-400">Error</span>
                </div>
                <pre className="text-xs text-red-300 font-mono whitespace-pre-wrap">{error}</pre>
              </div>
            ) : result ? (
              <div className="space-y-3">
                {/* Status */}
                <div className={cn(
                  'flex items-center gap-2 px-3 py-2 rounded-lg border',
                  isSuccess ? 'bg-green-500/10 border-green-500/20' :
                  isError ? 'bg-red-500/10 border-red-500/20' :
                  'bg-yellow-500/10 border-yellow-500/20'
                )}>
                  {getStatusIcon()}
                  <span className={cn('text-sm font-semibold', getStatusColor())}>{result.statusDescription}</span>
                </div>

                {/* Output */}
                {result.output && (
                  <div className="bg-[#2d2d2d] rounded-lg border border-[#3a3a3a] overflow-hidden">
                    <div className="flex items-center justify-between px-3 py-1.5 bg-[#333] border-b border-[#3a3a3a]">
                      <span className="text-[11px] font-medium text-gray-400 flex items-center gap-1.5">
                        <Terminal className="h-3 w-3" />
                        Output
                      </span>
                      <button
                        onClick={() => handleCopy(result.output)}
                        className="p-1 rounded hover:bg-[#444] text-gray-500 hover:text-white transition-colors"
                      >
                        {copied ? <Check className="h-3 w-3 text-green-400" /> : <Clipboard className="h-3 w-3" />}
                      </button>
                    </div>
                    <pre className="text-sm text-green-300 font-mono p-3 whitespace-pre-wrap max-h-48 overflow-auto custom-scrollbar">{result.output}</pre>
                  </div>
                )}

                {/* Error */}
                {result.error && (
                  <div className="bg-[#2d2d2d] rounded-lg border border-red-500/20 overflow-hidden">
                    <div className="px-3 py-1.5 bg-red-500/10 border-b border-red-500/20">
                      <span className="text-[11px] font-medium text-red-400">Error</span>
                    </div>
                    <pre className="text-xs text-red-300 font-mono p-3 whitespace-pre-wrap max-h-32 overflow-auto">{result.error}</pre>
                  </div>
                )}
              </div>
            ) : (
              <div className="flex flex-col items-center justify-center h-full text-gray-600 text-sm">
                <Terminal className="h-6 w-6 mb-2" />
                <p>Run your code to see output here</p>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
