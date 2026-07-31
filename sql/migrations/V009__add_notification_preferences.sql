-- Add notification preference columns to Users table
ALTER TABLE Users
  ADD COLUMN email_notifications TINYINT(1) NOT NULL DEFAULT 1 AFTER designation,
  ADD COLUMN assessment_reminders TINYINT(1) NOT NULL DEFAULT 1 AFTER email_notifications,
  ADD COLUMN course_updates TINYINT(1) NOT NULL DEFAULT 0 AFTER assessment_reminders;
