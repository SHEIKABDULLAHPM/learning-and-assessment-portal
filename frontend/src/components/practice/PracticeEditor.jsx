import { useState, useEffect, useRef, useCallback } from 'react';
import Editor from '@monaco-editor/react';
import { Play, RotateCcw, Settings, ChevronDown } from 'lucide-react';
import { POPULAR_LANGUAGES } from '../../features/coding/codeService';
import { DEFAULT_STARTER_CODE } from '../../features/coding/practice';
import { cn } from '../../lib/utils';

export default function PracticeEditor({
  problem,
  onRun,
  isRunning,
  selectedLanguage,
  setSelectedLanguage,
}) {
  const [code, setCode] = useState('');
  const [fontSize, setFontSize] = useState(14);
  const [showSettings, setShowSettings] = useState(false);
  const editorRef = useRef(null);

  // Load code: problem starter code > default template
  useEffect(() => {
    if (!problem) return;
    const langKey = selectedLanguage.monacoId;
    let starterCode = '';

    try {
      const parsed = problem.starterCode ? JSON.parse(problem.starterCode) : {};
      starterCode = parsed[langKey] || '';
    } catch {
      starterCode = '';
    }

    if (!starterCode) {
      starterCode = DEFAULT_STARTER_CODE[langKey] || '';
    }

    const timer = window.setTimeout(() => setCode(starterCode), 0);
    return () => window.clearTimeout(timer);
  }, [problem, selectedLanguage.monacoId]);

  const handleEditorMount = (editor) => {
    editorRef.current = editor;
    editor.focus();
  };

  const handleRun = useCallback(() => {
    if (onRun && code.trim()) {
      onRun(code, selectedLanguage.id);
    }
  }, [onRun, code, selectedLanguage.id]);

  const handleReset = () => {
    if (!problem) return;
    const langKey = selectedLanguage.monacoId;
    let starterCode = '';
    try {
      const parsed = problem.starterCode ? JSON.parse(problem.starterCode) : {};
      starterCode = parsed[langKey] || '';
    } catch {
      starterCode = '';
    }
    if (!starterCode) {
      starterCode = DEFAULT_STARTER_CODE[langKey] || '';
    }
    setCode(starterCode);
  };

  // Keyboard shortcut: Ctrl+Enter to run
  useEffect(() => {
    const handler = (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
        e.preventDefault();
        handleRun();
      }
    };
    window.addEventListener('keydown', handler);
    return () => window.removeEventListener('keydown', handler);
  }, [handleRun]);

  return (
    <div className="flex flex-col h-full bg-white">
      {/* Toolbar */}
      <div className="flex items-center justify-between px-3 py-2 bg-slate-50 border-b border-gray-200 shrink-0">
        <div className="flex items-center gap-2">
          {/* Language selector */}
          <div className="relative">
            <select
              value={selectedLanguage.id}
              onChange={(e) => {
                const lang = POPULAR_LANGUAGES.find(l => l.id === e.target.value);
                if (lang) setSelectedLanguage(lang);
              }}
              className="appearance-none bg-white text-gray-700 text-xs font-semibold rounded-lg pl-3 pr-7 py-2 border border-gray-200 focus:outline-none focus:ring-2 focus:ring-indigo-500/30 cursor-pointer shadow-sm"
            >
              {POPULAR_LANGUAGES.map((lang) => (
                <option key={lang.id} value={lang.id}>{lang.name}</option>
              ))}
            </select>
            <ChevronDown className="absolute right-2 top-1/2 -translate-y-1/2 h-3 w-3 text-gray-400 pointer-events-none" />
          </div>

          {/* Divider */}
          <div className="h-5 w-px bg-gray-200 hidden sm:block" />

          {/* Settings */}
          <div className="relative hidden sm:block">
            <button
              onClick={() => setShowSettings(!showSettings)}
              className="p-2 rounded-lg text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors"
              title="Editor settings"
            >
              <Settings className="h-3.5 w-3.5" />
            </button>
            {showSettings && (
              <div className="absolute top-full left-0 mt-1 bg-white border border-gray-200 rounded-xl shadow-xl p-3 z-10 min-w-44">
                <label className="text-[11px] font-medium text-gray-500 block mb-1.5">Font Size</label>
                <div className="flex items-center gap-2">
                  <input
                    type="range"
                    min="10"
                    max="24"
                    value={fontSize}
                    onChange={(e) => setFontSize(Number(e.target.value))}
                    className="flex-1 accent-indigo-600"
                  />
                  <span className="text-xs text-gray-700 font-semibold w-6 text-right">{fontSize}</span>
                </div>
              </div>
            )}
          </div>

          {/* Reset */}
          <button
            onClick={handleReset}
            className="p-2 rounded-lg text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors"
            title="Reset code"
          >
            <RotateCcw className="h-3.5 w-3.5" />
          </button>
        </div>

        <div className="flex items-center gap-3">
          <span className="text-[10px] font-medium text-gray-400 hidden md:inline">
            Ctrl+Enter to run
          </span>
          <button
            onClick={handleRun}
            disabled={isRunning || !code.trim()}
            className={cn(
              'inline-flex items-center gap-1.5 px-4 py-2 text-xs font-semibold rounded-lg transition-colors shadow-sm',
              isRunning
                ? 'bg-gray-200 text-gray-400 cursor-not-allowed'
                : 'bg-indigo-600 text-white hover:bg-indigo-700 shadow-indigo-600/20'
            )}
          >
            {isRunning ? (
              <>
                <svg className="animate-spin h-3.5 w-3.5" viewBox="0 0 24 24">
                  <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
                  <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
                </svg>
                Running...
              </>
            ) : (
              <>
                <Play className="h-3.5 w-3.5" />
                Run
              </>
            )}
          </button>
        </div>
      </div>

      {/* Monaco Editor */}
      <div className="flex-1 min-h-0">
        <Editor
          height="100%"
          language={selectedLanguage.monacoId}
          value={code}
          onChange={(value) => setCode(value || '')}
          onMount={handleEditorMount}
          theme="light"
          options={{
            fontSize,
            fontFamily: "'Fira Code', 'Cascadia Code', 'JetBrains Mono', Consolas, monospace",
            fontLigatures: true,
            minimap: { enabled: false },
            scrollBeyondLastLine: false,
            automaticLayout: true,
            tabSize: 4,
            insertSpaces: true,
            wordWrap: 'on',
            lineNumbers: 'on',
            renderLineHighlight: 'all',
            suggestOnTriggerCharacters: true,
            quickSuggestions: true,
            padding: { top: 12, bottom: 12 },
            scrollbar: {
              verticalScrollbarSize: 8,
              horizontalScrollbarSize: 8,
            },
          }}
        />
      </div>
    </div>
  );
}
