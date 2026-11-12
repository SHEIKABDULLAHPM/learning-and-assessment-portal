#!/usr/bin/env python3
"""
P-04: the deadline load test.

Seeds N students who are all inside the same exam, then fires N finishes at the same
instant. This is the only way to measure two things the code cannot tell us:

  * whether 256 lock stripes (≈4 students per monitor at 1 000 finishes) hold up, i.e.
    whether the lock map spreads the load or serialises it;
  * what the 120-connection pool does when N finishes queue on it, and how long a student
    actually waits at the deadline.

It also proves the correctness invariants hold at scale: no 5xx, no duplicate result rows,
no attempt left open, and a second wave of repeat finishes creating nothing new.

Usage: python3 load_finish.py [N]     (default 1000)
"""
import os
import statistics
import subprocess
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor

import requests

BASE = os.environ.get("LAP_API", "http://127.0.0.1:8081/api")
HERE = os.path.dirname(os.path.abspath(__file__))
SQL_HELPER = os.path.join(HERE, "sql.sh")
UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0 Safari/537.36"
PW = "Test@1234"
ASSESSMENT = 9005
SLOT = 9005
TAG = str(int(time.time()))[-6:]
N = int(sys.argv[1]) if len(sys.argv) > 1 else 1000
checks = []


def check(name, ok, detail=""):
    checks.append((name, bool(ok), detail))
    print(("PASS  " if ok else "FAIL  ") + name + (f"  [{detail}]" if detail else ""))


def sql(query):
    out = subprocess.run([ "bash", SQL_HELPER, query ], capture_output=True, text=True)
    if out.returncode != 0:
        raise RuntimeError(out.stderr.strip())
    return [line.split("\t") for line in out.stdout.strip().splitlines() if line.strip()]


def login(email, password="Test@1234"):
    s = requests.Session()
    s.headers.update({"User-Agent": UA})
    r = s.post(BASE + "/auth/login", json={"identifier": email, "password": password}, timeout=60)
    if r.status_code != 200:
        raise RuntimeError(f"login {email} -> {r.status_code} {r.text[:120]}")
    tok = s.cookies.get("access_token")
    s.headers["Cookie"] = f"access_token={tok}"
    return s


