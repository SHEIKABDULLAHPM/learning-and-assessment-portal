-- V073: restore the intended delete rule on assessment_attempts.booking_id.
--
-- Background
-- ----------
-- V045 added assessment_attempts.booking_id precisely to record which student_bookings
-- row produced an attempt, and declared the FK as:
--
--     ADD CONSTRAINT fk_attempt_booking FOREIGN KEY (booking_id)
--         REFERENCES student_bookings(booking_id) ON DELETE SET NULL;
--
-- V047 then dropped the legacy slot_id, making booking_id the only booking pointer.
--
-- Two things went wrong afterwards:
--
--   1. Nothing ever WROTE the column. Neither attempt writer set it (the entity did not
--      even map it), so booking_id was NULL for every row. That also silently neutered
--      AssessmentAttemptRepository.detachFromSlots and pushed every booking lookup onto
--      the booked_at-proximity guess in AssessmentService.findBookingForAttempt.
--
--   2. The live FK is NOT the constraint V045 created -- it is an auto-named Hibernate
--      constraint with DELETE_RULE = NO ACTION, so the ON DELETE SET NULL intent was lost
--      along with the name. Nothing could correct this because the code deliberately
--      compensates instead: BookingEngine.cleanupExpiredSlots calls detachFromSlots first
--      precisely because NO ACTION would otherwise raise an FK violation.
--
-- Why this migration
-- ------------------
-- student_bookings rows are transient by design: the V065 retention sweep deletes expired
-- slots together with their bookings, and assessment/course deletion cascades remove them.
-- A NO ACTION pointer therefore has to be cleared by hand at EVERY booking-delete site
-- (retention sweep, admin slot delete, removeBookingByStaff, course/assessment cascade,
-- deleteUser). That is fragile -- a single missed site turns a routine delete into a 500.
--
-- ON DELETE SET NULL makes the database do it, which is what V045 asked for. It is
-- strictly weaker than NO ACTION, so it cannot introduce a new failure, and it keeps the
-- attempt rows themselves (the permanent audit record) intact: only the transient pointer
-- is cleared. detachFromSlots stays in place so the retention sweep's detach counter and
-- log line remain meaningful.
--
-- NOTE ON BACKFILL: existing rows are deliberately left NULL. Their bookings are almost
-- all already purged by the retention sweep, and guessing the remainder by time proximity
-- would risk mis-attributing a permanent audit record. NULL here is a documented, handled
-- state: readers fall back to the frozen slot_start_at/deadline_at snapshots on the attempt.

SET @db = DATABASE();

-- Resolve the FK that actually exists on the booking_id column, whatever it is named.
SET @fk = (
    SELECT rc.CONSTRAINT_NAME
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    JOIN information_schema.KEY_COLUMN_USAGE kcu
      ON kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME
     AND kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.TABLE_NAME = 'assessment_attempts'
      AND kcu.COLUMN_NAME = 'booking_id'
    LIMIT 1
);

SET @rule = (
    SELECT rc.DELETE_RULE
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.CONSTRAINT_NAME = @fk
);

-- Only rebuild when the rule is not already SET NULL (idempotent).
-- CONCAT, not '+': in MySQL the + operator is arithmetic, so 'ALTER TABLE...' + @fk
-- evaluates to 0 and PREPARE then fails with a syntax error near '0'.
SET @do = IF(@fk IS NULL OR @rule = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_attempts DROP FOREIGN KEY `', @fk, '`'));

PREPARE stmt FROM @do;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @do2 = IF(@fk IS NULL OR @rule = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_attempts ADD CONSTRAINT `', @fk,
           '` FOREIGN KEY (booking_id) REFERENCES student_bookings(booking_id) ON DELETE SET NULL'));

PREPARE stmt2 FROM @do2;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;