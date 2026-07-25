ALTER TABLE `coding_profiles`
    ADD COLUMN `leetcode_accepted_submissions` INT DEFAULT NULL AFTER `leetcode_total_submissions`;
