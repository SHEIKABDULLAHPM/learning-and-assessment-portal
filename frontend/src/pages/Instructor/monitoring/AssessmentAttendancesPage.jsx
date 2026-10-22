import PageHeader from "../../../components/common/PageHeader";
import AttendanceRollCall from "../../../components/assessment/AttendanceRollCall";

/**
 * Live Monitoring → Assessment Attendances.
 *
 * <p><b>This page is the single unified attendance and proctoring setup interface.</b>
 * An instructor marks a student Present or Absent here. Marking Present is what grants
 * launch eligibility, and it is the ONLY thing that decides it —
 * session (webcam/screen verified). Marking ABSENT rejects the proctoring session.</p>
 *
 * <p>Default status is ABSENT: a student who has never been marked is not present, and
 * therefore cannot launch. Marking Present is what grants launch eligibility and
 * the student's proctoring setup is never separately approved.</p>
 *
 * <p>The separate "Session Approvals" workflow (listing proctored sessions awaiting
 * camera/screen review, with its own approve/reject path and a pending queue) was
 * REMOVED — it is what this roll call replaced.
 * into this roll-call. The server-enforced gate {@code assertPresentForLaunch} and the
 * attendance marking {@code PUT /api/assessments/{id}/attendance} now handle both
 * there is no second approval path and no pending queue anywhere in the product.</p>
 *
 * <p>The separation is enforced on the server, not just here:
 * {@code PUT /api/assessments/{id}/attendance} is the ONLY writer of attendance, and it
 * also decides proctoring launch eligibility. No proctoring endpoint writes
 * attendance or overrides the attendance gate.</p>
 */
export default function AssessmentAttendancesPage() {
  return (
    <div className="space-y-5">
      <PageHeader
        title="Assessment Attendances"
        subtitle="Roll-call students present so they can launch their assessment. Students are Absent by default and can only launch once you mark them Present — this roll call is the only approval they need."
        backTo="/instructor/monitoring"
        backLabel="Back to Live Monitoring"
      />

      <AttendanceRollCall />
    </div>
  );
}