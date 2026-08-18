-- -----------------------------------------------------------------------------
-- Judge0 Java JVM memory caps (idempotent — safe to re-run)
-- Fixes: "Error occurred during initialization of VM
--        Could not reserve enough space for 256000KB object heap"
-- -----------------------------------------------------------------------------
-- In "ulimit" mode (ENABLE_PER_PROCESS_AND_THREAD_MEMORY_LIMIT=true, see
-- docker-compose.yml), isolate enforces the per-submission memory limit as
-- RLIMIT_AS (virtual address space). The OpenJDK 13 JVM sizes its heap off that
-- address-space limit and dies at startup when the cap is tight. This pins the
-- Java language (id 62) to a small, deterministic footprint:
--   * -Xmx128m            heap (OOM becomes a clean OutOfMemoryError)
--   * MaxMetaspaceSize    compile/reflection metadata
--   * ReservedCodeCacheSize  JIT code cache
-- Keep MEMORY_LIMIT / MAX_MEMORY_LIMIT >= 1024000 (1GB) in the compose env —
-- below ~1GB the JVM cannot start regardless of these flags.
--
-- Apply against the running judge0-db (re-apply after recreating the
-- judge0_data volume, because the languages table is seeded by the image):
--
--     docker exec -i judge0-db psql -U judge0 -d judge0 < judge0/java-jvm-memory-limit.sql
-- -----------------------------------------------------------------------------

UPDATE languages
SET compile_cmd = '/usr/local/openjdk13/bin/javac -J-Xmx128m -J-XX:MaxMetaspaceSize=96m -J-XX:ReservedCodeCacheSize=48m %s Main.java',
    run_cmd     = '/usr/local/openjdk13/bin/java -Xmx128m -XX:MaxMetaspaceSize=96m -XX:ReservedCodeCacheSize=48m Main'
WHERE id = 62; -- Java (OpenJDK 13.0.1)
