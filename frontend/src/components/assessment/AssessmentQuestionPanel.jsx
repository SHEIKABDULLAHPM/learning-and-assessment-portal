import { DIFFICULTY_BADGE } from '../../features/assessment/assessmentService';

/**
 * AssessmentQuestionPanel – displays coding question details with full specification.
 */
export default function AssessmentQuestionPanel({ question }) {
  if (!question) {
    return (
      <div className="h-full flex items-center justify-center text-gray-500">
        Select a question to begin
      </div>
    );
  }

  const diff = DIFFICULTY_BADGE[question.difficulty] || DIFFICULTY_BADGE.EASY;

  return (
    <div className="h-full overflow-y-auto p-6 bg-[#1e1e1e] text-gray-200">
      {/* Title + Difficulty */}
      <div className="flex items-center gap-3 mb-4">
        <h2 className="text-xl font-bold text-white">{question.title}</h2>
        <span
          className={`px-2 py-0.5 text-xs font-semibold rounded-full border ${diff.bg} ${diff.color} ${diff.border}`}
        >
          {diff.label}
        </span>
      </div>

      {/* Problem Description */}
      <div className="mb-6">
        <h3 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-2">
          Problem Description
        </h3>
        <div className="text-sm leading-relaxed whitespace-pre-wrap text-gray-300">
          {question.description}
        </div>
      </div>

      {/* Input Format */}
      {question.inputFormat && (
        <div className="mb-4">
          <h3 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-2">
            Input Format
          </h3>
          <div className="bg-gray-800/50 border border-gray-700 rounded-lg p-3 text-sm text-gray-300 whitespace-pre-wrap">
            {question.inputFormat}
          </div>
        </div>
      )}

      {/* Output Format */}
      {question.outputFormat && (
        <div className="mb-4">
          <h3 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-2">
            Output Format
          </h3>
          <div className="bg-gray-800/50 border border-gray-700 rounded-lg p-3 text-sm text-gray-300 whitespace-pre-wrap">
            {question.outputFormat}
          </div>
        </div>
      )}

      {/* Constraints */}
      {question.constraints && (
        <div className="mb-4">
          <h3 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-2">
            Constraints
          </h3>
          <div className="bg-gray-800/50 border border-gray-700 rounded-lg p-3 text-sm text-gray-300 whitespace-pre-wrap">
            {question.constraints}
          </div>
        </div>
      )}

      {/* Sample Input/Output */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 mb-4">
        {question.sampleInput && (
          <div>
            <h3 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-2">
              Sample Input
            </h3>
            <pre className="bg-gray-800 border border-gray-700 rounded-lg p-3 text-sm text-green-400 font-mono overflow-x-auto">
              {question.sampleInput}
            </pre>
          </div>
        )}
        {question.sampleOutput && (
          <div>
            <h3 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-2">
              Sample Output
            </h3>
            <pre className="bg-gray-800 border border-gray-700 rounded-lg p-3 text-sm text-green-400 font-mono overflow-x-auto">
              {question.sampleOutput}
            </pre>
          </div>
        )}
      </div>

      {/* Visible Test Cases */}
      {question.testCases && question.testCases.filter((tc) => !tc.hidden).length > 0 && (
        <div className="mb-4">
          <h3 className="text-sm font-semibold text-gray-400 uppercase tracking-wide mb-2">
            Visible Test Cases
          </h3>
          <div className="space-y-3">
            {question.testCases
              .filter((tc) => !tc.hidden)
              .map((tc, idx) => (
                <div key={tc.testCaseId || idx} className="bg-gray-800/50 border border-gray-700 rounded-lg p-3">
                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <span className="text-xs text-gray-500 uppercase">Input</span>
                      <pre className="text-sm text-gray-300 font-mono mt-1">{tc.input}</pre>
                    </div>
                    <div>
                      <span className="text-xs text-gray-500 uppercase">Expected Output</span>
                      <pre className="text-sm text-green-400 font-mono mt-1">{tc.expectedOutput}</pre>
                    </div>
                  </div>
                </div>
              ))}
          </div>
        </div>
      )}

      {/* Hidden test cases indicator */}
      {question.testCases && question.testCases.filter((tc) => tc.hidden).length > 0 && (
        <div className="bg-gray-800/30 border border-gray-700 rounded-lg p-3 text-center">
          <p className="text-xs text-gray-500">
            + {question.testCases.filter((tc) => tc.hidden).length} hidden test cases
          </p>
        </div>
      )}
    </div>
  );
}
