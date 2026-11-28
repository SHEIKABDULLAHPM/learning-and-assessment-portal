import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Plus, Pencil, Trash2, ChevronDown, ChevronRight,
  Layers, BookOpen, Terminal, FileText, AlertCircle, CheckCircle2, Lock, SlidersHorizontal,
  ShieldAlert, RefreshCw, Clock
} from 'lucide-react';
import {
  getAssessmentSections,
  createAssessmentSection,
  updateAssessmentSection,
  deleteAssessmentSection,
  getEnabledAssessmentCategories,
  getEnabledAssessmentTypesByCategory,
} from './assessmentService';
import Button from '../../components/ui/Button';
import Modal from '../../components/ui/Modal';
import Badge from '../../components/ui/Badge';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import { toast } from 'react-hot-toast';

/**
 * SectionManager — manages assessment sections (CRUD, reorder, config).
 * Used by instructor/admin assessment management pages.
 */
// '' -> null (inherit) ; anything numeric -> Number. Keeps "blank means inherit"
// honest: an empty input must clear the override, not send 0.
const toNumberOrNull = (v) => {
  if (v === '' || v === null || v === undefined) return null;
  const n = Number(v);
  return Number.isNaN(n) ? null : n;
};

const toBoolOrNull = (v) => {
  if (v === '' || v === null || v === undefined) return null;
  return v === 'true' || v === true;
};

// The API returns a LocalDateTime without a zone ("2026-09-26T09:45:00"). Feeding that
// straight into <input type="datetime-local"> renders as invalid/empty in most browsers,
// so trim it to the "YYYY-MM-DDTHH:mm" the input actually wants.
const toLocalInput = (v) => {
  if (!v) return '';
  return String(v).slice(0, 16);
};

// One labelled control in the per-section settings grid. The hint keeps the
// "blank = inherit" rule visible next to every field instead of only in the header.
function Field({ label, hint, children }) {
  return (
    <div>
      <label className="block text-sm font-medium text-gray-700 mb-1">{label}</label>
      {children}
      {hint && <p className="mt-1 text-[11px] text-gray-500">{hint}</p>}
    </div>
  );
}

