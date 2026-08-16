import { useState } from "react";
import {
  useQuery,
  useMutation,
  useQueryClient,
  useQueries,
} from "@tanstack/react-query";
import { Link } from "react-router-dom";
import {
  Calendar,
  Clock,
  MapPin,
  CheckCircle2,
  AlertCircle,
  ArrowRight,
  Lock,
  Unlock,
  ShieldCheck,
} from "lucide-react";
import { useAuth } from "../../hooks/useAuth";
import {
  getAvailableAssessments,
  getMySlots,
  bookSlot,
  getSlotSchedule,
  getAssessmentUnlockStatus,
  ASSESSMENT_STATUS,
  SLOT_STATUS,
} from "../../features/assessment/assessmentService";
import { isStudentBlockedForAssessment } from "../../features/proctoring/proctoringService";
import SlotCalendar from "../../components/student/SlotCalendar";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import ConfirmDialog from "../../components/common/ConfirmDialog";
import PageHeader from "../../components/common/PageHeader";
import Button, { buttonVariants } from "../../components/ui/Button";
import Badge from "../../components/ui/Badge";
import { cn } from "../../lib/utils";
import toast from "react-hot-toast";

export default function AssessmentSlotsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState("available");
  const [selectedSlots, setSelectedSlots] = useState({});
  const [confirmBooking, setConfirmBooking] = useState(null);

  const { data: availableAssessments = [], isLoading: loadingAvailable } =
    useQuery({
      queryKey: ["available-assessments"],
      queryFn: getAvailableAssessments,
    });

  const { data: mySlots = [], isLoading: loadingSlots } = useQuery({
    queryKey: ["my-slots", user?.userId],
    queryFn: () => getMySlots(user?.userId),
    enabled: !!user?.userId,
  });

  // Fetch unlock status for each assessment
  const unlockQueries = useQueries({
    queries: availableAssessments.map((assessment) => ({
      queryKey: ["assessment-unlock", assessment.assessmentId, user?.userId],
      queryFn: () =>
        getAssessmentUnlockStatus(assessment.assessmentId, user?.userId),
      enabled: !!user?.userId,
    })),
  });

  const unlockStatusByAssessment = availableAssessments.reduce(
    (acc, assessment, idx) => {
      acc[assessment.assessmentId] = unlockQueries[idx]?.data || {
        unlocked: false,
        reason: "Checking...",
      };
      return acc;
    },
    {},
  );

  const slotScheduleQueries = useQueries({
    queries: availableAssessments.map((assessment) => ({
      queryKey: ["slot-schedule", assessment.assessmentId],
      queryFn: () => getSlotSchedule(assessment.assessmentId),
      enabled: activeTab === "available",
    })),
  });

  const slotSchedulesByAssessment = availableAssessments.reduce(
    (acc, assessment, idx) => {
      acc[assessment.assessmentId] = slotScheduleQueries[idx]?.data || [];
      return acc;
    },
    {},
  );

  const bookMutation = useMutation({
    mutationFn: ({ assessmentId, payload }) =>
      bookSlot(assessmentId, user.userId, payload),
    onSuccess: () => {
      toast.success("Slot booked successfully!");
      queryClient.invalidateQueries({ queryKey: ["available-assessments"] });
      queryClient.invalidateQueries({ queryKey: ["my-slots"] });
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || "Failed to book slot");
    },
  });

  const activeBookingStatuses = new Set(["BOOKED", "CONFIRMED", "IN_PROGRESS"]);
  const bookedAssessmentIds = new Set(
    mySlots
      .filter((s) => activeBookingStatuses.has(s.status))
      .map((s) => s.assessment?.assessmentId),
  );

  // If an instructor terminated/rejected the student's session, they are locked
  // out until a reattempt is granted — disable the Start button in that case.
  const blockedQueries = useQueries({
    queries: [...bookedAssessmentIds]
      .filter((id) => id != null)
      .map((assessmentId) => ({
        queryKey: ["assessment-blocked", assessmentId, user?.userId],
        queryFn: () => isStudentBlockedForAssessment(assessmentId),
        enabled: !!user?.userId,
        refetchInterval: 5000,
        staleTime: 3000,
      })),
  });

  const blockedAssessmentIds = new Set(
    [...bookedAssessmentIds]
      .filter((id) => id != null)
      .filter((_, idx) => blockedQueries[idx]?.data?.blocked === true),
  );

  // Slot windows are defined in Indian Standard Time (Asia/Kolkata), so all
  // slot date/time formatting renders in IST regardless of the browser's zone.
  const IST_TIME_ZONE = "Asia/Kolkata";

  const formatDate = (dateStr) => {
    if (!dateStr) return "";
    const d = new Date(dateStr);
    return d.toLocaleDateString("en-US", {
      weekday: "short",
      year: "numeric",
      month: "short",
      day: "numeric",
      timeZone: IST_TIME_ZONE,
    });
  };

  const formatTime = (dateStr) => {
    if (!dateStr) return "";
    const d = new Date(dateStr);
    return d.toLocaleTimeString("en-US", {
      hour: "2-digit",
      minute: "2-digit",
      timeZone: IST_TIME_ZONE,
    });
  };

  const formatSlotTime = (timeStr) => {
    if (!timeStr) return "";
    const [h, m] = timeStr.split(":").map(Number);
    // Interpret "HH:mm" as IST wall-clock time. IST is UTC+05:30, so the
    // matching instant is UTC (h-5, m-30); formatting it back in IST yields
    // the original wall-clock time regardless of the browser's timezone.
    const d = new Date(Date.UTC(2000, 0, 1, h - 5, m - 30));
    return d.toLocaleTimeString("en-US", {
      hour: "2-digit",
      minute: "2-digit",
      timeZone: IST_TIME_ZONE,
    });
  };

  if (loadingAvailable || loadingSlots) {
    return <LoadingSpinner message="Loading assessments..." className="h-64" />;
  }

  const tabs = [
    { key: "available", label: "Available Assessments" },
    { key: "booked", label: "My Bookings" },
  ];

  return (
    <div className="animate-fadeIn">
      <PageHeader
        title="Assessment Slots"
        subtitle="View available assessments and manage your bookings."
      />

      {/* Tabs */}
      <div className="inline-flex items-center gap-1 p-1 bg-slate-100 rounded-xl mb-6">
        {tabs.map((tab) => (
          <button
            key={tab.key}
            onClick={() => setActiveTab(tab.key)}
            className={cn(
              "px-4 py-2 text-sm font-medium rounded-lg transition-all duration-200",
              activeTab === tab.key
                ? "bg-white text-indigo-700 shadow-sm"
                : "text-gray-500 hover:text-gray-700",
            )}
          >
            {tab.label}
            {tab.key === "booked" && (
              <span
                className={cn(
                  "ml-1.5 inline-flex items-center justify-center min-w-5 h-5 px-1 rounded-full text-[11px] font-bold",
                  activeTab === tab.key
                    ? "bg-indigo-100 text-indigo-700"
                    : "bg-slate-200 text-gray-500",
                )}
              >
                {mySlots.length}
              </span>
            )}
          </button>
        ))}
      </div>

      {/* Available Assessments */}
      {activeTab === "available" && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {availableAssessments.length === 0 ? (
            <div className="col-span-2 text-center py-16">
              <div className="mx-auto h-16 w-16 rounded-2xl bg-indigo-50 flex items-center justify-center mb-4">
                <Calendar className="h-8 w-8 text-indigo-300" />
              </div>
              <p className="text-gray-500 font-medium">
                No assessments available at the moment.
              </p>
            </div>
          ) : (
            availableAssessments.map((assessment) => {
              const isBooked = bookedAssessmentIds.has(assessment.assessmentId);
              const unlockStatus =
                unlockStatusByAssessment[assessment.assessmentId] || {};
              const isUnlocked = unlockStatus.unlocked;
              const slotsLeft =
                assessment.totalSlots - (assessment.bookedSlots || 0);
              const schedule =
                slotSchedulesByAssessment[assessment.assessmentId] || [];

              const selected = selectedSlots[assessment.assessmentId] || {};
              const dateSchedule = schedule.find(
                (d) => d.date === selected.slotDate,
              );
              const slotSchedule = dateSchedule?.slots?.find(
                (s) => s.slotIndex === Number(selected.slotIndex),
              );
              const bookedCount = slotSchedule?.bookedCount || 0;
              const slotCapacity =
                slotSchedule?.capacity || assessment.totalSlots || 1;
              const slotsLeftInWindow = slotCapacity - bookedCount;

              return (
                <div
                  key={assessment.assessmentId}
                  className={cn(
                    "bg-white rounded-2xl border shadow-sm px-5 py-4 transition-all duration-300",
                    !isUnlocked
                      ? "border-amber-200"
                      : "border-gray-200 hover:shadow-md hover:border-indigo-200",
                  )}
                >
                  {/* Header row */}
                  <div className="flex items-center gap-2 mb-2">
                    <div className="min-w-0 flex-1">
                      <h3 className="text-[15px] font-semibold text-gray-900 leading-snug truncate">
                        {assessment.title}
                      </h3>
                      <p className="text-xs text-gray-400 truncate mt-0.5">
                        {assessment.course?.title || "Course"} ·{" "}
                        {assessment.instructor?.fullName || "Instructor"} ·{" "}
                        {assessment.durationMinutes} min
                      </p>
                    </div>
                    <span
                      className={cn(
                        "shrink-0 inline-flex items-center gap-1 px-2.5 py-1 text-[11px] font-semibold rounded-full border",
                        isUnlocked
                          ? "text-emerald-700 bg-emerald-50 border-emerald-200"
                          : "text-amber-700 bg-amber-50 border-amber-200",
                      )}
                    >
                      {isUnlocked ? (
                        <Unlock className="h-3 w-3" />
                      ) : (
                        <Lock className="h-3 w-3" />
                      )}
                      {isUnlocked ? "Unlocked" : "Locked"}
                    </span>
                  </div>

                  <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 mb-3 text-xs text-gray-500">
                    <Badge
                      variant={
                        assessment.status === "SCHEDULED" ? "blue" : "gray"
                      }
                    >
                      {ASSESSMENT_STATUS[assessment.status]?.label ||
                        assessment.status}
                    </Badge>
                    {assessment.venue && (
                      <span className="inline-flex items-center gap-1">
                        <MapPin className="h-3 w-3 text-gray-400" />
                        <span className="font-medium text-gray-600">
                          {assessment.venue}
                        </span>
                      </span>
                    )}
                    <span
                      className={cn(
                        "inline-flex items-center gap-1 font-semibold",
                        slotsLeft > 5
                          ? "text-emerald-600"
                          : slotsLeft > 0
                            ? "text-amber-600"
                            : "text-red-600",
                      )}
                    >
                      <Clock className="h-3 w-3" />
                      {slotsLeft > 0 ? `${slotsLeft} slots left` : "No slots"}
                    </span>
                  </div>

                  {assessment.description && (
                    <p className="text-xs text-gray-500 leading-relaxed mb-3 line-clamp-1">
                      {assessment.description}
                    </p>
                  )}

                  {/* Lock reason */}
                  {!isUnlocked && unlockStatus.reason && (
                    <div className="flex items-start gap-1.5 p-2.5 bg-amber-50 border border-amber-200 rounded-lg mb-3">
                      <Lock className="h-3.5 w-3.5 text-amber-600 mt-0.5 shrink-0" />
                      <p className="text-[11px] text-amber-700 leading-relaxed">
                        {unlockStatus.reason}
                      </p>
                    </div>
                  )}

                  {/* Booking UI - only show if unlocked */}
                  {isUnlocked && (
                    <div className="rounded-xl border border-gray-200 bg-slate-50/60 p-3.5 mb-3 space-y-3.5">
                      <div>
                        <label
                          htmlFor={`date-step-${assessment.assessmentId}`}
                          className="flex items-center gap-2 text-[11px] font-semibold text-gray-500 uppercase tracking-wide mb-2"
                        >
                          <span className="inline-flex h-4 w-4 items-center justify-center rounded-full bg-indigo-600 text-[10px] font-bold text-white">
                            1
                          </span>
                          Select Date
                        </label>
                        <div
                          id={`date-step-${assessment.assessmentId}`}
                          aria-live="polite"
                        >
                          <SlotCalendar
                            schedule={schedule}
                            selectedDate={selected.slotDate}
                            onSelect={(date) =>
                              setSelectedSlots((prev) => ({
                                ...prev,
                                [assessment.assessmentId]: {
                                  slotDate: date,
                                  slotIndex: "",
                                },
                              }))
                            }
                            disabled={isBooked}
                          />
                          {selected.slotDate && !isBooked && (
                            <p className="mt-1.5 text-[11px] text-gray-500 font-medium">
                              Picked:{" "}
                              <span className="text-indigo-600 font-semibold">
                                {formatDate(`${selected.slotDate}T00:00:00`)}
                              </span>
                            </p>
                          )}
                        </div>
                      </div>

                      <div className="flex flex-col sm:flex-row sm:items-end gap-2.5">
                        <div className="flex-1">
                          <label
                            htmlFor={`slot-select-${assessment.assessmentId}`}
                            className="flex items-center gap-2 text-[11px] font-semibold text-gray-500 uppercase tracking-wide mb-2"
                          >
                            <span className="inline-flex h-4 w-4 items-center justify-center rounded-full bg-indigo-600 text-[10px] font-bold text-white">
                              2
                            </span>
                            Select Time Slot
                          </label>
                          <select
                            id={`slot-select-${assessment.assessmentId}`}
                            value={selected.slotIndex || ""}
                            onChange={(e) =>
                              setSelectedSlots((prev) => ({
                                ...prev,
                                [assessment.assessmentId]: {
                                  ...(prev[assessment.assessmentId] || {}),
                                  slotIndex: e.target.value,
                                },
                              }))
                            }
                            className="w-full border border-gray-300 rounded-lg px-3 py-2.5 text-sm bg-white focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20 outline-none transition-all"
                            disabled={!selected.slotDate || isBooked}
                          >
                            <option value="">Choose slot</option>
                            {(dateSchedule?.slots || [])
                              .filter((slot) => slot.available)
                              .map((slot) => (
                                <option value={slot.slotIndex}>
                                  {slot.label} ({slot.bookedCount || 0}/
                                  {slot.capacity || "?"} booked)
                                </option>
                              ))}
                          </select>
                        </div>
                        <div className="shrink-0">
                          {isBooked ? (
                            <span className="inline-flex items-center gap-1.5 px-4 py-2.5 text-sm font-semibold text-emerald-700 bg-emerald-50 border border-emerald-200 rounded-lg whitespace-nowrap">
                              <CheckCircle2 className="h-4 w-4" />
                              Booked
                            </span>
                          ) : (
                            <Button
                              onClick={() =>
                                setConfirmBooking({
                                  assessmentId: assessment.assessmentId,
                                  payload: {
                                    slotDate: selected.slotDate,
                                    slotIndex: Number(selected.slotIndex),
                                  },
                                })
                              }
                              disabled={
                                slotsLeftInWindow <= 0 ||
                                bookMutation.isPending ||
                                !selected.slotDate ||
                                !selected.slotIndex ||
                                !slotSchedule?.available
                              }
                              loading={bookMutation.isPending}
                            >
                              {bookMutation.isPending
                                ? "Booking..."
                                : "Book Slot"}
                            </Button>
                          )}
                        </div>
                      </div>
                    </div>
                  )}

                  {!isUnlocked && (
                    <span className="text-[11px] text-amber-600 font-semibold">
                      Complete prerequisites to unlock
                    </span>
                  )}
                </div>
              );
            })
          )}
        </div>
      )}

      {/* My Bookings */}
      {activeTab === "booked" && (
        <div className="space-y-4">
          {mySlots.length === 0 ? (
            <div className="text-center py-16 bg-white rounded-2xl border border-dashed border-gray-300">
              <div className="mx-auto h-16 w-16 rounded-2xl bg-indigo-50 flex items-center justify-center mb-4">
                <AlertCircle className="h-8 w-8 text-indigo-300" />
              </div>
              <p className="text-gray-500 font-medium">
                You haven&apos;t booked any assessment slots yet.
              </p>
            </div>
          ) : (
            mySlots.map((slot) => (
              <div
                key={slot.slotId}
                className="bg-white rounded-2xl border border-gray-200 p-6 flex items-center justify-between gap-4 shadow-sm hover:shadow-md transition-shadow"
              >
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-3 mb-2 flex-wrap">
                    <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-indigo-50 to-violet-100 flex items-center justify-center shrink-0">
                      <ShieldCheck className="h-5 w-5 text-indigo-600" />
                    </div>
                    <h3 className="text-lg font-semibold text-gray-900">
                      {slot.assessment?.title || "Assessment"}
                    </h3>
                    <Badge
                      variant={
                        slot.status === "COMPLETED"
                          ? "gray"
                          : slot.status === "CANCELLED"
                            ? "red"
                            : slot.status === "EXPIRED"
                              ? "orange"
                              : "indigo"
                      }
                    >
                      {SLOT_STATUS[slot.status]?.label || slot.status}
                    </Badge>
                  </div>
                  <div className="flex flex-wrap items-center gap-5 text-sm text-gray-500 ml-12">
                    <div className="flex items-center gap-1.5">
                      <Calendar className="h-3.5 w-3.5 text-gray-400" />
                      <span className="font-medium">
                        {slot.slotDate
                          ? formatDate(`${slot.slotDate}T00:00:00`)
                          : formatDate(slot.assessment?.scheduledAt)}
                      </span>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <Clock className="h-3.5 w-3.5 text-gray-400" />
                      <span className="font-medium">
                        {slot.slotTime
                          ? formatSlotTime(slot.slotTime)
                          : formatTime(slot.assessment?.scheduledAt)}
                      </span>
                    </div>
                    {slot.assessment?.venue && (
                      <div className="flex items-center gap-1.5">
                        <MapPin className="h-3.5 w-3.5 text-gray-400" />
                        <span className="font-medium">
                          {slot.assessment.venue}
                        </span>
                      </div>
                    )}
                  </div>
                </div>

                {slot.status === "BOOKED" || slot.status === "CONFIRMED" ? (
                  blockedAssessmentIds.has(slot.assessment?.assessmentId) ? (
                    <div className="flex flex-col items-end gap-1.5 shrink-0">
                      <Button
                        variant="secondary"
                        size="md"
                        disabled
                        title="Assessment locked — awaiting instructor reattempt approval"
                      >
                        <Lock className="h-4 w-4" />
                        Locked
                      </Button>
                      <span className="text-[11px] text-red-500 font-medium">
                        Awaiting instructor reattempt approval
                      </span>
                    </div>
                  ) : (
                    <Link
                      to={`/student/assessment/${slot.assessment?.assessmentId}/guidelines`}
                      className={cn(
                        buttonVariants({ variant: "primary" }),
                        "shrink-0",
                      )}
                    >
                      Start Assessment
                      <ArrowRight className="h-4 w-4" />
                    </Link>
                  )
                ) : slot.status === "COMPLETED" ? (
                  <Link
                    to={`/student/assessment/${slot.assessment?.assessmentId}/result`}
                    className={cn(
                      buttonVariants({ variant: "secondary" }),
                      "shrink-0",
                    )}
                  >
                    View Result
                    <ArrowRight className="h-4 w-4" />
                  </Link>
                ) : slot.status === "EXPIRED" ? (
                  <div className="flex flex-col items-end gap-1.5 shrink-0">
                    <span className="inline-flex items-center gap-1.5 px-4 py-2.5 text-sm font-semibold text-orange-700 bg-orange-50 border border-orange-200 rounded-lg whitespace-nowrap">
                      <Lock className="h-4 w-4" />
                      Expired
                    </span>
                    <span className="text-[11px] text-orange-600 font-medium text-right">
                      Missed slot — closed. Book again if attempts remain.
                    </span>
                  </div>
                ) : null}
              </div>
            ))
          )}
        </div>
      )}

      <ConfirmDialog
        isOpen={!!confirmBooking}
        onClose={() => setConfirmBooking(null)}
        onConfirm={async () => {
          const cb = confirmBooking;
          setConfirmBooking(null);
          bookMutation.mutate(cb);
        }}
        title="Book Slot"
        message="Are you sure you want to book this assessment slot?"
        confirmLabel="Book"
        variant="primary"
      />
    </div>
  );
}
