# Schema bootstrap & runtime guards (ADM-16)

How a database gets from "empty volume" to "backend starts under `validate`", and what the
log lines mean when it does not.

Related: `backend/src/main/java/com/miniprojects/learnandassessportal/config/SchemaMigrationConfig.java`,
`backend/src/test/java/com/miniprojects/learnandassessportal/config/SchemaMigrationGuardToleranceTest.java`,
`sql/migrations/`.

---

## 1. The two moving parts

**`ddl-auto=validate`** — the backend never alters the schema. It starts only if every
entity mapping matches the database. `spring.jpa.hibernate.ddl-auto` defaults to `validate`
(`backend/src/main/resources/application.properties`, overridable with
`SPRING_JPA_HIBERNATE_DDL_AUTO`; the compose stack passes `validate` by default).

**`SchemaMigrationConfig`** — a `CommandLineRunner` that applies the MySQL-only guard
statements Hibernate cannot express or that only exist as SQL: missing columns, indexes,
generated columns, foreign-key delete rules, and application-owned tables
(`system_settings`, `lesson_progress`, `ai_capacity_leases`, `assessment_attempts`, …).
It runs **after** Hibernate validation, so it can only fix things `validate` does not
complain about.

`sql/migrations/` holds 82 ordered migration files (V001…V085, with unused numbers at
V008, V072, V073 and V084 — the directory listing is authoritative). They are
**incremental** `ALTER`/`CREATE` statements that
assume the core model already exists. **They are not a base schema** and most are not
idempotent (`ALTER TABLE … ADD COLUMN` fails when the column is already there), so they
must not be blindly replayed on a Hibernate-created schema.

---

## 2. Fresh volume — supported order

### 2a. Generate the base model (one boot only)

Let Hibernate emit the model once, then go back to `validate` forever:

```bash
# 1. database first
docker compose up -d mysql          # wait for healthy

# 2. one boot that CREATES the schema
SPRING_JPA_HIBERNATE_DDL_AUTO=create docker compose up -d backend
#    ...wait until healthy / "Started LearnandassessportalApplication" appears...

# 3. discard that container and boot under validate
docker compose up -d --force-recreate backend   # .env says SPRING_JPA_HIBERNATE_DDL_AUTO=validate
```

If you run compose through an override file, set the variable there instead:

```yaml
# /tmp/compose-bootstrap.yml — remove after the first boot
services:
  backend:
    environment:
      SPRING_JPA_HIBERNATE_DDL_AUTO: create
```

```bash
docker compose -f docker-compose.yml -f /tmp/compose-bootstrap.yml up -d backend
# then, once healthy:
docker compose up -d --force-recreate backend
```

### 2b. Or restore a baseline dump

Restore a dump **taken from the same entity model** (`mysqldump` of a schema produced by
2a), then boot under `validate`. Do not restore a dump that predates entity changes unless
you are prepared to apply the missing migrations by hand.

### 2c. Then read the log

On this path the guards fill in what Hibernate does not create (indexes, generated columns,
`ON DELETE SET NULL` rules, application tables). Expect a small number of `WARN` lines on
the **first** boot only — see §4. Once the schema has been migrated, a restart should be
silent apart from `INFO` lines.

---

## 3. Existing volume / production upgrade

Leave `ddl-auto=validate` alone and let the guard chain apply what it can. Anything the
guards do not mirror must be applied from its migration file before the new build starts:

```bash
docker exec -i lap-mysql env MYSQL_PWD="$MYSQL_ROOT_PASSWORD" \
  mysql -uroot learning_and_assessment_portal < sql/migrations/V0NN__your_change.sql
```

`validate` ignores **extra** columns, so a column left behind by an abandoned feature does
not block startup. Do not re-add a guard for it — removing it is the migration's job.

---

## 4. Benign log lines on a fresh (Hibernate-created) schema

These are expected once and are not defects:

| Log line | Why |
| --- | --- |
| `Could not default the deprecated approval_status column` / `proctoring_sessions.approval_status: deprecated` | V082 retired the session-approval feature; the guard only normalises legacy data when the column still exists. |
| `Schema guard statement failed … course_levels.requires_approval` | V062 dropped `requires_approval` from the flow; a Hibernate-created schema has no such column. |
| `Schema guard statement failed … assessment_slots …` | The legacy per-student slot table was replaced by `student_bookings`/`booking_slots`; the backfill is kept for old databases only. |
| `Schema guard already applied (skipped): …` (DEBUG) | The column/index/FK already exists. Expected on every restart, hence DEBUG rather than WARN. |

Anything else at `WARN` deserves a look: it names the statement and the SQL error in the
same line.

---

## 5. The guard contract (why one failure cannot abort the chain)

Every statement in `SchemaMigrationConfig` is issued through `safeExecute`, `safeUpdate` or
an `ensure*` helper. Each one:

1. runs the statement,
2. catches **any** exception,
3. classifies it — "already applied" (duplicate column/index/FK, missing legacy table) goes
   to `DEBUG`, everything else to `WARN` with the statement text,
4. returns, so the next guard runs.

This is not cosmetic. The block used to be a single `try` around hundreds of statements; one
failing legacy `UPDATE` skipped every guard below it. In production that silently skipped the
`ai_capacity_leases` table creation, and the AI capacity reconciler then warned every 60
seconds about the missing table while the application kept running.

**Rules for changing the chain**

* Never add a bare `jdbcTemplate.execute(...)` / `jdbcTemplate.update(...)` to the runner.
  Wrap it in a helper that tolerates failure.
* If a statement must succeed for correctness, encode the requirement in the entity mapping
  so `validate` enforces it — `validate` failing startup is loud, a swallowed guard is not.
* Keep the "already applied" classification current when a legacy object is retired, so old
  databases log `DEBUG` instead of `WARN` forever.

`SchemaMigrationGuardToleranceTest` pins the contract: a failing `safeExecute` does not
throw, the next guard still executes, and `safeUpdate` behaves the same way.
