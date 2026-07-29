ALTER TABLE assessment_slots
    ADD UNIQUE KEY uq_assessment_slots_assessment_student (assessment_id, student_id);