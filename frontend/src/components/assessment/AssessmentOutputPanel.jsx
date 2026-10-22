import { useState } from 'react';
import {
  Terminal,
  Clipboard,
  Check,
  Clock,
  Cpu,
  XCircle,
  CheckCircle2,
  AlertTriangle,
  Eye,
  EyeOff,
  Timer,
  HardDrive,
  ChevronDown,
} from 'lucide-react';
import { cn } from '../../lib/utils';

const STATUS_META = {
  PASSED: { icon: CheckCircle2, label: 'All tests passed', cls: 'text-emerald-600', bg: 'bg-emerald-50 border-emerald-200', iconCls: 'text-emerald-500' },
  PARTIAL: { icon: AlertTriangle, label: 'Partial pass', cls: 'text-amber-600', bg: 'bg-amber-50 border-amber-200', iconCls: 'text-amber-500' },
  FAILED: { icon: XCircle, label: 'Tests failed', cls: 'text-red-600', bg: 'bg-red-50 border-red-200', iconCls: 'text-red-500' },
  ERROR: { icon: XCircle, label: 'Execution error', cls: 'text-red-600', bg: 'bg-red-50 border-red-200', iconCls: 'text-red-500' },
};

function ComplexityBadge({ icon, label, value }) {
  const Icon = icon;
  if (value == null) return null;
  return (
    <div className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-slate-100 border border-gray-200">
      <Icon className="h-3.5 w-3.5 text-indigo-500" />
      <span className="text-[11px] font-medium text-gray-500">{label}</span>
      <span className="text-[11px] font-bold text-gray-800 font-mono">{value}</span>
    </div>
  );
}

