<<<<<<< Updated upstream
import { useState } from 'react';
import { useCodeExecution } from '../../hooks/useCodeExecution';
import { POPULAR_LANGUAGES } from '../../features/coding/codeService';

const DEFAULT_CODE = {
  java: `public class Main {\n    public static void main(String[] args) {\n        System.out.println("Hello, World!");\n    }\n}`,
  python: `print("Hello, World!")`,
  cpp: `#include <iostream>\nusing namespace std;\n\nint main() {\n    cout << "Hello, World!" << endl;\n    return 0;\n}`,
  c: `#include <stdio.h>\n\nint main() {\n    printf("Hello, World!\\n");\n    return 0;\n}`,
  javascript: `console.log("Hello, World!");`,
};

export default function CodeEditor() {
  const [selectedLanguage, setSelectedLanguage] = useState(POPULAR_LANGUAGES[0]);
  const [code, setCode] = useState(DEFAULT_CODE.java);
  const [stdin, setStdin] = useState('');
  const { runCode, isRunning, result, error } = useCodeExecution();

  const handleRun = () => {
    runCode(code, selectedLanguage.id, stdin);
  };

  const getStatusColor = () => {
    if (!result) return '';
    if (result.statusCode === 200 && result.statusDescription === 'Success') return 'text-green-400';
    if (result.error) return 'text-red-400';
    return 'text-yellow-400';
  };

  return (
    <div className="min-h-screen bg-gray-900 text-white p-6">
      <div className="max-w-6xl mx-auto">
        {/* Header */}
        <div className="flex items-center justify-between mb-6">
          <h1 className="text-2xl font-bold">Code Editor</h1>
          <div className="flex items-center gap-4">
            {/* Language Selector */}
            <select
              value={selectedLanguage.id}
              onChange={(e) => {
                const lang = POPULAR_LANGUAGES.find((l) => l.id === e.target.value);
                if (!lang) return;
                setSelectedLanguage(lang);
                setCode(DEFAULT_CODE[lang.monacoId] || '');
              }}
              className="bg-gray-800 border border-gray-600 rounded-lg px-3 py-2 text-sm"
            >
              {POPULAR_LANGUAGES.map((lang) => (
                <option key={lang.id} value={lang.id}>{lang.name}</option>
              ))}
            </select>

            {/* Run Button */}
            <button
              onClick={handleRun}
              disabled={isRunning}
              className={`px-6 py-2 rounded-lg font-semibold text-sm transition-colors ${
                isRunning
                  ? 'bg-gray-600 cursor-not-allowed'
                  : 'bg-green-600 hover:bg-green-700'
              }`}
            >
              {isRunning ? (
                <span className="flex items-center gap-2">
                  <svg className="animate-spin h-4 w-4" viewBox="0 0 24 24">
                    <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
                    <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
                  </svg>
                  Running...
                </span>
              ) : (
                '▶ Run Code'
              )}
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* Code Input */}
          <div>
            <label className="block text-sm font-medium text-gray-400 mb-2">Source Code</label>
            <textarea
              value={code}
              onChange={(e) => setCode(e.target.value)}
              className="w-full h-80 bg-gray-800 border border-gray-700 rounded-lg p-4 font-mono text-sm resize-none focus:outline-none focus:ring-2 focus:ring-blue-500"
              spellCheck={false}
              placeholder="Write your code here..."
            />

            {/* Stdin Input */}
            <label className="block text-sm font-medium text-gray-400 mt-4 mb-2">Standard Input (stdin)</label>
            <textarea
              value={stdin}
              onChange={(e) => setStdin(e.target.value)}
              className="w-full h-24 bg-gray-800 border border-gray-700 rounded-lg p-4 font-mono text-sm resize-none focus:outline-none focus:ring-2 focus:ring-blue-500"
              placeholder="Enter input for your program..."
            />
          </div>

          {/* Output */}
          <div>
            <label className="block text-sm font-medium text-gray-400 mb-2">Output</label>
            <div className="bg-gray-800 border border-gray-700 rounded-lg p-4 h-80 overflow-auto font-mono text-sm">
              {error && (
                <div className="text-red-400">
                  <p className="font-semibold">Error:</p>
                  <pre className="whitespace-pre-wrap">{error}</pre>
                </div>
              )}

              {result && (
                <div>
                  {/* Status */}
                  <div className={`mb-3 font-semibold ${getStatusColor()}`}>
                    Status: {result.statusDescription}
                  </div>

                  {/* Output */}
                  {result.output && (
                    <div className="mb-3">
                      <p className="text-gray-400 text-xs mb-1">Output:</p>
                      <pre className="whitespace-pre-wrap text-green-300">{result.output}</pre>
                    </div>
                  )}

                  {/* Error */}
                  {result.error && (
                    <div className="mb-3">
                      <p className="text-gray-400 text-xs mb-1">Error:</p>
                      <pre className="whitespace-pre-wrap text-red-300">{result.error}</pre>
                    </div>
                  )}

                  {/* Execution Info */}
                  <div className="mt-4 pt-3 border-t border-gray-700 text-xs text-gray-500">
                    {result.cpuTime && <span className="mr-4">CPU Time: {result.cpuTime}s</span>}
                    {result.memory && <span>Memory: {result.memory} KB</span>}
                  </div>
                </div>
              )}

              {!result && !error && (
                <p className="text-gray-500 italic">Run your code to see the output here...</p>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
=======
import { useState } from 'react';
import { useCodeExecution } from '../../hooks/useCodeExecution';
import { POPULAR_LANGUAGES } from '../../features/coding/codeService';

const DEFAULT_CODE = {
  java: `public class Main {\n    public static void main(String[] args) {\n        System.out.println("Hello, World!");\n    }\n}`,
  python: `print("Hello, World!")`,
  cpp: `#include <iostream>\nusing namespace std;\n\nint main() {\n    cout << "Hello, World!" << endl;\n    return 0;\n}`,
  c: `#include <stdio.h>\n\nint main() {\n    printf("Hello, World!\\n");\n    return 0;\n}`,
  javascript: `console.log("Hello, World!");`,
};

export default function CodeEditor() {
  const [selectedLanguage, setSelectedLanguage] = useState(POPULAR_LANGUAGES[0]);
  const [code, setCode] = useState(DEFAULT_CODE.java);
  const [stdin, setStdin] = useState('');
  const { runCode, isRunning, result, error } = useCodeExecution();

  const handleRun = () => {
    runCode(code, selectedLanguage.id, stdin);
  };

  const getStatusColor = () => {
    if (!result) return '';
    if (result.statusCode === 200 && result.statusDescription === 'Success') return 'text-green-400';
    if (result.error) return 'text-red-400';
    return 'text-yellow-400';
  };

  return (
    <div className="min-h-screen bg-gray-900 text-white p-6">
      <div className="max-w-6xl mx-auto">
        {/* Header */}
        <div className="flex items-center justify-between mb-6">
          <h1 className="text-2xl font-bold">Code Editor</h1>
          <div className="flex items-center gap-4">
            {/* Language Selector */}
            <select
              value={selectedLanguage.id}
              onChange={(e) => {
                const lang = POPULAR_LANGUAGES.find((l) => l.id === e.target.value);
                if (!lang) return;
                setSelectedLanguage(lang);
                setCode(DEFAULT_CODE[lang.monacoId] || '');
              }}
              className="bg-gray-800 border border-gray-600 rounded-lg px-3 py-2 text-sm"
            >
              {POPULAR_LANGUAGES.map((lang) => (
                <option key={lang.id} value={lang.id}>{lang.name}</option>
              ))}
            </select>

            {/* Run Button */}
            <button
              onClick={handleRun}
              disabled={isRunning}
              className={`px-6 py-2 rounded-lg font-semibold text-sm transition-colors ${
                isRunning
                  ? 'bg-gray-600 cursor-not-allowed'
                  : 'bg-green-600 hover:bg-green-700'
              }`}
            >
              {isRunning ? (
                <span className="flex items-center gap-2">
                  <svg className="animate-spin h-4 w-4" viewBox="0 0 24 24">
                    <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
                    <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
                  </svg>
                  Running...
                </span>
              ) : (
                '▶ Run Code'
              )}
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* Code Input */}
          <div>
            <label className="block text-sm font-medium text-gray-400 mb-2">Source Code</label>
            <textarea
              value={code}
              onChange={(e) => setCode(e.target.value)}
              className="w-full h-80 bg-gray-800 border border-gray-700 rounded-lg p-4 font-mono text-sm resize-none focus:outline-none focus:ring-2 focus:ring-blue-500"
              spellCheck={false}
              placeholder="Write your code here..."
            />

            {/* Stdin Input */}
            <label className="block text-sm font-medium text-gray-400 mt-4 mb-2">Standard Input (stdin)</label>
            <textarea
              value={stdin}
              onChange={(e) => setStdin(e.target.value)}
              className="w-full h-24 bg-gray-800 border border-gray-700 rounded-lg p-4 font-mono text-sm resize-none focus:outline-none focus:ring-2 focus:ring-blue-500"
              placeholder="Enter input for your program..."
            />
          </div>

          {/* Output */}
          <div>
            <label className="block text-sm font-medium text-gray-400 mb-2">Output</label>
            <div className="bg-gray-800 border border-gray-700 rounded-lg p-4 h-80 overflow-auto font-mono text-sm">
              {error && (
                <div className="text-red-400">
                  <p className="font-semibold">Error:</p>
                  <pre className="whitespace-pre-wrap">{error}</pre>
                </div>
              )}

              {result && (
                <div>
                  {/* Status */}
                  <div className={`mb-3 font-semibold ${getStatusColor()}`}>
                    Status: {result.statusDescription}
                  </div>

                  {/* Output */}
                  {result.output && (
                    <div className="mb-3">
                      <p className="text-gray-400 text-xs mb-1">Output:</p>
                      <pre className="whitespace-pre-wrap text-green-300">{result.output}</pre>
                    </div>
                  )}

                  {/* Error */}
                  {result.error && (
                    <div className="mb-3">
                      <p className="text-gray-400 text-xs mb-1">Error:</p>
                      <pre className="whitespace-pre-wrap text-red-300">{result.error}</pre>
                    </div>
                  )}

                  {/* Execution Info */}
                  <div className="mt-4 pt-3 border-t border-gray-700 text-xs text-gray-500">
                    {result.cpuTime && <span className="mr-4">CPU Time: {result.cpuTime}s</span>}
                    {result.memory && <span>Memory: {result.memory} KB</span>}
                  </div>
                </div>
              )}

              {!result && !error && (
                <p className="text-gray-500 italic">Run your code to see the output here...</p>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
>>>>>>> Stashed changes
