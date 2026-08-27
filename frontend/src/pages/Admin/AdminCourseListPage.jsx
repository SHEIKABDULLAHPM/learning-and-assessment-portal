import { useState, useMemo } from 'react';
import { Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  Plus, Search, BookOpen, Users, Pencil, Trash2,
  ChevronRight, RefreshCw, Layers, UserCheck,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import Modal from '../../components/ui/Modal';
import {
  getAdminCourses,
  createCourse,
  updateCourse,
  deleteCourse,
  getCourseLevels,
  getInstructors,
  assignCourseToInstructor,
} from '../../features/admin/adminService';

export default function AdminCourseListPage() {
  const queryClient = useQueryClient();
  const [search, setSearch] = useState('');
  const [courseModal, setCourseModal] = useState(null); // null | { mode: 'create'|'edit', course? }
  const [confirmDialog, setConfirmDialog] = useState(null);
  const [assignModal, setAssignModal] = useState(null);

  const { data: courses = [], isLoading } = useQuery({
    queryKey: ['admin-courses'],
    queryFn: getAdminCourses,
  });

  const { data: instructors = [] } = useQuery({
    queryKey: ['admin-instructors'],
    queryFn: getInstructors,
  });

  // Fetch level counts for each course
  const { data: levelCounts = {} } = useQuery({
    queryKey: ['admin-course-level-counts', courses.map(c => c.courseId).join(',')],
    queryFn: async () => {
      const counts = {};
      await Promise.all(
        courses.map(async (c) => {
          try {
            const levels = await getCourseLevels(c.courseId);
            counts[c.courseId] = Array.isArray(levels) ? levels.length : 0;
          } catch {
            counts[c.courseId] = 0;
          }
        })
      );
      return counts;
    },
    enabled: courses.length > 0,
  });

  const createMutation = useMutation({
    mutationFn: (data) => createCourse(data),
    onSuccess: () => {
      toast.success('Course created');
      setCourseModal(null);
      queryClient.invalidateQueries({ queryKey: ['admin-courses'] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create course'),
  });

  const updateMutation = useMutation({
    mutationFn: ({ courseId, data }) => updateCourse(courseId, data),
    onSuccess: () => {
      toast.success('Course updated');
      setCourseModal(null);
      queryClient.invalidateQueries({ queryKey: ['admin-courses'] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update course'),
  });

  const deleteMutation = useMutation({
    mutationFn: (courseId) => deleteCourse(courseId),
    onSuccess: () => {
      toast.success('Course deleted');
      queryClient.invalidateQueries({ queryKey: ['admin-courses'] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete course'),
  });

  const assignMutation = useMutation({
    mutationFn: ({ courseId, instructorId }) => assignCourseToInstructor(courseId, instructorId),
    onSuccess: () => {
      toast.success('Course assigned');
      setAssignModal(null);
      queryClient.invalidateQueries({ queryKey: ['admin-courses'] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to assign course'),
  });

  const filteredCourses = useMemo(() => {
    if (!search.trim()) return courses;
    const q = search.toLowerCase();
    return courses.filter(
      (c) =>
        c.title?.toLowerCase().includes(q) ||
        c.description?.toLowerCase().includes(q) ||
        c.category?.toLowerCase().includes(q) ||
        c.instructor?.fullName?.toLowerCase().includes(q)
    );
  }, [courses, search]);

  if (isLoading) return <LoadingSpinner message="Loading courses..." className="h-64" />;

  return (
    <div>
      <PageHeader
        title="Courses"
        subtitle="Manage courses and their level-wise academic structure"
        variant="hero"
        eyebrow="Course Management"
        icon={BookOpen}
        actions={
          <>
            <Button variant="secondary" onClick={() => queryClient.invalidateQueries({ queryKey: ['admin-courses'] })}>
              <RefreshCw className="h-4 w-4" /> Refresh
            </Button>
            <Button onClick={() => setCourseModal({ mode: 'create' })}>
              <Plus className="h-4 w-4" /> New Course
            </Button>
          </>
        }
      />

      {/* Search */}
      <div className="mb-6">
        <div className="relative max-w-md">
          <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
          <input
            type="text"
            placeholder="Search courses..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="w-full pl-10 pr-4 py-2.5 text-sm border border-gray-200 rounded-xl bg-white focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
          />
        </div>
      </div>

      {/* Courses Table */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full">
            <thead className="bg-gray-50 border-b border-gray-100">
              <tr>
                <th className="text-left px-6 py-3.5 text-xs font-semibold text-gray-500 uppercase tracking-wider">Course</th>
                <th className="text-left px-6 py-3.5 text-xs font-semibold text-gray-500 uppercase tracking-wider">Levels</th>
                <th className="text-left px-6 py-3.5 text-xs font-semibold text-gray-500 uppercase tracking-wider">Instructor</th>
                <th className="text-left px-6 py-3.5 text-xs font-semibold text-gray-500 uppercase tracking-wider">Category</th>
                <th className="text-right px-6 py-3.5 text-xs font-semibold text-gray-500 uppercase tracking-wider">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {filteredCourses.map((course) => (
                <tr key={course.courseId} className="hover:bg-gray-50/50 transition-colors">
                  <td className="px-6 py-4">
                    <Link
                      to={`/admin/courses/${course.courseId}`}
                      className="group flex items-center gap-3 min-w-0"
                    >
                      <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
                        <BookOpen className="h-5 w-5 text-indigo-600" />
                      </div>
                      <div className="min-w-0">
                        <p className="text-sm font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors truncate">
                          {course.title}
                        </p>
                        {course.description && (
                          <p className="text-xs text-gray-400 mt-0.5 truncate max-w-xs">{course.description}</p>
                        )}
                      </div>
                    </Link>
                  </td>
                  <td className="px-6 py-4">
                    <div className="flex items-center gap-1.5">
                      <Layers className="h-3.5 w-3.5 text-gray-400" />
                      <span className="text-sm font-medium text-gray-700">{levelCounts[course.courseId] ?? '—'}</span>
                    </div>
                  </td>
                  <td className="px-6 py-4">
                    {course.instructor?.fullName ? (
                      <div className="flex items-center gap-2">
                        <div className="h-6 w-6 rounded-full bg-violet-100 flex items-center justify-center text-violet-700 text-xs font-semibold shrink-0">
                          {course.instructor.fullName.charAt(0).toUpperCase()}
                        </div>
                        <span className="text-sm text-gray-700 truncate max-w-[140px]">{course.instructor.fullName}</span>
                      </div>
                    ) : (
                      <Badge variant="gray">Unassigned</Badge>
                    )}
                  </td>
                  <td className="px-6 py-4">
                    {course.category ? (
                      <Badge variant="blue">{course.category}</Badge>
                    ) : (
                      <span className="text-sm text-gray-400">—</span>
                    )}
                  </td>
                  <td className="px-6 py-4">
                    <div className="flex items-center justify-end gap-1">
                      <button
                        onClick={() => setAssignModal({ courseId: course.courseId, courseName: course.title, currentInstructorId: course.instructor?.userId })}
                        className="p-2 rounded-lg text-gray-400 hover:text-violet-600 hover:bg-violet-50 transition-colors"
                        title="Assign Instructor"
                      >
                        <UserCheck className="h-4 w-4" />
                      </button>
                      <button
                        onClick={() => setCourseModal({ mode: 'edit', course })}
                        className="p-2 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                        title="Edit"
                      >
                        <Pencil className="h-4 w-4" />
                      </button>
                      <button
                        onClick={() => setConfirmDialog({
                          action: 'deleteCourse',
                          title: `Delete "${course.title}"?`,
                          message: 'This will permanently remove the course and all its content. This action cannot be undone.',
                          id: course.courseId,
                        })}
                        className="p-2 rounded-lg text-gray-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                        title="Delete"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                      <Link
                        to={`/admin/courses/${course.courseId}`}
                        className="p-2 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                        title="View Details"
                      >
                        <ChevronRight className="h-4 w-4" />
                      </Link>
                    </div>
                  </td>
                </tr>
              ))}
              {filteredCourses.length === 0 && (
                <tr>
                  <td colSpan={5} className="px-6 py-12 text-center">
                    <BookOpen className="h-10 w-10 mx-auto text-gray-300 mb-3" />
                    <p className="text-sm font-medium text-gray-500">
                      {search ? 'No courses match your search.' : 'No courses have been created yet.'}
                    </p>
                    {!search && (
                      <Button size="sm" className="mt-3" onClick={() => setCourseModal({ mode: 'create' })}>
                        <Plus className="h-3.5 w-3.5" /> Create First Course
                      </Button>
                    )}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Create/Edit Course Modal */}
      {courseModal && (
        <CourseFormModal
          mode={courseModal.mode}
          course={courseModal.course}
          onSave={(data) => {
            if (courseModal.mode === 'create') {
              createMutation.mutate(data);
            } else {
              updateMutation.mutate({ courseId: courseModal.course.courseId, data });
            }
          }}
          onClose={() => setCourseModal(null)}
          loading={createMutation.isPending || updateMutation.isPending}
        />
      )}

      {/* Assign Instructor Modal */}
      {assignModal && (
        <AssignInstructorModal
          courseId={assignModal.courseId}
          courseName={assignModal.courseName}
          currentInstructorId={assignModal.currentInstructorId}
          instructors={instructors}
          onAssign={(instructorId) => assignMutation.mutate({ courseId: assignModal.courseId, instructorId })}
          onClose={() => setAssignModal(null)}
          loading={assignMutation.isPending}
        />
      )}

      {/* Delete Confirmation */}
      <ConfirmDialog
        isOpen={!!confirmDialog}
        onClose={() => setConfirmDialog(null)}
        onConfirm={async () => {
          const cd = confirmDialog;
          setConfirmDialog(null);
          if (cd.action === 'deleteCourse') await deleteMutation.mutateAsync(cd.id);
        }}
        title={confirmDialog?.title}
        message={confirmDialog?.message}
        confirmLabel="Delete Course"
        variant="danger"
      />
    </div>
  );
}

// ─── Course Form Modal ─────────────────────────────────────

function CourseFormModal({ mode, course, onSave, onClose, loading }) {
  const [form, setForm] = useState({
    title: course?.title || '',
    description: course?.description || '',
    category: course?.category || '',
  });

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title.trim()) {
      toast.error('Title is required');
      return;
    }
    onSave(form);
  };

  return (
    <Modal
      isOpen
      onClose={onClose}
      title={mode === 'create' ? 'Create Course' : 'Edit Course'}
      subtitle={mode === 'create' ? 'Add a new course to the system' : `Editing "${course?.title}"`}
      icon={BookOpen}
      size="lg"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">
            Course Title <span className="text-red-500">*</span>
          </label>
          <input
            required
            value={form.title}
            onChange={(e) => setForm({ ...form, title: e.target.value })}
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            placeholder="e.g. Java Programming"
          />
        </div>
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">Description</label>
          <textarea
            value={form.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all resize-none"
            rows={3}
            placeholder="Brief course description"
          />
        </div>
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">Category</label>
          <input
            value={form.category}
            onChange={(e) => setForm({ ...form, category: e.target.value })}
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            placeholder="e.g. Programming, Database, Web"
          />
        </div>
        <div className="flex justify-end gap-3 pt-2">
          <Button type="button" variant="ghost" onClick={onClose}>Cancel</Button>
          <Button type="submit" loading={loading}>
            {mode === 'create' ? 'Create Course' : 'Save Changes'}
          </Button>
        </div>
      </form>
    </Modal>
  );
}

// ─── Assign Instructor Modal ───────────────────────────────

function AssignInstructorModal({ courseId, courseName, currentInstructorId, instructors, onAssign, onClose, loading }) {
  const [selectedId, setSelectedId] = useState(currentInstructorId || '');

  return (
    <Modal
      isOpen
      onClose={onClose}
      title="Assign Instructor"
      subtitle={`Assign an instructor to "${courseName}"`}
      icon={UserCheck}
      size="md"
    >
      <div className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">Select Instructor</label>
          <select
            value={selectedId}
            onChange={(e) => setSelectedId(e.target.value)}
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
          >
            <option value="">Select instructor...</option>
            {instructors.map((inst) => (
              <option key={inst.userId} value={inst.userId}>
                {inst.fullName} ({inst.email})
              </option>
            ))}
          </select>
        </div>
        <div className="flex justify-end gap-3 pt-2">
          <Button variant="ghost" onClick={onClose}>Cancel</Button>
          <Button
            onClick={() => {
              if (selectedId) onAssign(Number(selectedId));
            }}
            disabled={!selectedId}
            loading={loading}
          >
            Assign
          </Button>
        </div>
      </div>
    </Modal>
  );
}