export default function AssessmentOutputPanel({
  result,
  error,
  isRunning,
  onSubmitMode,
}) {
  const [copied, setCopied] = useState(false);
  const [showHidden, setShowHidden] = useState(false);

  const handleCopy = (text) => {
    navigator.clipboard?.writeText(text || '');
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const meta = STATUS_META[result?.status] || null;
  const hiddenTests = result?.testResults?.filter((tr) => tr.isHidden) || [];
  const hiddenPassed = hiddenTests.filter((tr) => tr.passed).length;

  return (
    <div className="flex flex-col h-full bg-white overflow-hidden">
      {/* Header */}
      <div className="flex items-center justify-between px-3 py-2 bg-slate-50 border-b border-gray-200 shrink-0">
        <div className="flex items-center gap-2">
          <Terminal className="h-3.5 w-3.5 text-gray-400" />
          <span className="text-xs font-semibold text-gray-600 uppercase tracking-wide">
            Output
          </span>
          {result?.cpuTime != null || result?.memory != null ? (
            <span className="ml-1 inline-flex items-center gap-1.5">
              <ComplexityBadge icon={Timer} label="Time" value={`${result.cpuTime ?? '—'}s`} />
              <ComplexityBadge icon={HardDrive} label="Memory" value={`${result.memory ?? '—'} KB`} />
            </span>
          ) : null}
        </div>
        {result?.output && (
          <button
            onClick={() => handleCopy(result.output)}
            className="p-1.5 rounded-lg text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors"
            title="Copy output"
          >
            {copied ? <Check className="h-3.5 w-3.5 text-emerald-500" /> : <Clipboard className="h-3.5 w-3.5" />}
          </button>
        )}
      </div>

      {/* Body */}
      <div className="flex-1 overflow-y-auto p-3">
        {isRunning && (
          <div className="flex items-center gap-3 text-gray-500 py-4">
            <svg className="animate-spin h-5 w-5 text-indigo-500" viewBox="0 0 24 24">
              <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
              <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
            </svg>
            <span className="text-sm font-medium">
              {onSubmitMode ? 'Running against all test cases...' : 'Running against sample test cases...'}
            </span>
          </div>
        )}

        {!isRunning && error && (
          <div className="bg-red-50 border border-red-200 rounded-xl p-3">
            <div className="flex items-center gap-2 mb-1.5">
              <XCircle className="h-4 w-4 text-red-500" />
              <span className="text-xs font-semibold text-red-600">Error</span>
            </div>
            <pre className="text-xs text-red-600 font-mono whitespace-pre-wrap">{error}</pre>
          </div>
        )}

        {!isRunning && result && (
          <div className="space-y-3">
            {/* Summary banner */}
            {meta && (
              <div className={cn('flex items-center gap-2.5 px-3 py-2.5 rounded-xl border', meta.bg)}>
                <meta.icon className={cn('h-4 w-4', meta.iconCls)} />
                <div className="flex-1">
                  <span className={cn('text-sm font-bold', meta.cls)}>{meta.label}</span>
                  <span className="text-xs text-gray-500 ml-2">
                    {result.passedTests}/{result.totalTests} passed
                    {result.score != null && ` · ${result.score.toFixed(0)}%`}
                  </span>
                </div>
                {result.cpuTime != null && (
                  <span className="inline-flex items-center gap-1 text-[11px] text-gray-500 font-medium">
                    <Clock className="h-3 w-3 text-gray-400" /> {result.cpuTime}s
                  </span>
                )}
                {result.memory != null && (
                  <span className="inline-flex items-center gap-1 text-[11px] text-gray-500 font-medium">
                    <Cpu className="h-3 w-3 text-gray-400" /> {result.memory} KB
                  </span>
                )}
              </div>
            )}

            {/* Hidden test cases summary */}
            {onSubmitMode && hiddenTests.length > 0 && (
              <div className="rounded-xl border border-gray-200 bg-slate-50 overflow-hidden">
                <button
                  onClick={() => setShowHidden((s) => !s)}
                  className="w-full flex items-center justify-between px-3 py-2.5 hover:bg-slate-100 transition-colors"
                >
                  <span className="flex items-center gap-2 text-xs font-semibold text-gray-700">
                    {showHidden ? <EyeOff className="h-3.5 w-3.5 text-gray-400" /> : <Eye className="h-3.5 w-3.5 text-gray-400" />}
                    Hidden Test Cases
                  </span>
                  <span className="inline-flex items-center gap-1.5 text-[11px]">
                    <span className={cn('px-1.5 py-0.5 rounded-full font-semibold',
                      hiddenPassed === hiddenTests.length ? 'bg-emerald-100 text-emerald-700' : hiddenPassed > 0 ? 'bg-amber-100 text-amber-700' : 'bg-red-100 text-red-700')}>
                      {hiddenPassed}/{hiddenTests.length} passed
                    </span>
                    <ChevronDown className={cn('h-3.5 w-3.5 text-gray-400 transition-transform', showHidden && 'rotate-180')} />
                  </span>
                </button>
                {showHidden && (
                  <div className="border-t border-gray-200 overflow-x-auto">
                    <table className="w-full min-w-[480px] text-xs">
                      <thead>
                        <tr className="bg-slate-100/80 text-left">
                          <th className="px-3 py-2 font-semibold text-gray-500 text-[10px] uppercase tracking-wider">
                            Test Case
                          </th>
                          <th className="px-3 py-2 font-semibold text-gray-500 text-[10px] uppercase tracking-wider">
                            Status
                          </th>
                          <th className="px-3 py-2 font-semibold text-gray-500 text-[10px] uppercase tracking-wider">
                            Execution Time
                          </th>
                          <th className="px-3 py-2 font-semibold text-gray-500 text-[10px] uppercase tracking-wider">
                            Space
                          </th>
                        </tr>
                      </thead>
                      <tbody>
                        {hiddenTests.map((tr, idx) => (
                          <tr
                            key={tr.testCaseId || idx}
                            className={cn(
                              'border-t border-gray-100',
                              tr.passed ? 'hover:bg-emerald-50/40' : 'hover:bg-red-50/40',
                            )}
                          >
                            <td className="px-3 py-2.5 font-semibold text-gray-700 whitespace-nowrap">
                              #{tr.testCaseOrder || idx + 1}
                            </td>
                            <td className="px-3 py-2.5">
                              <span
                                className={cn(
                                  'inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold',
                                  tr.passed
                                    ? 'bg-emerald-50 text-emerald-600'
                                    : 'bg-red-50 text-red-500',
                                )}
                              >
                                {tr.passed ? <CheckCircle2 className="h-3 w-3" /> : <XCircle className="h-3 w-3" />}
                                {tr.passed ? 'Success' : 'Failed'}
                              </span>
                            </td>
                            <td className="px-3 py-2.5 text-gray-600 font-mono whitespace-nowrap">
                              {tr.cpuTime != null ? `${tr.cpuTime}s` : '—'}
                            </td>
                            <td className="px-3 py-2.5 text-gray-600 font-mono whitespace-nowrap">
                              {tr.memory != null ? `${tr.memory} KB` : '—'}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            )}

            {/* Visible test cases */}
            {result.testResults?.filter((tr) => !tr.isHidden).map((tr, idx) => (
              <div
                key={tr.testCaseId || idx}
                className={cn(
                  'border rounded-xl p-3',
                  tr.passed ? 'border-emerald-200 bg-emerald-50/50' : 'border-red-200 bg-red-50/50',
                )}
              >
                <div className="flex items-center justify-between mb-1.5">
                  <span className="text-xs font-medium text-gray-600">
                    Test Case {tr.testCaseOrder || idx + 1}
                  </span>
                  <span className={cn('inline-flex items-center gap-1 text-xs font-bold', tr.passed ? 'text-emerald-600' : 'text-red-500')}>
                    {tr.passed ? <CheckCircle2 className="h-3.5 w-3.5" /> : <XCircle className="h-3.5 w-3.5" />}
                    {tr.passed ? 'PASSED' : 'FAILED'}
                  </span>
                </div>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  <div>
                    <span className="text-[10px] text-gray-400 uppercase font-medium">Expected</span>
                    <pre className="text-xs text-gray-700 mt-0.5 font-mono whitespace-pre-wrap bg-white rounded-lg p-2 border border-gray-100">
                      {tr.expectedOutput || '(empty)'}
                    </pre>
                  </div>
                  <div>
                    <span className="text-[10px] text-gray-400 uppercase font-medium">Actual</span>
                    <pre className={cn('text-xs mt-0.5 font-mono whitespace-pre-wrap bg-white rounded-lg p-2 border',
                      tr.passed ? 'text-emerald-700 border-emerald-100' : 'text-red-600 border-red-100')}>
                      {tr.actualOutput || '(empty)'}
                    </pre>
                  </div>
                </div>
              </div>
            ))}
          </div>
        )}

        {!isRunning && !result && !error && (
          <div className="flex flex-col items-center justify-center h-full text-gray-300 text-sm">
            <div className="h-12 w-12 rounded-xl bg-slate-50 flex items-center justify-center mb-2">
              <Terminal className="h-6 w-6 text-gray-300" />
            </div>
            <p className="text-gray-400 font-medium">Run code to test sample cases</p>
            <p className="text-xs text-gray-400 mt-1">Submit to validate hidden test cases</p>
          </div>
        )}
      </div>
    </div>
  );
}
