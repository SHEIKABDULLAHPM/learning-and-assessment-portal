-- ============================================================
-- CLEANUP SCRIPT: Delete all data except admin, instructor,
-- assessment categories, assessment types, and instructor type
-- assignments. Database structure (tables, FKs, indexes) is
-- preserved.
-- ============================================================

SET FOREIGN_KEY_CHECKS = 0;

-- ─── Assessment lifecycle data ──────────────────────────────
DELETE FROM execution_jobs;
DELETE FROM assessment_submissions;
DELETE FROM assessment_test_cases;
DELETE FROM time_extensions;
DELETE FROM assessment_results;
DELETE FROM assessment_attempts;
DELETE FROM assessment_slots;
DELETE FROM assessment_questions;

-- ─── Assessment definitions (but NOT categories/types) ──────
DELETE FROM proctoring_policies;
DELETE FROM assessments;

-- ─── Proctoring ─────────────────────────────────────────────
DELETE FROM proctoring_violations;
DELETE FROM proctoring_sessions;
DELETE FROM proctoring_action_approvals;

-- ─── Courses, modules, lessons, quizzes ─────────────────────
DELETE FROM lesson_progress;
DELETE FROM lessons;
DELETE FROM quizattempts;
DELETE FROM quizzes;
DELETE FROM modules;
DELETE FROM course_enrollments;
DELETE FROM courses;

-- ─── Practice ───────────────────────────────────────────────
DELETE FROM practice_submissions;
DELETE FROM test_cases;
DELETE FROM practice_problems;

-- ─── User data (but NOT admin/instructor users) ─────────────
DELETE FROM coding_profiles;
DELETE FROM refresh_tokens;
DELETE FROM password_reset_tokens;
DELETE FROM ai_capacity_leases;

-- Delete STUDENT users only — preserve admin (5) and instructor (2)
DELETE FROM users WHERE role = 'STUDENT';

-- ─── System / audit ─────────────────────────────────────────
DELETE FROM audit_events;
DELETE FROM system_settings;

SET FOREIGN_KEY_CHECKS = 1;

-- ─── Verify ─────────────────────────────────────────────────
-- Should show only admin + instructor
SELECT user_id, email, role FROM users ORDER BY user_id;
-- Should show categories preserved
SELECT category_id, name FROM assessment_categories ORDER BY category_id;
-- Should show types preserved
SELECT type_id, name FROM assessment_types ORDER BY type_id;
-- Should show instructor assignments preserved
SELECT id, user_id, type_id FROM instructor_type_assignments ORDER BY id;
