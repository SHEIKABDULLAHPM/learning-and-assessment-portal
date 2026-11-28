import { useState, useMemo } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import { Plus, Pencil, Trash2, Loader2, Layers, Tag, ChevronDown, UserCheck, Shield, Check } from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import Modal from '../../components/ui/Modal';
import {
  getAssessmentCategories,
  createAssessmentCategory,
  updateAssessmentCategory,
  deleteAssessmentCategory,
  getAssessmentCategoryDeleteImpact,
  createAssessmentType,
  updateAssessmentType,
  deleteAssessmentType,
  getInstructorsWithAssignedTypes,
  updateInstructorAssignedTypes,
} from '../../features/assessment/assessmentService';

export default function AssessmentCategoriesPage() {
  const queryClient = useQueryClient();
  const [confirmDialog, setConfirmDialog] = useState(null);
  const [catModal, setCatModal] = useState(null);
  const [typeModal, setTypeModal] = useState(null);
  const [expandedCats, setExpandedCats] = useState(new Set());

  // Instructor permissions modal state
  const [assignModalOpen, setAssignModalOpen] = useState(false);
  const [selectedInstructor, setSelectedInstructor] = useState(null);
  const [assignedTypeIds, setAssignedTypeIds] = useState([]);
  const [saving, setSaving] = useState(false);

  // ADM-13: delete-impact preview state. Declared with the other hooks — every hook must
  // run on every render, including the render that early-returns on `isLoading`.
  const [deleteImpact, setDeleteImpact] = useState(null);
  const [impactLoading, setImpactLoading] = useState(false);

  const { data: categories = [], isLoading } = useQuery({
    queryKey: ['admin-categories'],
    queryFn: getAssessmentCategories,
  });

  const { data: instructors = [], refetch: refetchInstructors } = useQuery({
    queryKey: ['admin-instructors-assigned-types'],
    queryFn: getInstructorsWithAssignedTypes,
    enabled: assignModalOpen,
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['admin-categories'] });
    queryClient.invalidateQueries({ queryKey: ['admin-types-by-category'] });
  };

  const catMutation = useMutation({
    mutationFn: (data) => (data.id ? updateAssessmentCategory(data.id, data) : createAssessmentCategory(data)),
    onSuccess: () => { toast.success('Category saved'); setCatModal(null); invalidate(); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save category'),
  });

  const typeMutation = useMutation({
    mutationFn: (data) => (data.id ? updateAssessmentType(data.id, data) : createAssessmentType(data.categoryId, data)),
    onSuccess: () => { toast.success('Type saved'); setTypeModal(null); invalidate(); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save type'),
  });

  const catDeleteMutation = useMutation({
    // ADM-13: the backend only performs the delete with an explicit confirm=true.
    mutationFn: ({ id }) => deleteAssessmentCategory(id, true),
    onSuccess: () => { toast.success('Category deleted'); invalidate(); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete category', { duration: 8000 }),
  });

  const typeDeleteMutation = useMutation({
    mutationFn: deleteAssessmentType,
    onSuccess: () => { toast.success('Type deleted'); invalidate(); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete type'),
  });

  // Compute all available types across all categories (for the assignment modal)
  const allTypes = useMemo(() => {
    return categories.flatMap(cat => (cat.types || []).map(t => ({ ...t, categoryName: cat.name, categoryId: cat.categoryId })));
  }, [categories]);

  // Group types by category for the assignment modal
  const typesByCategory = useMemo(() => {
    const grouped = {};
    for (const cat of categories) {
      if (cat.types && cat.types.length > 0) {
        grouped[cat.categoryId] = { name: cat.name, types: cat.types };
      }
    }
    return grouped;
  }, [categories]);

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-20">
        <Loader2 className="h-8 w-8 animate-spin text-gray-400" />
      </div>
    );
  }

  const toggleExpand = (catId) => {
    setExpandedCats(prev => {
      const next = new Set(prev);
      if (next.has(catId)) next.delete(catId);
      else next.add(catId);
      return next;
    });
  };

  const handleSavePermissions = async () => {
    if (!selectedInstructor) return;
    setSaving(true);
    try {
      await updateInstructorAssignedTypes(selectedInstructor.userId, assignedTypeIds);
      toast.success(`Updated permissions for ${selectedInstructor.fullName}`);
      refetchInstructors();
      setAssignModalOpen(false);
      setSelectedInstructor(null);
    } catch (err) {
      const msg = err.response?.data?.message || err.message || 'Failed to update instructor permissions';
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const toggleType = (typeId) => {
    setAssignedTypeIds(prev =>
      prev.includes(typeId) ? prev.filter(id => id !== typeId) : [...prev, typeId]
    );
  };

  const toggleCategory = (cat) => {
    const catTypeIds = (cat.types || []).map(t => t.typeId);
    const allSelected = catTypeIds.every(id => assignedTypeIds.includes(id));
    if (allSelected) {
      setAssignedTypeIds(prev => prev.filter(id => !catTypeIds.includes(id)));
    } else {
      setAssignedTypeIds(prev => [...new Set([...prev, ...catTypeIds])]);
    }
  };

  const areAllSelected = allTypes.length > 0 && allTypes.every(t => assignedTypeIds.includes(t.typeId));

  // ADM-13: deleting a category is not a local change — its types go with it, every
  // instructor assignment to those types is dropped, and every assessment that used the
  // category or one of its types is detached (silently moving that paper back to the
  // generic/untyped behaviour). The impact is read before the dialog opens so the
  // operator confirms against real numbers, not a bare "are you sure?".
  const openCategoryDelete = async (cat) => {
    setConfirmDialog({ kind: 'category', id: cat.categoryId, name: cat.name });
    setDeleteImpact(null);
    setImpactLoading(true);
    try {
      setDeleteImpact(await getAssessmentCategoryDeleteImpact(cat.categoryId));
    } catch (err) {
      // Non-fatal: the delete endpoint repeats the impact inside its 409 if this
      // preview could not be read, so the dialog is still safe to use.
      toast.error(err.response?.data?.message || 'Could not load the delete impact');
    } finally {
      setImpactLoading(false);
    }
  };

  const closeConfirm = () => {
    setConfirmDialog(null);
    setDeleteImpact(null);
  };

  return (
    <div>
      <PageHeader
        title="Assessment Categories"
        subtitle="Define assessment categories and the types instructors can select per assessment"
        variant="hero"
        eyebrow="Assessment Configuration"
        icon={Layers}
        actions={
          <>
            <Button variant="secondary" onClick={() => setAssignModalOpen(true)}>
              <UserCheck className="h-4 w-4" /> Assign to Instructors
            </Button>
            <Button onClick={() => setCatModal({ name: '', description: '', enabled: true, displayOrder: 0 })}>
              <Plus className="h-4 w-4" /> New Category
            </Button>
          </>
        }
      />


      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
        {categories.map((cat) => {
          const catTypes = Array.isArray(cat.types) ? cat.types : [];
          const isExpanded = expandedCats.has(cat.categoryId);
          const visibleTypes = isExpanded ? catTypes : catTypes.slice(0, 4);
          return (
            <div key={cat.categoryId} className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden flex flex-col">
              {/* Category Header */}
              <div className="p-5 pb-3">
                <div className="flex items-start justify-between gap-2 mb-3">
                  <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0">
                    <Layers className="h-5 w-5 text-indigo-500" />
                  </div>
                  {!cat.enabled && (
                    <span className="text-[11px] px-2 py-0.5 rounded-full bg-amber-100 text-amber-700 font-medium">Disabled</span>
                  )}
                </div>
                <h3 className="text-sm font-semibold text-gray-800 line-clamp-1">{cat.name}</h3>
                {cat.description && <p className="text-xs text-gray-500 mt-1 line-clamp-2">{cat.description}</p>}
                <p className="text-xs text-gray-400 mt-2 flex items-center gap-1">
                  <Tag className="h-3 w-3" /> {catTypes.length} type{catTypes.length !== 1 ? 's' : ''}
                </p>
              </div>

              {/* Types List */}
              <div className="px-5 pb-3 flex-1">
                {catTypes.length === 0 ? (
                  <p className="text-xs text-gray-400">No types defined yet.</p>
                ) : (
                  <div className="space-y-1.5">
                    {visibleTypes.map((t) => (
                      <div key={t.typeId} className="flex items-center justify-between gap-2 rounded-lg border border-gray-100 bg-slate-50/70 px-2.5 py-1.5">
                        <div className="min-w-0">
                          <span className="text-xs font-medium text-gray-800">{t.name}</span>
                          {!t.enabled && (
                            <span className="ml-1.5 text-[10px] px-1.5 py-0.5 rounded-full bg-amber-100 text-amber-700">Disabled</span>
                          )}
                        </div>
                        <div className="flex items-center shrink-0">
                          <button
                            type="button"
                            className="p-1 text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 rounded-md"
                            onClick={() => setTypeModal({ categoryId: cat.categoryId, id: t.typeId, name: t.name, description: t.description, enabled: t.enabled, displayOrder: t.displayOrder, configJson: t.configJson, allowedCompilers: t.allowedCompilers || '' })}
                            title="Edit type"
                          >
                            <Pencil className="h-3.5 w-3.5" />
                          </button>
                          <button
                            type="button"
                            className="p-1 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-md"
                            onClick={() => setConfirmDialog({ kind: 'type', id: t.typeId, name: t.name })}
                            title="Delete type"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                    ))}
                    {catTypes.length > 4 && (
                      <button
                        type="button"
                        onClick={() => toggleExpand(cat.categoryId)}
                        className="w-full text-xs font-medium text-indigo-600 hover:text-indigo-700 py-1 flex items-center justify-center gap-1"
                      >
                        {isExpanded ? (
                          <><ChevronDown className="h-3 w-3" /> Show fewer</>
                        ) : (
                          <>+{catTypes.length - 4} more</>
                        )}
                      </button>
                    )}
                  </div>
                )}
              </div>

              {/* Footer Actions */}
              <div className="mt-auto border-t border-gray-100 px-4 py-2.5 flex items-center justify-between gap-2 bg-gray-50/40">
                <Button variant="secondary" size="xs" onClick={() => setTypeModal({ categoryId: cat.categoryId, name: '', description: '', enabled: true, displayOrder: 0, allowedCompilers: '' })}>
                  <Plus className="h-3.5 w-3.5" /> Add Type
                </Button>
                <div className="flex items-center gap-1">
                  <button
                    type="button"
                    className="p-2 text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 rounded-lg"
                    onClick={() => setCatModal({ id: cat.categoryId, name: cat.name, description: cat.description, enabled: cat.enabled, displayOrder: cat.displayOrder })}
                    title="Edit category"
                  >
                    <Pencil className="h-4 w-4" />
                  </button>
                  <button
                    type="button"
                    className="p-2 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-lg"
                    onClick={() => openCategoryDelete(cat)}
                    title="Delete category"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              </div>
            </div>
          );
        })}

        {categories.length === 0 && (
          <div className="text-center py-20 bg-white rounded-xl border-2 border-dashed border-gray-200 sm:col-span-2 xl:col-span-3">
            <Layers className="h-10 w-10 mx-auto text-gray-300 mb-3" />
            <p className="text-gray-500">No categories defined yet.</p>
          </div>
        )}
      </div>

      {/* Category modal */}
      <Modal isOpen={!!catModal} onClose={() => setCatModal(null)} title={catModal?.id ? 'Edit Category' : 'New Category'}>
        {catModal && (
          <div className="space-y-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Name</label>
              <input
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                value={catModal.name}
                onChange={(e) => setCatModal({ ...catModal, name: e.target.value })}
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
              <textarea
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                rows={2}
                value={catModal.description}
                onChange={(e) => setCatModal({ ...catModal, description: e.target.value })}
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Display Order</label>
              <input
                type="number"
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                value={catModal.displayOrder}
                onChange={(e) => setCatModal({ ...catModal, displayOrder: Number(e.target.value) })}
              />
            </div>
            <label className="flex items-center">
              <input
                type="checkbox"
                checked={catModal.enabled}
                onChange={(e) => setCatModal({ ...catModal, enabled: e.target.checked })}
                className="h-4 w-4 text-indigo-600 rounded border-gray-300"
              />
              <span className="ml-2 text-sm text-gray-700">Enabled</span>
            </label>
            <div className="pt-2 flex justify-end">
              <Button onClick={() => catMutation.mutate(catModal)} disabled={catMutation.isPending}>
                {catMutation.isPending && <Loader2 className="h-4 w-4 mr-2 animate-spin" />}
                Save Category
              </Button>
            </div>
          </div>
        )}
      </Modal>

      {/* Type modal */}
      <Modal isOpen={!!typeModal} onClose={() => setTypeModal(null)} title={typeModal?.id ? 'Edit Type' : 'Add Type'}>
        {typeModal && (
          <div className="space-y-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Name</label>
              <input
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                value={typeModal.name}
                onChange={(e) => setTypeModal({ ...typeModal, name: e.target.value })}
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
              <textarea
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                rows={2}
                value={typeModal.description}
                onChange={(e) => setTypeModal({ ...typeModal, description: e.target.value })}
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Display Order</label>
              <input
                type="number"
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                value={typeModal.displayOrder}
                onChange={(e) => setTypeModal({ ...typeModal, displayOrder: Number(e.target.value) })}
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Config JSON</label>
              <textarea
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                rows={2}
                value={typeModal.configJson || ''}
                onChange={(e) => setTypeModal({ ...typeModal, configJson: e.target.value })}
                placeholder="Optional JSON configuration"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Allowed Compilers</label>
              <input
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
                value={typeModal.allowedCompilers || ''}
                onChange={(e) => setTypeModal({ ...typeModal, allowedCompilers: e.target.value })}
                placeholder="e.g. java,python3,cpp (blank = all supported compilers)"
              />
              <p className="mt-1 text-xs text-gray-500">
                Comma-separated compiler IDs instructors may select for this type. Leave blank to allow all.
              </p>
            </div>
            <label className="flex items-center">
              <input
                type="checkbox"
                checked={typeModal.enabled}
                onChange={(e) => setTypeModal({ ...typeModal, enabled: e.target.checked })}
                className="h-4 w-4 text-indigo-600 rounded border-gray-300"
              />
              <span className="ml-2 text-sm text-gray-700">Enabled</span>
            </label>
            <div className="pt-2 flex justify-end">
              <Button onClick={() => typeMutation.mutate(typeModal)} disabled={typeMutation.isPending}>
                {typeMutation.isPending && <Loader2 className="h-4 w-4 mr-2 animate-spin" />}
                Save Type
              </Button>
            </div>
          </div>
        )}
      </Modal>

      <ConfirmDialog
        isOpen={!!confirmDialog}
        onClose={closeConfirm}
        onConfirm={() => {
          if (confirmDialog.kind === 'category') catDeleteMutation.mutate({ id: confirmDialog.id });
          else typeDeleteMutation.mutate(confirmDialog.id);
          closeConfirm();
        }}
        title={`Delete ${confirmDialog?.kind === 'category' ? 'Category' : 'Type'}`}
        message={
          confirmDialog?.kind === 'category' ? (
            <div className="space-y-2">
              <p>
                Deleting <span className="font-medium text-gray-900">&ldquo;{confirmDialog?.name}&rdquo;</span> also
                removes everything attached to it:
              </p>
              {impactLoading && <p className="text-sm text-gray-500">Checking what will be affected…</p>}
              {!impactLoading && deleteImpact && (
                <ul className="text-sm space-y-1 rounded-lg border border-gray-200 bg-gray-50 p-3">
                  <li><span className="font-medium text-gray-900">{deleteImpact.typesDeleted}</span> type(s) deleted</li>
                  <li><span className="font-medium text-gray-900">{deleteImpact.assessmentsDetached}</span> assessment(s) detached from their category/type</li>
                  <li><span className="font-medium text-gray-900">{deleteImpact.instructorAssignmentsDropped}</span> instructor type assignment(s) dropped</li>
                </ul>
              )}
              {!impactLoading && !deleteImpact && (
                <p className="text-sm text-amber-700">The impact could not be loaded — the server will state it if the delete is refused.</p>
              )}
              <p className="text-sm text-gray-500">This cannot be undone.</p>
            </div>
          ) : (
            `Are you sure you want to delete "${confirmDialog?.name}"?`
          )
        }
        confirmLabel="Delete"
        variant="danger"
      />

      {/* ── Instructor Category & Subtype Assignment Modal ── */}
      <Modal
        isOpen={assignModalOpen}
        onClose={() => { setAssignModalOpen(false); setSelectedInstructor(null); }}
        title="Assign Categories & Subtypes to Instructors"
      >
        <div className="space-y-5">
          {/* Instructor selector */}
          <div>
            <label className="block text-xs font-semibold uppercase tracking-wider text-gray-600 mb-1.5">
              Select Instructor
            </label>
            <select
              className="w-full border border-gray-300 rounded-lg px-3 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/30 bg-white"
              value={selectedInstructor?.userId || ''}
              onChange={(e) => {
                const inst = instructors.find(i => i.userId === Number(e.target.value));
                setSelectedInstructor(inst || null);
                setAssignedTypeIds(inst?.assignedTypeIds || []);
              }}
            >
              <option value="">— Choose an instructor —</option>
              {instructors.map((inst) => (
                <option key={inst.userId} value={inst.userId}>
                  {inst.fullName} ({inst.email}) — {inst.assignedTypeIds?.length ? `${inst.assignedTypeIds.length} type(s) assigned` : 'No types assigned'}
                </option>
              ))}
            </select>
          </div>

          {/* Assignment panel — only visible after selecting an instructor */}
          {selectedInstructor && (
            <div className="border-t border-gray-200 pt-4 space-y-4">
              {/* Header with summary + controls */}
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Shield className="h-4 w-4 text-indigo-600" />
                  <h3 className="text-sm font-semibold text-gray-900">
                    Permitted Subtypes
                  </h3>
                  <span className="text-xs text-gray-400 bg-gray-100 px-2 py-0.5 rounded-full">
                    {assignedTypeIds.length} of {allTypes.length} selected
                  </span>
                </div>
                <button
                  type="button"
                  onClick={() => setAssignedTypeIds(areAllSelected ? [] : allTypes.map(t => t.typeId))}
                  className="text-xs text-indigo-600 hover:text-indigo-800 font-medium underline underline-offset-2"
                >
                  {areAllSelected ? 'Clear All' : 'Select All'}
                </button>
              </div>

              {/* Category → Type tree */}
              <div className="max-h-72 overflow-y-auto space-y-3 pr-1 border border-gray-100 rounded-lg p-3 bg-gray-50/50">
                {Object.keys(typesByCategory).length === 0 ? (
                  <p className="text-sm text-gray-400 text-center py-4">
                    No categories with types defined yet.
                  </p>
                ) : (
                  Object.entries(typesByCategory).map(([catId, cat]) => {
                    const catTypeIds = cat.types.map(t => t.typeId);
                    const selectedCount = catTypeIds.filter(id => assignedTypeIds.includes(id)).length;
                    const allCatSelected = selectedCount === catTypeIds.length;
                    const someCatSelected = selectedCount > 0 && !allCatSelected;

                    return (
                      <div key={catId} className="bg-white border border-gray-200 rounded-lg overflow-hidden">
                        {/* Category header — click to toggle all types in category */}
                        <button
                          type="button"
                          onClick={() => toggleCategory(cat)}
                          className="w-full flex items-center justify-between px-3 py-2 hover:bg-gray-50 transition-colors"
                        >
                          <div className="flex items-center gap-2">
                            <div className={`w-4 h-4 rounded border-2 flex items-center justify-center transition-colors ${
                              allCatSelected
                                ? 'bg-indigo-600 border-indigo-600'
                                : someCatSelected
                                  ? 'bg-indigo-200 border-indigo-400'
                                  : 'border-gray-300 bg-white'
                            }`}>
                              {allCatSelected && <Check className="w-3 h-3 text-white" />}
                              {someCatSelected && <div className="w-2 h-0.5 bg-indigo-600 rounded" />}
                            </div>
                            <Layers className="h-3.5 w-3.5 text-indigo-500" />
                            <span className="text-sm font-medium text-gray-800">{cat.name}</span>
                          </div>
                          <span className="text-xs text-gray-400">
                            {selectedCount}/{catTypeIds.length}
                          </span>
                        </button>

                        {/* Types grid */}
                        <div className="border-t border-gray-100 px-3 py-2 grid grid-cols-2 gap-x-4 gap-y-1.5">
                          {cat.types.map((t) => {
                            const isChecked = assignedTypeIds.includes(t.typeId);
                            return (
                              <label
                                key={t.typeId}
                                className="flex items-center gap-2 text-xs text-gray-700 cursor-pointer py-1 px-1 rounded hover:bg-gray-50 transition-colors"
                              >
                                <input
                                  type="checkbox"
                                  checked={isChecked}
                                  onChange={() => toggleType(t.typeId)}
                                  className="rounded text-indigo-600 border-gray-300 focus:ring-indigo-500 h-3.5 w-3.5"
                                />
                                <span className={isChecked ? 'font-medium text-gray-900' : ''}>{t.name}</span>
                                {!t.enabled && (
                                  <span className="text-[10px] px-1.5 py-0 rounded bg-amber-100 text-amber-600">Off</span>
                                )}
                              </label>
                            );
                          })}
                        </div>
                      </div>
                    );
                  })
                )}
              </div>

              {/* Action buttons */}
              <div className="flex items-center justify-between pt-2 border-t border-gray-100">
                <p className="text-xs text-gray-400">
                  {assignedTypeIds.length === 0
                    ? 'No types selected — instructor will have no assessment access.'
                    : `Instructor will be able to create assessments for ${assignedTypeIds.length} type(s).`}
                </p>
                <div className="flex gap-2">
                  <Button
                    variant="secondary"
                    onClick={() => { setAssignModalOpen(false); setSelectedInstructor(null); }}
                    disabled={saving}
                  >
                    Cancel
                  </Button>
                  <Button onClick={handleSavePermissions} disabled={saving}>
                    {saving && <Loader2 className="h-4 w-4 mr-2 animate-spin" />}
                    Save Permissions
                  </Button>
                </div>
              </div>
            </div>
          )}

          {/* Empty state — no instructors */}
          {!selectedInstructor && instructors.length === 0 && (
            <p className="text-sm text-gray-400 text-center py-6">
              No instructors found in the system.
            </p>
          )}
        </div>
      </Modal>
    </div>
  );
}
