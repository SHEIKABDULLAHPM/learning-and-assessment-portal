import { useState, useEffect } from 'react';
import axios from '../../lib/axios';
import { toast } from 'react-hot-toast';
import { Plus, Pencil, Trash2, RefreshCw, UserCheck, BookOpen, ShieldCheck } from 'lucide-react';
import ConfirmDialog from '../../components/common/ConfirmDialog';

export default function CourseAndAssessmentPage() {
  const [courses, setCourses] = useState([]);
  const [assessments, setAssessments] = useState([]);
  const [instructors, setInstructors] = useState([]);
  const [loading, setLoading] = useState(true);

  // Modal state
  const [showModal, setShowModal] = useState(false);
  const [modalType, setModalType] = useState('course'); // 'course' | 'assessment'
  const [editing, setEditing] = useState(null);
  const [confirmDialog, setConfirmDialog] = useState(null); // { action, title, message, id }

  // Course form
  const [courseForm, setCourseForm] = useState({ title: '', description: '', category: '' });

  // Assessment form
  const [assessForm, setAssessForm] = useState({
    title: '', description: '', courseId: '', categoryId: '', typeId: '', scheduledAt: '', durationMinutes: 60, totalSlots: 30
  });
  const [categories, setCategories] = useState([]);
  const [typesForCategory, setTypesForCategory] = useState([]);

  useEffect(() => { fetchData(); }, []);

  // Load the subtype list whenever the selected category changes (modal open).
  useEffect(() => {
    if (!assessForm.categoryId) {
      setTypesForCategory([]);
      if (assessForm.typeId) setAssessForm((p) => ({ ...p, typeId: '' }));
      return;
    }
    let cancelled = false;
    axios
      .get(`/assessments/categories/${assessForm.categoryId}/types/enabled`)
      .then((res) => {
        if (!cancelled) setTypesForCategory(res.data || []);
      })
      .catch(() => {
        if (!cancelled) setTypesForCategory([]);
      });
    return () => { cancelled = true; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [assessForm.categoryId]);

  const fetchData = async () => {
    try {
      setLoading(true);
      const [coursesRes, assessmentsRes, instructorsRes, categoriesRes] = await Promise.all([
        axios.get('/courses'),
        axios.get('/assessments'),
        axios.get('/admin/instructors'),
        axios.get('/assessments/categories/enabled'),
      ]);
      setCourses(coursesRes.data);
      setAssessments(assessmentsRes.data);
      setInstructors(instructorsRes.data);
      setCategories(categoriesRes.data || []);
    } catch {
      toast.error('Failed to load data');
    } finally {
      setLoading(false);
    }
  };

  // ─── Course CRUD ────────────────────────────────────────

  const openCourseCreate = () => {
    setModalType('course');
    setEditing(null);
    setCourseForm({ title: '', description: '', category: '' });
    setShowModal(true);
  };

  const openCourseEdit = (course) => {
    setModalType('course');
    setEditing(course);
    setCourseForm({ title: course.title, description: course.description || '', category: course.category || '' });
    setShowModal(true);
  };

  const handleCourseSave = async () => {
    if (!courseForm.title.trim()) { toast.error('Title is required'); return; }
    try {
      if (editing) {
        await axios.put(`/courses/${editing.courseId}`, courseForm);
        toast.success('Course updated');
      } else {
        await axios.post('/courses', courseForm);
        toast.success('Course created');
      }
      setShowModal(false);
      fetchData();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to save course');
    }
  };

  const handleCourseDelete = async (courseId) => {
    try {
      await axios.delete(`/courses/${courseId}`);
      toast.success('Course deleted');
      fetchData();
    } catch {
      toast.error('Failed to delete course');
    }
  };

  const handleCourseAssign = async (courseId, instructorId) => {
    if (!instructorId) return;
    try {
      await axios.put(`/admin/courses/${courseId}/assign`, { instructorId: Number(instructorId) });
      toast.success('Course assigned successfully');
      fetchData();
    } catch {
      toast.error('Failed to assign course');
    }
  };

  // ─── Assessment CRUD ────────────────────────────────────

  const openAssessCreate = () => {
    setModalType('assessment');
    setEditing(null);
    setAssessForm({ title: '', description: '', courseId: '', categoryId: '', typeId: '', scheduledAt: '', durationMinutes: 60, totalSlots: 30 });
    setShowModal(true);
  };

  const openAssessEdit = (a) => {
    setModalType('assessment');
    setEditing(a);
    setAssessForm({
      title: a.title,
      description: a.description || '',
      courseId: a.course?.courseId || '',
      categoryId: a.category?.categoryId ? String(a.category.categoryId) : '',
      typeId: a.type?.typeId ? String(a.type.typeId) : '',
      scheduledAt: a.scheduledAt ? a.scheduledAt.slice(0, 16) : '',
      durationMinutes: a.durationMinutes || 60,
      totalSlots: a.totalSlots || 30,
    });
    setShowModal(true);
  };

  const handleAssessSave = async () => {
    if (!assessForm.title.trim() || !assessForm.courseId) { toast.error('Title and course are required'); return; }
    if (!assessForm.categoryId || !assessForm.typeId) {
      toast.error('Category and subtype are required for the assessment');
      return;
    }
    const body = {
      title: assessForm.title,
      description: assessForm.description,
      courseId: Number(assessForm.courseId),
      categoryId: Number(assessForm.categoryId),
      typeId: Number(assessForm.typeId),
      scheduledAt: assessForm.scheduledAt || new Date(Date.now() + 7 * 86400000).toISOString().slice(0, 16),
      durationMinutes: Number(assessForm.durationMinutes),
      totalSlots: Number(assessForm.totalSlots),
    };
    try {
      if (editing) {
        await axios.put(`/assessments/${editing.assessmentId}/settings`, body);
        toast.success('Assessment updated');
      } else {
        await axios.post('/assessments', body);
        toast.success('Assessment created');
      }
      setShowModal(false);
      fetchData();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to save assessment');
    }
  };

  const handleAssessDelete = async (assessmentId) => {
    try {
      await axios.delete(`/assessments/${assessmentId}`);
      toast.success('Assessment deleted');
      fetchData();
    } catch {
      toast.error('Failed to delete assessment');
    }
  };

  const handleAssessAssign = async (assessmentId, instructorId) => {
    if (!instructorId) return;
    try {
      await axios.put(`/admin/assessments/${assessmentId}/assign`, { instructorId: Number(instructorId) });
      toast.success('Assessment assigned successfully');
      fetchData();
    } catch {
      toast.error('Failed to assign assessment');
    }
  };

  const getStatusBadge = (status) => {
    const colors = {
      DRAFT: 'bg-gray-100 text-gray-700',
      SCHEDULED: 'bg-blue-100 text-blue-700',
      ACTIVE: 'bg-green-100 text-green-700',
      COMPLETED: 'bg-indigo-100 text-indigo-700',
      CANCELLED: 'bg-red-100 text-red-700',
    };
    return `inline-flex px-2 py-1 text-xs font-medium rounded-full ${colors[status] || 'bg-gray-100 text-gray-700'}`;
  };

  if (loading) return <div className="text-center py-12 text-gray-500">Loading...</div>;

  return (
    <div>
      <div className="flex flex-col sm:flex-row items-center justify-between gap-3 mb-6">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Assign Courses &amp; Assessments</h1>
          <p className="text-gray-500 mt-1">Create, edit, delete, and assign courses and assessments to instructors. Instructors manage the content of the resources assigned to them.</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button onClick={fetchData} className="flex items-center px-3 py-2 text-sm bg-gray-100 rounded-lg hover:bg-gray-200">
            <RefreshCw className="h-4 w-4 mr-2" /> Refresh
          </button>
          <button onClick={openAssessCreate} className="flex items-center px-4 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700">
            <Plus className="h-4 w-4 mr-2" /> New Assessment
          </button>
          <button onClick={openCourseCreate} className="flex items-center px-4 py-2 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700">
            <Plus className="h-4 w-4 mr-2" /> New Course
          </button>
        </div>
      </div>

      {/* ─── Courses Table ─────────────────────────────────── */}
      <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-x-auto mb-8">
        <div className="px-6 py-4 border-b border-gray-100 flex items-center">
          <BookOpen className="h-5 w-5 text-blue-500 mr-2" />
          <h2 className="text-lg font-semibold text-gray-900">Courses</h2>
        </div>
        <table className="w-full min-w-[640px]">
          <thead className="bg-gray-50 border-b">
            <tr>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">ID</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Title</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Category</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Instructor</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Assign To</th>
              <th className="text-right px-6 py-3 text-xs font-medium text-gray-500 uppercase">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-100">
            {courses.map((c) => (
              <tr key={c.courseId} className="hover:bg-gray-50">
                <td className="px-6 py-4 text-sm text-gray-500">{c.courseId}</td>
                <td className="px-6 py-4">
                  <span className="text-sm font-medium text-gray-900">{c.title}</span>
                  {c.description && <p className="text-xs text-gray-400 mt-0.5 truncate max-w-xs">{c.description}</p>}
                </td>
                <td className="px-6 py-4">
                  {c.category ? <span className="inline-flex px-2 py-1 text-xs font-medium bg-blue-50 text-blue-700 rounded-full">{c.category}</span> : <span className="text-gray-400">—</span>}
                </td>
                <td className="px-6 py-4 text-sm text-gray-600">{c.instructor?.fullName || 'Unassigned'}</td>
                <td className="px-6 py-4">
                  <select
                    id={`assign-course-${c.courseId}`}
                    className="text-sm border border-gray-300 rounded-lg px-3 py-1.5 w-full max-w-xs"
                    defaultValue=""
                  >
                    <option value="">Select instructor...</option>
                    {instructors.map((inst) => (
                      <option key={inst.userId} value={inst.userId}>
                        {inst.fullName} ({inst.email})
                      </option>
                    ))}
                  </select>
                </td>
                <td className="px-6 py-4 text-right whitespace-nowrap">
                  <button
                    onClick={() => {
                      const select = document.querySelector(`#assign-course-${c.courseId}`);
                      if (select) handleCourseAssign(c.courseId, select.value);
                    }}
                    className="text-green-500 hover:text-green-700 p-2" title="Assign"
                  >
                    <UserCheck className="h-4 w-4" />
                  </button>
                  <button onClick={() => openCourseEdit(c)} className="text-blue-500 hover:text-blue-700 p-2" title="Edit">
                    <Pencil className="h-4 w-4" />
                  </button>
                  <button onClick={() => setConfirmDialog({ action: 'deleteCourse', title: 'Delete Course', message: 'Delete this course and all its content?', id: c.courseId })} className="text-red-500 hover:text-red-700 p-2" title="Delete">
                    <Trash2 className="h-4 w-4" />
                  </button>
                </td>
              </tr>
            ))}
            {courses.length === 0 && (
              <tr><td colSpan={6} className="text-center py-8 text-gray-500">No courses yet</td></tr>
            )}
          </tbody>
        </table>
      </div>

      {/* ─── Assessments Table ─────────────────────────────── */}
      <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-x-auto">
        <div className="px-6 py-4 border-b border-gray-100 flex items-center">
          <ShieldCheck className="h-5 w-5 text-green-500 mr-2" />
          <h2 className="text-lg font-semibold text-gray-900">Assessments</h2>
        </div>
        <table className="w-full min-w-[640px]">
          <thead className="bg-gray-50 border-b">
            <tr>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">ID</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Title</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Course</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Category</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Subtype</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Instructor</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Duration</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Status</th>
              <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Assign To</th>
              <th className="text-right px-6 py-3 text-xs font-medium text-gray-500 uppercase">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-100">
            {assessments.map((a) => (
              <tr key={a.assessmentId} className="hover:bg-gray-50">
                <td className="px-6 py-4 text-sm text-gray-500">{a.assessmentId}</td>
                <td className="px-6 py-4">
                  <span className="text-sm font-medium text-gray-900">{a.title}</span>
                  {a.description && <p className="text-xs text-gray-400 mt-0.5 truncate max-w-xs">{a.description}</p>}
                </td>
                <td className="px-6 py-4 text-sm text-gray-600">{a.course?.title || '—'}</td>
                <td className="px-6 py-4">
                  {a.category ? (
                    <span className="inline-flex px-2 py-1 text-xs font-medium bg-blue-50 text-blue-700 rounded-full">{a.category.name}</span>
                  ) : (
                    <span className="text-gray-400">—</span>
                  )}
                </td>
                <td className="px-6 py-4">
                  {a.type ? (
                    <span className="inline-flex px-2 py-1 text-xs font-medium bg-indigo-50 text-indigo-700 rounded-full">{a.type.name}</span>
                  ) : (
                    <span className="text-gray-400">—</span>
                  )}
                </td>
                <td className="px-6 py-4 text-sm text-gray-600">{a.instructor?.fullName || 'Unassigned'}</td>
                <td className="px-6 py-4 text-sm text-gray-600">{a.durationMinutes} min</td>
                <td className="px-6 py-4"><span className={getStatusBadge(a.status)}>{a.status}</span></td>
                <td className="px-6 py-4">
                  <select
                    id={`assign-assess-${a.assessmentId}`}
                    className="text-sm border border-gray-300 rounded-lg px-3 py-1.5 w-full max-w-xs"
                    defaultValue=""
                  >
                    <option value="">Select instructor...</option>
                    {instructors.map((inst) => (
                      <option key={inst.userId} value={inst.userId}>
                        {inst.fullName} ({inst.email})
                      </option>
                    ))}
                  </select>
                </td>
                <td className="px-6 py-4 text-right whitespace-nowrap">
                  <button
                    onClick={() => {
                      const select = document.querySelector(`#assign-assess-${a.assessmentId}`);
                      if (select) handleAssessAssign(a.assessmentId, select.value);
                    }}
                    className="text-green-500 hover:text-green-700 p-2" title="Assign"
                  >
                    <UserCheck className="h-4 w-4" />
                  </button>
                  <button onClick={() => openAssessEdit(a)} className="text-blue-500 hover:text-blue-700 p-2" title="Edit">
                    <Pencil className="h-4 w-4" />
                  </button>
                  <button onClick={() => setConfirmDialog({ action: 'deleteAssessment', title: 'Delete Assessment', message: 'Delete this assessment and all its data?', id: a.assessmentId })} className="text-red-500 hover:text-red-700 p-2" title="Delete">
                    <Trash2 className="h-4 w-4" />
                  </button>
                </td>
              </tr>
            ))}
            {assessments.length === 0 && (
              <tr><td colSpan={10} className="text-center py-8 text-gray-500">No assessments yet</td></tr>
            )}
          </tbody>
        </table>
      </div>

      {/* ─── Create / Edit Modal ───────────────────────────── */}
      {showModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40" onClick={() => setShowModal(false)}>
          <div className="bg-white rounded-xl shadow-xl w-full max-w-lg mx-4 p-6" onClick={(e) => e.stopPropagation()}>
            {modalType === 'course' ? (
              <>
                <h2 className="text-lg font-semibold text-gray-900 mb-4">{editing ? 'Edit Course' : 'Create Course'}</h2>
                <div className="space-y-4">
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Title *</label>
                    <input
                      value={courseForm.title} onChange={(e) => setCourseForm({ ...courseForm, title: e.target.value })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      placeholder="Course title"
                    />
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
                    <textarea
                      value={courseForm.description} onChange={(e) => setCourseForm({ ...courseForm, description: e.target.value })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      rows={3} placeholder="Course description"
                    />
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Category</label>
                    <input
                      value={courseForm.category} onChange={(e) => setCourseForm({ ...courseForm, category: e.target.value })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      placeholder="e.g. Programming, Database, Web"
                    />
                  </div>
                </div>
                <div className="flex justify-end gap-3 mt-6">
                  <button onClick={() => setShowModal(false)} className="px-4 py-2 text-sm text-gray-600 hover:bg-gray-100 rounded-lg">Cancel</button>
                  <button onClick={handleCourseSave} className="px-4 py-2 text-sm bg-indigo-600 text-white rounded-lg hover:bg-indigo-700">
                    {editing ? 'Update' : 'Create'}
                  </button>
                </div>
              </>
            ) : (
              <>
                <h2 className="text-lg font-semibold text-gray-900 mb-4">{editing ? 'Edit Assessment' : 'Create Assessment'}</h2>
                <div className="space-y-4">
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Title *</label>
                    <input
                      value={assessForm.title} onChange={(e) => setAssessForm({ ...assessForm, title: e.target.value })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      placeholder="Assessment title"
                    />
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
                    <textarea
                      value={assessForm.description} onChange={(e) => setAssessForm({ ...assessForm, description: e.target.value })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      rows={2} placeholder="Assessment description"
                    />
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Course *</label>
                    <select
                      value={assessForm.courseId} onChange={(e) => setAssessForm({ ...assessForm, courseId: e.target.value })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                    >
                      <option value="">Select course...</option>
                      {courses.map((c) => <option key={c.courseId} value={c.courseId}>{c.title}</option>)}
                    </select>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Category *</label>
                    <select
                      value={assessForm.categoryId}
                      onChange={(e) => {
                        const categoryId = e.target.value;
                        const typeStillValid = typesForCategory.some((t) => String(t.typeId) === assessForm.typeId);
                        setAssessForm((p) => ({
                          ...p,
                          categoryId,
                          typeId: typeStillValid ? p.typeId : '',
                        }));
                      }}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                    >
                      <option value="">Select category...</option>
                      {categories.map((c) => <option key={c.categoryId} value={c.categoryId}>{c.name}</option>)}
                    </select>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Subtype *</label>
                    <select
                      value={assessForm.typeId}
                      onChange={(e) => setAssessForm((p) => ({ ...p, typeId: e.target.value }))}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      disabled={!assessForm.categoryId}
                    >
                      <option value="">{assessForm.categoryId ? 'Select subtype...' : 'Select a category first'}</option>
                      {typesForCategory.map((t) => <option key={t.typeId} value={t.typeId}>{t.name}</option>)}
                    </select>
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Duration (min)</label>
                      <input type="number" min={15} value={assessForm.durationMinutes}
                        onChange={(e) => setAssessForm({ ...assessForm, durationMinutes: e.target.value })}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      />
                    </div>
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Slots</label>
                      <input type="number" min={1} value={assessForm.totalSlots}
                        onChange={(e) => setAssessForm({ ...assessForm, totalSlots: e.target.value })}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      />
                    </div>
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Scheduled</label>
                      <input type="datetime-local" value={assessForm.scheduledAt}
                        onChange={(e) => setAssessForm({ ...assessForm, scheduledAt: e.target.value })}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
                      />
                    </div>
                  </div>
                </div>
                <div className="flex justify-end gap-3 mt-6">
                  <button onClick={() => setShowModal(false)} className="px-4 py-2 text-sm text-gray-600 hover:bg-gray-100 rounded-lg">Cancel</button>
                  <button onClick={handleAssessSave} className="px-4 py-2 text-sm bg-indigo-600 text-white rounded-lg hover:bg-indigo-700">
                    {editing ? 'Update' : 'Create'}
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {/* ─── Confirmation Dialog ──────────────────────────── */}
      <ConfirmDialog
        isOpen={!!confirmDialog}
        onClose={() => setConfirmDialog(null)}
        onConfirm={async () => {
          const cd = confirmDialog;
          setConfirmDialog(null);
          if (cd.action === 'deleteCourse') await handleCourseDelete(cd.id);
          else if (cd.action === 'deleteAssessment') await handleAssessDelete(cd.id);
        }}
        title={confirmDialog?.title || 'Confirm'}
        message={confirmDialog?.message}
        confirmLabel="Delete"
        variant="danger"
      />
    </div>
  );
}
