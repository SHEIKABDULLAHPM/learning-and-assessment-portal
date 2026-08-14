import { useState, useEffect } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import { Plus, Pencil, Trash2, Loader2, Layers, Tag, ChevronDown, ChevronRight, UserCheck, Shield } from 'lucide-react';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import Modal from '../../components/ui/Modal';
import {
  getAssessmentCategories,
  createAssessmentCategory,
  updateAssessmentCategory,
  deleteAssessmentCategory,
  getAssessmentTypesByCategory,
  createAssessmentType,
  updateAssessmentType,
  deleteAssessmentType,
  getInstructorsWithAssignedTypes,
  updateInstructorAssignedTypes,
} from '../../features/assessment/assessmentService';

export default function AssessmentCategoriesPage() {
  const queryClient = useQueryClient();
  const [confirmDialog, setConfirmDialog] = useState(null);
  const [catModal, setCatModal] = useState(null); // { id?, name, description, enabled, displayOrder }
  const [typeModal, setTypeModal] = useState(null); // { categoryId, id?, name, description, enabled, displayOrder, configJson, allowedCompilers }
  const [expandedCat, setExpandedCat] = useState(null);

  // Instructor permissions modal state
  const [assignModalOpen, setAssignModalOpen] = useState(false);
  const [selectedInstructor, setSelectedInstructor] = useState(null);
  const [assignedTypeIds, setAssignedTypeIds] = useState([]);

  const { data: categories = [], isLoading } = useQuery({
    queryKey: ['admin-categories'],
    queryFn: getAssessmentCategories,
  });

  const { data: instructors = [], refetch: refetchInstructors } = useQuery({
    queryKey: ['admin-instructors-assigned-types'],
    queryFn: getInstructorsWithAssignedTypes,
    enabled: assignModalOpen,
  });


  const { data: rawTypes = [], refetch: refetchTypes } = useQuery({
    queryKey: ['admin-types-by-category', expandedCat],
    queryFn: () => (expandedCat ? getAssessmentTypesByCategory(expandedCat) : Promise.resolve([])),
    enabled: !!expandedCat,
  });
  const typesByCat = Array.isArray(rawTypes) ? rawTypes : [];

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
    mutationFn: deleteAssessmentCategory,
    onSuccess: () => { toast.success('Category deleted'); invalidate(); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete category'),
  });

  const typeDeleteMutation = useMutation({
    mutationFn: deleteAssessmentType,
    onSuccess: () => { toast.success('Type deleted'); refetchTypes(); invalidate(); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete type'),
  });

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-20">
        <Loader2 className="h-8 w-8 animate-spin text-gray-400" />
      </div>
    );
  }

  const toggleExpand = (catId) => {
    setExpandedCat(prev => (prev === catId ? null : catId));
    if (expandedCat !== catId) refetchTypes();
  };

  return (
    <div>
      <div className="mb-6 flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Assessment Categories & Types</h1>
          <p className="text-gray-500 mt-1">Define assessment categories and the types instructors can select per assessment.</p>
        </div>
        <div className="flex items-center space-x-3">
          <Button variant="secondary" onClick={() => setAssignModalOpen(true)}>
            <UserCheck className="h-4 w-4 mr-2 text-indigo-600" /> Assign to Instructors
          </Button>
          <Button onClick={() => setCatModal({ name: '', description: '', enabled: true, displayOrder: 0 })}>
            <Plus className="h-4 w-4 mr-2" /> New Category
          </Button>
        </div>
      </div>


      <div className="space-y-4">
        {categories.map((cat) => (
          <div key={cat.categoryId} className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
            <div className="px-6 py-4 flex items-center justify-between hover:bg-gray-50">
              <button
                type="button"
                className="flex items-center space-x-3 flex-1 text-left"
                onClick={() => toggleExpand(cat.categoryId)}
              >
                {expandedCat === cat.categoryId ? (
                  <ChevronDown className="h-4 w-4 text-gray-400" />
                ) : (
                  <ChevronRight className="h-4 w-4 text-gray-400" />
                )}
                <Layers className="h-5 w-5 text-indigo-500" />
                <div>
                  <div className="flex items-center space-x-2">
                    <span className="font-semibold text-gray-800">{cat.name}</span>
                    {!cat.enabled && (
                      <span className="text-xs px-2 py-0.5 rounded-full bg-amber-100 text-amber-700">Disabled</span>
                    )}
                  </div>
                  <p className="text-xs text-gray-500">{cat.description}</p>
                </div>
              </button>
              <div className="flex items-center space-x-1">
                <button
                  type="button"
                  className="p-2 text-gray-500 hover:text-indigo-600 hover:bg-indigo-50 rounded-lg"
                  onClick={() => setCatModal({ id: cat.categoryId, name: cat.name, description: cat.description, enabled: cat.enabled, displayOrder: cat.displayOrder })}
                  title="Edit category"
                >
                  <Pencil className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  className="p-2 text-gray-500 hover:text-red-600 hover:bg-red-50 rounded-lg"
                  onClick={() => setConfirmDialog({ kind: 'category', id: cat.categoryId, name: cat.name })}
                  title="Delete category"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>

            {expandedCat === cat.categoryId && (
              <div className="border-t border-gray-100 px-6 py-4 bg-slate-50">
                <div className="mb-3 flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-gray-700 flex items-center">
                    <Tag className="h-4 w-4 mr-1.5 text-indigo-500" /> Types
                  </h3>
                  <Button variant="secondary" size="sm" onClick={() => setTypeModal({ categoryId: cat.categoryId, name: '', description: '', enabled: true, displayOrder: 0, allowedCompilers: '' })}>
                    <Plus className="h-4 w-4 mr-1.5" /> Add Type
                  </Button>
                </div>
                {typesByCat.length === 0 ? (
                  <p className="text-sm text-gray-400 py-2">No types defined for this category.</p>
                ) : (
                  <div className="border border-gray-200 rounded-lg divide-y divide-gray-100 bg-white">
                    {typesByCat.map((t) => (
                      <div key={t.typeId} className="px-4 py-3 flex items-center justify-between">
                        <div>
                          <span className="font-medium text-gray-800">{t.name}</span>
                          {!t.enabled && (
                            <span className="ml-2 text-xs px-2 py-0.5 rounded-full bg-amber-100 text-amber-700">Disabled</span>
                          )}
                          <p className="text-xs text-gray-500">{t.description}</p>
                        </div>
                        <div className="flex items-center space-x-1">
                          <button
                            type="button"
                            className="p-2 text-gray-500 hover:text-indigo-600 hover:bg-indigo-50 rounded-lg"
                            onClick={() => setTypeModal({ categoryId: cat.categoryId, id: t.typeId, name: t.name, description: t.description, enabled: t.enabled, displayOrder: t.displayOrder, configJson: t.configJson, allowedCompilers: t.allowedCompilers || '' })}
                            title="Edit type"
                          >
                            <Pencil className="h-4 w-4" />
                          </button>
                          <button
                            type="button"
                            className="p-2 text-gray-500 hover:text-red-600 hover:bg-red-50 rounded-lg"
                            onClick={() => setConfirmDialog({ kind: 'type', id: t.typeId, name: t.name })}
                            title="Delete type"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
          </div>
        ))}

        {categories.length === 0 && (
          <div className="text-center py-20 bg-white rounded-xl border-2 border-dashed border-gray-200">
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
        onClose={() => setConfirmDialog(null)}
        onConfirm={() => {
          if (confirmDialog.kind === 'category') catDeleteMutation.mutate(confirmDialog.id);
          else typeDeleteMutation.mutate(confirmDialog.id);
          setConfirmDialog(null);
        }}
        title={`Delete ${confirmDialog?.kind === 'category' ? 'Category' : 'Type'}`}
        message={`Are you sure you want to delete "${confirmDialog?.name}"?`}
        confirmLabel="Delete"
        variant="danger"
      />

      {/* Instructor Category & Subtype Assignment Modal */}
      <Modal
        isOpen={assignModalOpen}
        onClose={() => { setAssignModalOpen(false); setSelectedInstructor(null); }}
        title="Assign Categories & Subtypes to Instructors"
      >
        <div className="space-y-5">
          <p className="text-xs text-gray-500">
            Select an instructor to configure which assessment categories and subtypes they are permitted to assign.
          </p>

          <div className="grid grid-cols-1 gap-4">
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wider text-gray-600 mb-1.5">
                Select Instructor
              </label>
              <select
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500/30"
                value={selectedInstructor?.userId || ''}
                onChange={(e) => {
                  const inst = instructors.find(i => i.userId === Number(e.target.value));
                  setSelectedInstructor(inst || null);
                  setAssignedTypeIds(inst?.assignedTypeIds || []);
                }}
              >
                <option value="">-- Choose Instructor --</option>
                {instructors.map((inst) => (
                  <option key={inst.userId} value={inst.userId}>
                    {inst.fullName} ({inst.email}) — {inst.assignedTypeIds?.length ? `${inst.assignedTypeIds.length} assigned` : 'All permitted (default)'}
                  </option>
                ))}
              </select>
            </div>

            {selectedInstructor && (
              <div className="space-y-4 pt-2 border-t border-gray-100">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-gray-900 flex items-center gap-1.5">
                    <Shield className="h-4 w-4 text-indigo-600" />
                    Permitted Subtypes for {selectedInstructor.fullName}
                  </h3>
                  <button
                    type="button"
                    onClick={() => {
                      // Toggle all / none
                      const allTypeIds = categories.flatMap(c => c.types || []).map(t => t.typeId);
                      setAssignedTypeIds(assignedTypeIds.length > 0 ? [] : allTypeIds);
                    }}
                    className="text-xs text-indigo-600 hover:text-indigo-700 font-medium"
                  >
                    {assignedTypeIds.length > 0 ? 'Clear All (Allow All)' : 'Select None'}
                  </button>
                </div>

                <div className="space-y-3 max-h-60 overflow-y-auto pr-1">
                  {categories.map((cat) => (
                    <div key={cat.categoryId} className="bg-slate-50 border border-gray-200 rounded-lg p-3 space-y-2">
                      <p className="text-xs font-bold text-gray-800 flex items-center gap-1">
                        <Layers className="h-3.5 w-3.5 text-indigo-500" /> {cat.name}
                      </p>
                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 pl-4">
                        {(cat.types || []).map((t) => (
                          <label key={t.typeId} className="flex items-center space-x-2 text-xs text-gray-700 cursor-pointer">
                            <input
                              type="checkbox"
                              checked={assignedTypeIds.includes(t.typeId)}
                              onChange={(e) => {
                                if (e.target.checked) {
                                  setAssignedTypeIds([...assignedTypeIds, t.typeId]);
                                } else {
                                  setAssignedTypeIds(assignedTypeIds.filter(id => id !== t.typeId));
                                }
                              }}
                              className="rounded text-indigo-600 border-gray-300 focus:ring-indigo-500"
                            />
                            <span>{t.name}</span>
                          </label>
                        ))}
                        {(!cat.types || cat.types.length === 0) && (
                          <p className="text-[11px] text-gray-400 italic">No subtypes</p>
                        )}
                      </div>
                    </div>
                  ))}
                </div>

                <div className="pt-2 flex justify-end gap-2">
                  <Button variant="secondary" onClick={() => setAssignModalOpen(false)}>Cancel</Button>
                  <Button onClick={async () => {
                    try {
                      await updateInstructorAssignedTypes(selectedInstructor.userId, assignedTypeIds);
                      toast.success(`Updated permissions for ${selectedInstructor.fullName}`);
                      refetchInstructors();
                      setAssignModalOpen(false);
                    } catch (err) {
                      toast.error('Failed to update instructor permissions');
                    }
                  }}>
                    Save Permissions
                  </Button>
                </div>
              </div>
            )}
          </div>
        </div>
      </Modal>
    </div>
  );
}