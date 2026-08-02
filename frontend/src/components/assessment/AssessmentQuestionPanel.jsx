import { DIFFICULTY_BADGE } from '../../features/assessment/assessmentService';

/**
 * AssessmentQuestionPanel – displays coding question details with full specification.
 */
export default function AssessmentQuestionPanel({ question }) {
  if (!question) {
    return (
      <div className="h-full flex items-center justify-center text-gray-400 text-sm">
        Select a question to begin
      </div>
    );
  }

  const diff = DIFFICULTY_BADGE[question.difficulty] || DIFFICULTY_BADGE.EASY;

  return (
    <div
      data-question-content
      className="h-full overflow-y-auto p-6 bg-slate-50 text-gray-800 select-none"
    >
      {/* Title + Difficulty */}
      <div className="flex items-center gap-3 mb-4 flex-wrap">
        <h2 className="text-xl font-bold text-gray-900 tracking-tight">
          {question.title}
        </h2>
        <span
          className={`px-2.5 py-1 text-xs font-semibold rounded-full border ${diff.bg} ${diff.color} ${diff.border}`}
        >
          {diff.label}
        </span>
      </div>

      {/* Problem Description */}
      <div className="mb-6">
        <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-2">
          Problem Description
        </h3>
        <div className="text-sm leading-relaxed whitespace-pre-wrap text-gray-700">
          {question.description}
        </div>
      </div>

      {/* Input Format */}
      {question.inputFormat && (
        <div className="mb-4">
          <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-2">
            Input Format
          </h3>
          <div className="bg-white border border-gray-200 rounded-lg p-3 text-sm text-gray-700 whitespace-pre-wrap">
            {question.inputFormat}
          </div>
        </div>
      )}

      {/* Output Format */}
      {question.outputFormat && (
        <div className="mb-4">
          <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-2">
            Output Format
          </h3>
          <div className="bg-white border border-gray-200 rounded-lg p-3 text-sm text-gray-700 whitespace-pre-wrap">
            {question.outputFormat}
          </div>
        </div>
      )}

      {/* Constraints */}
      {question.constraints && (
        <div className="mb-4">
          <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-2">
            Constraints
          </h3>
          <div className="bg-white border border-gray-200 rounded-lg p-3 text-sm text-gray-700 whitespace-pre-wrap">
            {question.constraints}
          </div>
        </div>
      )}

      {/* Sample Input/Output */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 mb-4">
        {question.sampleInput && (
          <div>
            <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-2">
              Sample Input
            </h3>
            <pre className="bg-gray-900 border border-gray-800 rounded-lg p-3 text-sm text-emerald-300 font-mono overflow-x-auto">
              {question.sampleInput}
            </pre>
          </div>
        )}
        {question.sampleOutput && (
          <div>
            <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-2">
              Sample Output
            </h3>
            <pre className="bg-gray-900 border border-gray-800 rounded-lg p-3 text-sm text-emerald-300 font-mono overflow-x-auto">
              {question.sampleOutput}
            </pre>
          </div>
        )}
      </div>

      {/* Visible Test Cases */}
      {question.testCases &&
        question.testCases.filter((tc) => !tc.isHidden).length > 0 && (
          <div className="mb-4">
            <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-2">
              Visible Test Cases
            </h3>
            <div className="space-y-3">
              {question.testCases
                .filter((tc) => !tc.isHidden)
                .map((tc, idx) => (
                  <div
                    key={tc.testCaseId || idx}
                    className="bg-white border border-gray-200 rounded-lg p-3"
                  >
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                      <div>
                        <span className="text-[11px] text-gray-400 uppercase font-medium">
                          Input
                        </span>
                        <pre className="text-sm text-gray-700 font-mono mt-1 whitespace-pre-wrap">
                          {tc.input}
                        </pre>
                      </div>
                      <div>
                        <span className="text-[11px] text-gray-400 uppercase font-medium">
                          Expected Output
                        </span>
                        <pre className="text-sm text-emerald-600 font-mono mt-1 whitespace-pre-wrap">
                          {tc.expectedOutput}
                        </pre>
                      </div>
                    </div>
                  </div>
                ))}
            </div>
          </div>
        )}
    </div>
  );
}
