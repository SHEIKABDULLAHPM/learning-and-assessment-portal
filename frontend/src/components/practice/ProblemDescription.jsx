import { ExternalLink, Tag, AlertTriangle } from 'lucide-react';
import { DIFFICULTY_CONFIG, PLATFORM_CONFIG } from '../../features/coding/practice';
import { cn } from '../../lib/utils';

export default function ProblemDescription({ problem }) {
  if (!problem) {
    return (
      <div className="flex flex-col items-center justify-center h-full text-gray-400 bg-white">
        <div className="h-14 w-14 rounded-2xl bg-indigo-50 flex items-center justify-center mb-3">
          <AlertTriangle className="h-6 w-6 text-indigo-300" />
        </div>
        <p className="text-sm font-medium">Select a problem to begin</p>
      </div>
    );
  }

  const diffConfig = DIFFICULTY_CONFIG[problem.difficulty] || DIFFICULTY_CONFIG.EASY;
  const platConfig = PLATFORM_CONFIG[problem.platform] || PLATFORM_CONFIG.CUSTOM;

  let examples = [];
  try {
    examples = problem.examples ? JSON.parse(problem.examples) : [];
  } catch {
    examples = [];
  }

  let constraints = [];
  try {
    constraints = problem.constraints ? problem.constraints.split('\n').filter(Boolean) : [];
  } catch {
    constraints = [];
  }

  return (
    <div className="h-full overflow-y-auto bg-white text-gray-700">
      {/* Section header */}
      <div className="px-5 py-3.5 border-b border-gray-100 bg-slate-50/60 flex items-center justify-between gap-3 sticky top-0 z-10">
        <div className="flex items-center gap-2.5 min-w-0">
          <span className="text-[11px] font-semibold text-gray-500 uppercase tracking-wide">Problem</span>
          <span className="text-gray-300">/</span>
          <span className="text-[11px] font-semibold text-indigo-600 uppercase tracking-wide truncate">
            {problem.platform ? platConfig.label : 'Custom'}
          </span>
        </div>
        <div className="flex items-center gap-2">
          <span className={cn('text-[10px] font-semibold px-2 py-0.5 rounded-full border', diffConfig.bg, diffConfig.color, diffConfig.border)}>
            {diffConfig.label}
          </span>
          {problem.platformUrl && (
            <a
              href={problem.platformUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="shrink-0 inline-flex items-center gap-1.5 px-2.5 py-1 text-[11px] font-semibold bg-indigo-50 text-indigo-600 rounded-lg border border-indigo-100 hover:bg-indigo-100 transition-colors"
            >
              <ExternalLink className="h-3 w-3" />
              Open
            </a>
          )}
        </div>
      </div>

      <div className="p-5">
        {/* Title */}
        <div className="mb-4">
          <h1 className="text-lg font-bold text-gray-900 leading-tight">{problem.title}</h1>
        </div>

        {/* Tags */}
        {problem.tags && (
          <div className="flex flex-wrap gap-1.5 mb-4">
            {problem.tags.split(',').map((tag, i) => (
              <span key={i} className="inline-flex items-center gap-1 text-[11px] font-medium text-gray-500 bg-slate-50 px-2 py-1 rounded-md border border-gray-200">
                <Tag className="h-2.5 w-2.5" />
                {tag.trim()}
              </span>
            ))}
          </div>
        )}

        {/* Description */}
        <div className="text-sm text-gray-600 leading-relaxed whitespace-pre-wrap">
          {problem.description}
        </div>

        {/* Examples */}
        {examples.length > 0 && (
          <div className="mt-6 space-y-4">
            {examples.map((ex, idx) => (
              <div key={idx} className="bg-slate-50 rounded-xl border border-gray-200 overflow-hidden">
                <div className="px-4 py-2 bg-slate-100/70 border-b border-gray-200">
                  <span className="text-xs font-semibold text-gray-500">Example {idx + 1}</span>
                </div>
                <div className="p-4 space-y-2 font-mono text-sm">
                  <div>
                    <span className="text-gray-400 text-xs font-sans font-medium">Input:</span>
                    <pre className="text-emerald-700 mt-0.5 whitespace-pre-wrap bg-white border border-gray-100 rounded-lg p-2 text-xs">{ex.input}</pre>
                  </div>
                  <div>
                    <span className="text-gray-400 text-xs font-sans font-medium">Output:</span>
                    <pre className="text-indigo-700 mt-0.5 whitespace-pre-wrap bg-white border border-gray-100 rounded-lg p-2 text-xs">{ex.output}</pre>
                  </div>
                  {ex.explanation && (
                    <div>
                      <span className="text-gray-400 text-xs font-sans font-medium">Explanation:</span>
                      <p className="text-gray-600 mt-0.5 text-xs whitespace-pre-wrap">{ex.explanation}</p>
                    </div>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}

        {/* Constraints */}
        {constraints.length > 0 && (
          <div className="mt-6">
            <h3 className="text-sm font-semibold text-gray-800 mb-2">Constraints</h3>
            <ul className="space-y-1.5">
              {constraints.map((c, i) => (
                <li key={i} className="text-xs text-gray-500 flex items-start gap-2">
                  <span className="text-indigo-400 mt-0.5">•</span>
                  <code className="text-gray-600 bg-slate-100 px-1.5 py-0.5 rounded text-[11px] border border-gray-200">{c}</code>
                </li>
              ))}
            </ul>
          </div>
        )}

        {/* Sample Input / Expected Output */}
        {(problem.sampleInput || problem.expectedOutput) && (
          <div className="mt-6">
            <h3 className="text-sm font-semibold text-gray-800 mb-2">Sample Test</h3>
            <div className="bg-slate-50 rounded-xl border border-gray-200 overflow-hidden">
              <div className="p-4 space-y-3 font-mono text-sm">
                {problem.sampleInput && (
                  <div>
                    <span className="text-gray-400 text-xs font-sans font-medium">Input (stdin):</span>
                    <pre className="text-emerald-700 mt-0.5 whitespace-pre-wrap bg-white border border-gray-100 rounded-lg p-2 text-xs">{problem.sampleInput}</pre>
                  </div>
                )}
                {problem.expectedOutput && (
                  <div>
                    <span className="text-gray-400 text-xs font-sans font-medium">Expected Output:</span>
                    <pre className="text-indigo-700 mt-0.5 whitespace-pre-wrap bg-white border border-gray-100 rounded-lg p-2 text-xs">{problem.expectedOutput}</pre>
                  </div>
                )}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
