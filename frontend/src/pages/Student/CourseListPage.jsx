import { useState, useMemo } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  BookOpen, Search, Filter, ChevronRight, Layers, Tag,
  CheckCircle2, ArrowRight, List, GraduationCap
} from 'lucide-react';
import api from '../../lib/axios';
import { toast } from 'react-hot-toast';
import EmptyState from '../../components/ui/EmptyState';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import { cn } from '../../lib/utils';

export default function CourseListPage() {
  const queryClient = useQueryClient();
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('All');
  const [sort, setSort] = useState('name');

  const { data: courses, isLoading, isError } = useQuery({
    queryKey: ['available-courses'],
    queryFn: () => api.get('/student/available-courses').then(r => r.data),
  });

  const enroll = useMutation({
    mutationFn: (id) => api.post(`/courses/${id}/enroll`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['available-courses'] });
      queryClient.invalidateQueries({ queryKey: ['my-courses'] });
      queryClient.invalidateQueries({ queryKey: ['my-enrollments'] });
      toast.success('Enrolled successfully!');
    },
    onError: (e) => toast.error(e.response?.data?.message || 'Enrollment failed'),
  });

  const list = courses ?? [];

  const cats = useMemo(() => {
    const s = new Set();
    list.forEach(c => c.category && s.add(c.category));
    return ['All', ...Array.from(s).sort()];
  }, [list]);

  const counts = useMemo(() => {
    const m = { All: list.length };
    list.forEach(c => { if (c.category) m[c.category] = (m[c.category] || 0) + 1; });
    return m;
  }, [list]);

  const filtered = useMemo(() => {
    let out = [...list];
    if (search.trim()) {
      const q = search.toLowerCase();
      out = out.filter(c =>
        c.title?.toLowerCase().includes(q) ||
        c.description?.toLowerCase().includes(q) ||
        c.category?.toLowerCase().includes(q)
      );
    }
    if (category !== 'All') out = out.filter(c => c.category === category);
    if (sort === 'name') out.sort((a, b) => (a.title || '').localeCompare(b.title || ''));
    else if (sort === 'levels') out.sort((a, b) => (b.totalLevels || 0) - (a.totalLevels || 0));
    return out;
  }, [list, search, category, sort]);

  if (isLoading) return <LoadingSpinner message="Loading courses..." className="h-64" />;
  if (isError) return (
    <div className="p-8 text-center">
      <EmptyState icon={BookOpen} title="Unable to load courses" description="Please try again later." />
    </div>
  );

  return (
    <div className="animate-fadeIn">
      {/* Header */}
      <div className="mb-6">
        <h1 className="text-2xl font-bold text-gray-900">Courses Available</h1>
        <p className="text-sm text-gray-500 mt-1">
          Showing {filtered.length} of {list.length} courses
        </p>
      </div>

      {/* Search + Filters */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center gap-3 mb-6">
        <div className="relative flex-1 max-w-md">
          <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
          <input
            type="text"
            placeholder="Search courses by name or category..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="w-full pl-10 pr-4 py-2.5 bg-white border border-gray-200 rounded-xl text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30 focus:border-indigo-300 transition-all"
          />
        </div>

        <div className="relative">
          <select
            value={category}
            onChange={(e) => setCategory(e.target.value)}
            className="appearance-none pl-3 pr-8 py-2.5 bg-white border border-gray-200 rounded-xl text-sm font-medium text-gray-700 focus:outline-none focus:ring-2 focus:ring-indigo-500/30 focus:border-indigo-300 cursor-pointer"
          >
            {cats.map(c => (
              <option key={c} value={c}>{c === 'All' ? 'All Categories' : c}</option>
            ))}
          </select>
          <Filter className="absolute right-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-gray-400 pointer-events-none" />
        </div>

        <div className="relative">
          <select
            value={sort}
            onChange={(e) => setSort(e.target.value)}
            className="appearance-none pl-3 pr-8 py-2.5 bg-white border border-gray-200 rounded-xl text-sm font-medium text-gray-700 focus:outline-none focus:ring-2 focus:ring-indigo-500/30 focus:border-indigo-300 cursor-pointer"
          >
            <option value="name">Sort by Name</option>
            <option value="levels">Sort by Levels</option>
          </select>
          <List className="absolute right-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-gray-400 pointer-events-none" />
        </div>
      </div>

      {/* Category Tabs */}
      <div className="flex items-center gap-2 mb-6 overflow-x-auto pb-2 -mx-1 px-1">
        {cats.map(c => (
          <button
            key={c}
            onClick={() => setCategory(c)}
            className={cn(
              'inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium whitespace-nowrap transition-all',
              category === c
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'bg-white text-gray-600 border border-gray-200 hover:bg-gray-50'
            )}
          >
            {c === 'All' ? 'All Courses' : c}
            <span className={cn(
              'text-[10px] px-1.5 py-0.5 rounded-full font-bold',
              category === c ? 'bg-white/20' : 'bg-gray-100'
            )}>
              {counts[c] || 0}
            </span>
          </button>
        ))}
      </div>

      {/* Course Grid */}
      {filtered.length === 0 ? (
        <EmptyState
          icon={BookOpen}
          title="No courses found"
          description={search ? "Try adjusting your search or filters." : "Courses will appear here once they are created."}
        />
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-5">
          {filtered.map(course => (
            <CourseCard
              key={course.courseId}
              course={course}
              onEnroll={() => enroll.mutate(course.courseId)}
              loading={enroll.isPending}
            />
          ))}
        </div>
      )}
    </div>
  );
}

