-- Add new proctoring policy columns for AI/Non-AI proctored assessment configuration
-- Run this manually against your MySQL database, or switch to ddl-auto=update temporarily.
--
-- Usage:
--   mysql -u root -p learning_assessment_portal < sql/migrations/V007__add_ai_nonai_proctoring_policy_columns.sql

ALTER TABLE proctoring_policies
  ADD COLUMN microphone_required BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN face_visibility_check BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN identity_verification BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN profile_photo_matching BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN person_detection BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN mobile_phone_detection BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN prohibited_object_detection BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN looking_away_detection BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN browser_focus_detection BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN screenshot_on_violation BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN real_time_monitoring BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN live_notifications BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN optional_webcam_required BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN optional_screen_sharing_required BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN webcam_required BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN screen_sharing_required BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN continuous_identity_verification BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN capture_evidence_on_violation BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN assessment_monitoring_enabled BOOLEAN NOT NULL DEFAULT TRUE;