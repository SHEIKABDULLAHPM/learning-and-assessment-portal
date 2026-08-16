-- V029: Server-persisted lesson progress.
--
-- Tracks which lessons a student has completed, per course. This replaces the
-- localStorage-only completion state in the course player: localStorage remains
-- an offline fallback, but the server is now the source of truth so progress
-- follows the student across devices/browsers.
--
--   mysql -u root -p learning_assessment_portal < sql/migrations/V029__create_lesson_progress.sql
--   (or restore from a dump and re-run; the SchemaMigrationConfig guard also
--    creates this table automatically at startup)
CREATE TABLE IF NOT EXISTS lesson_progress (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id INT NOT NULL,
  lesson_id BIGINT NOT NULL,
  completed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_lesson_progress_user_lesson (user_id, lesson_id),
  KEY idx_lesson_progress_user (user_id),
  KEY idx_lesson_progress_lesson (lesson_id),
  CONSTRAINT fk_lesson_progress_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE,
  CONSTRAINT fk_lesson_progress_lesson FOREIGN KEY (lesson_id) REFERENCES lessons (lesson_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
