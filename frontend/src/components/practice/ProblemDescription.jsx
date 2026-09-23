import { ExternalLink, Tag, AlertTriangle, Code, FileText, CheckCircle2 } from 'lucide-react';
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
    if (problem.examples) {
      const parsed = typeof problem.examples === 'string' ? JSON.parse(problem.examples) : problem.examples;
      if (Array.isArray(parsed)) {
        examples = parsed.filter((e) => e && (e.input !== undefined || e.output !== undefined));
      }
    }
  } catch {
    examples = [];
  }

  // If no parsed examples but sampleInput / expectedOutput exists, provide as first example
  if (examples.length === 0 && (problem.sampleInput || problem.expectedOutput)) {
    examples.push({
      input: problem.sampleInput || '',
      output: problem.expectedOutput || '',
      explanation: problem.explanation || '',
    });
  }

  let constraints = [];
  try {
    constraints = problem.constraints ? problem.constraints.split('\n').filter(Boolean) : [];
  } catch {
    constraints = [];
  }

  const signature = problem.methodName
    ? `public ${problem.returnType || 'void'} ${problem.methodName}(${problem.parameterDef || ''})`
    : null;

  return (
    <div className="h-full overflow-y-auto bg-white text-gray-700">
      {/* Section Header */}
      <div className="px-5 py-3.5 border-b border-gray-100 bg-slate-50/60 flex items-center justify-between gap-3 sticky top-0 z-10 backdrop-blur-sm">
        <div className="flex items-center gap-2.5 min-w-0">
          <span className="text-[11px] font-semibold text-gray-500 uppercase tracking-wide">Problem</span>
          <span className="text-gray-300">/</span>
          <span className="text-[11px] font-semibold text-indigo-600 uppercase tracking-wide truncate">
            {problem.category || 'Core Java'}
          </span>
        </div>
        <div className="flex items-center gap-2">
          <span className={cn('text-[10px] font-semibold px-2.5 py-0.5 rounded-full border', diffConfig.bg, diffConfig.color, diffConfig.border)}>
            {diffConfig.label}
          </span>
          {problem.platformUrl && (
            <a
              href={problem.platformUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center gap-1.5 px-2.5 py-1 text-[11px] font-semibold bg-amber-50 text-amber-800 hover:bg-amber-100 border border-amber-200 rounded-lg transition-colors shadow-xs cursor-pointer"
              title="Open problem on LeetCode"
            >
              <span>LeetCode</span>
              <ExternalLink className="h-3 w-3 text-amber-600" />
            </a>
          )}
        </div>
      </div>

      <div className="p-5 space-y-5">
        {/* Title */}
        <div>
          <h1 className="text-xl font-bold text-gray-900 leading-tight">{problem.title}</h1>
        </div>


        {/* Tags */}
        {problem.tags && (
          <div className="flex flex-wrap gap-1.5">
            {problem.tags.split(',').map((tag, i) => (
              <span key={i} className="inline-flex items-center gap-1 text-[11px] font-medium text-gray-500 bg-slate-50 px-2.5 py-1 rounded-md border border-gray-200">
                <Tag className="h-2.5 w-2.5" />
                {tag.trim()}
              </span>
            ))}
          </div>
        )}

        {/* Description */}
        <div className="text-sm text-gray-700 leading-relaxed whitespace-pre-wrap">
          {problem.description}
        </div>

        {/* Input & Output Format (if provided) */}
        {(problem.inputFormat || problem.outputFormat) && (
          <div className="space-y-3 pt-2">
            {problem.inputFormat && (
              <div>
                <h4 className="text-xs font-bold text-gray-700 uppercase tracking-wide mb-1">Input Format</h4>
                <p className="text-xs text-gray-600 leading-relaxed bg-slate-50 border border-gray-200 rounded-lg p-3">
                  {problem.inputFormat}
                </p>
              </div>
            )}
            {problem.outputFormat && (
              <div>
                <h4 className="text-xs font-bold text-gray-700 uppercase tracking-wide mb-1">Output Format</h4>
                <p className="text-xs text-gray-600 leading-relaxed bg-slate-50 border border-gray-200 rounded-lg p-3">
                  {problem.outputFormat}
                </p>
              </div>
            )}
          </div>
        )}

        {/* Constraints */}
        {constraints.length > 0 && (
          <div className="pt-2">
            <h3 className="text-sm font-bold text-gray-800 mb-2">Constraints</h3>
            <ul className="space-y-1.5">
              {constraints.map((c, i) => (
                <li key={i} className="text-xs text-gray-600 flex items-start gap-2">
                  <span className="text-indigo-500 mt-0.5">&bull;</span>
                  <code className="text-gray-700 bg-slate-100 px-2 py-0.5 rounded text-[11px] border border-gray-200 font-mono">{c}</code>
                </li>
              ))}
            </ul>
          </div>
        )}

        {/* Two Examples (Given by Instructor) - Below Constraints */}
        {examples.length > 0 && (
          <div className="space-y-3.5 pt-3 border-t border-gray-100">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold text-gray-800">Examples</h3>
              <span className="text-[11px] font-medium text-slate-500 bg-slate-100 px-2 py-0.5 rounded-full border border-gray-200">
                Instructor Provided
              </span>
            </div>
            {examples.slice(0, 2).map((ex, idx) => (
              <div key={idx} className="bg-slate-50/80 rounded-xl border border-gray-200 overflow-hidden shadow-xs">
                <div className="px-3.5 py-1.5 bg-slate-100/80 border-b border-gray-200 flex items-center justify-between">
                  <span className="text-xs font-bold text-gray-700">Example {idx + 1}</span>
                </div>
                <div className="p-3.5 space-y-2.5 font-mono text-xs">
                  <div>
                    <span className="text-gray-500 text-[11px] font-sans font-semibold">Input:</span>
                    <pre className="text-emerald-700 mt-1 whitespace-pre-wrap bg-white border border-gray-200 rounded-lg p-2.5 font-mono text-xs selection:bg-emerald-100">{ex.input}</pre>
                  </div>
                  <div>
                    <span className="text-gray-500 text-[11px] font-sans font-semibold">Output:</span>
                    <pre className="text-indigo-700 mt-1 whitespace-pre-wrap bg-white border border-gray-200 rounded-lg p-2.5 font-mono text-xs selection:bg-indigo-100">{ex.output}</pre>
                  </div>
                  {ex.explanation && (
                    <div>
                      <span className="text-gray-500 text-[11px] font-sans font-semibold">Explanation:</span>
                      <p className="text-gray-600 mt-1 text-xs font-sans whitespace-pre-wrap leading-relaxed bg-white/60 border border-gray-100 rounded-lg p-2">{ex.explanation}</p>
                    </div>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
