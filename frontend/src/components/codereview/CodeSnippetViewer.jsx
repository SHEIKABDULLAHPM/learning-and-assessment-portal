import React, { useState } from 'react';
import { Copy, Check, Code2, ChevronDown, ChevronUp } from 'lucide-react';
import toast from 'react-hot-toast';

export default function CodeSnippetViewer({
  code = '',
  language = 'java',
  title = '',
  collapsible = false,
  defaultExpanded = true,
  maxHeight = 'max-h-96',
  className = '',
}) {
  const [copied, setCopied] = useState(false);
  const [expanded, setExpanded] = useState(defaultExpanded);

  const handleCopy = (e) => {
    e.stopPropagation();
    if (!code) return;
    navigator.clipboard.writeText(code);
    setCopied(true);
    toast.success('Code copied to clipboard!');
    setTimeout(() => setCopied(false), 2000);
  };

  const lines = (code || '').split('\n');

  return (
    <div className={`rounded-xl border border-gray-800 bg-[#0f172a] text-gray-100 overflow-hidden shadow-sm font-mono text-xs ${className}`}>
      {/* Header Bar */}
      <div
        className={`flex items-center justify-between px-4 py-2.5 bg-[#1e293b] border-b border-gray-800 select-none ${
          collapsible ? 'cursor-pointer hover:bg-[#283548] transition-colors' : ''
        }`}
        onClick={collapsible ? () => setExpanded(!expanded) : undefined}
      >
        <div className="flex items-center gap-2">
          <div className="flex items-center gap-1.5 mr-2">
            <span className="w-2.5 h-2.5 rounded-full bg-red-500/80 inline-block" />
            <span className="w-2.5 h-2.5 rounded-full bg-amber-500/80 inline-block" />
            <span className="w-2.5 h-2.5 rounded-full bg-emerald-500/80 inline-block" />
          </div>
          <Code2 className="w-3.5 h-3.5 text-indigo-400" />
          <span className="font-semibold text-gray-300 font-sans tracking-tight">
            {title || `${language.toUpperCase()} Snippet`}
          </span>
          <span className="px-2 py-0.5 rounded bg-indigo-500/20 text-indigo-300 text-[10px] font-mono uppercase tracking-wider font-semibold border border-indigo-500/30">
            {language}
          </span>
          <span className="text-gray-400 font-sans text-[11px]">
            ({lines.length} {lines.length === 1 ? 'line' : 'lines'})
          </span>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={handleCopy}
            title="Copy code"
            className="flex items-center gap-1 px-2.5 py-1 rounded bg-gray-800 hover:bg-gray-700 text-gray-300 hover:text-white transition-all text-xs border border-gray-700 active:scale-95"
          >
            {copied ? (
              <>
                <Check className="w-3 h-3 text-emerald-400" />
                <span className="text-emerald-400">Copied</span>
              </>
            ) : (
              <>
                <Copy className="w-3 h-3 text-gray-400" />
                <span>Copy</span>
              </>
            )}
          </button>

          {collapsible && (
            <button
              type="button"
              className="p-1 text-gray-400 hover:text-gray-200"
              aria-label={expanded ? 'Collapse code' : 'Expand code'}
            >
              {expanded ? <ChevronUp className="w-4 h-4" /> : <ChevronDown className="w-4 h-4" />}
            </button>
          )}
        </div>
      </div>

      {/* Code body with line numbers */}
      {(!collapsible || expanded) && (
        <div className={`overflow-x-auto overflow-y-auto ${maxHeight} p-3 font-mono text-[12.5px] leading-relaxed select-text`}>
          <table className="w-full border-collapse">
            <tbody>
              {lines.map((line, idx) => (
                <tr key={idx} className="hover:bg-slate-800/60 transition-colors">
                  <td className="pr-4 pl-1 text-right select-none text-slate-500 w-8 align-top text-[11px] font-sans">
                    {idx + 1}
                  </td>
                  <td className="whitespace-pre text-slate-200 font-mono align-top pl-2 border-l border-slate-800">
                    {line || ' '}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
