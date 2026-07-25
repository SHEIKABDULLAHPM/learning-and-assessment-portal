ALTER TABLE `coding_profiles`
    ADD COLUMN `github_total_stars` INT DEFAULT NULL AFTER `github_contributions`,
    ADD COLUMN `github_total_forks` INT DEFAULT NULL AFTER `github_total_stars`;
