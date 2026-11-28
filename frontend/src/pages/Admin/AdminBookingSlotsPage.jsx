import { useState, useMemo, useRef, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Calendar, Clock, Users, Plus, Pencil, Trash2, ChevronDown, ChevronRight,
  MapPin, BookOpen, GraduationCap, Filter, RefreshCw, AlertCircle, CheckCircle2,
  BarChart3, Zap, X, Layers,
} from 'lucide-react';
import {
  getAdminBookingSlots, createBookingSlot, updateBookingSlot, deleteBookingSlot,
  bulkGenerateBookingSlots, getBookingSlotStats, getAdminCourses,
  getAllocations, getCourseLevels, bulkDeleteBookingSlots, getInstructors,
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
import { formatISTDateTime } from '../../lib/utils';

// ─── Time Formatting Helpers ─────────────────────────────────
const INPUT_CLS = 'w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30';

function fmtDateTime(iso) {
  if (!iso) return '—';
  // Always 12-hour AM/PM: a slot is never shown as "14:30".
  return formatISTDateTime(iso, { hour12: true, hour: 'numeric' });
}

function fmtDate(iso) {
  if (!iso) return '—';
  return formatISTDateTime(iso, { dateOnly: true });
}

function fmtTime(iso) {
  if (!iso) return '—';
  return formatISTDateTime(iso, { timeOnly: true, hour12: true, hour: 'numeric' });
}

/** "06/10/2026 · 9:00 AM – 10:00 AM" — the slot date is printed once. */
function fmtWindow(start, end) {
  if (!start) return '—';
  const date = fmtDate(start);
  const from = fmtTime(start);
  if (!end) return `${date} · ${from}`;
  const endDate = fmtDate(end);
  const to = fmtTime(end);
  return endDate === date
    ? `${date} · ${from} – ${to}`
    : `${date} ${from} – ${endDate} ${to}`;
}



// ─── Form Section Card ───────────────────────────────────────
// Groups one concern of the slot form. Booking Availability (Open At), the
// Assessment Schedule (Slot Date/Start/Duration) and the Venue must read as
// three distinct blocks so an admin can never conflate them.
function FormSection({ icon, title, hint, accent = 'text-indigo-600 bg-indigo-50', children }) {
  const Icon = icon;
  return (
    <div className="rounded-xl border border-gray-200 overflow-hidden">
      <div className="px-4 py-3 bg-gray-50 border-b border-gray-200 flex items-start gap-2.5">
        <span className={`h-7 w-7 shrink-0 rounded-lg flex items-center justify-center ${accent}`}>
          <Icon className="h-4 w-4" />
        </span>
        <div className="min-w-0">
          <p className="text-sm font-semibold text-gray-900">{title}</p>
          {hint && <p className="text-xs text-gray-500 mt-0.5">{hint}</p>}
        </div>
      </div>
      <div className="p-4">{children}</div>
    </div>
  );
}

// ─── Status Badge ─────────────────────────────────────────────
const SLOT_STATUS = {
  ACTIVE: { variant: 'green', label: 'Active', icon: CheckCircle2 },
  CLOSED: { variant: 'gray', label: 'Closed', icon: AlertCircle },
  EXPIRED: { variant: 'red', label: 'Expired', icon: AlertCircle },
  ARCHIVED: { variant: 'gray', label: 'Archived', icon: AlertCircle },
};

function SlotStatusBadge({ status }) {
  const s = SLOT_STATUS[status] || SLOT_STATUS.ACTIVE;
  const Icon = s.icon;
  return (
    <Badge variant={s.variant}>
      <Icon className="h-3 w-3 mr-1" />
      {s.label}
    </Badge>
  );
}

// ─── Stats Card ───────────────────────────────────────────────
function StatsCard({ icon, label, value, color }) {
  const IconComp = icon;
  return (
    <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-4">
      <div className="flex items-center gap-3">
        <div className={`h-10 w-10 rounded-xl flex items-center justify-center ${color}`}>
          <IconComp className="h-5 w-5" />
        </div>
        <div>
          <p className="text-2xl font-bold text-gray-900">{value ?? '—'}</p>
          <p className="text-xs text-gray-500">{label}</p>
        </div>
      </div>
    </div>
  );
}

// ─── Slot Card ────────────────────────────────────────────────
function SlotCard({ slot, onEdit, onDelete, isSelected, onToggleSelect }) {
  const navigate = useNavigate();
  const eligibilities = slot.eligibilities || [];
  const venueAllocations = slot.venueAllocations || [];
  const remaining = slot.remainingCapacity ?? (slot.maxCapacity - slot.bookedCount);
  const isFull = remaining <= 0;

  return (
    <div className={`bg-white rounded-xl border shadow-sm overflow-hidden transition-all hover:shadow-md ${
      isSelected
        ? 'border-indigo-400 bg-indigo-50/20 ring-1 ring-indigo-400'
        : isFull ? 'border-red-200' : 'border-gray-200'
    }`}>
      <div className="p-4">
        {/* Header */}
        <div className="flex items-start justify-between mb-3 gap-2">
          <div className="flex items-center gap-2.5 min-w-0">
            <input
              type="checkbox"
              checked={isSelected}
              onChange={() => onToggleSelect(slot.slotId)}
              aria-label={`Select slot ${slot.slotId}`}
              className="rounded border-gray-300 text-indigo-600 focus:ring-indigo-500 h-4 w-4 cursor-pointer shrink-0"
            />
            <div className={`h-10 w-10 rounded-xl flex items-center justify-center shrink-0 ${
              isFull ? 'bg-red-50' : 'bg-indigo-50'
            }`}>
              <Calendar className={`h-5 w-5 ${isFull ? 'text-red-500' : 'text-indigo-600'}`} />
            </div>
            <div className="min-w-0">
              <h3 className="text-sm font-semibold text-gray-900 truncate">
                {slot.durationMinutes} min Slot
              </h3>
              <p className="text-xs text-gray-500 truncate">
                {fmtWindow(slot.startDateTime, slot.endDateTime)}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <SlotStatusBadge status={slot.status} />
            <Button variant="secondary" size="sm" onClick={() => onEdit(slot)}>
              <Pencil className="h-3 w-3" />
            </Button>
            <Button variant="danger" size="sm" onClick={() => onDelete(slot.slotId)}>
              <Trash2 className="h-3 w-3" />
            </Button>
          </div>
        </div>

        {/* Capacity Bar */}
        <div className="mb-3">
          <div className="flex items-center justify-between text-xs mb-1">
            <span className="text-gray-500">Capacity</span>
            <span className={`font-medium ${isFull ? 'text-red-600' : 'text-emerald-600'}`}>
              {slot.bookedCount}/{slot.maxCapacity} booked • {remaining} available
            </span>
          </div>
          <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
            <div
              className={`h-full rounded-full transition-all ${
                isFull ? 'bg-red-500' : 'bg-emerald-500'
              }`}
              style={{ width: `${Math.min(100, (slot.bookedCount / slot.maxCapacity) * 100)}%` }}
            />
          </div>
        </div>

        {/* Venue Allocations */}
        {venueAllocations.length > 0 && (
          <div className="mb-2">
            <p className="text-xs text-gray-500 mb-1">Eligible Venues:</p>
            <div className="flex flex-wrap gap-1">
              {venueAllocations.map((alloc, i) => (
                <span key={i} className="inline-flex items-center gap-1 px-2 py-0.5 bg-gray-50 text-gray-600 rounded-full text-xs">
                  <MapPin className="h-3 w-3" />
                  {alloc.venue?.name || 'Unknown'} ({alloc.capacity} seats)
                </span>
              ))}
            </div>
          </div>
        )}

        {/* Eligibility Tags */}
        {eligibilities.length > 0 && (
          <div className="mt-2 flex flex-wrap gap-1">
            {eligibilities.map((el, i) => (
              <span key={i} className="inline-flex items-center gap-1 px-2 py-0.5 bg-indigo-50 text-indigo-700 rounded-full text-xs">
                {el.courseTitle && <><BookOpen className="h-3 w-3" /> {el.courseTitle}</>}
                {el.levelNumber && <><GraduationCap className="h-3 w-3" /> L{el.levelNumber}</>}
                {el.assessmentTitle && <span className="font-medium">{el.assessmentTitle}</span>}
                {!el.courseTitle && !el.levelNumber && !el.assessmentTitle && 'All Courses'}
              </span>
            ))}
          </div>
        )}

        {/* Booking Availability — separate from the slot window shown in the header */}
        <div className="flex flex-wrap items-center gap-2 text-xs mt-2">
          {slot.opensAt && (
            <span className="inline-flex items-center gap-1 px-2 py-0.5 bg-emerald-50 text-emerald-700 rounded-full font-medium">
              <Clock className="h-3.5 w-3.5" /> Booking opens {fmtDateTime(slot.opensAt)}
            </span>
          )}
          {slot.closesAt ? (
            <span className="inline-flex items-center gap-1 px-2 py-0.5 bg-amber-50 text-amber-700 rounded-full font-medium">
              <Clock className="h-3.5 w-3.5" /> Booking closes {fmtDateTime(slot.closesAt)}
            </span>
          ) : (
            <span className="inline-flex items-center gap-1 px-2 py-0.5 bg-gray-50 text-gray-500 rounded-full">
              <Clock className="h-3.5 w-3.5" /> Booking open until the slot ends
            </span>
          )}
        </div>

        {/* Assigned Instructor */}
        <div className="mt-2.5 pt-2 border-t border-gray-100 flex items-center justify-between text-xs">
          <span className="text-gray-500 font-medium flex items-center gap-1">
            <Users className="h-3.5 w-3.5 text-indigo-500" /> Assigned Instructor:
          </span>
          {slot.instructorName ? (
            <span className="font-semibold text-indigo-700 bg-indigo-50 px-2 py-0.5 rounded-md truncate max-w-[200px]" title={slot.instructorEmail}>
              {slot.instructorName}
            </span>
          ) : (
            <span className="text-gray-400 italic">Unassigned</span>
          )}
        </div>
        <Button
          variant="outline"
          size="sm"
          className="mt-3 w-full"
          onClick={() => navigate(`/admin/bookings?slotId=${slot.slotId}`)}
        >
          View students booked in this slot
        </Button>
      </div>
    </div>
  );
}

// ─── Eligibility Row Picker (Course → Level → Assessment cascade) ───
function EligibilityRowPicker({ value, onRemove, courses, onChange }) {
  const val = value || { courseId: '', levelId: '', assessmentId: '' };
  const courseId = val.courseId ? Number(val.courseId) : null;

  const { data: levelsRaw = [] } = useQuery({
    queryKey: ['admin-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
    enabled: !!courseId,
  });
  const { data: allAssessmentsRaw = [] } = useQuery({
    queryKey: ['admin-all-assessments'],
    queryFn: getAllAssessments,
    enabled: !!courseId,
  });

  const levels = Array.isArray(levelsRaw) ? levelsRaw : [];
  const allAssessments = useMemo(
    () => (Array.isArray(allAssessmentsRaw) ? allAssessmentsRaw : []),
    [allAssessmentsRaw],
  );

  const cascadeAssessments = useMemo(() => {
    if (!courseId || !val.levelId) return [];
    const seen = new Set();
    const out = [];
    for (const a of allAssessments) {
      if (seen.has(a.assessmentId)) continue;
      if (Number(a?.course?.courseId) === courseId && Number(a?.level?.levelId) === Number(val.levelId)) {
        seen.add(a.assessmentId);
        out.push(a);
      }
    }
    return out;
  }, [allAssessments, courseId, val.levelId]);

  return (
    <div className="border border-gray-200 rounded-lg p-3 bg-gray-50/60 space-y-2">
      <div className="grid grid-cols-1 sm:grid-cols-4 gap-2 items-end">
        <div className="sm:col-span-3">
          <label className="block text-xs font-medium text-gray-600 mb-1">Course (optional)</label>
          <select
            value={val.courseId}
            onChange={(e) => onChange({ courseId: e.target.value, levelId: '', assessmentId: '' })}
            className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
          >
            <option value="">All courses</option>
            {courses.map((c) => (
              <option key={c.courseId} value={c.courseId}>{c.title}</option>
            ))}
          </select>
        </div>
        <div>
          <label className="block text-xs font-medium text-gray-600 mb-1">Level (optional)</label>
          <select
            value={val.levelId}
            disabled={!courseId}
            onChange={(e) => onChange({ ...val, levelId: e.target.value, assessmentId: '' })}
            className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30 disabled:bg-gray-100 disabled:text-gray-400"
          >
            <option value="">All levels</option>
            {levels.map((l) => (
              <option key={l.levelId} value={l.levelId}>Level {l.levelNumber} — {l.title}</option>
            ))}
          </select>
        </div>
        <div>
          <label className="block text-xs font-medium text-gray-600 mb-1">Assessment (optional)</label>
          <select
            value={val.assessmentId}
            disabled={!val.levelId}
            onChange={(e) => onChange({ ...val, assessmentId: e.target.value })}
            className="w-full rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30 disabled:bg-gray-100 disabled:text-gray-400"
          >
            <option value="">All assessments</option>
            {cascadeAssessments.map((a) => (
              <option key={a.assessmentId} value={a.assessmentId}>{a.title}</option>
            ))}
          </select>
        </div>
      </div>
      <div className="flex justify-end">
        <button type="button" onClick={onRemove} className="inline-flex items-center gap-1 text-xs text-red-600 hover:text-red-700">
          <X className="h-3 w-3" /> Remove
        </button>
      </div>
    </div>
  );
}

// ─── Main Page ────────────────────────────────────────────────
export default function AdminBookingSlotsPage() {
  const queryClient = useQueryClient();

  // Filters
  const [filterCourse, setFilterCourse] = useState('');
  const [filterStatus, setFilterStatus] = useState('');

  // Modal states
  const [createModal, setCreateModal] = useState(false);
  const [editModal, setEditModal] = useState(false);
  const [editingSlot, setEditingSlot] = useState(null);
  const [slotForm, setSlotForm] = useState({
    slotDate: '',
    slotTime: '',
    durationMinutes: 60,
    maxCapacity: 100,
    opensAt: '',
    closesAt: '',
    allocationIds: [],
    eligibilities: [],
    instructorId: '',
  });

  // Bulk delete by status or selection
  const [selectedSlotIds, setSelectedSlotIds] = useState([]);
  const [showDeleteDropdown, setShowDeleteDropdown] = useState(false);
  const [bulkDeleteModal, setBulkDeleteModal] = useState(false);
  const [deleteOption, setDeleteOption] = useState('EXPIRED'); // 'EXPIRED' | 'ACTIVE' | 'CLOSED' | 'ARCHIVED' | 'ALL' | 'SELECTED'
  const deleteDropdownRef = useRef(null);

  useEffect(() => {
    function handleClickOutside(event) {
      if (deleteDropdownRef.current && !deleteDropdownRef.current.contains(event.target)) {
        setShowDeleteDropdown(false);
      }
    }
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  // Bulk generate modal
  const [bulkModal, setBulkModal] = useState(false);
  const [bulkSelectedDates, setBulkSelectedDates] = useState([]);
  const [bulkDateInput, setBulkDateInput] = useState('');
  const [bulkOpensAt, setBulkOpensAt] = useState('');
  const [bulkClosesAt, setBulkClosesAt] = useState('');
  // Last bulk-generate outcome: per-Slot-Date counts + Open At warnings (spec §5).
  const [bulkResult, setBulkResult] = useState(null);
  const [confirmDeleteSlot, setConfirmDeleteSlot] = useState(null);

  const resetBulkModal = () => {
    setBulkModal(false);
    setBulkResult(null);
    setBulkSelectedDates([]);
    setBulkDateInput('');
    setBulkOpensAt('');
    setBulkClosesAt('');
  };

  // ─── Queries ────────────────────────────────────────────────
  const { data: slots = [], isLoading } = useQuery({
    queryKey: ['admin-booking-slots', filterCourse, filterStatus],
    queryFn: () => getAdminBookingSlots({
      courseId: filterCourse || undefined,
      status: filterStatus || undefined,
    }),
  });

  const statusCounts = useMemo(() => {
    const counts = { EXPIRED: 0, ACTIVE: 0, CLOSED: 0, ARCHIVED: 0, ALL: slots.length };
    for (const slot of slots) {
      const st = (slot.status || 'ACTIVE').toUpperCase();
      if (counts[st] !== undefined) counts[st]++;
    }
    return counts;
  }, [slots]);

  const handleToggleSelect = (slotId) => {
    setSelectedSlotIds((prev) =>
      prev.includes(slotId) ? prev.filter((id) => id !== slotId) : [...prev, slotId]
    );
  };

  const handleSelectAllVisible = () => {
    const visibleIds = slots.map((s) => s.slotId);
    const allSelected = visibleIds.length > 0 && visibleIds.every((id) => selectedSlotIds.includes(id));
    if (allSelected) {
      setSelectedSlotIds([]);
    } else {
      setSelectedSlotIds(visibleIds);
    }
  };

  const openDeleteConfirmModal = (option) => {
    setDeleteOption(option);
    setShowDeleteDropdown(false);
    setBulkDeleteModal(true);
  };

  const { data: coursesRaw } = useQuery({
    queryKey: ['admin-courses'],
    queryFn: getAdminCourses,
  });
  const courses = Array.isArray(coursesRaw) ? coursesRaw : [];

  const { data: allocationsRaw } = useQuery({
    queryKey: ['admin-allocations'],
    queryFn: () => getAllocations(),
  });
  const allAllocations = Array.isArray(allocationsRaw) ? allocationsRaw : [];
  const enabledAllocations = allAllocations.filter((a) => a.enabled !== false);

  const { data: stats } = useQuery({
    queryKey: ['admin-booking-stats'],
    queryFn: getBookingSlotStats,
  });

  const { data: instructorsRaw = [] } = useQuery({
    queryKey: ['admin-instructors'],
    queryFn: getInstructors,
  });
  const instructors = Array.isArray(instructorsRaw) ? instructorsRaw : [];

  // ─── Mutations ──────────────────────────────────────────────
  const invalidateSlots = () => {
    queryClient.invalidateQueries({ queryKey: ['admin-booking-slots'] });
    queryClient.invalidateQueries({ queryKey: ['admin-booking-stats'] });
    queryClient.invalidateQueries({ queryKey: ['slot-booked-students'] });
    queryClient.invalidateQueries({ queryKey: ['booking-available-slots'] });
    // Invalidate student-facing bookable slots & assessments so any slot changes reflect immediately
    queryClient.invalidateQueries({ queryKey: ['bookable-slots'] });
    queryClient.invalidateQueries({ queryKey: ['level-assessment'] });
    queryClient.invalidateQueries({ queryKey: ['course-levels'] });
    queryClient.invalidateQueries({ queryKey: ['my-courses'] });
  };

  // The admin form keeps Slot Date and Start Time as SEPARATE fields (spec §7) —
  // Booking Availability (Open At / Closes At) never edits them. The backend's
  // canonical window is the single startDateTime = Slot Date + Start Time.
  const buildStartDateTime = (form) =>
    form.slotDate && form.slotTime ? `${form.slotDate}T${form.slotTime}` : '';

  const cleanSlotPayload = (form) => {
    const { slotDate, slotTime, ...rest } = form;
    const payload = { ...rest, startDateTime: buildStartDateTime(form) };
    if (!payload.eligibilities || payload.eligibilities.length === 0) {
      delete payload.eligibilities;
    }
    return payload;
  };

  // Client-side mirror of the backend Open At rules (spec §4) so the admin gets
  // an immediate message instead of a round-trip 400.
  const validateSlotForm = (form) => {
    const startDateTime = buildStartDateTime(form);
    if (!startDateTime) return 'Slot Date and Start Time are both required';
    if (!form.allocationIds || form.allocationIds.length === 0) {
      return 'Select at least one venue allocation';
    }
    if (!(form.maxCapacity >= 1)) return 'Max capacity must be at least 1';

    const opensAt = (form.opensAt || '').trim();
    const closesAt = (form.closesAt || '').trim();
    if (opensAt && opensAt >= startDateTime) {
      return 'Booking Availability (Open At) must be before the slot start — students can never book at or after the assessment starts.';
    }
    if (opensAt && closesAt && closesAt <= opensAt) {
      return 'Booking Closes At must be after Open At.';
    }
    return null;
  };

  const submitSlot = (form, mutate) => {
    const error = validateSlotForm(form);
    if (error) {
      toast.error(error);
      return;
    }
    mutate(form);
  };

  const createSlotMutation = useMutation({
    mutationFn: (data) => createBookingSlot(cleanSlotPayload(data)),
    onSuccess: () => {
      toast.success('Booking slot created');
      setCreateModal(false);
      setSlotForm({ slotDate: '', slotTime: '', durationMinutes: 60, maxCapacity: 100, opensAt: '', closesAt: '', allocationIds: [], eligibilities: [] });
      invalidateSlots();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create slot'),
  });

  const updateSlotMutation = useMutation({
    mutationFn: ({ id, data }) => updateBookingSlot(id, cleanSlotPayload(data)),
    onSuccess: () => {
      toast.success('Booking slot updated');
      setEditModal(false);
      setEditingSlot(null);
      invalidateSlots();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update slot'),
  });

  const deleteSlotMutation = useMutation({
    mutationFn: (id) => deleteBookingSlot(id),
    onSuccess: () => {
      toast.success('Booking slot deleted');
      invalidateSlots();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete slot'),
  });

  const bulkDeleteMutation = useMutation({
    mutationFn: (payload) => bulkDeleteBookingSlots(payload),
    onSuccess: (res) => {
      const { deletedCount = 0, skippedCount = 0, message } = res || {};
      if (deletedCount > 0) {
        toast.success(message || `Successfully deleted ${deletedCount} booking slot(s)`);
        setSelectedSlotIds((prev) => prev.filter((id) => !res.deletedSlotIds?.includes(id)));
        invalidateSlots();
      } else if (skippedCount > 0) {
        toast.error(message || 'No slots could be deleted due to active bookings', { duration: 6000 });
      } else {
        toast.info(message || 'No slots matched for deletion');
      }
      setBulkDeleteModal(false);
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to delete booking slots', { duration: 6000 });
    },
  });

  const handleConfirmBulkDelete = () => {
    if (deleteOption === 'SELECTED') {
      if (selectedSlotIds.length === 0) {
        toast.error('No slots selected');
        return;
      }
      bulkDeleteMutation.mutate({ slotIds: selectedSlotIds });
    } else {
      bulkDeleteMutation.mutate({ status: deleteOption });
    }
  };

  const bulkGenerateMutation = useMutation({
    mutationFn: ({ selectedDates, opensAt, closesAt }) =>
      bulkGenerateBookingSlots(
        null,
        selectedDates && selectedDates.length > 0 ? selectedDates : null,
        { opensAt: opensAt || undefined, closesAt: closesAt || undefined }
      ),
    onSuccess: (result) => {
      const warnings = result.warnings || [];
      if (warnings.length > 0) {
        toast(`Generated ${result.totalGenerated || 0} slots — ${warnings.length} warning(s) (see details)`, { icon: '⚠️' });
      } else if (result.totalGenerated === 0) {
        toast.info('No slots were generated. Select one or more Slot Dates to generate for.');
      } else {
        toast.success(`Generated ${result.totalGenerated || 0} booking slots`);
      }
      setBulkResult(result);
      setBulkSelectedDates([]);
      setBulkDateInput('');
      setBulkOpensAt('');
      setBulkClosesAt('');
      invalidateSlots();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to generate slots'),
  });

  const handleBulkSubmit = () => {
    const pending = bulkDateInput && !bulkSelectedDates.includes(bulkDateInput) ? [bulkDateInput] : [];
    const allDates = [...bulkSelectedDates, ...pending];

    const opensAt = (bulkOpensAt || '').trim();
    const closesAt = (bulkClosesAt || '').trim();

    if (opensAt && closesAt && closesAt <= opensAt) {
      toast.error('Booking Closes At must be after Open At.');
      return;
    }

    bulkGenerateMutation.mutate({
      selectedDates: allDates,
      opensAt: opensAt || null,
      closesAt: closesAt || null,
    });
  };

  // ─── Handlers ───────────────────────────────────────────────
  const openCreateModal = () => {
    setSlotForm({ slotDate: '', slotTime: '', durationMinutes: 60, maxCapacity: 100, opensAt: '', closesAt: '', allocationIds: [], eligibilities: [], instructorId: '' });
    setCreateModal(true);
  };

  const openEditModal = (slot) => {
    setEditingSlot(slot);
    const startIso = slot.startDateTime ? slot.startDateTime.slice(0, 16) : '';
    setSlotForm({
      slotDate: startIso ? startIso.slice(0, 10) : '',
      slotTime: startIso ? startIso.slice(11, 16) : '',
      durationMinutes: slot.durationMinutes || 60,
      maxCapacity: slot.maxCapacity || 100,
      opensAt: slot.opensAt ? slot.opensAt.slice(0, 16) : '',
      closesAt: slot.closesAt ? slot.closesAt.slice(0, 16) : '',
      instructorId: slot.instructorId || '',
      allocationIds: (slot.venueAllocations || []).map((a) => a.allocationId),
      eligibilities: (slot.eligibilities || []).map((e) => ({
        courseId: e.courseId != null ? String(e.courseId) : '',
        levelId: e.levelId != null ? String(e.levelId) : '',
        assessmentId: e.assessmentId != null ? String(e.assessmentId) : '',
      })),
    });
    setEditModal(true);
  };

  const handleDelete = (slotId) => setConfirmDeleteSlot(slotId);

  if (isLoading) return <LoadingSpinner message="Loading booking slots..." className="h-64" />;

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Booking System"
        icon={Calendar}
        title="Booking Slots"
        subtitle="Manage booking slots as the primary booking entity. Students select eligible time windows, and the system automatically allocates venues."
        actions={
          <div className="flex items-center gap-2">
            <Button
              variant="secondary"
              onClick={() => { setBulkResult(null); setBulkModal(true); }}
              title="Bulk Generate Slots with Booking Availability"
            >
              <Zap className="h-4 w-4" /> Bulk Generate &amp; Booking Availability
            </Button>
            <Button variant="primary" onClick={openCreateModal}>
              <Plus className="h-4 w-4" /> New Slot
            </Button>
          </div>
        }
      />

      {/* Stats */}
      {stats && (
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4 mb-6">
          <StatsCard icon={Calendar} label="Total Slots" value={stats.totalSlots} color="bg-indigo-50 text-indigo-600" />
          <StatsCard icon={CheckCircle2} label="Active Slots" value={stats.activeSlots} color="bg-emerald-50 text-emerald-600" />
          <StatsCard icon={Users} label="Total Bookings" value={stats.totalBookings} color="bg-blue-50 text-blue-600" />
          <StatsCard icon={Zap} label="Active Bookings" value={stats.activeBookings} color="bg-amber-50 text-amber-600" />
        </div>
      )}

      {/* Filters */}
      <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 mb-6">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div className="flex flex-wrap items-center gap-4">
            <div className="flex items-center gap-2">
              <Filter className="h-4 w-4 text-gray-400" />
              <span className="text-sm font-medium text-gray-700">Filters:</span>
            </div>
            <select
              value={filterCourse}
              onChange={(e) => setFilterCourse(e.target.value)}
              className="rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
            >
              <option value="">All Courses</option>
              {courses.map(c => (
                <option key={c.courseId} value={c.courseId}>{c.title}</option>
              ))}
            </select>
            <select
              value={filterStatus}
              onChange={(e) => setFilterStatus(e.target.value)}
              className="rounded-lg border border-gray-300 bg-white py-2 px-3 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
            >
              <option value="">All Statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="CLOSED">Closed</option>
              <option value="EXPIRED">Expired</option>
              <option value="ARCHIVED">Archived</option>
            </select>
          </div>

          {/* Delete All Dropdown in Filter Section */}
          <div className="relative self-start sm:self-auto" ref={deleteDropdownRef}>
            <Button
              variant="secondary"
              onClick={() => setShowDeleteDropdown((prev) => !prev)}
              className="text-red-600 hover:text-red-700 hover:bg-red-50 border-red-200"
              title="Delete booking slots by status or selection"
            >
              <Trash2 className="h-4 w-4" /> Delete All <ChevronDown className="h-3.5 w-3.5 ml-1" />
            </Button>

            {showDeleteDropdown && (
              <div className="absolute right-0 mt-2 w-60 bg-white rounded-xl shadow-lg border border-gray-200 py-1.5 z-30 animate-in fade-in duration-100">
                <div className="px-3 py-1.5 text-xs font-semibold text-gray-500 uppercase tracking-wider border-b border-gray-100">
                  Delete Option
                </div>
                {selectedSlotIds.length > 0 && (
                  <button
                    type="button"
                    onClick={() => openDeleteConfirmModal('SELECTED')}
                    className="w-full text-left px-3 py-2 text-sm text-red-600 hover:bg-red-50 flex items-center justify-between font-medium"
                  >
                    <span className="flex items-center gap-2">
                      <Trash2 className="h-4 w-4" /> Selected Slots
                    </span>
                    <span className="text-xs px-2 py-0.5 rounded-full bg-red-100 text-red-700 font-semibold">
                      {selectedSlotIds.length}
                    </span>
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => openDeleteConfirmModal('EXPIRED')}
                  className="w-full text-left px-3 py-2 text-sm text-gray-700 hover:bg-red-50 hover:text-red-600 flex items-center justify-between"
                >
                  <span className="flex items-center gap-2">
                    <AlertCircle className="h-4 w-4 text-red-500" /> Expired Slots
                  </span>
                  <span className="text-xs px-2 py-0.5 rounded-full bg-gray-100 text-gray-600 font-medium">
                    {statusCounts.EXPIRED}
                  </span>
                </button>
                <button
                  type="button"
                  onClick={() => openDeleteConfirmModal('ACTIVE')}
                  className="w-full text-left px-3 py-2 text-sm text-gray-700 hover:bg-red-50 hover:text-red-600 flex items-center justify-between"
                >
                  <span className="flex items-center gap-2">
                    <CheckCircle2 className="h-4 w-4 text-emerald-500" /> Active Slots
                  </span>
                  <span className="text-xs px-2 py-0.5 rounded-full bg-gray-100 text-gray-600 font-medium">
                    {statusCounts.ACTIVE}
                  </span>
                </button>
                <button
                  type="button"
                  onClick={() => openDeleteConfirmModal('CLOSED')}
                  className="w-full text-left px-3 py-2 text-sm text-gray-700 hover:bg-red-50 hover:text-red-600 flex items-center justify-between"
                >
                  <span className="flex items-center gap-2">
                    <AlertCircle className="h-4 w-4 text-gray-400" /> Closed Slots
                  </span>
                  <span className="text-xs px-2 py-0.5 rounded-full bg-gray-100 text-gray-600 font-medium">
                    {statusCounts.CLOSED}
                  </span>
                </button>
                <button
                  type="button"
                  onClick={() => openDeleteConfirmModal('ARCHIVED')}
                  className="w-full text-left px-3 py-2 text-sm text-gray-700 hover:bg-red-50 hover:text-red-600 flex items-center justify-between"
                >
                  <span className="flex items-center gap-2">
                    <Layers className="h-4 w-4 text-gray-400" /> Archived Slots
                  </span>
                  <span className="text-xs px-2 py-0.5 rounded-full bg-gray-100 text-gray-600 font-medium">
                    {statusCounts.ARCHIVED}
                  </span>
                </button>
                <div className="my-1 border-t border-gray-100" />
                <button
                  type="button"
                  onClick={() => openDeleteConfirmModal('ALL')}
                  className="w-full text-left px-3 py-2 text-sm text-red-600 hover:bg-red-50 flex items-center justify-between font-semibold"
                >
                  <span className="flex items-center gap-2">
                    <Trash2 className="h-4 w-4" /> All Slots
                  </span>
                  <span className="text-xs px-2 py-0.5 rounded-full bg-red-100 text-red-700 font-semibold">
                    {statusCounts.ALL}
                  </span>
                </button>
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Bulk Selection Bar */}
      {selectedSlotIds.length > 0 && (
        <div className="bg-indigo-50 border border-indigo-200 rounded-xl px-4 py-3 mb-6 flex flex-wrap items-center justify-between gap-3 shadow-sm animate-in fade-in duration-150">
          <div className="flex items-center gap-3">
            <span className="text-sm font-semibold text-indigo-900">
              {selectedSlotIds.length} slot{selectedSlotIds.length === 1 ? '' : 's'} selected
            </span>
            <button
              type="button"
              onClick={handleSelectAllVisible}
              className="text-xs text-indigo-600 hover:text-indigo-800 font-medium underline"
            >
              {slots.length > 0 && slots.every((s) => selectedSlotIds.includes(s.slotId))
                ? 'Deselect all visible slots'
                : `Select all ${slots.length} visible slots`}
            </button>
            <button
              type="button"
              onClick={() => setSelectedSlotIds([])}
              className="text-xs text-gray-500 hover:text-gray-700 font-medium underline"
            >
              Deselect all
            </button>
          </div>
          <Button
            variant="danger"
            size="sm"
            onClick={() => openDeleteConfirmModal('SELECTED')}
          >
            <Trash2 className="h-4 w-4 mr-1.5" /> Delete Selected ({selectedSlotIds.length})
          </Button>
        </div>
      )}

      {/* Slots Grid */}
      {slots.length === 0 ? (
        <EmptyState
          icon={Calendar}
          title="No booking slots"
          description="Create booking slots or use Bulk Generate to create slots from allocation schedules."
          action={
            <div className="flex gap-2 mt-4">
              <Button
                variant="secondary"
                onClick={() => { setBulkResult(null); setBulkModal(true); }}
                title="Bulk Generate Slots with Booking Availability"
              >
                <Zap className="h-4 w-4" /> Bulk Generate &amp; Booking Availability
              </Button>
              <Button variant="primary" onClick={openCreateModal}>
                <Plus className="h-4 w-4" /> Create Slot
              </Button>
            </div>
          }
        />
      ) : (
        <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
          {slots.map((slot) => (
            <SlotCard
              key={slot.slotId}
              slot={slot}
              isSelected={selectedSlotIds.includes(slot.slotId)}
              onToggleSelect={handleToggleSelect}
              onEdit={openEditModal}
              onDelete={handleDelete}
            />
          ))}
        </div>
      )}

      {/* ─── Create Slot Modal ─── */}
      <Modal
        isOpen={createModal}
        onClose={() => setCreateModal(false)}
        title="Create Booking Slot"
        subtitle="Booking Availability, Assessment Schedule and Venue are configured as separate concerns."
        size="lg"
        icon={Calendar}
      >
        <form onSubmit={(e) => { e.preventDefault(); submitSlot(slotForm, createSlotMutation.mutate); }} className="space-y-4">
          <FormSection
            icon={Clock}
            title="Booking Availability"
            hint="When students may book this window — kept strictly separate from the assessment date and the venue's operating hours."
            accent="text-emerald-600 bg-emerald-50"
          >
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Open At (date &amp; time)</label>
                <input
                  type="datetime-local"
                  value={slotForm.opensAt}
                  onChange={(e) => setSlotForm({ ...slotForm, opensAt: e.target.value })}
                  className={INPUT_CLS}
                />
                <p className="text-xs text-gray-500 mt-1">When students can start booking. Leave empty to open immediately.</p>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Booking Closes At (date &amp; time)</label>
                <input
                  type="datetime-local"
                  value={slotForm.closesAt}
                  onChange={(e) => setSlotForm({ ...slotForm, closesAt: e.target.value })}
                  className={INPUT_CLS}
                />
                <p className="text-xs text-gray-500 mt-1">Optional. Leave empty to keep booking open until the slot ends.</p>
              </div>
            </div>
            <p className="text-xs text-amber-700 bg-amber-50 border border-amber-200 rounded-lg px-2.5 py-2 mt-3 flex items-start gap-1.5">
              <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
              Open At must be earlier than the slot start. Changing it never moves the assessment date or the venue hours.
            </p>
          </FormSection>

          <FormSection
            icon={Calendar}
            title="Assessment Schedule"
            hint="The exam window itself: Slot Date + Start Time + Duration. Not changed by Booking Availability."
            accent="text-indigo-600 bg-indigo-50"
          >
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Slot Date</label>
                <input
                  type="date"
                  required
                  value={slotForm.slotDate}
                  onChange={(e) => setSlotForm({ ...slotForm, slotDate: e.target.value })}
                  className={INPUT_CLS}
                />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Start Time</label>
                <input
                  type="time"
                  required
                  value={slotForm.slotTime}
                  onChange={(e) => setSlotForm({ ...slotForm, slotTime: e.target.value })}
                  className={INPUT_CLS}
                />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Duration (minutes)</label>
                <select
                  value={slotForm.durationMinutes}
                  onChange={(e) => setSlotForm({ ...slotForm, durationMinutes: Number(e.target.value) })}
                  className={INPUT_CLS}
                >
                  <option value={30}>30 minutes</option>
                  <option value={60}>60 minutes</option>
                  <option value={90}>90 minutes</option>
                  <option value={120}>120 minutes</option>
                </select>
              </div>
            </div>
            <p className="text-xs text-gray-500 mt-2">
              The window must start and end on the same date and sit inside the venue's operating hours (set per schedule on the Venues page).
            </p>
          </FormSection>

          <FormSection
            icon={MapPin}
            title="Venue &amp; Capacity"
            hint="Seats available for this window and the venue allocations that provide them."
            accent="text-violet-600 bg-violet-50"
          >
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Max Capacity</label>
              <input
                type="number"
                required
                min="1"
                value={slotForm.maxCapacity}
                onChange={(e) => setSlotForm({ ...slotForm, maxCapacity: Number(e.target.value) })}
                className={INPUT_CLS}
              />
              <p className="text-xs text-gray-500 mt-1">
                Booking limit for this time window — it cannot exceed the combined capacity of the selected venue allocations.
              </p>
            </div>

            <div className="mt-4">
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Layers className="h-3.5 w-3.5 inline mr-1" /> Venue Allocations (capacity pools)
              </label>
              {enabledAllocations.length > 0 ? (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 max-h-48 overflow-y-auto rounded-lg border border-gray-200 p-2">
                  {enabledAllocations.map((a) => {
                    const checked = (slotForm.allocationIds || []).includes(a.allocationId);
                    return (
                      <label key={a.allocationId} className={`flex items-start gap-2 rounded-lg border px-2.5 py-2 cursor-pointer text-sm ${checked ? 'border-indigo-300 bg-indigo-50' : 'border-gray-200 bg-white hover:border-gray-300'}`}>
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={(e) => {
                            const cur = slotForm.allocationIds || [];
                            const next = e.target.checked ? [...cur, a.allocationId] : cur.filter((id) => id !== a.allocationId);
                            setSlotForm({ ...slotForm, allocationIds: next });
                          }}
                          className="mt-0.5"
                        />
                        <span>
                          <span className="flex items-center gap-1 font-medium text-gray-800">
                            <MapPin className="h-3 w-3 text-gray-400" /> {a.venue?.name || 'Venue'} — {a.name || 'Allocation'}
                          </span>
                          <span className="text-xs text-gray-500">{a.capacity} seats • priority {a.priority}</span>
                        </span>
                      </label>
                    );
                  })}
                </div>
              ) : (
                <p className="text-xs text-gray-500">No venue allocations configured.</p>
              )}
              <p className="text-xs text-gray-500 mt-1">At least one allocation is required — it also defines the venue hours the window must fit.</p>
            </div>
          </FormSection>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-2">Eligibility (Course / Level / Assessment — optional)</label>
            {(slotForm.eligibilities || []).map((el, idx) => (
              <div key={idx} className="mb-2">
                <EligibilityRowPicker
                  value={el}
                  courses={courses}
                  onChange={(next) => {
                    const nextList = [...(slotForm.eligibilities || [])];
                    nextList[idx] = next;
                    setSlotForm({ ...slotForm, eligibilities: nextList });
                  }}
                  onRemove={() => {
                    const nextList = [...(slotForm.eligibilities || [])];
                    nextList.splice(idx, 1);
                    setSlotForm({ ...slotForm, eligibilities: nextList });
                  }}
                />
              </div>
            ))}
            <button
              type="button"
              onClick={() => setSlotForm({ ...slotForm, eligibilities: [...(slotForm.eligibilities || []), { courseId: '', levelId: '', assessmentId: '' }] })}
              className="inline-flex items-center gap-1 text-sm text-indigo-600 hover:text-indigo-700 font-medium"
            >
              <Plus className="h-3.5 w-3.5" /> Add eligibility
            </button>
            <p className="text-xs text-gray-500 mt-1">
              Leave course empty for all courses, level empty for all levels, and assessment empty for all assessments of the level.
              If left empty entirely, eligibility is derived from the selected allocations.
            </p>
          </div>

          <FormSection
            icon={Users}
            title="Instructor Assignment"
            hint="Assign an instructor to supervise and monitor students attending this slot."
            accent="text-purple-600 bg-purple-50"
          >
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Assign Instructor</label>
              <select
                value={slotForm.instructorId || ''}
                onChange={(e) => setSlotForm({ ...slotForm, instructorId: e.target.value ? Number(e.target.value) : '' })}
                className={INPUT_CLS}
              >
                <option value="">-- No Instructor Assigned --</option>
                {(instructors || []).map((inst) => (
                  <option key={inst.userId} value={inst.userId}>
                    {inst.fullName || inst.email} ({inst.email})
                  </option>
                ))}
              </select>
              <p className="text-xs text-gray-500 mt-1">
                Only the assigned instructor will be able to monitor live student activity and proctoring events for this slot.
              </p>
            </div>
          </FormSection>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" type="button" onClick={() => setCreateModal(false)}>Cancel</Button>
            <Button variant="primary" type="submit" loading={createSlotMutation.isPending}>
              Create Slot
            </Button>
          </div>
        </form>
      </Modal>
      {/* ─── Edit Slot Modal ─── */}
      <Modal
        isOpen={editModal}
        onClose={() => { setEditModal(false); setEditingSlot(null); }}
        title="Edit Booking Slot"
        subtitle="Booking Availability, Assessment Schedule and Venue are configured as separate concerns."
        size="lg"
        icon={Pencil}
      >
        <form onSubmit={(e) => { e.preventDefault(); submitSlot(slotForm, (f) => updateSlotMutation.mutate({ id: editingSlot?.slotId, data: f })); }} className="space-y-4">
          <FormSection
            icon={Clock}
            title="Booking Availability"
            hint="When students may book this window — kept strictly separate from the assessment date and the venue's operating hours."
            accent="text-emerald-600 bg-emerald-50"
          >
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Open At (date &amp; time)</label>
                <input
                  type="datetime-local"
                  value={slotForm.opensAt}
                  onChange={(e) => setSlotForm({ ...slotForm, opensAt: e.target.value })}
                  className={INPUT_CLS}
                />
                <p className="text-xs text-gray-500 mt-1">When students can start booking. Leave empty to open immediately.</p>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Booking Closes At (date &amp; time)</label>
                <input
                  type="datetime-local"
                  value={slotForm.closesAt}
                  onChange={(e) => setSlotForm({ ...slotForm, closesAt: e.target.value })}
                  className={INPUT_CLS}
                />
                <p className="text-xs text-gray-500 mt-1">Optional. Leave empty to keep booking open until the slot ends.</p>
              </div>
            </div>
            <p className="text-xs text-amber-700 bg-amber-50 border border-amber-200 rounded-lg px-2.5 py-2 mt-3 flex items-start gap-1.5">
              <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
              Open At must be earlier than the slot start. Changing it never moves the assessment date or the venue hours.
            </p>
          </FormSection>

          <FormSection
            icon={Calendar}
            title="Assessment Schedule"
            hint="The exam window itself: Slot Date + Start Time + Duration. Not changed by Booking Availability."
            accent="text-indigo-600 bg-indigo-50"
          >
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Slot Date</label>
                <input
                  type="date"
                  required
                  value={slotForm.slotDate}
                  onChange={(e) => setSlotForm({ ...slotForm, slotDate: e.target.value })}
                  className={INPUT_CLS}
                />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Start Time</label>
                <input
                  type="time"
                  required
                  value={slotForm.slotTime}
                  onChange={(e) => setSlotForm({ ...slotForm, slotTime: e.target.value })}
                  className={INPUT_CLS}
                />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Duration (minutes)</label>
                <select
                  value={slotForm.durationMinutes}
                  onChange={(e) => setSlotForm({ ...slotForm, durationMinutes: Number(e.target.value) })}
                  className={INPUT_CLS}
                >
                  <option value={30}>30 minutes</option>
                  <option value={60}>60 minutes</option>
                  <option value={90}>90 minutes</option>
                  <option value={120}>120 minutes</option>
                </select>
              </div>
            </div>
            <p className="text-xs text-gray-500 mt-2">
              The window must start and end on the same date and sit inside the venue's operating hours (set per schedule on the Venues page).
            </p>
          </FormSection>

          <FormSection
            icon={MapPin}
            title="Venue &amp; Capacity"
            hint="Seats available for this window and the venue allocations that provide them."
            accent="text-violet-600 bg-violet-50"
          >
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Max Capacity</label>
              <input
                type="number"
                required
                min="1"
                value={slotForm.maxCapacity}
                onChange={(e) => setSlotForm({ ...slotForm, maxCapacity: Number(e.target.value) })}
                className={INPUT_CLS}
              />
              <p className="text-xs text-gray-500 mt-1">
                Booking limit for this time window — it cannot exceed the combined capacity of the selected venue allocations.
              </p>
            </div>

            <div className="mt-4">
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Layers className="h-3.5 w-3.5 inline mr-1" /> Venue Allocations (capacity pools)
              </label>
              {enabledAllocations.length > 0 ? (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 max-h-48 overflow-y-auto rounded-lg border border-gray-200 p-2">
                  {enabledAllocations.map((a) => {
                    const checked = (slotForm.allocationIds || []).includes(a.allocationId);
                    return (
                      <label key={a.allocationId} className={`flex items-start gap-2 rounded-lg border px-2.5 py-2 cursor-pointer text-sm ${checked ? 'border-indigo-300 bg-indigo-50' : 'border-gray-200 bg-white hover:border-gray-300'}`}>
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={(e) => {
                            const cur = slotForm.allocationIds || [];
                            const next = e.target.checked ? [...cur, a.allocationId] : cur.filter((id) => id !== a.allocationId);
                            setSlotForm({ ...slotForm, allocationIds: next });
                          }}
                          className="mt-0.5"
                        />
                        <span>
                          <span className="flex items-center gap-1 font-medium text-gray-800">
                            <MapPin className="h-3 w-3 text-gray-400" /> {a.venue?.name || 'Venue'} — {a.name || 'Allocation'}
                          </span>
                          <span className="text-xs text-gray-500">{a.capacity} seats • priority {a.priority}</span>
                        </span>
                      </label>
                    );
                  })}
                </div>
              ) : (
                <p className="text-xs text-gray-500">No venue allocations configured.</p>
              )}
              <p className="text-xs text-gray-500 mt-1">At least one allocation is required — it also defines the venue hours the window must fit.</p>
            </div>
          </FormSection>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-2">Eligibility (Course / Level / Assessment — optional)</label>
            {(slotForm.eligibilities || []).map((el, idx) => (
              <div key={idx} className="mb-2">
                <EligibilityRowPicker
                  value={el}
                  courses={courses}
                  onChange={(next) => {
                    const nextList = [...(slotForm.eligibilities || [])];
                    nextList[idx] = next;
                    setSlotForm({ ...slotForm, eligibilities: nextList });
                  }}
                  onRemove={() => {
                    const nextList = [...(slotForm.eligibilities || [])];
                    nextList.splice(idx, 1);
                    setSlotForm({ ...slotForm, eligibilities: nextList });
                  }}
                />
              </div>
            ))}
            <button
              type="button"
              onClick={() => setSlotForm({ ...slotForm, eligibilities: [...(slotForm.eligibilities || []), { courseId: '', levelId: '', assessmentId: '' }] })}
              className="inline-flex items-center gap-1 text-sm text-indigo-600 hover:text-indigo-700 font-medium"
            >
              <Plus className="h-3.5 w-3.5" /> Add eligibility
            </button>
            <p className="text-xs text-gray-500 mt-1">
              Leave course empty for all courses, level empty for all levels, and assessment empty for all assessments of the level.
              If left empty entirely, eligibility is derived from the selected allocations.
            </p>
          </div>

          {editingSlot && (
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Status</label>
              <select
                value={slotForm.status || editingSlot.status}
                onChange={(e) => setSlotForm({ ...slotForm, status: e.target.value })}
                className={INPUT_CLS}
              >
                <option value="ACTIVE">Active</option>
                <option value="CLOSED">Closed</option>
                <option value="ARCHIVED">Archived</option>
              </select>
            </div>
          )}

          <FormSection
            icon={Users}
            title="Instructor Assignment"
            hint="Assign or reassign an instructor to supervise and monitor students attending this slot."
            accent="text-purple-600 bg-purple-50"
          >
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Assigned Instructor</label>
              <select
                value={slotForm.instructorId || ''}
                onChange={(e) => setSlotForm({ ...slotForm, instructorId: e.target.value ? Number(e.target.value) : '' })}
                className={INPUT_CLS}
              >
                <option value="">-- No Instructor Assigned --</option>
                {(instructors || []).map((inst) => (
                  <option key={inst.userId} value={inst.userId}>
                    {inst.fullName || inst.email} ({inst.email})
                  </option>
                ))}
              </select>
              <p className="text-xs text-gray-500 mt-1">
                Admins can assign, update, or reassign instructors. Only the assigned instructor can monitor this slot.
              </p>
            </div>
          </FormSection>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" type="button" onClick={() => { setEditModal(false); setEditingSlot(null); }}>Cancel</Button>
            <Button variant="primary" type="submit" loading={updateSlotMutation.isPending}>
              Save Changes
            </Button>
          </div>
        </form>
      </Modal>
      {/* ─── Bulk Generate Modal ─── */}
      <Modal
        isOpen={bulkModal}
        onClose={resetBulkModal}
        title="Bulk Generate Slots & Booking Availability"
        subtitle="Generate booking slots from allocation schedules with configurable Booking Availability for selected dates."
        size="lg"
        icon={Zap}
      >
        <div className="space-y-4">
          {bulkResult ? (
            /* ── Generation report: per-Slot-Date counts + Open At warnings ── */
            <div className="space-y-4">
              {bulkResult.totalGenerated > 0 || bulkResult.totalSynced > 0 ? (
                <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4">
                  <div className="flex items-center gap-2 text-emerald-800 font-semibold text-sm">
                    <CheckCircle2 className="h-4 w-4" />
                    {bulkResult.totalGenerated || 0} slot(s) generated
                    {bulkResult.totalSynced ? ` • ${bulkResult.totalSynced} existing window(s) re-synced` : ''}
                    {bulkResult.totalSkipped ? ` • ${bulkResult.totalSkipped} skipped` : ''}
                  </div>
                  <p className="text-xs text-emerald-700 mt-1">
                    {bulkResult.opensAt
                      ? `Every new window received custom Booking Availability (Open At: ${fmtDateTime(bulkResult.opensAt)}${bulkResult.closesAt ? `, Closes At: ${fmtDateTime(bulkResult.closesAt)}` : ''}).`
                      : 'Every new window received its Booking Availability (Open At) from the schedule covering its Slot Date.'}
                    Existing windows keep the Open At they already had.
                  </p>
                </div>
              ) : (
                <div className="rounded-xl border border-amber-200 bg-amber-50 p-4">
                  <div className="flex items-center gap-2 text-amber-800 font-semibold text-sm">
                    <AlertCircle className="h-4 w-4" />
                    No slots were generated{bulkResult.totalSynced ? ` (${bulkResult.totalSynced} existing window(s) re-synced)` : ''}
                  </div>
                  <p className="text-xs text-amber-700 mt-1">
                    Date-less recurring schedules only generate for Slot Dates you pick in the Generate dialog.
                    Select one or more dates and run again.
                  </p>
                </div>
              )}

              {Object.keys(bulkResult.generatedByDate || {}).length > 0 && (
                <div>
                  <p className="text-sm font-medium text-gray-700 mb-2">Slots per Slot Date</p>
                  <div className="max-h-56 overflow-y-auto rounded-lg border border-gray-200 divide-y divide-gray-100">
                    {Object.entries(bulkResult.generatedByDate).sort().map(([date, count]) => (
                      <div key={date} className="flex items-center justify-between px-3 py-2 text-sm">
                        <span className="flex items-center gap-2 text-gray-700">
                          <Calendar className="h-3.5 w-3.5 text-indigo-500" />
                          {new Date(date + 'T00:00:00').toLocaleDateString('en-GB', { day: '2-digit', month: '2-digit', year: 'numeric' })}
                        </span>
                        <span className="font-semibold text-gray-900">
                          {count} slot{count === 1 ? '' : 's'}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {(bulkResult.warnings || []).length > 0 && (
                <div className="rounded-lg border border-amber-200 bg-amber-50 p-3">
                  <p className="text-xs font-semibold text-amber-800 flex items-center gap-1 mb-1.5">
                    <AlertCircle className="h-3.5 w-3.5" />
                    {bulkResult.totalSkipped > 0
                      ? 'Skipped windows — Booking Availability (Open At) was not before the slot start'
                      : 'Generation notes'}
                  </p>
                  <ul className="space-y-1 text-xs text-amber-800 list-disc list-inside max-h-40 overflow-y-auto">
                    {bulkResult.warnings.map((w, i) => (
                      <li key={i}>{w}</li>
                    ))}
                  </ul>
                </div>
              )}

              <div className="flex justify-end gap-2">
                <Button variant="secondary" onClick={() => setBulkResult(null)}>Generate more</Button>
                <Button variant="primary" onClick={resetBulkModal}>Done</Button>
              </div>
            </div>
          ) : (
            <>
              <div className="bg-amber-50 border border-amber-200 rounded-lg p-3">
                <p className="text-sm text-amber-800">
                  <AlertCircle className="h-4 w-4 inline mr-1" />
                  Select one or more Slot Dates below and optionally configure Booking Availability. Schedules without a fixed date
                  range only generate for the dates you pick — an empty list produces nothing.
                  Existing slots will not be duplicated and keep their Open At.
                </p>
              </div>

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-2">Select Slot Date(s)</label>
                <div className="flex items-start gap-2">
                  <input
                    type="date"
                    value={bulkDateInput}
                    onChange={(e) => setBulkDateInput(e.target.value)}
                    className={INPUT_CLS}
                  />
                  <Button
                    variant="secondary"
                    type="button"
                    disabled={!bulkDateInput || bulkSelectedDates.includes(bulkDateInput)}
                    onClick={() => {
                      if (bulkDateInput && !bulkSelectedDates.includes(bulkDateInput)) {
                        setBulkSelectedDates([...bulkSelectedDates, bulkDateInput].sort());
                        setBulkDateInput('');
                      }
                    }}
                  >
                    <Plus className="h-4 w-4" /> Add
                  </Button>
                  <Button
                    variant="outline"
                    type="button"
                    onClick={() => { setBulkSelectedDates([]); }}
                    disabled={bulkSelectedDates.length === 0}
                  >
                    <X className="h-4 w-4" /> Clear
                  </Button>
                </div>

                {bulkSelectedDates.length > 0 && (
                  <div className="flex flex-wrap gap-1 mt-2">
                    {bulkSelectedDates.map((d) => (
                      <span key={d} className="inline-flex items-center gap-1 px-2 py-1 bg-indigo-50 text-indigo-700 rounded-full text-xs">
                        <Calendar className="h-3 w-3" />
                        {new Date(d + 'T00:00:00').toLocaleDateString('en-GB', { day: '2-digit', month: '2-digit', year: 'numeric' })}
                        <button
                          type="button"
                          onClick={() => setBulkSelectedDates(bulkSelectedDates.filter((x) => x !== d))}
                          className="text-indigo-400 hover:text-indigo-700"
                          aria-label={`Remove ${d}`}
                        >
                          <X className="h-3 w-3" />
                        </button>
                      </span>
                    ))}
                  </div>
                )}
              </div>

              <FormSection
                icon={Clock}
                title="Booking Availability"
                hint="When students may book these generated windows — kept strictly separate from the assessment dates and venue hours."
                accent="text-emerald-600 bg-emerald-50"
              >
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Open At (date &amp; time)</label>
                    <input
                      type="datetime-local"
                      value={bulkOpensAt}
                      onChange={(e) => setBulkOpensAt(e.target.value)}
                      className={INPUT_CLS}
                    />
                    <p className="text-xs text-gray-500 mt-1">When students can start booking. Leave empty to derive from schedule.</p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Booking Closes At (date &amp; time)</label>
                    <input
                      type="datetime-local"
                      value={bulkClosesAt}
                      onChange={(e) => setBulkClosesAt(e.target.value)}
                      className={INPUT_CLS}
                    />
                    <p className="text-xs text-gray-500 mt-1">Optional. Leave empty to keep booking open until each slot ends.</p>
                  </div>
                </div>
                <p className="text-xs text-amber-700 bg-amber-50 border border-amber-200 rounded-lg px-2.5 py-2 mt-3 flex items-start gap-1.5">
                  <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                  Open At must be earlier than the slot start. Generated slots starting at or before Open At will be skipped.
                </p>
              </FormSection>

              <div className="flex justify-end gap-2">
                <Button variant="secondary" onClick={resetBulkModal}>Cancel</Button>
                <Button
                  variant="primary"
                  loading={bulkGenerateMutation.isPending}
                  onClick={handleBulkSubmit}
                >
                  <RefreshCw className="h-4 w-4" /> Generate Slots
                </Button>
              </div>
            </>
          )}
        </div>
      </Modal>

      {/* ─── Bulk Delete Modal ────────────────────────────── */}
      <Modal
        isOpen={bulkDeleteModal}
        onClose={() => setBulkDeleteModal(false)}
        title="Delete Booking Slots"
        subtitle="Delete slots by status or selection"
        icon={Trash2}
        size="md"
      >
        <div className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">
              Selection Option
            </label>
            <select
              value={deleteOption}
              onChange={(e) => setDeleteOption(e.target.value)}
              className={INPUT_CLS}
            >
              <option value="EXPIRED">Expired Slots ({statusCounts.EXPIRED})</option>
              <option value="ACTIVE">Active Slots ({statusCounts.ACTIVE})</option>
              <option value="CLOSED">Closed Slots ({statusCounts.CLOSED})</option>
              <option value="ARCHIVED">Archived Slots ({statusCounts.ARCHIVED})</option>
              <option value="ALL">All Slots ({statusCounts.ALL})</option>
              {selectedSlotIds.length > 0 && (
                <option value="SELECTED">Selected Slots ({selectedSlotIds.length})</option>
              )}
            </select>
          </div>

          <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-xs text-amber-800 leading-relaxed">
            <p className="font-semibold text-amber-900 mb-1 flex items-center gap-1.5">
              <AlertCircle className="h-4 w-4 text-amber-600 shrink-0" />
              {deleteOption === 'EXPIRED' && `Deleting ${statusCounts.EXPIRED} Expired Slot(s)`}
              {deleteOption === 'ACTIVE' && `Deleting ${statusCounts.ACTIVE} Active Slot(s)`}
              {deleteOption === 'CLOSED' && `Deleting ${statusCounts.CLOSED} Closed Slot(s)`}
              {deleteOption === 'ARCHIVED' && `Deleting ${statusCounts.ARCHIVED} Archived Slot(s)`}
              {deleteOption === 'ALL' && `Deleting All ${statusCounts.ALL} Slot(s)`}
              {deleteOption === 'SELECTED' && `Deleting ${selectedSlotIds.length} Selected Slot(s)`}
            </p>
            <p>
              {deleteOption === 'EXPIRED'
                ? 'All expired slots and their stale booking records will be removed, and affected student level progress will be reconciled. This cannot be undone.'
                : 'Any slots with active student bookings cannot be deleted and will be safely preserved. This action cannot be undone.'}
            </p>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setBulkDeleteModal(false)}>
              Cancel
            </Button>
            <Button
              variant="danger"
              loading={bulkDeleteMutation.isPending}
              disabled={
                (deleteOption === 'SELECTED' ? selectedSlotIds.length : (statusCounts[deleteOption] || 0)) === 0
              }
              onClick={handleConfirmBulkDelete}
            >
              <Trash2 className="h-4 w-4 mr-1.5" />
              {deleteOption === 'SELECTED'
                ? `Delete ${selectedSlotIds.length} Selected`
                : `Delete ${deleteOption.charAt(0) + deleteOption.slice(1).toLowerCase()} Slots`}
            </Button>
          </div>
        </div>
      </Modal>

      <ConfirmDialog
        isOpen={!!confirmDeleteSlot}
        onClose={() => setConfirmDeleteSlot(null)}
        title="Delete Booking Slot"
        message="Delete this booking slot? This cannot be undone."
        confirmLabel="Delete"
        onConfirm={() => {
          if (confirmDeleteSlot) deleteSlotMutation.mutate(confirmDeleteSlot);
          setConfirmDeleteSlot(null);
        }}
      />
    </div>
  );
}