export default function SectionManager({ assessmentId, onUpdate }) {
  const queryClient = useQueryClient();
  const [expanded, setExpanded] = useState(true);
  const [modalOpen, setModalOpen] = useState(false);
  const [editingSection, setEditingSection] = useState(null);
  // Section settings use '' to mean "inherit the assessment value" (sent as null).
  // That is deliberately distinct from the structural fields above, where null means
  // "leave unchanged" on edit.
  const [form, setForm] = useState({
    title: '',
    description: '',
    categoryId: '',
    typeId: '',
    displayOrder: '',
    navigationMode: 'FREE',
    enabled: true,
    maxMarks: '',
    negativeMarking: '',
    questionsPerAttempt: '',
    timeLimitMinutes: '',
    passMarks: '',
    questionRandomizationEnabled: '',
    availableFrom: '',
    availableTo: '',
  });
  const [confirmDelete, setConfirmDelete] = useState(null);

  const asArray = (data) => (Array.isArray(data) ? data : []);

  // Fetch sections. Keep it fresh so a section created/edited in another tab or
  // session can never leave a stale per-section category/type behind on screen.
  const { data: rawSections, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['assessment-sections', assessmentId],
    queryFn: () => getAssessmentSections(assessmentId),
    enabled: !!assessmentId,
    staleTime: 0,
    refetchOnWindowFocus: true,
  });
  const sections = asArray(rawSections);

  // Fetch enabled categories for the form (instructor-accessible endpoint)
  const { data: rawCategories } = useQuery({
    queryKey: ['assessment-categories-enabled'],
    queryFn: getEnabledAssessmentCategories,
  });
  const categories = asArray(rawCategories);

  // Fetch types for the selected category
  const { data: rawTypes } = useQuery({
    queryKey: ['assessment-types', form.categoryId],
    queryFn: () => getEnabledAssessmentTypesByCategory(form.categoryId),
    enabled: !!form.categoryId,
  });
  const types = asArray(rawTypes);

  // Mutations
  const createMutation = useMutation({
    mutationFn: (data) => createAssessmentSection(assessmentId, data),
    onSuccess: () => {
      toast.success('Section created');
      setModalOpen(false);
      resetForm();
      queryClient.invalidateQueries({ queryKey: ['assessment-sections', assessmentId] });
      onUpdate?.();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create section'),
  });

  const updateMutation = useMutation({
    mutationFn: ({ sectionId, data }) => updateAssessmentSection(assessmentId, sectionId, data),
    onSuccess: () => {
      toast.success('Section updated');
      setModalOpen(false);
      setEditingSection(null);
      resetForm();
      queryClient.invalidateQueries({ queryKey: ['assessment-sections', assessmentId] });
      onUpdate?.();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update section'),
  });

  const deleteMutation = useMutation({
    mutationFn: (sectionId) => deleteAssessmentSection(assessmentId, sectionId),
    onSuccess: () => {
      toast.success('Section deleted');
      setConfirmDelete(null);
      queryClient.invalidateQueries({ queryKey: ['assessment-sections', assessmentId] });
      onUpdate?.();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete section'),
  });

  const resetForm = () => {
    setForm({
      title: '',
      description: '',
      categoryId: '',
      typeId: '',
      displayOrder: '',
      navigationMode: 'FREE',
      enabled: true,
      maxMarks: '',
      negativeMarking: '',
      questionsPerAttempt: '',
      timeLimitMinutes: '',
      passMarks: '',
      questionRandomizationEnabled: '',
      availableFrom: '',
      availableTo: '',
    });
  };

  const openCreateModal = () => {
    setEditingSection(null);
    resetForm();
    setForm({ ...form, displayOrder: String(sections.length + 1) });
    setModalOpen(true);
  };

  const openEditModal = (section) => {
    setEditingSection(section);
    setForm({
      title: section.title || '',
      description: section.description || '',
      categoryId: section.category?.id || section.category?.categoryId || '',
      typeId: section.type?.id || section.type?.typeId || '',
      displayOrder: String(section.displayOrder || ''),
      navigationMode: section.navigationMode || 'FREE',
      enabled: section.enabled ?? true,
      maxMarks: section.maxMarks ?? '',
      negativeMarking: section.negativeMarking ?? '',
      questionsPerAttempt: section.questionsPerAttempt ?? '',
      timeLimitMinutes: section.timeLimitMinutes ?? '',
      passMarks: section.passMarks ?? '',
      questionRandomizationEnabled:
        section.questionRandomizationEnabled == null ? '' : String(section.questionRandomizationEnabled),
      availableFrom: toLocalInput(section.availableFrom),
      availableTo: toLocalInput(section.availableTo),
    });
    setModalOpen(true);
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    const data = {
      title: form.title,
      description: form.description || null,
      categoryId: form.categoryId ? Number(form.categoryId) : null,
      typeId: form.typeId ? Number(form.typeId) : null,
      displayOrder: form.displayOrder ? Number(form.displayOrder) : null,
      navigationMode: form.navigationMode,
      enabled: form.enabled,
      // '' means inherit -> null. A number is an override for THIS section only.
      maxMarks: toNumberOrNull(form.maxMarks),
      negativeMarking: toNumberOrNull(form.negativeMarking),
      questionsPerAttempt: toNumberOrNull(form.questionsPerAttempt),
      timeLimitMinutes: toNumberOrNull(form.timeLimitMinutes),
      passMarks: toNumberOrNull(form.passMarks),
      questionRandomizationEnabled: toBoolOrNull(form.questionRandomizationEnabled),
      availableFrom: form.availableFrom || null,
      availableTo: form.availableTo || null,
    };

    if (editingSection) {
      updateMutation.mutate({ sectionId: editingSection.sectionId, data });
    } else {
      createMutation.mutate(data);
    }
  };

  const inputCls =
    'w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30';

  const getCategoryIcon = (section) => {
    const catName = (section.category?.name || '').toLowerCase();
    const typeName = (section.type?.name || '').toLowerCase();
    if (catName.includes('coding') || typeName.includes('coding')) return Terminal;
    if (catName.includes('mcq') || typeName.includes('mcq') || typeName.includes('objective')) return FileText;
    return Layers;
  };

  // A 403/404 must never reach the empty state below: with no error branch the
  // failed query simply looks like zero sections, which tells a non-owner the
  // opposite of the truth ("you have no sections here" instead of "you may not
  // view this assessment") and hides a real authorization denial.
  if (isError) {
    const status = error?.response?.status;
    return (
      <div className="rounded-2xl border border-red-200 bg-red-50 p-5">
        <div className="flex items-start gap-3">
          <ShieldAlert className="h-5 w-5 text-red-600 shrink-0 mt-0.5" />
          <div className="min-w-0 flex-1">
            <p className="text-sm font-semibold text-red-900">
              {status === 403
                ? 'You do not have access to these sections'
                : status === 404
                  ? 'This assessment no longer exists'
                  : 'Could not load sections'}
            </p>
            <p className="text-sm text-red-800 mt-1">
              {error?.response?.data?.message
                || 'You may not own this assessment, or it has been removed.'}
            </p>
            <Button variant="secondary" size="sm" className="mt-3" onClick={() => refetch()}>
              <RefreshCw className="h-3.5 w-3.5" /> Retry
            </Button>
          </div>
        </div>
      </div>
    );
  }

  if (sections.length === 0 && !isLoading) {
    return (
      <div className="bg-gray-50 border border-gray-200 rounded-xl p-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2 text-sm text-gray-500">
            <Layers className="h-4 w-4" />
            <span>No sections configured. A default section will be created automatically.</span>
          </div>
          <Button variant="secondary" size="sm" onClick={openCreateModal}>
            <Plus className="h-3.5 w-3.5" /> Add Section
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className="bg-white border border-gray-200 rounded-2xl shadow-sm overflow-hidden">
      {/* Header */}
      <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between gap-3">
        <button
          onClick={() => setExpanded(!expanded)}
          className="flex items-center gap-2 text-base font-semibold text-gray-900 hover:text-indigo-600 transition-colors group"
        >
          <Layers className="h-5 w-5 text-indigo-500" />
          Assessment Sections
          <span className="text-xs font-medium text-gray-400 bg-gray-100 rounded-full px-2 py-0.5">
            {sections.length}
          </span>
          {expanded
            ? <ChevronDown className="h-4 w-4 text-gray-400 group-hover:text-indigo-500 transition-colors" />
            : <ChevronRight className="h-4 w-4 text-gray-400 group-hover:text-indigo-500 transition-colors" />}
        </button>
        <div className="flex items-center gap-2 shrink-0">
          {sections.some((s) => s.timeLimitMinutes != null) && (
            <span className="hidden sm:inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold bg-purple-50 text-purple-700 border border-purple-200">
              <Clock className="h-3.5 w-3.5" />
              Allocated: {sections.reduce((acc, s) => acc + (s.timeLimitMinutes || 0), 0)} min
            </span>
          )}
          <Button variant="secondary" size="sm" onClick={(e) => { e.stopPropagation(); openCreateModal(); }}>
            <Plus className="h-3.5 w-3.5" /> Add Section
          </Button>
        </div>
      </div>

      {/* Sections List */}
      {expanded && (
        <div className="divide-y divide-gray-100">
          {sections.map((section) => {
            const Icon = getCategoryIcon(section);
            return (
              <div key={section.sectionId} className="flex items-center gap-3 px-6 py-3.5 hover:bg-gray-50/60 transition-colors">
                {/* The order is set with "Display Order" in the section editor. A drag
                    handle was shown here but the reorder endpoint takes no client-supplied
                    order (it only re-compacts display_order to 1..n), so dragging could never
                    do anything — it looked interactive while being inert. */}
                <span
                  className="text-xs font-semibold text-gray-400 w-8 text-center shrink-0"
                  title={`Display order ${section.displayOrder} — change it with Edit`}
                >
                  {section.displayOrder}
                </span>
                <Icon className="h-4 w-4 text-indigo-500 shrink-0" />
                <div className="flex-1 min-w-0">
                  <span className="text-sm font-medium text-gray-900">{section.title}</span>
                  {section.description && (
                    <p className="text-xs text-gray-500 truncate mt-0.5">{section.description}</p>
                  )}
                </div>
                {section.category && (
                  <Badge variant="indigo" className="text-xs shrink-0">{section.category.name}</Badge>
                )}
                {section.type && (
                  <Badge variant="blue" className="text-xs shrink-0">{section.type.name}</Badge>
                )}
                <Badge variant={section.navigationMode === 'SEQUENTIAL' ? 'amber' : 'green'} className="text-xs shrink-0">
                  {section.navigationMode === 'SEQUENTIAL' ? 'Sequential' : 'Free Nav'}
                </Badge>
                {section.timeLimitMinutes != null ? (
                  <span className="px-2 py-0.5 text-xs font-semibold rounded-md bg-purple-50 text-purple-700 border border-purple-200 flex items-center gap-1 shrink-0">
                    <Clock className="h-3 w-3" /> {section.timeLimitMinutes} min
                  </span>
                ) : (
                  <span className="text-[11px] text-gray-400 italic shrink-0">Inherited</span>
                )}
                {!section.enabled && <Badge variant="gray" className="text-xs shrink-0">Disabled</Badge>}
                <div className="flex items-center gap-1.5 shrink-0">
                  <Button variant="secondary" size="sm" onClick={() => openEditModal(section)}>
                    <Pencil className="h-3 w-3" />
                  </Button>
                  <Button variant="danger" size="sm" onClick={() => setConfirmDelete(section)}>
                    <Trash2 className="h-3 w-3" />
                  </Button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Create/Edit Modal */}
      <Modal
        isOpen={modalOpen}
        onClose={() => { setModalOpen(false); setEditingSection(null); resetForm(); }}
        title={editingSection ? 'Edit Section' : 'New Section'}
        subtitle="Configure the assessment section properties."
        size="md"
        icon={Layers}
      >
        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Section Title *</label>
            <input
              required
              value={form.title}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
              placeholder="e.g., Coding Section 1"
              className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
            <textarea
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
              rows={2}
              className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
            />
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Category</label>
              <select
                value={form.categoryId}
                onChange={(e) => setForm({ ...form, categoryId: e.target.value, typeId: '' })}
                className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm"
              >
                <option value="">None</option>
                {categories.map((c) => (
                  <option key={c.categoryId} value={c.categoryId}>{c.name}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Type</label>
              <select
                value={form.typeId}
                onChange={(e) => setForm({ ...form, typeId: e.target.value })}
                disabled={!form.categoryId}
                className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm disabled:bg-gray-50"
              >
                <option value="">{form.categoryId ? 'None' : 'Select category first'}</option>
                {types.map((t) => (
                  <option key={t.typeId} value={t.typeId}>{t.name}</option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Display Order</label>
              <input
                type="number"
                min="1"
                value={form.displayOrder}
                onChange={(e) => setForm({ ...form, displayOrder: e.target.value })}
                className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Navigation</label>
              <select
                value={form.navigationMode}
                onChange={(e) => setForm({ ...form, navigationMode: e.target.value })}
                className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm"
              >
                <option value="FREE">Free Navigation</option>
                <option value="SEQUENTIAL">Sequential (locked until previous complete)</option>
              </select>
            </div>
          </div>

          {/* ---- Per-section settings (V069) ----
              Every field is an OPTIONAL override. Blank inherits the assessment-level
              value, so a section that is not configured behaves exactly as before. */}
          <div className="rounded-xl border border-indigo-100 bg-indigo-50/40 p-4 space-y-4">
            <div className="flex items-start gap-2">
              <SlidersHorizontal className="h-4 w-4 text-indigo-600 mt-0.5 shrink-0" />
              <p className="text-xs text-indigo-900/80">
                Override the assessment settings for <span className="font-semibold">this section only</span>.
                Leave a field blank to inherit the assessment value.
              </p>
            </div>

            <div className="grid grid-cols-2 gap-4">
              <Field label="Max Marks" hint="Total marks for this section">
                <input
                  type="number" min="0" step="0.5"
                  value={form.maxMarks}
                  onChange={(e) => setForm({ ...form, maxMarks: e.target.value })}
                  placeholder="Inherit"
                  className={inputCls}
                />
              </Field>
              <Field label="Pass Marks (%)" hint="Percentage needed to pass this section">
                <input
                  type="number" min="0" max="100" step="0.5"
                  value={form.passMarks}
                  onChange={(e) => setForm({ ...form, passMarks: e.target.value })}
                  placeholder="Inherit"
                  className={inputCls}
                />
              </Field>
              <Field label="Questions per Attempt" hint="Drawn from this section's bank">
                <input
                  type="number" min="1" step="1"
                  value={form.questionsPerAttempt}
                  onChange={(e) => setForm({ ...form, questionsPerAttempt: e.target.value })}
                  placeholder="Inherit (all)"
                  className={inputCls}
                />
              </Field>
              <Field label="Negative Marking (%)" hint="Penalty for a wrong answer">
                <input
                  type="number" min="0" max="100" step="0.5"
                  value={form.negativeMarking}
                  onChange={(e) => setForm({ ...form, negativeMarking: e.target.value })}
                  placeholder="Inherit"
                  className={inputCls}
                />
              </Field>
              <Field label="Time Limit (minutes)" hint="Enforced per attempt; blank inherits the exam duration">
                <input
                  type="number" min="1" step="1"
                  value={form.timeLimitMinutes}
                  onChange={(e) => setForm({ ...form, timeLimitMinutes: e.target.value })}
                  placeholder="Inherit"
                  className={inputCls}
                />
              </Field>
              <Field label="Question Randomization" hint="Shuffle order for this section">
                <select
                  value={form.questionRandomizationEnabled}
                  onChange={(e) => setForm({ ...form, questionRandomizationEnabled: e.target.value })}
                  className={inputCls}
                >
                  <option value="">Inherit</option>
                  <option value="true">On</option>
                  <option value="false">Off</option>
                </select>
              </Field>
              <Field label="Available From" hint="Section opens at this time">
                <input
                  type="datetime-local"
                  value={form.availableFrom}
                  onChange={(e) => setForm({ ...form, availableFrom: e.target.value })}
                  className={inputCls}
                />
              </Field>
              <Field label="Available To" hint="Section closes at this time">
                <input
                  type="datetime-local"
                  value={form.availableTo}
                  onChange={(e) => setForm({ ...form, availableTo: e.target.value })}
                  className={inputCls}
                />
              </Field>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <input
              type="checkbox"
              id="sectionEnabled"
              checked={form.enabled}
              onChange={(e) => setForm({ ...form, enabled: e.target.checked })}
              className="rounded border-gray-300 text-indigo-600 focus:ring-indigo-500"
            />
            <label htmlFor="sectionEnabled" className="text-sm text-gray-700">Enabled</label>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" type="button" onClick={() => { setModalOpen(false); setEditingSection(null); resetForm(); }}>
              Cancel
            </Button>
            <Button
              variant="primary"
              type="submit"
              loading={editingSection ? updateMutation.isPending : createMutation.isPending}
            >
              {editingSection ? 'Save Changes' : 'Create Section'}
            </Button>
          </div>
        </form>
      </Modal>

      {/* Delete Confirmation */}
      {confirmDelete && (
        <ConfirmDialog
          isOpen
          title="Delete Section"
          message={`Delete section "${confirmDelete.title}"? Questions in this section will be detached (not deleted).`}
          onClose={() => setConfirmDelete(null)}
          onConfirm={() => deleteMutation.mutate(confirmDelete.sectionId)}
        />
      )}
    </div>
  );
}
