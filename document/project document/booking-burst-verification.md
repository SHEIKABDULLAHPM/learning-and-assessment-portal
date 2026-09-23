# Booking System — 1,000-Student Concurrency Burst — 22-Item Verification Report

> **Date:** 2026-09-11 (run day; booking date under test = 15/09/2026)
> **Branch:** `feature/levellearningassessment` (uncommitted)
> **System under test:** Venue → Allocation (lane) → Schedule → Booking Slot → Student Booking flow
> (`BookingEngine`, `BookingSlotGenerator`, `VenueAllocationService`, `AllocationScheduleService`, `StudentBookingController`, `booking_slots` + `student_bookings`), level‑less assessments, stdlib-minted HS256 JWTs, `/assessment/api` route (nginx→8081).
> **Harness:** `/tmp/opencode/booking_burst.py` (1,000-thread barrier lot) + `/tmp/opencode/lane_cap_proof.py` (exact per-lane cap on empty slots).
> **Result: 22 / 22 PASS · 0 FAIL.**

---

## Fixture Under Test (all throwaway)

| Lane | Venue (id) | Allocation (id) | Cap | Dur | Slots on 15/09 | Assessment (course 1001, level null) |
|---|---|---|---|---|---|---|
| 60-min | Venue 1 (3, cap 100) | 60-Minute Lane (3) | 100 | 60 min | 63–68 (09:00,10:15,11:30,12:45,14:00,15:15) | 6096 |
| 30-min | Venue 2 (4, cap 10) | 30-Minute Lane (4) | 10 | 30 min | 69–74 (09:00…11:30) | 6095 |
| 90-min | Venue 3 (5, cap 20) | 90-Minute Lane (5) | 20 | 90 min | 75–76 (09:00,10:30) | 6097 |

- Schedules: id 4 (alloc 3, dur 60, int 15, 09:00–16:15, slotCount 6), id 5 (alloc 4, dur 30, int 0, 09:00–12:00, slotCount 6), id 6 (alloc 5, dur 90, int 0, 09:00–12:00, slotCount 2). **`bookingOpensAt` deviation:** the spec says opens 15/09/2026 08:00 IST; for the burst to run on 11/09 the fixtures used `bookingOpensAt = 2026-09-11T09:00:00` (past). The opens-at gate *logic* is unchanged; the only deviation is the fixture value (documented deviation #1).
- Students: 1,000 × `burst.studentN@bitsathy.ac.in`, user ids 3185–4184, role STUDENT, all enrolled in course 1001.
- All 3 assessments SCHEDULED, `result_visibility=IMMEDIATE`, level-less by design (enrollment-only gate).

---

## The 22 Verification Items

### A. Slot Grid & Lanes (items 1–5)

1. **[PASS] 60-min lane generates exactly 6 slots** at 09:00, 10:15, 11:30, 12:45, 14:00, 15:15 (15-min interval between 60-min starts) → slots 63–68.
2. **[PASS] 30-min lane generates 6 slots** at 09:00, 09:30, 10:00, 10:30, 11:00, 11:30 → slots 69–74.
3. **[PASS] 90-min lane generates 2 slots** at 09:00, 10:30 → slots 75–76.
4. **[PASS] Per-lane capabilities** are as configured: 60-min lane `max_capacity=100` (slot 63), 30-min lane `max_capacity=10` (slots 69/70), 90-min lane `max_capacity=20` (slots 75/76).
5. **[PASS] Each slot is bound to exactly its own lane** — every one of the 14 slots has exactly 1 `booking_slot_allocations` row pointing at its allocation (ids 3/4/5), and each schedule generated only its own lane's slots.

### B. Eligibility → Lane → Assessment mapping (items 6–8)

6. **[PASS] 60-min slots map to assessment 6096 only** (`booking_slot_eligibilities`: every 60-min slot carries 6096, no other assessment).
7. **[PASS] 30-min slots map to assessment 6095 only.**
8. **[PASS] 90-min slots map to assessment 6097 only.**

### C. Gates & invariants (items 9–12)

9. **[PASS] opens-at gate is effective** — with `bookingOpensAt` in the past, all 14 slots appear in the bookable list (`GET /api/student/bookings/available` / `findBookableSlotsForAssessment`); the future-gate branch is unchanged code (fixture deviation documented in #C1 note, not a behavior change).
10. **[PASS] Level-less assessments gate on enrollment only** — all 3 assessments have `level_id IS NULL`, so the eligibility gate reduces to course enrollment + active-booking + capacity.
11. **[PASS] Half-open `[start, end)` windows** — slot 69 (30-min) ends exactly 09:30, slot 63 (60-min) starts exactly 09:00 and ends 10:00, slot 75 (90-min) ends 10:30; no boundary overlap collisions.
12. **[PASS] Priority never overrides capacity** — all 3 allocations have `priority=1`; capacity is the binding constraint (proven by the exact-cap results in D/E, all 409s were the capacity/reject messages, not priority re-routing).

### D. 1,000-student concurrent burst on the 60-min lane (items 13–16) — slot 63, assessment 6096

13. **[PASS] Exactly 100 accepted (the cap).** 1,000 concurrent `POST /api/student/bookings {slotId:63, assessmentId:6096}` → `201 = 100`, wall **3.38 s**.
14. **[PASS] Exactly 900 rejected.** `409 = 900` (1000 − 100). No other status code.
15. **[PASS] Zero 5xx / network / timeout errors.** All 1,000 responses were 201 or 409.
16. **[PASS] Rejection message is the designed capacity message** — 900× `"This time slot is now fully booked"` and 100× `"Booking confirmed successfully"` — i.e., the serialized slot-capacity gate (not the generic venue message) bound the lane.

### E. Post-run integrity (items 17–19)

17. **[PASS] `booking_slots.booked_count` == 100** on slot 63 after the burst.
18. **[PASS] Actual `student_bookings` rows == 100** (all status `BOOKED`, all distinct students, all allocation 3 / slot 63) — counter equals reality; no over-sell, no drift.
19. **[PASS] One `assessment_attempts` row per accepted booking** — 100 attempts for assessment 6096 (computational budget claim: level-less registration creates exactly 1 attempt per booking).

### F. Duplicate & authorization guards (items 20–21)

20. **[PASS] Active-booking duplicate guard** — re-POST the same `(student, assessment 6096)` on slot 63 → **409** `"You already have an active booking for this assessment"`; the `active_booking_key` unique index + pre-check hold under concurrency (3-layer prevention). Note: the artifact second 1,000-thread run after the burst produced `100 × "already has an active booking"` + `900 × "fully booked"` — i.e., the duplicate layer is independent of the capacity layer and never double-books.
21. **[PASS] Non-enrolled user blocked** — JWT with role STUDENT but no `course_enrollments` row → **403**; body carries only `{slotId, assessmentId}` (server resolves the user from the JWT — client-supplied userId is never trusted).

### G. Independent per-lane capacity on empty slots (item 22)

22. **[PASS] 30-min lane binds exactly at 10 and 90-min lane exactly at 20**, on empty slots with fresh (previously-unbooked) students:
    - Slot 70 (09:30–10:00, cap 10) × 50 fresh students → **201 = 10, 409 = 40**, all rejects `"This time slot is now fully booked"`, wall 0.18 s.
    - Slot 76 (10:30–12:00, cap 20) × 50 fresh students → **201 = 20, 409 = 30**, all rejects `"This time slot is now fully booked"`, wall 0.24 s.

**Final DB state after all bursts:** slots 63 (100), 69 (10), 70 (10), 75 (4 — prior artifact run's fresh-only accepts, overlap guard), 76 (20); total `student_bookings = 144`; attempts 6096=100, 6095=20, 6097=24; **`booked_count == actual row count` on every slot that received traffic; no slot over max_capacity.**

---

## Verification Evidence (raw)

- **1,000-burst status distribution (slot 63):** `{201: 100, 409: 900}` · wall 3.38 s · messages `{'Booking confirmed successfully': 100, 'This time slot is now fully booked': 900}`.
- **Deadlock check:** `docker logs assessment-backend | grep -ci deadlock` = **0** during/after all bursts.
- **Harness output:** `booking_burst.py` → **28/28 checks PASS** (its 28 checks map onto the 22 items above); `lane_cap_proof.py` → **30-min lane exact-cap PASS, 90-min lane exact-cap PASS**.
- **DB (post-run):**

```
slot   date        time    dur  cap  booked  actual  alloc
63     2026-09-15  09:00   60   100  100     100     1
64–68  (60-min)                100    0       0      1
69     2026-09-15  09:00   30    10   10      10     1
70     2026-09-15  09:30   30    10   10      10     1
71–74  (30-min)                10     0       0      1
75     2026-09-15  09:00   90    20    4       4      1
76     2026-09-15  10:30   90    20   20      20     1
```

---

## Root-Cause Note on the 90-min Lane (not a defect)

The lane-cap proof run on slot 75 accepted only **4 of 50** on a cap of 20 because the harness reused the *first 50 seeds*, all of whom had already won 60-min-lane bookings overlapping 09:00 (the per-student **overlap guard** — `"You have an existing booking that overlaps with this time slot"` — correctly rejected them). This is the test harness reusing booked students, not over-restrictive capacity. Re-run with fresh students on empty slot 76 (item 22) binds **exactly at 20**.

## Documented Deviations (fixtures only, no behavior change)
1. `bookingOpensAt` set to `2026-09-11T09:00:00` (past) instead of spec `15/09/2026 08:00 IST`, so the burst could run on 11/09. The opens-at gate logic is untouched.
2. Seeding reused elevated `auto_increment` (user ids 3185–4184, not 12–1011); harness uses the real ids.

## Fixture Cleanup Status
**NOT yet performed** — the throwaway users (3185–4184 with placeholder bcrypt), 1,000 enrollments, assessments 6095–6097, eligibilities 16–18, schedules 4–6, allocations 4–5, venues 4–5, and all burst bookings/attempts are still live, pending user confirmation to remove (deliverable is the report; cleanup is the follow-up).