def main():
    print(f"== deadline load test: {N} simultaneous finishes (tag {TAG}) ==")
    admin = login("admin@example.com", "Admin123")
    instructor = login("instructor@example.com", "Testpass1")

    # ── clean any previous run ───────────────────────────────────────────────
    cleanup = f"""
DELETE m FROM code_review_messages m JOIN code_reviews r ON m.review_id = r.id
  WHERE r.assessment_id = {ASSESSMENT} OR r.title LIKE 'Load test%';
DELETE FROM code_reviews WHERE assessment_id = {ASSESSMENT} OR title LIKE 'Load test%';
DELETE FROM assessment_slots WHERE assessment_id = {ASSESSMENT};
DELETE FROM assessment_attendance WHERE assessment_id = {ASSESSMENT};
DELETE FROM assessment_section_progress WHERE section_id = {ASSESSMENT};
DELETE FROM assessment_submissions WHERE assessment_id = {ASSESSMENT};
DELETE v FROM proctoring_violations v JOIN proctoring_sessions s ON v.session_id = s.id
  WHERE s.assessment_id = {ASSESSMENT};
DELETE FROM proctoring_action_approvals WHERE assessment_id = {ASSESSMENT};
DELETE FROM proctoring_policies WHERE assessment_id = {ASSESSMENT};
DELETE FROM proctoring_sessions WHERE assessment_id = {ASSESSMENT};
UPDATE assessment_attempts SET result_id = NULL WHERE assessment_id = {ASSESSMENT};
UPDATE assessment_results SET attempt_id = NULL WHERE assessment_id = {ASSESSMENT};
DELETE FROM assessment_results WHERE assessment_id = {ASSESSMENT};
DELETE FROM assessment_attempts WHERE assessment_id = {ASSESSMENT};
DELETE FROM student_bookings WHERE assessment_id = {ASSESSMENT};
DELETE FROM booking_slots WHERE slot_id = {SLOT};
DELETE FROM assessment_questions WHERE assessment_id = {ASSESSMENT};
DELETE FROM assessment_sections WHERE assessment_id = {ASSESSMENT};
DELETE FROM assessments WHERE assessment_id = {ASSESSMENT};
DELETE FROM refresh_tokens
  WHERE user_id IN (SELECT user_id FROM users WHERE email LIKE 'load.t%');
DELETE FROM course_enrollments WHERE course_id = 1
  AND student_id IN (SELECT user_id FROM users WHERE email LIKE 'load.t%');
DELETE FROM users WHERE email LIKE 'load.t%';
"""
    subprocess.run(["bash", "-c",
                    'PW="$(docker exec lap-mysql printenv MYSQL_ROOT_PASSWORD)"; '
                    'docker exec -i lap-mysql env MYSQL_PWD="$PW" mysql -uroot learning_portal'],
                   input=cleanup, text=True, check=True)

    # ── seed: one assessment, one open slot, N students ─────────────────────
    fixture = f"""
INSERT INTO assessments
  (assessment_id, created_at, description, duration_minutes, scheduled_at, status, title, venue,
   course_id, instructor_id, attempt_limit, pass_marks, result_visibility, allowed_compilers,
   category_id, type_id, linux_marked_sheet, negative_marking, question_count, marks_per_question,
   partial_credit, level_id, code_review_criteria_enabled, code_review_criteria_rules,
   code_review_max_percentage, code_review_min_percentage, code_review_require_all_tests,
   code_review_require_clean_code)
VALUES
  ({ASSESSMENT}, NOW(), 'Load test fixture', 60, NOW() - INTERVAL 5 MINUTE, 'SCHEDULED',
   'LOAD-TEST-FIXTURE', 'LAB-1', 1, 2, 3, 1, 'IMMEDIATE', NULL, 2, 6, NULL, 0, 1, 1, 0, NULL,
   0, NULL, NULL, NULL, 0, 0);

INSERT INTO assessment_sections
  (section_id, assessment_id, title, description, display_order, enabled, navigation_mode,
   category_id, type_id, marks_per_question, questions_per_attempt, max_marks, pass_marks,
   created_at, updated_at)
VALUES ({ASSESSMENT}, {ASSESSMENT}, 'Load Section', 'load', 1, 1, 'FREE', 2, 6, 1, 1, 1, 1,
        NOW(), NOW());

INSERT INTO assessment_questions
  (question_id, assessment_id, section_id, section_name, title, description, difficulty, marks,
   multiple_answer, question_type, options_json, correct_answer, constraints, input_format,
   output_format, sample_input, sample_output, starter_code, verification_script)
VALUES ({ASSESSMENT}, {ASSESSMENT}, {ASSESSMENT}, 'Load Section', 'Load Q', 'Pick one', 'EASY',
        1, 0, 'SINGLE_ANSWER', '["alpha","beta"]', 'alpha', NULL, NULL, NULL, NULL, NULL, NULL, NULL);

INSERT INTO booking_slots
  (slot_id, booked_count, closes_at, created_at, duration_minutes, end_datetime, max_capacity,
   opens_at, start_datetime, status, updated_at)
VALUES ({SLOT}, {N}, NOW() + INTERVAL 40 MINUTE, NOW(), 60, NOW() + INTERVAL 40 MINUTE,
        {N + 50}, NOW() - INTERVAL 1 DAY, NOW() - INTERVAL 5 MINUTE, 'ACTIVE', NOW());
"""
    subprocess.run(["bash", "-c",
                    'PW="$(docker exec lap-mysql printenv MYSQL_ROOT_PASSWORD)"; '
                    'docker exec -i lap-mysql env MYSQL_PWD="$PW" mysql -uroot learning_portal'],
                   input=fixture, text=True, check=True)
    check(f"fixture: assessment {ASSESSMENT} with an open slot", True)

    # ── register N students through the real endpoint ───────────────────────
    started = time.time()
    accounts = [f"load.t{N}.{TAG}.{i}@bitsathy.ac.in" for i in range(N)]

    def do_register(email):
        r = requests.post(BASE + "/auth/register",
                          json={"fullName": f"Load {email}", "email": email, "password": PW},
                          headers={"User-Agent": UA}, timeout=120)
        return email, r.status_code

    with ThreadPoolExecutor(max_workers=40) as pool:
        reg = list(pool.map(do_register, accounts))
    registered = [e for e, code in reg if code in (200, 201)]
    check(f"{N} probe students registered", len(registered) == N,
          f"ok={len(registered)} in {time.time() - started:.1f}s")

    # ── bookings + attempts + attendance in bulk SQL ────────────────────────
    seed_rows = f"""
INSERT INTO student_bookings
  (booked_at, created_at, status, updated_at, assessment_id, course_id, level_id, slot_id,
   student_id, allocated_allocation_id, allocated_venue_name)
SELECT NOW(), NOW(), 'BOOKED', NOW(), {ASSESSMENT}, 1, NULL, {SLOT}, user_id, NULL, NULL
FROM users WHERE email LIKE 'load.t{N}.{TAG}.%';

INSERT INTO assessment_attempts
  (assessment_id, student_id, attempt_number, status, started_at, booked_at, booking_id,
   device_hash)
SELECT {ASSESSMENT}, b.student_id, 1, 'IN_PROGRESS', NOW(), NOW(), b.booking_id, 'load-test'
FROM student_bookings b WHERE b.assessment_id = {ASSESSMENT};

INSERT INTO course_enrollments (course_id, student_id, enrolled_at, completed)
SELECT 1, user_id, NOW(), 0 FROM users WHERE email LIKE 'load.t{N}.{TAG}.%';

INSERT INTO assessment_attendance
  (assessment_id, booking_id, slot_id, student_id, status, marked_at, marked_by, created_at,
   updated_at)
SELECT {ASSESSMENT}, b.booking_id, {SLOT}, b.student_id, 'PRESENT', NOW(), 2, NOW(), NOW()
FROM student_bookings b WHERE b.assessment_id = {ASSESSMENT};
"""
    subprocess.run(["bash", "-c",
                    'PW="$(docker exec lap-mysql printenv MYSQL_ROOT_PASSWORD)"; '
                    'docker exec -i lap-mysql env MYSQL_PWD="$PW" mysql -uroot learning_portal'],
                   input=seed_rows, text=True, check=True)
    counts = sql(f"""select
        (select count(*) from student_bookings where assessment_id = {ASSESSMENT}),
        (select count(*) from assessment_attempts where assessment_id = {ASSESSMENT}),
        (select count(*) from assessment_attendance where assessment_id = {ASSESSMENT})""")[0]
    check("bookings, attempts and attendance seeded", [int(c) for c in counts] == [N, N, N],
          f"{counts}")

    # ── log everyone in (bcrypt per student, as the real client would) ──────
    started = time.time()
    with ThreadPoolExecutor(max_workers=40) as pool:
        sessions = list(pool.map(login, registered))
    check(f"{N} student sessions established", len(sessions) == N,
          f"{time.time() - started:.1f}s for {N} logins")

    # ── the wave ────────────────────────────────────────────────────────────
    barrier = threading.Barrier(N, timeout=180)
    latencies = []
    codes = []
    lock = threading.Lock()

    def finish(session):
        barrier.wait()
        t0 = time.time()
        try:
            r = session.post(BASE + f"/assessments/{ASSESSMENT}/finish", timeout=300)
            code = r.status_code
        except Exception as ex:  # network/timeout is a result too
            code = f"EXC:{type(ex).__name__}"
        elapsed = time.time() - t0
        with lock:
            latencies.append(elapsed)
            codes.append(code)

    print(f"  firing {N} simultaneous finishes…")
    started = time.time()
    with ThreadPoolExecutor(max_workers=N) as pool:
        list(pool.map(finish, sessions))
    wall = time.time() - started

    ok_codes = [c for c in codes if c == 200]
    others = [c for c in codes if c != 200]
    server_errors = [c for c in codes if isinstance(c, int) and c >= 500]

    latencies.sort()
    p50 = statistics.median(latencies)
    p95 = latencies[int(len(latencies) * 0.95) - 1]
    p99 = latencies[int(len(latencies) * 0.99) - 1]
    print(f"  wall={wall:.1f}s p50={p50 * 1000:.0f}ms p95={p95 * 1000:.0f}ms "
          f"p99={p99 * 1000:.0f}ms max={latencies[-1] * 1000:.0f}ms")
    print(f"  codes: 200={len(ok_codes)} other={len(others)} sample={sorted(set(map(str, others)))[:6]}")

    check("no finish returned a 5xx", not server_errors, f"5xx={len(server_errors)}")
    check("every finish answered 200", len(ok_codes) == N,
          f"200={len(ok_codes)}/{N} others={sorted(set(map(str, others)))[:5]}")

    rows = sql(f"""select count(*), count(distinct student_id), max(c) from (
                     select student_id, count(*) c from assessment_results
                     where assessment_id = {ASSESSMENT} group by student_id) t""")[0]
    check("exactly one result per student",
          int(rows[0]) == N and int(rows[1]) == N and int(rows[2]) == 1,
          f"rows={rows[0]} students={rows[1]} max_per_student={rows[2]}")

    statuses = sql(f"""select status, count(*) from assessment_attempts
                       where assessment_id = {ASSESSMENT} group by status""")
    check("every attempt is closed", all(s[0] == "COMPLETED" for s in statuses), f"{statuses}")

    # ── second wave: repeat finishes must create nothing new ────────────────
    def refinish(session):
        r = session.post(BASE + f"/assessments/{ASSESSMENT}/finish", timeout=300)
        return r.status_code

    with ThreadPoolExecutor(max_workers=200) as pool:
        second = list(pool.map(refinish, sessions[:200]))
    after = sql(f"select count(*) from assessment_results where assessment_id = {ASSESSMENT}")[0][0]
    check("a second wave of finishes creates no extra result rows",
          int(after) == N, f"rows={after} (was {N}); second-wave codes={sorted(set(second))}")

    # ── cleanup ─────────────────────────────────────────────────────────────
    r = instructor.delete(BASE + f"/assessments/{ASSESSMENT}")
    check("load fixture assessment deleted", r.status_code in (200, 204), f"{r.status_code}")
    sql(f"delete from booking_slots where slot_id = {SLOT} and not exists "
        f"(select 1 from student_bookings b where b.slot_id = {SLOT})")
    sql(f"delete from refresh_tokens where user_id in "
        f"(select user_id from users where email like 'load.t{N}.{TAG}.%')")
    sql(f"delete from course_enrollments where course_id = 1 and student_id in "
        f"(select user_id from users where email like 'load.t{N}.{TAG}.%')")
    sql(f"delete from users where email like 'load.t{N}.{TAG}.%'")
    left = sql(f"""select
        (select count(*) from assessments where assessment_id = {ASSESSMENT})
      + (select count(*) from assessment_attempts where assessment_id = {ASSESSMENT})
      + (select count(*) from assessment_results where assessment_id = {ASSESSMENT})
      + (select count(*) from users where email like 'load.t{N}.{TAG}.%')
      + (select count(*) from booking_slots where slot_id = {SLOT})""")[0][0]
    check("load fixture fully removed", left == "0", f"remaining={left}")

    failed = [c for c in checks if not c[1]]
    print(f"\n== {len(checks) - len(failed)}/{len(checks)} checks passed ==")
    for name, _, detail in failed:
        print(f"  FAILED: {name} [{detail}]")
    print(f"SUMMARY wall={wall:.1f}s p50={p50:.3f}s p95={p95:.3f}s p99={p99:.3f}s "
          f"max={latencies[-1]:.3f}s")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
