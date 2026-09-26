import { useMemo, useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  MapPin, Plus, Pencil, Trash2, Users, Clock, Calendar, ChevronDown, ChevronRight,
  Layers, BookOpen, GraduationCap, Wand2, Settings, AlertCircle, CheckCircle2,
} from 'lucide-react';
import {
  getAllVenues, createVenue, updateVenue, deleteVenue,
  getAllocations, createAllocation, updateAllocation, deleteAllocation,
  getEligibilities, addEligibility, updateEligibility, removeEligibility,
  getSchedules, createSchedule, updateSchedule, deleteSchedule, regenerateSlots,
  getAdminCourses, getCourseLevels,
} from '../../features/admin/adminService';
import { getAllAssessments } from '../../features/assessment/assessmentService';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import EmptyState from '../../components/ui/EmptyState';
import Button from '../../components/ui/Button';
import Modal from '../../components/ui/Modal';
import Badge from '../../components/ui/Badge';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import { toast } from 'react-hot-toast';

// ─── Time Formatting Helpers ─────────────────────────────────
function fmtTime(t) {
  if (!t) return '—';
  const [h, m] = t.split(':');
  const hour = parseInt(h, 10);
  const ampm = hour >= 12 ? 'PM' : 'AM';
  const h12 = hour % 12 || 12;
  return `${String(h12).padStart(2, '0')}:${m} ${ampm}`;
}

function fmtDate(iso) {
  if (!iso) return '—';
  const d = new Date(`${iso}T00:00:00`);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleDateString('en-GB', { day: '2-digit', month: '2-digit', year: 'numeric' });
}

/** Full date + time (used for Booking Opens At, which always carries both). */
function fmtDateTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return `${fmtDate(iso.slice(0, 10))}, ${fmtTime(iso.slice(11, 16))}`;
}

function toTimeInput(timeStr) {
  if (!timeStr) return '';
  return timeStr.substring(0, 5);
}

function toLocalInput(iso) {
  if (!iso) return '';
  return iso.slice(0, 16);
}

// ─── Venue Card ──────────────────────────────────────────────
function VenueCard({ venue, allocations, courses, onEdit, onDelete, onSelectAllocation }) {
  const [expanded, setExpanded] = useState(false);

  return (
    <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
      <div className="p-5">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center">
              <MapPin className="h-5 w-5 text-indigo-600" />
            </div>
            <div>
              <h3 className="text-base font-semibold text-gray-900">{venue.name}</h3>
              <div className="flex items-center gap-3 mt-0.5 text-xs text-gray-500">
                <span className="flex items-center gap-1">
                  <Users className="h-3.5 w-3.5" /> Capacity: {venue.physicalCapacity}
                </span>
                <span className="flex items-center gap-1">
                  <Layers className="h-3.5 w-3.5" /> Priority: {venue.priority}
                </span>
                <Badge variant={venue.enabled ? 'green' : 'gray'}>
                  {venue.enabled ? 'Enabled' : 'Disabled'}
                </Badge>
              </div>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <Button variant="secondary" size="sm" onClick={() => onEdit(venue)}>
              <Pencil className="h-3.5 w-3.5" /> Edit
            </Button>
            <Button variant="danger" size="sm" onClick={() => onDelete(venue.venueId)}>
              <Trash2 className="h-3.5 w-3.5" />
            </Button>
          </div>
        </div>
      </div>

      {/* Allocations Section */}
      <div className="border-t border-gray-100 bg-gray-50/50">
        <button
          onClick={() => setExpanded(!expanded)}
          className="w-full flex items-center justify-between px-5 py-3 text-sm font-medium text-gray-700 hover:bg-gray-100/50 transition-colors"
        >
          <span className="flex items-center gap-2">
            <Settings className="h-4 w-4 text-gray-400" />
            Allocations ({allocations.length})
          </span>
          {expanded ? <ChevronDown className="h-4 w-4" /> : <ChevronRight className="h-4 w-4" />}
        </button>

        {expanded && (
          <div className="px-5 pb-4 space-y-3">
            {allocations.map((alloc) => (
              <AllocationCard
                key={alloc.allocationId}
                allocation={alloc}
                courses={courses}
                onEdit={() => onSelectAllocation(alloc)}
              />
            ))}
            <Button
              variant="secondary"
              size="sm"
              className="w-full"
              onClick={() => onSelectAllocation({ isNew: true, venueId: venue.venueId })}
            >
              <Plus className="h-3.5 w-3.5" /> Add Allocation
            </Button>
          </div>
        )}
      </div>
    </div>
  );
}

