-- Add leetcode_submission_calendar column to coding_profiles table
ALTER TABLE coding_profiles
  ADD COLUMN leetcode_submission_calendar TEXT DEFAULT NULL AFTER leetcode_contest_history;
