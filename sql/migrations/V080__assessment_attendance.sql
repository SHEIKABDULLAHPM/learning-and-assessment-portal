-- V072: Instructor-marked assessment attendance.
--
-- Until now attendance was a CLIENT-SIDE SELF-DECLARATION: the student's browser
-- held a `useState('PRESENT')` flag and let the student pick their own
-- Present/Absent before entering the exam. There was no server record at all, so
-- the "attendance" step was advisory only — a student could skip it, and nothing
-- tied a seat in a booked slot to a verified human being.
--
-- This migration adds the authoritative record: ONE row per booking (a booking is
-- exactly one student's seat in one slot for one assessment), defaulting to ABSENT.
-- The student cannot change it; only the assessment's owning instructor (or an
-- admin) can, and the backend refuses to let an ABSENT student launch the exam.
--
-- Design notes:
--   * keyed on booking_id, NOT (student, assessment). A student may re-book after
--     being marked absent, and each new booking must therefore start ABSENT again —
--     carrying a stale PRESENT across a new seat would be a security hole.
--   * status defaults to ABSENT at the database level, so even a row inserted by
--     hand, a migration, or a future code path that forgets the status cannot
--     accidentally grant access. Defaulting to PRESENT would fail open.
--   * marked_by / marked_at record WHO decided and WHEN, so an instructor's
--     roll-call is auditable after the fact.
--   * ON DELETE CASCADE on all three parents keeps the row out of the way when a
--     booking, assessment, or user is deleted — including the JPQL bulk deletes in
--     AssessmentService.deleteAssessment, which the database cascade still fires
--     for because they remove the parent row itself.
--
-- Existing rows are backfilled as ABSENT for every current active booking, which
-- is the safe direction: an unmarked student must not gain access because the
-- feature was switched on mid-cycle.

CREATE TABLE IF NOT EXISTS assessment_attendance (
    attendance_id   BIGINT      NOT NULL AUTO_INCREMENT,
    booking_id      BIGINT      NOT NULL,
    assessment_id   BIGINT      NOT NULL,
    slot_id         BIGINT      NULL,
    student_id      INT         NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'ABSENT',
    marked_by       INT         NULL,
    marked_at       DATETIME    NULL,
    created_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (attendance_id),
    CONSTRAINT uq_attendance_booking UNIQUE (booking_id),
    CONSTRAINT fk_attendance_booking
        FOREIGN KEY (booking_id) REFERENCES student_bookings (booking_id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (assessment_id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_student
        FOREIGN KEY (student_id) REFERENCES users (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_marker
        FOREIGN KEY (marked_by) REFERENCES users (user_id) ON DELETE SET NULL
);

-- The instructor roll-call lists by assessment; the student gate looks up by
-- booking. Both are hot paths on every exam-start request.
CREATE INDEX idx_attendance_assessment ON assessment_attendance (assessment_id, status);
CREATE INDEX idx_attendance_student ON assessment_attendance (student_id, assessment_id);

-- Backfill every currently-active booking as ABSENT. INSERT IGNORE keeps this
-- idempotent and safe to re-run.
INSERT IGNORE INTO assessment_attendance (booking_id, assessment_id, slot_id, student_id, status)
SELECT b.booking_id, b.assessment_id, b.slot_id, b.student_id, 'ABSENT'
FROM student_bookings b
WHERE b.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS');