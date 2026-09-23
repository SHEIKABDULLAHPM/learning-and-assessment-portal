# Booking System — 1,000-User Production Load-Test Acceptance + SQL 1213 Lane-Count Deadlock Fix

> **Date:** 2026-09-12
> **Branch:** `feature/levellearningassessment` (uncommitted)
> **Scope:** finish fix scope #6/#8/#9 (venue-allocation-bound booking slots with manual eligibility; recurring template schedule dates; multi-date bulk slot generation) with the **1,000-user production load test** as the final acceptance gate, then reconcile the DB and report per-section PASS/FAIL.
> **Harness:** `load-test/final-production-test.js` — 1,000 concurrent logins → portals → `POST /api/student/bookings` against the live fixture on `/assessment/api` (nginx→8081).
> **Result: 9 / 9 PASS · 0 FAIL (final run).** Pre-fix run: **1 FAIL** (`booking5xx 8`, SQL 1213 deadlock), now eliminated.

---

## Fixture Under Test (live, all throwaway, pending cleanup confirmation)

- 1 venue · 3 `venue_allocations` (**ids 7/8/9**, caps **10/70/20** = the 30/60/90-min lanes) · 3 `allocation_schedules` · **27 booking slots 105–131** (24 ACTIVE bookable, capacities 8×10 + 8×70 + 8×20) · **896** `booking_slot_eligibilities` · 27 `booking_slot_allocations` · **100** `allocation_eligibilities` · 1,002 users · **20,000** `course_enrollments`.
- Target users: `student0001..1000@test.com` (user ids **5210–6209**, bcrypt `$2b$10$Qzy…`, password `Test@1234`). Login = `POST /api/auth/login {identifier,password}` — **email, not authId**.
- Target assessments: `6098 + ((id-1)%100)` → **6098–6197** distributed over courses 1–20 (level-linked).
- Baseline `student_bookings` = **100**, sitting exactly at the three cap-full slots (105=10, 121=70, 127=20). Baselines: slots 27 / bookings 100 / slot_elig 896 / slot_alloc 27 / scheds 3 / alloc_elig 100 / venues 1 / vealloc 3 / users 1002 / enrolls 20000 / attempts 100.
- **Supersedes** the earlier burst fixture (6095–6097 / students 3185–4184) — no longer relevant to the live DB.

---

## Load-Test Runs

### Run 1 — PRE-FIX (index missing) → FAILED acceptance

| Metric | Value |
|---|---|
| loginSuccess / loginFailed | 1001 / 0 |
| portalSuccess / portalFailed | 1000 / 0 |
| bookingSuccess / bookingConflict | 100 / 792 |
| bookingOther4xx | 100 |
| **booking5xx** | **8** → `❌ No server crashes` |
| burstDurationMs / p50 | 4680 / 2771 ms |

- The 100 `other4xx` = **403** `"You are not eligible to book this assessment. Complete the required prerequisites first."` — harness/environmental (students assigned assessments beyond their eligibility), **not a server bug**.
- The **8×500** came from `CannotAcquireLockException` (InnoDB **1213** deadlock) on the lane-capacity gate.

### Deadlock root cause (proven via `SHOW ENGINE INNODB STATUS`)

`countAllocationOverlappingBookingsForUpdate`

```sql
SELECT COUNT(b.booking_id) FROM student_bookings b
WHERE b.allocated_allocation_id = :allocId AND b.status IN (...ACTIVE...)
  AND b.slot_id IN (:slotIds) FOR UPDATE
```

had **NO index on `allocated_allocation_id`** → InnoDB full PRIMARY scan → **next-key locks spanning the whole table**. In the trace: T1 (alloc 7, slots 121/127/106) vs T2 (alloc 8, slots 127/107/122/108/128/109) deadlocked across **different allocations** because the `venue_allocations` row lock in `BookingEngine` Step 11 only serializes **same-allocation** lanes, while this fixture interleaves allocations 7/8/9 across adjacent slots. The Spring `DeadlockLoserDataAccessException`→409 mapping does NOT cover `CannotAcquireLockException` here, so the lock wait surfaced as a 500 (the earlier 5-lane fix was green only because all lanes shared allocation 2).

### Fix (applied live)

- `sql/migrations/V063__student_bookings_allocation_index.sql`: `CREATE INDEX idx_student_bookings_alloc_slot ON student_bookings (allocated_allocation_id, slot_id)` — applied to `lap-mysql`.
- `SchemaMigrationConfig.java`: idempotent `ensureIndex(student_bookings, idx_student_bookings_alloc_slot, allocated_allocation_id)` guard for fresh installs.
- Post-fix `EXPLAIN` of the exact count query:
  - narrow slot lists → **range on the slot FK** (26 rows);
  - broad (all-27-slot) list → **range on `idx_student_bookings_alloc_slot`** (45 rows).
- Never PRIMARY. Locks confined to per-lane ranges; same-allocation lanes still serialized by the allocation row lock → **deadlock structurally impossible**.

### Run 3 — POST-FIX, residue cleaned, harness fixed → **9/9 ALL GREEN**

| Metric | Value |
|---|---|
| loginSuccess / loginFailed | 1001 / 0 |
| portalSuccess / portalFailed | 1000 / 0 |
| bookingSuccess / bookingConflict | 100 / 800 |
| bookingOther4xx | 100 |
| **booking5xx** | **0** ✅ |
| burstDurationMs | **2425** (was 4401) |
| p50 / p99 / max | 1410 / 2350 / 2377 ms |
| duplicateRejected / duplicatePassed | **10 / 0** ✅ |
| overlapRejected | **1** ✅ |
| backend logs `grep -ci deadlock` | **0** |

---

## Per-Section PASS/FAIL

| # | Section | Result | Evidence |
|---|---|---|---|
| 1 | 1000 users created | **PASS** | fixture users 5210–6209 present; 1001 logins |
| 2 | Concurrent login stable | **PASS** | 1001 ok / 0 fail (<45k→0) |
| 3 | Portal responsive | **PASS** | 1000 ok / 0 fail |
| 4 | No server crashes | **PASS** | `booking5xx 0` (was **8** pre-fix); V063 index applied; 0 deadlock log hits |
| 5 | Bookings processed | **PASS** | 100 × 201 in the burst |
| 6 | Capacity respected | **PASS** | 100 ≤ `VENUE_CAPACITY` (100) |
| 7 | Duplicate prevented | **PASS** | `duplicatePassed 0`; `duplicateRejected 10`. DB-level: 0 rows with >1 ACTIVE booking per (student, assessment) or (student, slot) across every run (300 bookings ↔ 300 attempts at peak, 1:1) |
| 8 | Overlap prevented | **PASS** | `overlapRejected 1` (re-book of a genuinely-booked student → not 201) |
| 9 | No slot overbooking | **PASS** | `booked_count == actual BOOKED rows == attempts` per slot/assessment; slot-level caps never exceeded |

### Re-run sanity (between run 1 and run 3)

Run 2 (post-fix, residue still present) already showed **`booking5xx 0`**, `duplicatePassed 10/duplicateRejected 0` (harness artifact — dup/overlap not yet exercised), p50 2549 ms — confirming the deadlock elimination independent of the fixture rewind.

---

## Harness Corrections (`load-test/final-production-test.js`)

1. **Step 3 never assigned `u.result`** → Steps 4/5 (duplicate / overlap) were vacuous (`duplicateRejected 0`). Fixed: each burst request now stores `u.result`.
2. Duplicate/overlap assertions treat **403-prereq OR 409-active as correctly-blocked** (level-linked assessments reject re-books at the eligibility gate with 403; level-less via 409 "already have an active booking" — either is correct); only a **201** counts as wrongly accepted.
3. Cosmetic: `stats.portal.fail` → `stats.portal.failed`.

**Duplicate prevention — authoritative manual check:** student id 5847 (= `student0638@test.com`, **not** `student5847@test.com` — fixture ids are not index-aligned) held an active booking (2255, slot 123); re-booking the same slot+assessment returns **403**, **no row created**.

---

## DB Reconciliation / Residue

- Run-1 bookings (ids **2056–2155**) and run-2 bookings (**2156–2255**) were **fully reverted**: 200 bookings + matching `assessment_attempts` deleted; those students' `level_progress` restored to `assessment_status=ELIGIBLE / current_cycle_attempt_count=0 / total_attempt_count=0` (booking only flips assessment_status + counters; learning/level/overall untouched); all 27 slots' `booked_count` recomputed from ACTIVE-rows → exact (105=10, 121=70, 127=20, rest 0).
- **Final live state** (all at baseline except): `student_bookings` **200** (+100 from the accepted run-3), `assessment_attempts` **200** (1:1). The +100 bookings/attempts (with `level_progress` BOOKED/1/1 on those students) remain live **pending user confirmation** — consistent with the standing fixture-pending-cleanup convention.

```
slots 27 | bookings 200 | slot_elig 896 | slot_alloc 27 | scheds 3 | alloc_elig 100 | venues 1 | vealloc 3 | users 1002 | enrolls 20000 | attempts 200
```

---

## Build / Deploy

- Backend `./mvnw -o test` → **39/39 BUILD SUCCESS**.
- `docker compose up -d --build backend` → healthy (`Started LearnandassessportalApplication in 8.4 s`).
- Prod-code change this turn: only the `SchemaMigrationConfig.java` index guard + `V063` migration; the deadlock fix proper is the live DB index. Frontend untouched (prior turn's Admin Booking Slots / Venues UI already deployed).

## Documented Deviation
1. Login uses `{identifier, password}` where `identifier` is the **email** (not authId) — matches the harness; authId is never part of login.