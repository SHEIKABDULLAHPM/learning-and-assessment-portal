-- Add webcam_monitoring and screen_monitoring columns to proctoring_policies table
-- These control independent feed visibility on the Instructor Live Monitoring page.
--
-- Run this manually against your MySQL database, or switch to ddl-auto=update temporarily.
--
-- Usage:
--   mysql -u root -p learning_assessment_portal < sql/migrations/V001__add_webcam_screen_monitoring_columns.sql

ALTER TABLE proctoring_policies
  ADD COLUMN webcam_monitoring BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN screen_monitoring BOOLEAN NOT NULL DEFAULT TRUE;
