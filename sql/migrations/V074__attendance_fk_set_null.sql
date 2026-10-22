-- V074: assessment_attendance must outlive the transient booking it describes.
--
-- Background
-- ----------
-- V072 built assessment_attendance with:
--
--     booking_id BIGINT NOT NULL  +  FK ... ON DELETE CASCADE
--     slot_id    BIGINT NULL      +  FK ... ON DELETE NO ACTION  (Hibernate auto-name)
--
-- Both rules are wrong for a HISTORY table that sits on top of a transient parent:
--
--   1. booking_id CASCADE deletes the attendance record whenever the parent booking goes
--      away. The retention sweep (BookingEngine.cleanupExpiredSlots) deletes expired
--      slots together with their bookings after the admin-configured
--      system_settings.booking_slot_cleanup_hours, so every PRESENT/ABSENT mark, its
--      marker and its markedAt timestamp were silently destroyed exactly when an
--      administrator asked the system to forget the SLOT. Attendance history, not
--      booking state, is what an auditor needs.
--
--   2. slot_id NO ACTION has the opposite failure: it REFUSES to delete. The retention
--      sweep deletes booking_slots rows, and an attendance row pointing at that slot
--      makes the foreign key raise, which rolls back the whole per-slot transaction —
--      so one marked student permanently blocks the cleanup of their slot. (Live
--      evidence: attendance row for booking 99907 references EXPIRED slot 9117.)
--
-- Why SET NULL on both
-- --------------------
-- student_bookings and booking_slots are transient by design (retention sweep, admin
-- slot delete, course/assessment cascade, removeBookingByStaff). ON DELETE SET NULL is
-- strictly weaker than both CASCADE and NO ACTION: it can never turn a previously
-- successful delete into a failure, and it keeps the permanent audit row while clearing
-- only the pointer. assessment_attempts.booking_id got the same treatment in V073.
--
-- A NULL booking_id here is a documented, handled state: roll-call sheets are built from
-- the bookings that are still in the attendance window, so an orphaned row simply stops
-- being rendered, while history readers keep returning it with its status/timestamps.
-- The unique index uq_attendance_booking is unaffected — MySQL allows repeated NULLs.
--
-- booking_id is widened to NULL first: MySQL refuses to create an ON DELETE SET NULL
-- foreign key on a NOT NULL column (error 1832). Both alters are guarded and idempotent.

SET @db = DATABASE();

-- ── 1. booking_id: NOT NULL → NULL ────────────────────────────────────────────
SET @col = (
    SELECT IS_NULLABLE
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db
      AND TABLE_NAME = 'assessment_attendance'
      AND COLUMN_NAME = 'booking_id'
    LIMIT 1
);

SET @do = IF(@col IS NULL OR @col = 'YES', 'SELECT 1',
    'ALTER TABLE assessment_attendance MODIFY COLUMN booking_id BIGINT NULL');
PREPARE stmt FROM @do;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ── 2. booking_id FK: CASCADE → SET NULL ──────────────────────────────────────
SET @fk = (
    SELECT rc.CONSTRAINT_NAME
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    JOIN information_schema.KEY_COLUMN_USAGE kcu
      ON kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME
     AND kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.TABLE_NAME = 'assessment_attendance'
      AND kcu.COLUMN_NAME = 'booking_id'
    LIMIT 1
);

SET @rule = (
    SELECT rc.DELETE_RULE
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.CONSTRAINT_NAME = @fk
);

-- CONCAT, not '+': in MySQL + is arithmetic, so 'ALTER TABLE...' + @fk evaluates to 0
-- and PREPARE then fails with a syntax error near '0'.
SET @drop = IF(@fk IS NULL OR @rule = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_attendance DROP FOREIGN KEY `', @fk, '`'));
PREPARE s1 FROM @drop;
EXECUTE s1;
DEALLOCATE PREPARE s1;

SET @add = IF(@fk IS NULL OR @rule = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_attendance ADD CONSTRAINT `', @fk,
           '` FOREIGN KEY (booking_id) REFERENCES student_bookings(booking_id) ON DELETE SET NULL'));
PREPARE s2 FROM @add;
EXECUTE s2;
DEALLOCATE PREPARE s2;

-- ── 3. slot_id FK: NO ACTION → SET NULL (otherwise the sweep FK-fails) ────────
SET @fk3 = (
    SELECT rc.CONSTRAINT_NAME
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    JOIN information_schema.KEY_COLUMN_USAGE kcu
      ON kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME
     AND kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.TABLE_NAME = 'assessment_attendance'
      AND kcu.COLUMN_NAME = 'slot_id'
    LIMIT 1
);

SET @rule3 = (
    SELECT rc.DELETE_RULE
    FROM information_schema.REFERENTIAL_CONSTRAINTS rc
    WHERE rc.CONSTRAINT_SCHEMA = @db
      AND rc.CONSTRAINT_NAME = @fk3
);

SET @drop3 = IF(@fk3 IS NULL OR @rule3 = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_attendance DROP FOREIGN KEY `', @fk3, '`'));
PREPARE s3 FROM @drop3;
EXECUTE s3;
DEALLOCATE PREPARE s3;

SET @add3 = IF(@fk3 IS NULL OR @rule3 = 'SET NULL', 'SELECT 1',
    CONCAT('ALTER TABLE assessment_attendance ADD CONSTRAINT `', @fk3,
           '` FOREIGN KEY (slot_id) REFERENCES booking_slots(slot_id) ON DELETE SET NULL'));
PREPARE s4 FROM @add3;
EXECUTE s4;
DEALLOCATE PREPARE s4;
