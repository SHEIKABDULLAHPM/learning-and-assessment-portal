import { useState, useMemo } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Search, SlidersHorizontal, ArrowLeft, Code2,
  ExternalLink, CheckCircle2, Circle, BarChart3, ChevronDown, X,
} from 'lucide-react';
import { cn, exitFullscreen } from '../../lib/utils';
import { DIFFICULTY_CONFIG, PLATFORM_CONFIG } from '../../features/coding/practice';

export default function ProblemSidebar({
  problems = [],
  activeProblem,
  setActiveProblem,
  sidebarOpen,
  setSidebarOpen,
  progress = {}, // Map of problemId -> { solved: boolean, attemptCount: number, bestExecutionTime: number }
  onRequestExit,
}) {
  const navigate = useNavigate();
  const [search, setSearch] = useState('');
  const [difficultyFilter, setDifficultyFilter] = useState('ALL');
  const [platformFilter, setPlatformFilter] = useState('ALL');
  const [selectedPatterns, setSelectedPatterns] = useState([]);
  const [showFilters, setShowFilters] = useState(false);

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
    let solvedCount = 0;
    all.forEach((p) => {
      if (progress[p.problemId]?.solved) {
        solvedCount += 1;
      }
    });

    return {
      total: all.length,
      easy: all.filter(p => p.difficulty === 'EASY').length,
      medium: all.filter(p => p.difficulty === 'MEDIUM').length,
      hard: all.filter(p => p.difficulty === 'HARD').length,
      solved: solvedCount,
    };
  }, [problems, progress]);

  const solvedPct = stats.total > 0 ? Math.round((stats.solved / stats.total) * 100) : 0;

  const activeFilters = [
    ...(difficultyFilter !== 'ALL' ? [DIFFICULTY_CONFIG[difficultyFilter]?.label] : []),
    ...(platformFilter !== 'ALL' ? [PLATFORM_CONFIG[platformFilter]?.label] : []),
    ...selectedPatterns,
  ].filter(Boolean);

  return (
    <aside className={cn(
      'bg-white border-r border-gray-200 flex flex-col shrink-0 transition-all duration-300 z-30',
      'absolute inset-y-0 md:relative',
      sidebarOpen ? 'w-80 translate-x-0 shadow-xl md:shadow-none' : '-translate-x-full md:translate-x-0 md:w-0 md:border-none overflow-hidden'
    )}>
      {/* Header */}
      <div className="px-4 py-4 border-b border-gray-100 flex items-center justify-between shrink-0">
        <div className="flex items-center gap-3 min-w-0">
          <div className="h-9 w-9 rounded-xl bg-gradient-to-br from-indigo-500 to-violet-600 flex items-center justify-center shadow-sm shadow-indigo-500/20 shrink-0">
            <Code2 className="h-4.5 w-4.5 text-white" />
          </div>
          <div className="min-w-0">
            <h2 className="font-bold text-gray-900 text-sm leading-tight">Practice Arena</h2>
            <p className="text-[11px] text-gray-400 mt-0.5 truncate">Secure Java Coding</p>
          </div>
        </div>
      </div>

      {/* Stats bar */}
      <div className="px-4 py-3.5 border-b border-gray-100 shrink-0">
        <div className="flex items-end justify-between gap-2">
          <div>
            <p className="text-[11px] font-medium text-gray-400 uppercase tracking-wide">Progress</p>
            <p className="text-lg font-bold text-gray-900 leading-tight mt-0.5">
              {stats.solved}<span className="text-sm font-medium text-gray-400">/{stats.total}</span> solved
            </p>
          </div>
          <span className="text-xs font-semibold text-indigo-600 flex items-center gap-1 pb-0.5">
            <BarChart3 className="h-3.5 w-3.5" /> {solvedPct}%
          </span>
        </div>
        <div className="flex items-center gap-2 mt-2.5">
          <div className="flex-1 h-1.5 bg-gray-100 rounded-full overflow-hidden">
            <div
              className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-500"
              style={{ width: `${solvedPct}%` }}
            />
          </div>
        </div>
        <div className="flex items-center gap-3 mt-3 text-[11px] font-semibold">
          <span className="flex items-center gap-1 text-green-600"><span className="h-1.5 w-1.5 rounded-full bg-green-500" />{stats.easy} Easy</span>
          <span className="flex items-center gap-1 text-amber-600"><span className="h-1.5 w-1.5 rounded-full bg-amber-500" />{stats.medium} Med</span>
          <span className="flex items-center gap-1 text-red-500"><span className="h-1.5 w-1.5 rounded-full bg-red-500" />{stats.hard} Hard</span>
          <span className="ml-auto text-gray-400 font-medium">{stats.total} total</span>
        </div>
      </div>

      {/* Search */}
      <div className="px-3 py-2.5 border-b border-gray-100 shrink-0">
        <div className="flex gap-2">
          <div className="relative flex-1">
            <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-gray-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search problems..."
              className="w-full bg-slate-50 text-gray-700 text-xs rounded-lg pl-8 pr-3 py-2 placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-indigo-500/30 border border-gray-200 focus:bg-white transition-all"
            />
          </div>
          <button
            onClick={() => setShowFilters(!showFilters)}
            className={cn(
              'inline-flex items-center gap-1.5 px-2.5 rounded-lg border transition-colors',
              showFilters ? 'bg-indigo-50 border-indigo-200 text-indigo-600' : 'bg-white border-gray-200 text-gray-400 hover:text-gray-600'
            )}
            aria-label="Toggle filters"
          >
            <SlidersHorizontal className="h-3.5 w-3.5" />
            {showFilters && <ChevronDown className="h-3 w-3 rotate-180 transition-transform" />}
          </button>
        </div>

        {/* Active filter chips */}
        {activeFilters.length > 0 && (
          <div className="flex flex-wrap gap-1.5 mt-2">
            {activeFilters.map((label) => (
              <span key={label} className="inline-flex items-center gap-1 text-[10px] font-semibold text-indigo-700 bg-indigo-50 border border-indigo-100 px-2 py-0.5 rounded-full">
                {label}
              </span>
            ))}
            <button
              type="button"
              onClick={() => { setDifficultyFilter('ALL'); setPlatformFilter('ALL'); setSelectedPatterns([]); }}
              className="text-[10px] font-semibold text-gray-400 hover:text-gray-600 underline underline-offset-2"
            >
              Clear all
            </button>
          </div>
        )}

        {showFilters && (
          <div className="mt-2.5 space-y-2 animate-fadeIn">
            <div className="flex gap-2">
              <select
                value={difficultyFilter}
                onChange={(e) => setDifficultyFilter(e.target.value)}
                className="flex-1 bg-white text-gray-700 text-xs rounded-lg px-2 py-2 border border-gray-200 focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
              >
                <option value="ALL">All Levels</option>
                <option value="EASY">Easy</option>
                <option value="MEDIUM">Medium</option>
                <option value="HARD">Hard</option>
              </select>
              <select
                value={platformFilter}
                onChange={(e) => setPlatformFilter(e.target.value)}
                className="flex-1 bg-white text-gray-700 text-xs rounded-lg px-2 py-2 border border-gray-200 focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
              >
                <option value="ALL">All Platforms</option>
                <option value="LEETCODE">LeetCode</option>
                <option value="HACKERRANK">HackerRank</option>
                <option value="NEETCODE">NeetCode</option>
                <option value="CUSTOM">Custom</option>
              </select>
            </div>

            <div className="rounded-xl border border-gray-200 bg-slate-50 p-2.5">
              <div className="mb-2 flex items-center justify-between">
                <p className="text-[11px] font-semibold text-gray-600">Pattern</p>
                {selectedPatterns.length > 0 && (
                  <button
                    type="button"
                    onClick={() => setSelectedPatterns([])}
                    className="text-[10px] font-medium text-indigo-600 hover:text-indigo-800"
                  >
                    Clear
                  </button>
                )}
              </div>

              {patternOptions.length === 0 ? (
                <p className="text-[10px] text-gray-400">No patterns available yet</p>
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
                          'text-[10px] font-medium rounded-full px-2.5 py-1 border transition-colors',
                          isSelected
                            ? 'bg-indigo-600 text-white border-indigo-600'
                            : 'bg-white text-gray-500 border-gray-200 hover:border-indigo-300 hover:text-indigo-600'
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

      {/* Problem list header */}
      <div className="px-4 py-2.5 border-b border-gray-100 flex items-center justify-between shrink-0 bg-gray-50/50">
        <span className="text-[11px] font-semibold text-gray-500 uppercase tracking-wide">Problem Bank</span>
        <span className="text-[11px] font-medium text-gray-400">{filteredProblems.length} shown</span>
      </div>

      {/* Problem list */}
      <div className="flex-1 overflow-y-auto">
        {filteredProblems.length === 0 ? (
          <div className="px-4 py-10 text-center">
            <div className="h-10 w-10 rounded-xl bg-gray-50 flex items-center justify-center mx-auto mb-2.5">
              <Search className="h-5 w-5 text-gray-300" />
            </div>
            <p className="text-xs font-medium text-gray-500">{problems?.length === 0 ? 'No practice problems added yet' : 'No matching problems'}</p>
            {(difficultyFilter !== 'ALL' || platformFilter !== 'ALL' || selectedPatterns.length > 0 || search) && (
              <button
                type="button"
                onClick={() => { setSearch(''); setDifficultyFilter('ALL'); setPlatformFilter('ALL'); setSelectedPatterns([]); }}
                className="mt-2 text-[11px] font-semibold text-indigo-600 hover:text-indigo-800"
              >
                Reset filters
              </button>
            )}
          </div>
        ) : (
          filteredProblems.map((problem, idx) => {
            const isActive = activeProblem?.problemId === problem.problemId;
            const probProgress = progress[problem.problemId];
            const isSolved = probProgress?.solved === true;
            const attempts = probProgress?.attemptCount || 0;
            const diffConfig = DIFFICULTY_CONFIG[problem.difficulty] || DIFFICULTY_CONFIG.EASY;
            const platConfig = PLATFORM_CONFIG[problem.platform] || PLATFORM_CONFIG.CUSTOM;

            return (
              <div
                key={problem.problemId}
                role="button"
                tabIndex={0}
                onClick={() => setActiveProblem(problem)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    setActiveProblem(problem);
                  }
                }}
                className={cn(
                  'w-full flex items-start gap-3 px-4 py-3 text-left transition-colors border-l-2 cursor-pointer',
                  'focus:outline-none focus-visible:bg-indigo-50/60',
                  isActive
                    ? 'bg-indigo-50/80 border-indigo-600 text-gray-900'
                    : 'border-transparent text-gray-600 hover:bg-gray-50'
                )}
              >
                <div className="shrink-0 mt-0.5">
                  {isSolved ? (
                    <CheckCircle2 className="h-4 w-4 text-emerald-500" />
                  ) : attempts > 0 ? (
                    <Circle className="h-4 w-4 text-amber-500" />
                  ) : (
                    <Circle className="h-4 w-4 text-gray-300" />
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <span className="text-xs text-gray-400 font-mono">{problem.problemOrder || idx + 1}.</span>
                    <span className="text-sm font-medium truncate">{problem.title}</span>
                  </div>
                  <div className="flex items-center gap-2 mt-1">
                    <span className={cn('text-[10px] font-semibold px-1.5 py-0.5 rounded', diffConfig.bg, diffConfig.color)}>
                      {diffConfig.label}
                    </span>
                    <span className="text-[10px] font-medium text-gray-400">
                      {problem.category || 'Practice'}
                    </span>
                    {attempts > 0 && (
                      <span className="text-[10px] font-medium text-gray-400 ml-auto">
                        {attempts} {attempts === 1 ? 'attempt' : 'attempts'}
                      </span>
                    )}
                  </div>
                  {problem.tags && (
                    <div className="flex flex-wrap gap-1 mt-1.5">
                      {problem.tags.split(',').slice(0, 3).map((tag, i) => (
                        <span key={i} className="text-[9px] font-medium text-gray-400 bg-slate-100 px-1.5 py-0.5 rounded">
                          {tag.trim()}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* Footer */}
      <div className="p-3 border-t border-gray-100 shrink-0 bg-gray-50/60">
        <button
          onClick={async () => {
            if (onRequestExit) {
              onRequestExit('/student/courses');
            } else {
              sessionStorage.removeItem('practice_started');
              await exitFullscreen();
              navigate('/student/courses');
            }
          }}
          type="button"
          className="inline-flex items-center text-xs font-medium text-gray-500 hover:text-indigo-600 transition-colors cursor-pointer"
        >
          <ArrowLeft className="h-3.5 w-3.5 mr-1.5" /> Back to Courses
        </button>
      </div>
    </aside>
  );
}