// ─── Allocation Card ─────────────────────────────────────────
function AllocationCard({ allocation, courses, onEdit }) {
  return (
    <div className="bg-white rounded-xl border border-gray-200 p-4">
      <div className="flex items-center justify-between">
        <div>
          <h4 className="text-sm font-semibold text-gray-900">{allocation.name}</h4>
          <div className="flex items-center gap-3 mt-1 text-xs text-gray-500">
            <span className="flex items-center gap-1">
              <Users className="h-3.5 w-3.5" /> {allocation.capacity} seats
            </span>
            <span>Priority: {allocation.priority}</span>
            <Badge variant={allocation.enabled ? 'green' : 'gray'}>
              {allocation.enabled ? 'Active' : 'Disabled'}
            </Badge>
          </div>
        </div>
        <Button variant="secondary" size="sm" onClick={onEdit}>
          <Pencil className="h-3 w-3" /> Configure
        </Button>
      </div>
    </div>
  );
}

// ─── Main Page ───────────────────────────────────────────────
export default function AdminVenuesPage() {
  const queryClient = useQueryClient();

  // Modal states
  const [venueModal, setVenueModal] = useState(false);
  const [editingVenue, setEditingVenue] = useState(null);
  const [venueForm, setVenueForm] = useState({});

  const [allocModal, setAllocModal] = useState(false);
  const [editingAlloc, setEditingAlloc] = useState(null);
  const [allocForm, setAllocForm] = useState({});

  const [configModal, setConfigModal] = useState(false);
  const [selectedAlloc, setSelectedAlloc] = useState(null);
  const [eligForm, setEligForm] = useState({ courseId: '', levelId: '', assessmentId: '' });
  const [editingEligibility, setEditingEligibility] = useState(null); // eligibility being edited
  const [schedForm, setSchedForm] = useState({
    slotDurationMinutes: 60, slotIntervalMinutes: 15, dailyStartTime: '09:00', dailyEndTime: '17:00',
    bookingOpensAt: '',
  });
  const [editingSchedule, setEditingSchedule] = useState(null); // schedule being edited
  const [confirmDialog, setConfirmDialog] = useState(null); // { kind: 'venue'|'allocation', id, title, message }

  // Queries
  const { data: venues = [], isLoading } = useQuery({
    queryKey: ['admin-venues'],
    queryFn: getAllVenues,
  });

  const { data: courses = [] } = useQuery({
    queryKey: ['admin-courses'],
    queryFn: getAdminCourses,
  });

  // Helper: invalidate all venue + allocation + modal data queries
  const invalidateAllVenueData = () => {
    queryClient.invalidateQueries({ queryKey: ['admin-venues'] });
    queryClient.invalidateQueries({ queryKey: ['admin-allocations'] });
  };

  // Venue mutations
  const saveVenue = useMutation({
    mutationFn: (data) => editingVenue ? updateVenue(editingVenue.venueId, data) : createVenue(data),
    onSuccess: () => {
      toast.success(editingVenue ? 'Venue updated' : 'Venue created');
      setVenueModal(false); setEditingVenue(null); setVenueForm({});
      invalidateAllVenueData();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save venue'),
  });

  const removeVenue = useMutation({
    mutationFn: (id) => deleteVenue(id),
    onSuccess: () => { toast.success('Venue deleted'); invalidateAllVenueData(); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete venue'),
  });

  // Allocation mutations
  const saveAllocation = useMutation({
    mutationFn: (data) => editingAlloc?.allocationId
      ? updateAllocation(editingAlloc.allocationId, data)
      : createAllocation(data),
    onSuccess: (_result, variables) => {
      toast.success(editingAlloc?.allocationId ? 'Allocation updated' : 'Allocation created');
      setAllocModal(false); setEditingAlloc(null); setAllocForm({});
      // If editing an existing allocation, also invalidate its modal data
      if (editingAlloc?.allocationId) {
        queryClient.invalidateQueries({ queryKey: ['admin-eligibilities', editingAlloc.allocationId] });
        queryClient.invalidateQueries({ queryKey: ['admin-schedules', editingAlloc.allocationId] });
      }
      invalidateAllVenueData();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save allocation'),
  });

  const removeAllocation = useMutation({
    mutationFn: (id) => deleteAllocation(id),
    onSuccess: () => { toast.success('Allocation deleted'); invalidateAllVenueData(); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete allocation'),
  });

  // Eligibility changes alter which students a generated slot is offered to, so the
  // admin slot listing and the student slot picker must be refetched too — exactly as the
  // schedule mutations below do. Without this an admin could add a course/level/assessment
  // mapping and an already-open student tab would keep showing "No booking slots available".
  const invalidateBookingSlotData = () => {
    queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
    queryClient.invalidateQueries({ queryKey: ['bookable-slots-v2'] });
    queryClient.invalidateQueries({ queryKey: ['admin-booking-stats-v2'] });
  };

  // Eligibility mutations — write the returned record straight to the open popup's
  // cache so it updates instantly, then refetch for an authoritative answer.
  const applyEligToCache = (allocationId, record) => {
    queryClient.setQueryData(['admin-eligibilities', allocationId], (old) => {
      const list = Array.isArray(old) ? old : [];
      const idx = list.findIndex((el) => el.eligibilityId === record.eligibilityId);
      if (idx === -1) return [...list, record];
      const next = [...list];
      next[idx] = record;
      return next;
    });
    queryClient.invalidateQueries({ queryKey: ['admin-eligibilities', allocationId] });
    invalidateBookingSlotData();
    invalidateAllVenueData();
  };

  const addElig = useMutation({
    mutationFn: ({ allocationId, data }) => addEligibility(allocationId, data),
    onSuccess: (result, variables) => {
      toast.success('Eligibility added');
      setEligForm({ courseId: '', levelId: '', assessmentId: '' });
      setEditingEligibility(null);
      applyEligToCache(variables.allocationId, result);
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to add eligibility'),
  });

  const updateElig = useMutation({
    mutationFn: ({ allocationId, eligibilityId, data }) => updateEligibility(allocationId, eligibilityId, data),
    onSuccess: (result, variables) => {
      toast.success('Eligibility updated');
      setEligForm({ courseId: '', levelId: '', assessmentId: '' });
      setEditingEligibility(null);
      applyEligToCache(variables.allocationId, result);
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update eligibility'),
  });

  const removeElig = useMutation({
    mutationFn: ({ allocationId, eligibilityId }) => removeEligibility(allocationId, eligibilityId),
    onSuccess: (_result, variables) => {
      toast.success('Eligibility removed');
      queryClient.invalidateQueries({ queryKey: ['admin-eligibilities', variables.allocationId] });
      invalidateBookingSlotData();
      invalidateAllVenueData();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to remove eligibility'),
  });

  // Schedule mutations — invalidate the modal's own data query + booking slots
  const addSched = useMutation({
    mutationFn: ({ allocationId, data }) => createSchedule(allocationId, data),
    onSuccess: (result, variables) => {
      toast.success(`Schedule created. ${result.slotCount || 0} slots generated.`);
      setSchedForm({
        slotDurationMinutes: 60, slotIntervalMinutes: 15, dailyStartTime: '09:00', dailyEndTime: '17:00',
        bookingOpensAt: '',
      });
      queryClient.invalidateQueries({ queryKey: ['admin-schedules', variables.allocationId] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots-v2'] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-stats-v2'] });
      invalidateAllVenueData();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create schedule'),
  });

  const editSched = useMutation({
    mutationFn: ({ allocationId, scheduleId, data }) => updateSchedule(allocationId, scheduleId, data),
    onSuccess: (_result, variables) => {
      toast.success('Schedule updated');
      setEditingSchedule(null);
      queryClient.invalidateQueries({ queryKey: ['admin-schedules', variables.allocationId] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots-v2'] });
      invalidateAllVenueData();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update schedule'),
  });

  const regenerateSched = useMutation({
    mutationFn: ({ allocationId, scheduleId }) => regenerateSlots(allocationId, scheduleId),
    onSuccess: (result, variables) => {
      toast.success(`Regenerated ${result.slotCount || result.count || 0} slots`);
      queryClient.invalidateQueries({ queryKey: ['admin-schedules', variables.allocationId] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots-v2'] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-stats-v2'] });
      invalidateAllVenueData();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to regenerate slots'),
  });

  const removeSched = useMutation({
    mutationFn: ({ allocationId, scheduleId }) => deleteSchedule(allocationId, scheduleId),
    onSuccess: (_result, variables) => {
      toast.success('Schedule deleted');
      queryClient.invalidateQueries({ queryKey: ['admin-schedules', variables.allocationId] });
      queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
      queryClient.invalidateQueries({ queryKey: ['bookable-slots-v2'] });
      invalidateAllVenueData();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete schedule'),
  });

  // Fetch allocations for each venue
  const { data: allAllocationsData } = useQuery({
    queryKey: ['admin-allocations'],
    queryFn: () => getAllocations(),
  });
  const allAllocations = Array.isArray(allAllocationsData) ? allAllocationsData : [];

  const allocsByVenue = useMemo(() => {
    const safeVenues = Array.isArray(venues) ? venues : [];
    const map = {};
    safeVenues.forEach((v) => { map[v.venueId] = []; });
    allAllocations.forEach((a) => {
      if (a?.venue?.venueId && map[a.venue.venueId]) map[a.venue.venueId].push(a);
    });
    return map;
  }, [venues, allAllocations]);

  // ─── Venue Modal ───
  const openCreateVenue = () => {
    setEditingVenue(null);
    setVenueForm({ name: '', physicalCapacity: 100, priority: 0, enabled: true });
    setVenueModal(true);
  };
  const openEditVenue = (v) => {
    setEditingVenue(v);
    setVenueForm({ name: v.name, physicalCapacity: v.physicalCapacity, priority: v.priority, enabled: v.enabled });
    setVenueModal(true);
  };

  // ─── Allocation Modal ───
  const openCreateAllocation = (venueId) => {
    setEditingAlloc({ isNew: true, venueId });
    setAllocForm({ name: '', capacity: 50, priority: 0, enabled: true, venueId });
    setAllocModal(true);
  };
  const openEditAllocation = (a) => {
    setEditingAlloc(a);
    setAllocForm({ name: a.name, capacity: a.capacity, priority: a.priority, enabled: a.enabled, venueId: a.venue?.venueId });
    setAllocModal(true);
  };

  // ─── Config Modal ───
  const openConfigModal = (alloc) => {
    if (alloc?.isNew) {
      // Create new allocation first
      openCreateAllocation(alloc.venueId);
      return;
    }
    setSelectedAlloc(alloc);
    setConfigModal(true);
  };

  if (isLoading) return <LoadingSpinner message="Loading venues..." className="h-64" />;

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Scheduling"
        icon={MapPin}
        title="Venues & Allocations"
        subtitle="Configure physical venues, allocation capacities, eligibility rules, and slot schedules."
        actions={
          <Button variant="primary" onClick={openCreateVenue}>
            <Plus className="h-4 w-4" /> New Venue
          </Button>
        }
      />

      {venues.length === 0 ? (
        <EmptyState
          icon={MapPin}
          title="No venues configured"
          description="Add physical venues with capacity to start using the booking system."
          action={
            <Button variant="primary" onClick={openCreateVenue} className="mt-4">
              <Plus className="h-4 w-4" /> Create Venue
            </Button>
          }
        />
      ) : (
        <div className="space-y-4">
          {venues.map((venue) => (
            <VenueCard
              key={venue.venueId}
              venue={venue}
              allocations={allocsByVenue[venue.venueId] || []}
              courses={courses}
              onEdit={openEditVenue}
              onDelete={(id) => {
                setConfirmDialog({
                  kind: 'venue', id,
                  title: 'Delete venue',
                  message: 'Delete this venue and all its allocations? This cannot be undone.',
                });
              }}
              onSelectAllocation={(alloc) => {
                if (alloc?.isNew) {
                  openCreateAllocation(venue.venueId);
                } else {
                  openConfigModal(alloc);
                }
              }}
            />
          ))}
        </div>
      )}

      {/* ─── Venue Create/Edit Modal ─── */}
      <Modal
        isOpen={venueModal}
        onClose={() => { setVenueModal(false); setEditingVenue(null); }}
        title={editingVenue ? 'Edit Venue' : 'New Venue'}
        subtitle="Configure the physical venue details."
        size="md"
        icon={MapPin}
      >
        <form onSubmit={(e) => { e.preventDefault(); saveVenue.mutate(venueForm); }} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Venue Name</label>
            <input required value={venueForm.name || ''} onChange={(e) => setVenueForm({ ...venueForm, name: e.target.value })}
              className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30" />
          </div>
          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Physical Capacity</label>
              <input required type="number" min="1" value={venueForm.physicalCapacity ?? ''} onChange={(e) => setVenueForm({ ...venueForm, physicalCapacity: Number(e.target.value) })}
                className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30" />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Priority (lower = higher)</label>
              <input type="number" value={venueForm.priority ?? 0} onChange={(e) => setVenueForm({ ...venueForm, priority: Number(e.target.value) })}
                className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30" />
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" type="button" onClick={() => { setVenueModal(false); setEditingVenue(null); }}>Cancel</Button>
            <Button variant="primary" type="submit" loading={saveVenue.isPending}>
              {editingVenue ? 'Save Changes' : 'Create Venue'}
            </Button>
          </div>
        </form>
      </Modal>

      {/* ─── Allocation Create/Edit Modal ─── */}
      <Modal
        isOpen={allocModal}
        onClose={() => { setAllocModal(false); setEditingAlloc(null); }}
        title={editingAlloc?.allocationId ? 'Edit Allocation' : 'New Allocation'}
        subtitle="Configure allocation capacity within the venue."
        size="md"
        icon={Layers}
      >
        <form onSubmit={(e) => { e.preventDefault(); saveAllocation.mutate(allocForm); }} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Allocation Name</label>
            <input required value={allocForm.name || ''} onChange={(e) => setAllocForm({ ...allocForm, name: e.target.value })}
              placeholder="e.g., MCQ Assessments"
              className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30" />
          </div>
          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Capacity (students)</label>
              <input required type="number" min="1" value={allocForm.capacity ?? ''} onChange={(e) => setAllocForm({ ...allocForm, capacity: Number(e.target.value) })}
                className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30" />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Priority</label>
              <input type="number" value={allocForm.priority ?? 0} onChange={(e) => setAllocForm({ ...allocForm, priority: Number(e.target.value) })}
                className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30" />
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" type="button" onClick={() => { setAllocModal(false); setEditingAlloc(null); }}>Cancel</Button>
            <Button variant="primary" type="submit" loading={saveAllocation.isPending}>
              {editingAlloc?.allocationId ? 'Save Changes' : 'Create Allocation'}
            </Button>
          </div>
        </form>
      </Modal>

      {/* ─── Configuration Modal (Eligibilities + Schedules) ─── */}
      {selectedAlloc?.allocationId && (
        <AllocationConfigModal
          isOpen={configModal}
          onClose={() => { setConfigModal(false); setSelectedAlloc(null); setEditingEligibility(null); }}
          allocationId={selectedAlloc.allocationId}
          allocationName={selectedAlloc.name}
          courses={courses}
          eligForm={eligForm}
          setEligForm={setEligForm}
          schedForm={schedForm}
          setSchedForm={setSchedForm}
          addEligMutation={addElig}
          updateEligMutation={updateElig}
          removeEligMutation={removeElig}
          editingEligibility={editingEligibility}
          setEditingEligibility={setEditingEligibility}
          addSchedMutation={addSched}
          editSchedMutation={editSched}
          removeSchedMutation={removeSched}
          regenerateSchedMutation={regenerateSched}
          editingSchedule={editingSchedule}
          setEditingSchedule={setEditingSchedule}
          onDeleteAllocation={() => {
            setConfirmDialog({
              kind: 'allocation', id: selectedAlloc.allocationId,
              title: 'Delete allocation',
              message: 'Delete this allocation? This cannot be undone.',
            });
          }}
        />
      )}

      {confirmDialog && (
        <ConfirmDialog
          isOpen
          title={confirmDialog.title}
          message={confirmDialog.message}
          onClose={() => setConfirmDialog(null)}
          onConfirm={() => {
            if (confirmDialog.kind === 'venue') {
              removeVenue.mutate(confirmDialog.id);
            } else if (confirmDialog.kind === 'allocation') {
              removeAllocation.mutate(confirmDialog.id);
              setConfigModal(false);
              setSelectedAlloc(null);
            }
            setConfirmDialog(null);
          }}
        />
      )}
    </div>
  );
}

// ─── Allocation Configuration Modal ──────────────────────────
function AllocationConfigModal({
  isOpen, onClose, allocationId, allocationName, courses, eligForm, setEligForm, schedForm, setSchedForm,
  addEligMutation, updateEligMutation, removeEligMutation, addSchedMutation, editSchedMutation, removeSchedMutation,
  regenerateSchedMutation, editingSchedule, setEditingSchedule, editingEligibility, setEditingEligibility, onDeleteAllocation,
}) {
  // Fetch the latest allocation data from the server (always fresh)
  const { data: allocation } = useQuery({
    queryKey: ['admin-allocations'],
    select: (data) => {
      const list = Array.isArray(data) ? data : [];
      return list.find((a) => a.allocationId === allocationId);
    },
  });

  const { data: eligibilities = [] } = useQuery({
    queryKey: ['admin-eligibilities', allocationId],
    queryFn: () => getEligibilities(allocationId),
    enabled: !!allocationId && isOpen,
  });

  const { data: schedules = [] } = useQuery({
    queryKey: ['admin-schedules', allocationId],
    queryFn: () => getSchedules(allocationId),
    enabled: !!allocationId && isOpen,
  });

  // ── Cascading Course → Level → Assessment dropdowns ──────────
  const selectedCourseId = eligForm.courseId ? Number(eligForm.courseId) : null;

  const { data: levels = [] } = useQuery({
    queryKey: ['admin-course-levels', selectedCourseId],
    queryFn: () => getCourseLevels(selectedCourseId),
    enabled: !!selectedCourseId,
  });

  const { data: allAssessments = [] } = useQuery({
    queryKey: ['admin-all-assessments'],
    queryFn: getAllAssessments,
    enabled: !!selectedCourseId,
  });

  // Levels/assessments narrowed by the current cascade selection.
  const cascadeLevels = useMemo(
    () => (Array.isArray(levels) ? levels : []),
    [levels]
  );

  const cascadeAssessments = useMemo(() => {
    if (!selectedCourseId || !Array.isArray(allAssessments)) return [];
    // Deduplicate by assessmentId — one logical assessment must appear exactly once.
    const seen = new Set();
    return allAssessments.filter(
      (a) => {
        if (seen.has(a.assessmentId)) return false;
        const match = Number(a?.course?.courseId) === selectedCourseId
          && Number(a?.level?.levelId) === Number(eligForm.levelId);
        if (match) seen.add(a.assessmentId);
        return match;
      }
    );
  }, [allAssessments, selectedCourseId, eligForm.levelId]);

  // When the course changes, levels/assessments cascade and stale selections reset.
  const handleCourseChange = (val) => {
    setEligForm({ ...eligForm, courseId: val, levelId: '', assessmentId: '' });
  };
  const handleLevelChange = (val) => {
    setEligForm({ ...eligForm, levelId: val, assessmentId: '' });
  };

  const startEditEligibility = (el) => {
    setEditingEligibility(el);
    setEligForm({
      courseId: el.course?.courseId != null ? String(el.course.courseId) : '',
      levelId: el.level?.levelId != null ? String(el.level.levelId) : '',
      assessmentId: el.assessment?.assessmentId != null ? String(el.assessment.assessmentId) : '',
    });
  };

  const cancelEditEligibility = () => {
    setEditingEligibility(null);
    setEligForm({ courseId: '', levelId: '', assessmentId: '' });
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={`Configure: ${allocationName || allocation?.name || 'Allocation'}`}
      subtitle="Manage eligibilities and slot schedules."
      size="xl"
      icon={Settings}
    >
      <div className="space-y-6">
        {/* Deprecation Notice for Allocations */}
        <div className="p-3 bg-amber-50 border border-amber-200 rounded-lg">
          <p className="text-xs text-amber-700">
            <AlertCircle className="h-3.5 w-3.5 inline mr-1" />
            <strong>Note:</strong> Venue allocations belong to the Booking System. Eligible venue capacity is consumed automatically at booking time for the booking slots it covers. Eligibility configured here drives the slot generator when creating booking slots.
          </p>
        </div>
        {/* Eligibilities */}
        <div>
          <h3 className="text-sm font-semibold text-gray-900 mb-3 flex items-center gap-2">
            <BookOpen className="h-4 w-4 text-indigo-500" /> Eligible Courses / Levels / Assessments
          </h3>
          {allocationId && (
            <>
              {eligibilities.length > 0 && (
                <div className="space-y-2 mb-3">
                  {eligibilities.map((el) => (
                    <div key={el.eligibilityId} className="flex items-center justify-between bg-gray-50 rounded-lg px-3 py-2 text-sm">
                      <span>
                        {el.course?.title || 'All Courses'}
                        {el.level && ` → Level ${el.level.levelNumber}`}
                        {el.assessment && ` → ${el.assessment.title}`}
                      </span>
                      <div className="flex items-center gap-1">
                        <Button variant="secondary" size="sm" onClick={() => startEditEligibility(el)}>
                          <Pencil className="h-3 w-3" />
                        </Button>
                        <Button variant="danger" size="sm" onClick={() => removeEligMutation.mutate({ allocationId, eligibilityId: el.eligibilityId })}>
                          <Trash2 className="h-3 w-3" />
                        </Button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
              {editingEligibility && (
                <p className="text-xs text-indigo-700 bg-indigo-50 border border-indigo-100 rounded-lg px-3 py-1.5 mb-2 flex items-center gap-1.5">
                  <Pencil className="h-3 w-3" />
                  Editing: {editingEligibility.course?.title || 'All Courses'}
                  {editingEligibility.level && ` → Level ${editingEligibility.level.levelNumber}`}
                  {editingEligibility.assessment && ` → ${editingEligibility.assessment.title}`}
                </p>
              )}
              <div className="grid grid-cols-3 gap-2">
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Course</label>
                  <select value={eligForm.courseId} onChange={(e) => handleCourseChange(e.target.value)}
                    className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm">
                    <option value="">All Courses</option>
                    {courses.map((c) => <option key={c.courseId} value={c.courseId}>{c.title}</option>)}
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Level</label>
                  <select value={eligForm.levelId} onChange={(e) => handleLevelChange(e.target.value)}
                    disabled={!selectedCourseId}
                    className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm disabled:bg-gray-50 disabled:text-gray-400">
                    <option value="">{selectedCourseId ? 'Select level' : 'Select course first'}</option>
                    {cascadeLevels.map((l) => <option key={l.levelId} value={l.levelId}>Level {l.levelNumber} — {l.title}</option>)}
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Assessment</label>
                  <select value={eligForm.assessmentId} onChange={(e) => setEligForm({ ...eligForm, assessmentId: e.target.value })}
                    disabled={!eligForm.levelId}
                    className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm disabled:bg-gray-50 disabled:text-gray-400">
                    <option value="">{eligForm.levelId ? (cascadeAssessments.length ? 'Select assessment' : 'No assessments') : 'Select level first'}</option>
                    {cascadeAssessments.map((a) => <option key={a.assessmentId} value={a.assessmentId}>{a.title}</option>)}
                  </select>
                </div>
              </div>
              {selectedCourseId && cascadeLevels.length === 0 && (
                <p className="text-xs text-amber-600 mt-1">This course has no levels.</p>
              )}
              {eligForm.levelId && cascadeAssessments.length === 0 && (
                <p className="text-xs text-amber-600 mt-1">This level has no assessment. Add an assessment first.</p>
              )}
              <div className="flex items-center justify-between gap-2 mt-2">
                <p className="text-xs text-red-600 min-w-0">
                  {editingEligibility
                    ? updateEligMutation.error?.response?.data?.message
                    : addEligMutation.error?.response?.data?.message}
                </p>
                <div className="flex items-center gap-2 shrink-0">
                  {editingEligibility && (
                    <Button variant="ghost" size="sm" onClick={cancelEditEligibility}>
                      Cancel
                    </Button>
                  )}
                  <Button variant="secondary" size="sm"
                    disabled={!eligForm.courseId}
                    loading={addEligMutation.isPending || updateEligMutation.isPending}
                    onClick={() => {
                      const data = {
                        courseId: eligForm.courseId ? Number(eligForm.courseId) : null,
                        levelId: eligForm.levelId ? Number(eligForm.levelId) : null,
                        assessmentId: eligForm.assessmentId ? Number(eligForm.assessmentId) : null,
                      };
                      if (editingEligibility) {
                        updateEligMutation.mutate({ allocationId, eligibilityId: editingEligibility.eligibilityId, data });
                      } else {
                        addEligMutation.mutate({ allocationId, data });
                      }
                    }}>
                    <Plus className="h-3.5 w-3.5" /> {editingEligibility ? 'Update Eligibility' : 'Add Eligibility'}
                  </Button>
                </div>
              </div>
            </>
          )}
        </div>

        {/* Schedules */}
        <div className="border-t pt-4">
          <h3 className="text-sm font-semibold text-gray-900 mb-3 flex items-center gap-2">
            <Clock className="h-4 w-4 text-indigo-500" /> Slot Schedules
          </h3>
          {allocationId && (
            <>
              {schedules.length > 0 && (
                <div className="space-y-2 mb-3">
                  {schedules.map((sch) => (
                    <div key={sch.scheduleId} className="bg-gray-50 rounded-lg px-3 py-2 text-sm">
                      {editingSchedule?.scheduleId === sch.scheduleId ? (
                        /* ── Inline Edit Form ── */
                        <ScheduleEditForm
                          schedule={sch}
                          onSave={(data) => editSchedMutation.mutate({ allocationId, scheduleId: sch.scheduleId, data })}
                          onCancel={() => setEditingSchedule(null)}
                          loading={editSchedMutation.isPending}
                        />
                      ) : (
                        /* ── Display Row ── */
                        <div className="flex items-center justify-between">
                          <span>
                            {sch.slotDurationMinutes}min {sch.slotIntervalMinutes > 0 ? `+ ${sch.slotIntervalMinutes}min break` : ''} • Venue {fmtTime(sch.dailyStartTime)} – {fmtTime(sch.dailyEndTime)}{sch.bookingOpensAt ? ` • Booking opens ${fmtDateTime(sch.bookingOpensAt)}` : ''}
                            {sch.startDate && sch.endDate && ` • ${fmtDate(sch.startDate)} – ${fmtDate(sch.endDate)}`}
                            {!sch.startDate && !sch.endDate && (
                              <span className="ml-1 inline-flex items-center gap-1 px-1.5 py-0.5 bg-violet-50 text-violet-700 rounded-full text-xs font-medium">
                                recurring template — uses Bulk Slot Generation dates
                              </span>
                            )}
                          </span>
                          <div className="flex items-center gap-1">
                            <Button variant="secondary" size="sm" onClick={() => regenerateSchedMutation.mutate({ allocationId, scheduleId: sch.scheduleId })} loading={regenerateSchedMutation.isPending}>
                              <Wand2 className="h-3 w-3" />
                            </Button>
                            <Button variant="secondary" size="sm" onClick={() => {
                              setEditingSchedule(sch);
                              setSchedForm({
                                slotDurationMinutes: sch.slotDurationMinutes,
                                slotIntervalMinutes: sch.slotIntervalMinutes || 0,
                                dailyStartTime: toTimeInput(sch.dailyStartTime),
                                dailyEndTime: toTimeInput(sch.dailyEndTime),
                                bookingOpensAt: sch.bookingOpensAt ? toLocalInput(sch.bookingOpensAt) : '',
                              });
                            }}>
                              <Pencil className="h-3 w-3" />
                            </Button>
                            <Button variant="danger" size="sm" onClick={() => removeSchedMutation.mutate({ allocationId, scheduleId: sch.scheduleId })}>
                              <Trash2 className="h-3 w-3" />
                            </Button>
                          </div>
                        </div>
                      )}
                    </div>
                  ))}
                </div>
              )}
              <p className="text-[11px] uppercase tracking-wide text-gray-400 font-semibold mb-1.5">Slot pattern</p>
              <div className="grid grid-cols-3 gap-2 mb-2">
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Duration (min)</label>
                  <input type="number" min="1" value={schedForm.slotDurationMinutes} onChange={(e) => setSchedForm({ ...schedForm, slotDurationMinutes: Number(e.target.value) })}
                    className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Slot Interval (min)</label>
                  <input type="number" min="0" value={schedForm.slotIntervalMinutes} onChange={(e) => setSchedForm({ ...schedForm, slotIntervalMinutes: Number(e.target.value) })}
                    className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Booking Opens At</label>
                  <input type="datetime-local" value={schedForm.bookingOpensAt} onChange={(e) => setSchedForm({ ...schedForm, bookingOpensAt: e.target.value })}
                    className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm" />
                </div>
              </div>
              <p className="text-[11px] uppercase tracking-wide text-gray-400 font-semibold mb-1.5">Venue hours (operating window)</p>
              <div className="grid grid-cols-2 gap-2 mb-2">
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Daily Start (venue)</label>
                  <input type="time" value={schedForm.dailyStartTime} onChange={(e) => setSchedForm({ ...schedForm, dailyStartTime: e.target.value })}
                    className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Daily End (venue)</label>
                  <input type="time" value={schedForm.dailyEndTime} onChange={(e) => setSchedForm({ ...schedForm, dailyEndTime: e.target.value })}
                    className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm" />
                </div>
              </div>
              <p className="text-xs text-gray-500 mb-2">
                <span className="font-medium text-gray-700">Booking Opens At</span> decides when students may book;
                <span className="font-medium text-gray-700"> Daily Start/End</span> are the venue's operating hours that every
                generated slot must fit inside. Booking dates are set via{' '}
                <span className="font-medium text-gray-700">Bulk Slot Generation</span> on the Booking Slots page (a schedule
                without dates is a recurring template and generates slots only for the dates you select there).
              </p>
              <Button variant="primary" size="sm"
                loading={addSchedMutation.isPending}
                onClick={() => addSchedMutation.mutate({ allocationId, data: {
                  ...schedForm,
                  bookingOpensAt: schedForm.bookingOpensAt ? `${schedForm.bookingOpensAt}:00` : undefined,
                }})}>
                <Wand2 className="h-3.5 w-3.5" /> Create Schedule
              </Button>
            </>
          )}
        </div>

        {/* Delete Allocation */}
        <div className="border-t pt-4">
          <Button variant="danger" size="sm" onClick={onDeleteAllocation}>
            <Trash2 className="h-3.5 w-3.5" /> Delete Allocation
          </Button>
        </div>
      </div>
    </Modal>
  );
}

// ─── Schedule Inline Edit Form ──────────────────────────────
function ScheduleEditForm({ schedule, onSave, onCancel, loading }) {
  const [form, setForm] = useState({
    slotDurationMinutes: schedule.slotDurationMinutes,
    slotIntervalMinutes: schedule.slotIntervalMinutes || 0,
    dailyStartTime: toTimeInput(schedule.dailyStartTime),
    dailyEndTime: toTimeInput(schedule.dailyEndTime),
    bookingOpensAt: schedule.bookingOpensAt ? toLocalInput(schedule.bookingOpensAt) : '',
  });

  return (
    <div className="space-y-2">
      <p className="text-[10px] uppercase tracking-wide text-gray-400 font-semibold">Slot pattern &amp; booking availability</p>
      <div className="grid grid-cols-3 gap-2">
        <div>
          <label className="block text-xs font-medium text-gray-600 mb-1">Duration (min)</label>
          <input type="number" min="1" value={form.slotDurationMinutes} onChange={(e) => setForm({ ...form, slotDurationMinutes: Number(e.target.value) })}
            className="w-full rounded-lg border border-gray-300 bg-white py-1.5 px-2 text-xs" />
        </div>
        <div>
          <label className="block text-xs font-medium text-gray-600 mb-1">Break (min)</label>
          <input type="number" min="0" value={form.slotIntervalMinutes} onChange={(e) => setForm({ ...form, slotIntervalMinutes: Number(e.target.value) })}
            className="w-full rounded-lg border border-gray-300 bg-white py-1.5 px-2 text-xs" />
        </div>
        <div>
          <label className="block text-xs font-medium text-gray-600 mb-1">Booking Opens At</label>
          <input type="datetime-local" value={form.bookingOpensAt} onChange={(e) => setForm({ ...form, bookingOpensAt: e.target.value })}
            className="w-full rounded-lg border border-gray-300 bg-white py-1.5 px-2 text-xs" />
        </div>
      </div>
      <p className="text-[10px] uppercase tracking-wide text-gray-400 font-semibold">Venue hours (operating window)</p>
      <div className="grid grid-cols-2 gap-2">
        <div>
          <label className="block text-xs font-medium text-gray-600 mb-1">Daily Start (venue)</label>
          <input type="time" value={form.dailyStartTime} onChange={(e) => setForm({ ...form, dailyStartTime: e.target.value })}
            className="w-full rounded-lg border border-gray-300 bg-white py-1.5 px-2 text-xs" />
        </div>
        <div>
          <label className="block text-xs font-medium text-gray-600 mb-1">Daily End (venue)</label>
          <input type="time" value={form.dailyEndTime} onChange={(e) => setForm({ ...form, dailyEndTime: e.target.value })}
            className="w-full rounded-lg border border-gray-300 bg-white py-1.5 px-2 text-xs" />
        </div>
      </div>
      <div className="flex justify-end gap-2">
        <Button variant="ghost" size="sm" onClick={onCancel}>Cancel</Button>
        <Button variant="primary" size="sm" loading={loading}
          onClick={() => onSave({
            ...form,
            bookingOpensAt: form.bookingOpensAt ? `${form.bookingOpensAt}:00` : undefined,
          })}>
          Save Changes
        </Button>
      </div>
    </div>
  );
}