function CourseCard({ course, onEnroll, loading }) {
  const enrolled = course.enrolled;
  const total = course.totalLevels || 0;
  const done = course.completedLevels || 0;
  const pct = total > 0 ? Math.round((done / total) * 100) : 0;

  return (
    <div className="group bg-white rounded-xl border border-gray-200 overflow-hidden hover:shadow-lg hover:shadow-gray-200/50 hover:-translate-y-0.5 transition-all duration-300">
      {/* Thumb */}
      <div className="relative h-36 bg-gradient-to-br from-indigo-50 via-violet-50 to-indigo-100 overflow-hidden">
        {course.thumbnail ? (
          <img
            src={course.thumbnail}
            alt={course.title}
            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500"
          />
        ) : (
          <div className="flex items-center justify-center h-full">
            <GraduationCap className="h-12 w-12 text-indigo-200" />
          </div>
        )}
        {enrolled && (
          <div className="absolute top-2.5 right-2.5">
            <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-emerald-700 bg-emerald-50 border border-emerald-100 px-2 py-0.5 rounded-full backdrop-blur-sm">
              <CheckCircle2 className="h-3 w-3" /> Enrolled
            </span>
          </div>
        )}
      </div>

      {/* Body */}
      <div className="p-4">
        <h3 className="text-sm font-semibold text-gray-900 line-clamp-1 group-hover:text-indigo-700 transition-colors">
          {course.title}
        </h3>
        <div className="flex items-center justify-between mt-2 text-xs text-gray-500">
          <span className="flex items-center gap-1">
            <Layers className="h-3.5 w-3.5 text-gray-400" />
            Levels: {total}
          </span>
          {course.category && (
            <span className="flex items-center gap-1">
              <Tag className="h-3.5 w-3.5 text-gray-400" />
              {course.category}
            </span>
          )}
        </div>

        {/* Progress */}
        {total > 0 && (
          <div className="mt-3">
            <div className="flex gap-0.5 mb-1.5">
              {Array.from({ length: Math.min(total, 20) }, (_, i) => (
                <div
                  key={i}
                  className={cn('h-1.5 flex-1 rounded-full', i < done ? 'bg-indigo-500' : 'bg-gray-200')}
                />
              ))}
            </div>
            <p className="text-[11px] text-gray-400 font-medium text-center">
              Progress: {done}/{total} levels ({pct}%)
            </p>
          </div>
        )}
      </div>

      {/* Footer */}
      <div className="px-4 pb-4">
        {enrolled ? (
          <Link
            to={`/student/courses/${course.courseId}`}
            className="flex items-center justify-center gap-2 w-full px-4 py-2 rounded-lg text-sm font-medium bg-indigo-50 text-indigo-700 hover:bg-indigo-100 transition-all"
          >
            View Course <ChevronRight className="h-4 w-4" />
          </Link>
        ) : (
          <Button variant="primary" className="w-full" size="sm" onClick={onEnroll} loading={loading}>
            Register <ArrowRight className="h-3.5 w-3.5" />
          </Button>
        )}
      </div>
    </div>
  );
}
