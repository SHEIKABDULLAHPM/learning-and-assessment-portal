-- Legacy imports could write MySQL's zero datetime into section timestamps.
-- MySQL Connector/J refuses to hydrate those values, so repair them from the
-- parent assessment before the application loads section proxies.
UPDATE assessment_sections s
LEFT JOIN assessments a ON a.assessment_id = s.assessment_id
SET s.created_at = COALESCE(a.created_at, CURRENT_TIMESTAMP)
WHERE YEAR(s.created_at) = 0;
