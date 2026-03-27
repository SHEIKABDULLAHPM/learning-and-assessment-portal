import { ExternalLink, Tag, AlertTriangle } from 'lucide-react';
import { DIFFICULTY_CONFIG, PLATFORM_CONFIG } from '../../features/coding/practiceService';
import { cn } from '../../lib/utils';

export default function ProblemDescription({ problem }) {
  if (!problem) {
    return (
      <div className="flex flex-col items-center justify-center h-full text-gray-500 bg-[#1e1e1e]">
        <AlertTriangle className="h-8 w-8 mb-2 text-gray-600" />
        <p className="text-sm">Select a problem to begin</p>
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
    <div className="h-full overflow-y-auto bg-[#1e1e1e] text-gray-200 custom-scrollbar">
      <div className="p-5">
        {/* Title & badges */}
        <div className="flex items-start justify-between gap-3 mb-4">
          <div>
            <h1 className="text-lg font-bold text-white leading-tight">{problem.title}</h1>
            <div className="flex items-center gap-2 mt-2">
              <span className={cn('text-xs font-semibold px-2 py-0.5 rounded-full border', diffConfig.bg, diffConfig.color, diffConfig.border)}>
                {diffConfig.label}
              </span>
              <span className="text-xs text-gray-400">
                {platConfig.icon} {platConfig.label}
              </span>
            </div>
          </div>
          {problem.platformUrl && (
            <a
              href={problem.platformUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="shrink-0 inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium bg-blue-500/10 text-blue-400 rounded-lg border border-blue-500/20 hover:bg-blue-500/20 transition-colors"
            >
              <ExternalLink className="h-3.5 w-3.5" />
              Solve on {platConfig.label}
            </a>
          )}
        </div>

        {/* Tags */}
        {problem.tags && (
          <div className="flex flex-wrap gap-1.5 mb-4">
            {problem.tags.split(',').map((tag, i) => (
              <span key={i} className="inline-flex items-center gap-1 text-[11px] text-gray-400 bg-[#2d2d2d] px-2 py-1 rounded-md border border-[#3a3a3a]">
                <Tag className="h-2.5 w-2.5" />
                {tag.trim()}
              </span>
            ))}
          </div>
        )}

        {/* Description */}
        <div className="prose-sm">
          <div className="text-sm text-gray-300 leading-relaxed whitespace-pre-wrap">
            {problem.description}
          </div>
        </div>

        {/* Examples */}
        {examples.length > 0 && (
          <div className="mt-6 space-y-4">
            {examples.map((ex, idx) => (
              <div key={idx} className="bg-[#252526] rounded-lg border border-[#333] overflow-hidden">
                <div className="px-4 py-2 bg-[#2d2d2d] border-b border-[#333]">
                  <span className="text-xs font-semibold text-gray-400">Example {idx + 1}</span>
                </div>
                <div className="p-4 space-y-2 font-mono text-sm">
                  <div>
                    <span className="text-gray-500 text-xs">Input:</span>
                    <pre className="text-green-400 mt-0.5 whitespace-pre-wrap">{ex.input}</pre>
                  </div>
                  <div>
                    <span className="text-gray-500 text-xs">Output:</span>
                    <pre className="text-blue-400 mt-0.5 whitespace-pre-wrap">{ex.output}</pre>
                  </div>
                  {ex.explanation && (
                    <div>
                      <span className="text-gray-500 text-xs">Explanation:</span>
                      <p className="text-gray-400 mt-0.5 text-xs whitespace-pre-wrap">{ex.explanation}</p>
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
            <h3 className="text-sm font-semibold text-gray-300 mb-2">Constraints</h3>
            <ul className="space-y-1">
              {constraints.map((c, i) => (
                <li key={i} className="text-xs text-gray-400 flex items-start gap-2">
                  <span className="text-gray-600 mt-0.5">•</span>
                  <code className="text-gray-300 bg-[#2d2d2d] px-1.5 py-0.5 rounded text-[11px]">{c}</code>
                </li>
              ))}
            </ul>
          </div>
        )}

        {/* Sample Input / Expected Output */}
        {(problem.sampleInput || problem.expectedOutput) && (
          <div className="mt-6">
            <h3 className="text-sm font-semibold text-gray-300 mb-2">Sample Test</h3>
            <div className="bg-[#252526] rounded-lg border border-[#333] overflow-hidden">
              <div className="p-4 space-y-3 font-mono text-sm">
                {problem.sampleInput && (
                  <div>
                    <span className="text-gray-500 text-xs font-sans">Input (stdin):</span>
                    <pre className="text-green-400 mt-0.5 whitespace-pre-wrap bg-[#1e1e1e] rounded p-2 text-xs">{problem.sampleInput}</pre>
                  </div>
                )}
                {problem.expectedOutput && (
                  <div>
                    <span className="text-gray-500 text-xs font-sans">Expected Output:</span>
                    <pre className="text-blue-400 mt-0.5 whitespace-pre-wrap bg-[#1e1e1e] rounded p-2 text-xs">{problem.expectedOutput}</pre>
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
