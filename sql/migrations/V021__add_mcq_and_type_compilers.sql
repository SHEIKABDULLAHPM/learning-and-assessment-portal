-- V021: per-type allowed-compiler configuration

-- Admin-defined compiler allowance per assessment type.
--   allowed_compilers : comma-separated compiler ids (java,python3,...), or blank meaning "all permitted".
ALTER TABLE assessment_types
    ADD COLUMN allowed_compilers TEXT NULL;
