import { useState, useMemo, useRef, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  Plus, Search, BookOpen, Users, Pencil, Trash2,
  ChevronRight, RefreshCw, Layers, UserCheck,
  Upload, X, Image, GraduationCap,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import Modal from '../../components/ui/Modal';
import { getCourseThumbnail } from '../../lib/courseImages';
import {
  getAdminCourses,
  createCourse,
  updateCourse,
  deleteCourse,
  getCourseLevels,
  getInstructors,
  assignCourseToInstructor,
  uploadCourseImage,
  removeCourseImage,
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
      queryClient.invalidateQueries({ queryKey: ['admin-courses'] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create course'),
  });

  const updateMutation = useMutation({
    mutationFn: ({ courseId, data }) => updateCourse(courseId, data),
    onSuccess: () => {
      toast.success('Course updated');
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
                      to={`/admin/courses/${course.encryptedId || course.courseId}`}
                      className="group flex items-center gap-3 min-w-0"
                    >
                      {getCourseThumbnail(course) ? (
                        <div className="h-10 w-10 rounded-xl overflow-hidden bg-gray-100 shrink-0">
                          <img
                            src={getCourseThumbnail(course)}
                            alt=""
                            onError={(e) => {
                              e.currentTarget.onerror = null;
                              e.currentTarget.src = '/courses/backend-architecture.svg';
                            }}
                            className="w-full h-full object-cover"
                          />
                        </div>
                      ) : (
                        <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
                          <BookOpen className="h-5 w-5 text-indigo-600" />
                        </div>
                      )}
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
                        to={`/admin/courses/${course.encryptedId || course.courseId}`}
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
          onSave={async (data) => {
            if (courseModal.mode === 'create') {
              return await createMutation.mutateAsync(data);
            } else {
              return await updateMutation.mutateAsync({ courseId: courseModal.course.courseId, data });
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

// Raster image types only. SVG is deliberately excluded: it is a script-capable
// document format, so an uploaded SVG served from the app's origin would be a
// stored XSS vector. The backend rejects it too — this is just the first gate.
const ACCEPTED_IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/gif', 'image/webp'];
const ACCEPTED_EXTENSIONS = '.png,.jpg,.jpeg,.gif,.webp';
const MAX_IMAGE_SIZE = 5 * 1024 * 1024; // 5 MB

function CourseFormModal({ mode, course, onSave, onClose, loading }) {
  const queryClient = useQueryClient();
  const [form, setForm] = useState({
    title: course?.title || '',
    description: course?.description || '',
    category: course?.category || '',
  });
  const [thumbnailPreview, setThumbnailPreview] = useState(course?.thumbnail || '');
  const [pendingFile, setPendingFile] = useState(null);
  const [dragOver, setDragOver] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [removing, setRemoving] = useState(false);
  const fileInputRef = useRef(null);

  const validateFile = useCallback((file) => {
    if (!ACCEPTED_IMAGE_TYPES.includes(file.type)) {
      // Fall back to the extension: some browsers report an empty or generic
      // MIME type for images picked from certain sources.
      const ext = file.name.split('.').pop().toLowerCase();
      if (!['png', 'jpg', 'jpeg', 'gif', 'webp'].includes(ext)) {
        toast.error('Unsupported format. Use PNG, JPEG, GIF, or WebP.');
        return false;
      }
    }
    if (file.size > MAX_IMAGE_SIZE) {
      toast.error('Image must be 5 MB or smaller.');
      return false;
    }
    return true;
  }, []);

  const handleFileSelect = useCallback((file) => {
    if (!validateFile(file)) return;
    setPendingFile(file);
    const reader = new FileReader();
    reader.onload = (e) => setThumbnailPreview(e.target.result);
    reader.readAsDataURL(file);
  }, [validateFile]);

  const handleDrop = useCallback((e) => {
    e.preventDefault();
    setDragOver(false);
    const file = e.dataTransfer.files?.[0];
    if (file) handleFileSelect(file);
  }, [handleFileSelect]);

  const handleDragOver = useCallback((e) => {
    e.preventDefault();
    setDragOver(true);
  }, []);

  const handleDragLeave = useCallback(() => {
    setDragOver(false);
  }, []);

  const handleRemoveImage = useCallback(async () => {
    if (!course?.courseId || !course?.thumbnail) {
      setPendingFile(null);
      setThumbnailPreview('');
      return;
    }
    setRemoving(true);
    try {
      await removeCourseImage(course.courseId);
      setPendingFile(null);
      setThumbnailPreview('');
      toast.success('Image removed');
      queryClient.invalidateQueries({ queryKey: ['admin-courses'] });
    } catch {
      toast.error('Failed to remove image');
    } finally {
      setRemoving(false);
    }
  }, [course, queryClient]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!form.title.trim()) {
      toast.error('Title is required');
      return;
    }

    try {
      // Save course data — mutateAsync returns the created/updated course object
      const result = await onSave(form);
      const courseId = result?.courseId || course?.courseId;

      // Upload image if one was selected
      if (pendingFile && courseId) {
        setUploading(true);
        try {
          await uploadCourseImage(courseId, pendingFile);
          queryClient.invalidateQueries({ queryKey: ['admin-courses'] });
        } catch {
          toast.error('Course saved but image upload failed');
        } finally {
          setUploading(false);
        }
      }

      // Close modal on successful save
      onClose();
    } catch {
      // Error already shown by mutation onError — keep modal open for retry
    }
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
      <form onSubmit={handleSubmit} className="space-y-5">
        {/* Course Image Upload */}
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">
            Course Image
          </label>
          <p className="text-xs text-gray-400 mb-2">
            Upload a thumbnail for this course. Supported: SVG, PNG, JPEG, GIF, WebP (max 5 MB).
          </p>

          {thumbnailPreview ? (
            <div className="relative group">
              <div className="w-full h-44 rounded-xl border border-gray-200 overflow-hidden bg-gray-50">
                <img
                  src={thumbnailPreview}
                  alt="Course thumbnail preview"
                  className="w-full h-full object-cover"
                  onError={(e) => { e.target.style.display = 'none'; }}
                />
              </div>
              <div className="absolute top-2 right-2 flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => fileInputRef.current?.click()}
                  className="p-1.5 rounded-lg bg-white/90 text-gray-600 hover:text-indigo-600 hover:bg-white shadow-sm border border-gray-200 transition-all"
                  title="Change image"
                >
                  <Pencil className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  onClick={handleRemoveImage}
                  disabled={removing}
                  className="p-1.5 rounded-lg bg-white/90 text-gray-600 hover:text-red-600 hover:bg-white shadow-sm border border-gray-200 transition-all disabled:opacity-50"
                  title="Remove image"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              </div>
              {pendingFile && (
                <p className="text-xs text-indigo-600 mt-1.5 font-medium">
                  ✓ New image selected — will be uploaded on save
                </p>
              )}
            </div>
          ) : (
            <div
              onDrop={handleDrop}
              onDragOver={handleDragOver}
              onDragLeave={handleDragLeave}
              onClick={() => fileInputRef.current?.click()}
              className={`
                w-full h-40 rounded-xl border-2 border-dashed cursor-pointer
                flex flex-col items-center justify-center gap-2 transition-all
                ${dragOver
                  ? 'border-indigo-400 bg-indigo-50/50' 
                  : 'border-gray-200 bg-gray-50/50 hover:border-indigo-300 hover:bg-indigo-50/30'
                }
              `}
            >
              <div className="p-2.5 rounded-xl bg-indigo-100/60">
                <Upload className="h-5 w-5 text-indigo-500" />
              </div>
              <div className="text-center">
                <p className="text-sm font-medium text-gray-600">
                  Click to upload or drag & drop
                </p>
                <p className="text-xs text-gray-400 mt-0.5">
                  SVG, PNG, JPEG, GIF, or WebP · Max 5 MB
                </p>
              </div>
            </div>
          )}

          <input
            ref={fileInputRef}
            type="file"
            accept={ACCEPTED_EXTENSIONS}
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file) handleFileSelect(file);
              e.target.value = '';
            }}
            className="hidden"
          />
        </div>

        {/* Course Details */}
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
          <Button type="submit" loading={loading || uploading}>
            {mode === 'create' ? 'Create Course' : 'Save Changes'}
          </Button>
        </div>
      </form>
    </Modal>
  );
}

// ─── Assign Instructor Modal ───────────────────────────────

function AssignInstructorModal({ courseName, currentInstructorId, instructors, onAssign, onClose, loading }) {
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
