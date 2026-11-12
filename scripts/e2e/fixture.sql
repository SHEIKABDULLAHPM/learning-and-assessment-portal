-- Controlled audit fixture (v2). Explicit ids 9001+ so cleanup is exact.
-- Level is deliberately NULL so no level-progress row is ever mutated by this fixture.

-- Legacy tables (no entity, still NO ACTION): clean before the assessments go.
DELETE m FROM code_review_messages m JOIN code_reviews r ON m.review_id = r.id
  WHERE r.assessment_id IN (9001,9002) OR r.title LIKE 'Audit %';
DELETE FROM code_reviews WHERE assessment_id IN (9001,9002) OR title LIKE 'Audit %';
DELETE FROM assessment_slots WHERE assessment_id IN (9001,9002);

DELETE FROM assessment_attendance WHERE assessment_id IN (9001,9002);
DELETE FROM assessment_section_progress WHERE section_id IN (9001,9002);
DELETE FROM assessment_submissions WHERE assessment_id IN (9001,9002);
DELETE v FROM proctoring_violations v JOIN proctoring_sessions s ON v.session_id = s.id
  WHERE s.assessment_id IN (9001,9002);
DELETE FROM proctoring_action_approvals WHERE assessment_id IN (9001,9002);
DELETE FROM proctoring_policies WHERE assessment_id IN (9001,9002);
DELETE FROM proctoring_sessions WHERE assessment_id IN (9001,9002);
UPDATE assessment_attempts SET result_id = NULL WHERE assessment_id IN (9001,9002);
UPDATE assessment_results SET attempt_id = NULL WHERE assessment_id IN (9001,9002);
DELETE FROM assessment_results WHERE assessment_id IN (9001,9002);
DELETE FROM assessment_attempts WHERE assessment_id IN (9001,9002);
DELETE FROM student_bookings WHERE assessment_id IN (9001,9002);
DELETE FROM booking_slots WHERE slot_id = 9001;
DELETE FROM assessment_questions WHERE assessment_id IN (9001,9002);
DELETE FROM assessment_sections WHERE assessment_id IN (9001,9002);
DELETE FROM assessments WHERE assessment_id IN (9001,9002);

-- Assessment 9001: MCQ, for the lifecycle / result / concurrency paths.
INSERT INTO assessments
  (assessment_id, created_at, description, duration_minutes, scheduled_at, status, title, venue,
   course_id, instructor_id, attempt_limit, pass_marks, result_visibility, allowed_compilers,
   category_id, type_id, linux_marked_sheet, negative_marking, question_count, marks_per_question,
   partial_credit, level_id, code_review_criteria_enabled, code_review_criteria_rules,
   code_review_max_percentage, code_review_min_percentage, code_review_require_all_tests,
   code_review_require_clean_code)
VALUES
  (9001, NOW(), 'Audit fixture - MCQ lifecycle', 60, NOW() - INTERVAL 5 MINUTE, 'SCHEDULED',
   'AUDIT-MCQ-FIXTURE', 'LAB-1', 1, 2, 3, 1, 'IMMEDIATE', NULL, 2, 6, NULL, 0, 2, 1, 0, NULL,
   0, NULL, NULL, NULL, 0, 0);

INSERT INTO assessment_sections
  (section_id, assessment_id, title, description, display_order, enabled, navigation_mode,
   category_id, type_id, marks_per_question, questions_per_attempt, max_marks, pass_marks,
   created_at, updated_at)
VALUES
  (9001, 9001, 'MCQ Section', 'audit fixture', 1, 1, 'FREE', 2, 6, 1, 2, 2, 1, NOW(), NOW());

INSERT INTO assessment_questions
  (question_id, assessment_id, section_id, section_name, title, description, difficulty, marks,
   multiple_answer, question_type, options_json, correct_answer, constraints, input_format,
   output_format, sample_input, sample_output, starter_code, verification_script)
