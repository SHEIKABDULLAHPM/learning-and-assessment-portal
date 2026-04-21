import { useState, useMemo } from 'react';
import { Link } from 'react-router-dom';
import {
  Search, Filter, ArrowLeft, Code2,
  ExternalLink, CheckCircle, Circle,
} from 'lucide-react';
import { cn } from '../../lib/utils';
import { DIFFICULTY_CONFIG, PLATFORM_CONFIG } from '../../features/coding/practice';

export default function ProblemSidebar({
  problems,
  activeProblem,
  setActiveProblem,
  sidebarOpen,
  setSidebarOpen,
}) {
  const [search, setSearch] = useState('');
  const [difficultyFilter, setDifficultyFilter] = useState('ALL');
  const [platformFilter, setPlatformFilter] = useState('ALL');
  const [selectedPatterns, setSelectedPatterns] = useState([]);
  const [showFilters, setShowFilters] = useState(false);
  const [solvedProblems] = useState(() => {
    try {
      const saved = localStorage.getItem('practice-solved');
      return saved ? new Set(JSON.parse(saved)) : new Set();
    } catch { return new Set(); }
  });

  const filteredProblems = useMemo(() => {
    return (problems || []).filter((p) => {
      const matchesSearch = !search || p.title.toLowerCase().includes(search.toLowerCase())
        || (p.tags && p.tags.toLowerCase().includes(search.toLowerCase()));
      const matchesDifficulty = difficultyFilter === 'ALL' || p.difficulty === difficultyFilter;
      const matchesPlatform = platformFilter === 'ALL' || p.platform === platformFilter;
      const normalizedTags = (p.tags || '')
        .split(',')
        .map((tag) => tag.trim().toLowerCase())
        .filter(Boolean);
      const matchesPattern = selectedPatterns.length === 0
        || selectedPatterns.some((pattern) => normalizedTags.includes(pattern));

      return matchesSearch && matchesDifficulty && matchesPlatform && matchesPattern;
    });
  }, [problems, search, difficultyFilter, platformFilter, selectedPatterns]);

  const patternOptions = useMemo(() => {
    const counts = new Map();

    (problems || []).forEach((problem) => {
      (problem.tags || '')
        .split(',')
        .map((tag) => tag.trim())
        .filter(Boolean)
        .forEach((tag) => {
          const key = tag.toLowerCase();
          const existing = counts.get(key);
          if (existing) {
            existing.count += 1;
          } else {
            counts.set(key, { label: tag, count: 1 });
          }
        });
    });

    return Array.from(counts.entries())
      .map(([value, meta]) => ({ value, label: meta.label, count: meta.count }))
      .sort((a, b) => {
        if (b.count !== a.count) return b.count - a.count;
        return a.label.localeCompare(b.label);
      });
  }, [problems]);

  const togglePattern = (patternValue) => {
    setSelectedPatterns((prev) => {
      if (prev.includes(patternValue)) {
        return prev.filter((value) => value !== patternValue);
      }
      return [...prev, patternValue];
    });
  };

  const stats = useMemo(() => {
    const all = problems || [];
    return {
      total: all.length,
      easy: all.filter(p => p.difficulty === 'EASY').length,
      medium: all.filter(p => p.difficulty === 'MEDIUM').length,
      hard: all.filter(p => p.difficulty === 'HARD').length,
      solved: solvedProblems.size,
    };
  }, [problems, solvedProblems]);

  return (
    <aside className={cn(
      'bg-[#1e1e1e] border-r border-[#333] flex flex-col shrink-0 transition-all duration-300',
      'absolute inset-y-0 z-30 md:relative',
      sidebarOpen ? 'w-80 translate-x-0' : '-translate-x-full md:translate-x-0 md:w-0 md:border-none'
    )}>
      {/* Header */}
      <div className="px-4 py-3 border-b border-[#333] bg-[#252526] flex items-center justify-between shrink-0">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <Code2 className="h-4 w-4 text-blue-400 shrink-0" />
            <h2 className="font-bold text-white truncate text-sm">Practice</h2>
          </div>
          <p className="text-xs text-gray-500 mt-0.5 truncate">Coding Challenges</p>
        </div>
        <button onClick={() => setSidebarOpen(false)} className="p-1 rounded hover:bg-[#333] md:hidden text-gray-400">
          ✕
        </button>
      </div>

      {/* Stats bar */}
      <div className="px-4 py-2 border-b border-[#333] flex items-center gap-3 text-[11px]">
        <span className="text-gray-400">{stats.total} problems</span>
        <span className="text-green-500">{stats.easy} E</span>
        <span className="text-yellow-500">{stats.medium} M</span>
        <span className="text-red-500">{stats.hard} H</span>
      </div>

      {/* Search */}
      <div className="px-3 py-2 border-b border-[#333]">
        <div className="flex gap-2">
          <div className="relative flex-1">
            <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-gray-500" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search problems..."
              className="w-full bg-[#333] text-white text-xs rounded-md pl-8 pr-3 py-1.5 placeholder-gray-500 focus:outline-none focus:ring-1 focus:ring-blue-500 border border-[#444]"
            />
          </div>
          <button
            onClick={() => setShowFilters(!showFilters)}
            className={cn(
              'p-1.5 rounded-md border transition-colors',
              showFilters ? 'bg-blue-500/20 border-blue-500/40 text-blue-400' : 'bg-[#333] border-[#444] text-gray-400 hover:text-white'
            )}
          >
            <Filter className="h-3.5 w-3.5" />
          </button>
        </div>

        {showFilters && (
          <div className="mt-2 space-y-2">
            <div className="flex gap-2">
              <select
                value={difficultyFilter}
                onChange={(e) => setDifficultyFilter(e.target.value)}
                className="flex-1 bg-[#333] text-white text-xs rounded-md px-2 py-1.5 border border-[#444] focus:outline-none focus:ring-1 focus:ring-blue-500"
              >
                <option value="ALL">All Levels</option>
                <option value="EASY">Easy</option>
                <option value="MEDIUM">Medium</option>
                <option value="HARD">Hard</option>
              </select>
              <select
                value={platformFilter}
                onChange={(e) => setPlatformFilter(e.target.value)}
                className="flex-1 bg-[#333] text-white text-xs rounded-md px-2 py-1.5 border border-[#444] focus:outline-none focus:ring-1 focus:ring-blue-500"
              >
                <option value="ALL">All Platforms</option>
                <option value="LEETCODE">LeetCode</option>
                <option value="HACKERRANK">HackerRank</option>
                <option value="NEETCODE">NeetCode</option>
                <option value="CUSTOM">Custom</option>
              </select>
            </div>

            <div className="rounded-md border border-[#444] bg-[#252526] p-2">
              <div className="mb-1.5 flex items-center justify-between">
                <p className="text-[11px] font-semibold text-gray-300">Pattern</p>
                {selectedPatterns.length > 0 && (
                  <button
                    type="button"
                    onClick={() => setSelectedPatterns([])}
                    className="text-[10px] text-blue-400 hover:text-blue-300"
                  >
                    Clear
                  </button>
                )}
              </div>

              {patternOptions.length === 0 ? (
                <p className="text-[10px] text-gray-500">No patterns available yet</p>
              ) : (
                <div className="max-h-24 overflow-y-auto pr-1 flex flex-wrap gap-1.5">
                  {patternOptions.map((pattern) => {
                    const isSelected = selectedPatterns.includes(pattern.value);
                    return (
                      <button
                        key={pattern.value}
                        type="button"
                        onClick={() => togglePattern(pattern.value)}
                        className={cn(
                          'text-[10px] rounded-full px-2 py-1 border transition-colors',
                          isSelected
                            ? 'bg-blue-500/20 text-blue-300 border-blue-400/50'
                            : 'bg-[#333] text-gray-400 border-[#444] hover:text-white'
                        )}
                        title={`${pattern.label} (${pattern.count})`}
                      >
                        {pattern.label}
                      </button>
                    );
                  })}
                </div>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Problem list */}
      <div className="flex-1 overflow-y-auto">
        {filteredProblems.length === 0 ? (
          <div className="px-4 py-8 text-center text-gray-500 text-xs">
            {problems?.length === 0 ? 'No practice problems added yet' : 'No matching problems'}
          </div>
        ) : (
          filteredProblems.map((problem, idx) => {
            const isActive = activeProblem?.problemId === problem.problemId;
            const isSolved = solvedProblems.has(problem.problemId);
            const diffConfig = DIFFICULTY_CONFIG[problem.difficulty] || DIFFICULTY_CONFIG.EASY;
            const platConfig = PLATFORM_CONFIG[problem.platform] || PLATFORM_CONFIG.CUSTOM;

            return (
              <button
                key={problem.problemId}
                onClick={() => setActiveProblem(problem)}
                className={cn(
                  'w-full flex items-start gap-3 px-4 py-3 text-left transition-colors border-l-2',
                  isActive
                    ? 'bg-blue-500/10 border-blue-500 text-white'
                    : 'border-transparent text-gray-300 hover:bg-[#2a2a2a]'
                )}
              >
                <div className="shrink-0 mt-0.5">
                  {isSolved ? (
                    <CheckCircle className="h-4 w-4 text-green-500" />
                  ) : (
                    <Circle className="h-4 w-4 text-gray-600" />
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <span className="text-xs text-gray-500 font-mono">{problem.problemOrder || idx + 1}.</span>
                    <span className="text-sm font-medium truncate">{problem.title}</span>
                  </div>
                  <div className="flex items-center gap-2 mt-1">
                    <span className={cn('text-[10px] font-semibold px-1.5 py-0.5 rounded', diffConfig.bg, diffConfig.color)}>
                      {diffConfig.label}
                    </span>
                    <span className="text-[10px] text-gray-500">
                      {platConfig.icon} {platConfig.label}
                    </span>
                  </div>
                  {problem.tags && (
                    <div className="flex flex-wrap gap-1 mt-1.5">
                      {problem.tags.split(',').slice(0, 3).map((tag, i) => (
                        <span key={i} className="text-[9px] text-gray-500 bg-[#333] px-1.5 py-0.5 rounded">
                          {tag.trim()}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
                {problem.platformUrl && (
                  <a
                    href={problem.platformUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    onClick={(e) => e.stopPropagation()}
                    className="shrink-0 p-1 rounded hover:bg-[#444] text-gray-500 hover:text-blue-400 transition-colors"
                    title={`Open on ${platConfig.label}`}
                  >
                    <ExternalLink className="h-3.5 w-3.5" />
                  </a>
                )}
              </button>
            );
          })
        )}
      </div>

      {/* Footer */}
      <div className="p-3 border-t border-[#333] shrink-0">
        <Link
          to="/student/dashboard"
          className="inline-flex items-center text-xs text-gray-400 hover:text-white transition-colors"
        >
          <ArrowLeft className="h-3.5 w-3.5 mr-1" /> Back to Dashboard
        </Link>
      </div>
    </aside>
  );
}