VALUES
  (9001, 9001, 9001, 'MCQ Section', 'Audit Q1', 'Pick one', 'EASY', 1, 0, 'SINGLE_ANSWER',
   '["alpha","beta","gamma","delta"]', 'alpha', NULL, NULL, NULL, NULL, NULL, NULL, NULL),
  (9002, 9001, 9001, 'MCQ Section', 'Audit Q2', 'Pick two', 'EASY', 1, 0, 'SINGLE_ANSWER',
   '["one","two","three","four"]', 'two', NULL, NULL, NULL, NULL, NULL, NULL, NULL);

-- Assessment 9002: Linux-capable, for the terminal launch gate (F-03) and the
-- container network isolation check.
INSERT INTO assessments
  (assessment_id, created_at, description, duration_minutes, scheduled_at, status, title, venue,
   course_id, instructor_id, attempt_limit, pass_marks, result_visibility, allowed_compilers,
   category_id, type_id, linux_marked_sheet, negative_marking, question_count, marks_per_question,
   partial_credit, level_id, code_review_criteria_enabled, code_review_criteria_rules,
   code_review_max_percentage, code_review_min_percentage, code_review_require_all_tests,
   code_review_require_clean_code)
VALUES
  (9002, NOW(), 'Audit fixture - Linux terminal gate', 60, NOW() - INTERVAL 5 MINUTE, 'SCHEDULED',
   'AUDIT-LINUX-FIXTURE', 'LAB-1', 1, 2, 3, 1, 'IMMEDIATE', NULL, 3, 8, NULL, 0, 1, 1, 0, NULL,
   0, NULL, NULL, NULL, 0, 0);

INSERT INTO assessment_sections
  (section_id, assessment_id, title, description, display_order, enabled, navigation_mode,
   category_id, type_id, marks_per_question, questions_per_attempt, max_marks, pass_marks,
   created_at, updated_at)
VALUES
  (9002, 9002, 'Linux Section', 'audit fixture', 1, 1, 'FREE', 3, 8, 1, 1, 1, 1, NOW(), NOW());

-- One open slot (live now, so the roll-call window and the slot window are both open).
INSERT INTO booking_slots
  (slot_id, booked_count, closes_at, created_at, duration_minutes, end_datetime, max_capacity,
   opens_at, start_datetime, status, updated_at)
VALUES
  (9001, 2, NOW() + INTERVAL 55 MINUTE, NOW(), 60, NOW() + INTERVAL 55 MINUTE, 10,
   NOW() - INTERVAL 1 DAY, NOW() - INTERVAL 5 MINUTE, 'ACTIVE', NOW());

-- One booking per probe student (ids injected by the harness).
INSERT INTO student_bookings
  (booking_id, booked_at, created_at, status, updated_at, assessment_id, course_id, level_id,
   slot_id, student_id, allocated_allocation_id, allocated_venue_name)
VALUES
  (9101, NOW(), NOW(), 'BOOKED', NOW(), 9001, 1, NULL, 9001, {STUDENT_A}, NULL, NULL),
  (9102, NOW(), NOW(), 'BOOKED', NOW(), 9001, 1, NULL, 9001, {STUDENT_B}, NULL, NULL),
  (9103, NOW(), NOW(), 'BOOKED', NOW(), 9002, 1, NULL, 9001, {STUDENT_C}, NULL, NULL);

-- Probe students must be enrolled in the course the assessment belongs to, otherwise
-- every student-facing read is refused with 403 "Not enrolled in this course".
DELETE FROM course_enrollments WHERE student_id IN ({STUDENT_A},{STUDENT_B},{STUDENT_C}) AND course_id = 1;
INSERT INTO course_enrollments (course_id, student_id, enrolled_at, completed)
VALUES (1, {STUDENT_A}, NOW(), 0), (1, {STUDENT_B}, NOW(), 0), (1, {STUDENT_C}, NOW(), 0);

-- Deliberately NO attendance row: the fixture starts ABSENT so the gate is testable.
