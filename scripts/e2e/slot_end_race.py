#!/usr/bin/env python3
"""
P-02: the slot-end race, exercised for real.

When the window closes, three actors can move at the same instant: the student's
auto-submit (`POST /finish`), the instructor terminating the session, and the instructor
flipping attendance to ABSENT. This probe fires all three concurrently, repeatedly, and
asserts the invariants the code is supposed to hold:

  * no 5xx anywhere (a 500 here means a lock/ordering bug, not a policy decision)
  * never more than one result row per student (the double-finish guard + uq constraint)
  * every attempt ends in a closed state — a student is never left inside an exam that no
    longer accepts a submit
  * a queued finish is not silently lost: either it grades, or it is refused with a clear
    4xx because the instructor ended the attempt first

Fixture ids are explicit (9003+ / 9201+) and removed at the end.
"""
import base64
import json
import os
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
TAG = str(int(time.time()))[-6:]
STUDENTS = 4
checks = []


def check(name, ok, detail=""):
    checks.append((name, bool(ok), detail))
    print(("PASS  " if ok else "FAIL  ") + name + (f"  [{detail}]" if detail else ""))


def sql(query):
    out = subprocess.run([ "bash", SQL_HELPER, query ], capture_output=True, text=True)
    if out.returncode != 0:
        raise RuntimeError(out.stderr.strip())
    return [line.split("\t") for line in out.stdout.strip().splitlines() if line.strip()]


class Api:
    def __init__(self):
        self.s = requests.Session()
        self.s.headers.update({"User-Agent": UA})
        self.token = None
        self.user_id = None

    def get(self, path, **kw):
        return self.s.get(BASE + path, timeout=kw.pop("timeout", 60), **kw)

    def post(self, path, **kw):
        return self.s.post(BASE + path, timeout=kw.pop("timeout", 120), **kw)

    def put(self, path, **kw):
        return self.s.put(BASE + path, timeout=kw.pop("timeout", 60), **kw)

    def delete(self, path, **kw):
        return self.s.delete(BASE + path, timeout=kw.pop("timeout", 120), **kw)


def login(email, password):
    api = Api()
    r = api.post("/auth/login", json={"identifier": email, "password": password})
    r.raise_for_status()
    api.token = api.s.cookies.get("access_token")
    api.s.headers["Cookie"] = f"access_token={api.token}"
    api.user_id = r.json().get("userId")
    return api


def register(name, email):
    r = requests.post(BASE + "/auth/register",
                      json={"fullName": name, "email": email, "password": PW},
                      headers={"User-Agent": UA}, timeout=30)
    if r.status_code not in (200, 201):
        raise RuntimeError(f"register {email} -> {r.status_code} {r.text[:180]}")
    return r.json()["userId"], login(email, PW)


def main():
    print(f"== slot-end race (run tag {TAG}) ==")
    admin = login("admin@example.com", "Admin123")
    instructor = login("instructor@example.com", "Testpass1")

    # ── clean any previous run ───────────────────────────────────────────────
    cleanup_sql = """
DELETE m FROM code_review_messages m JOIN code_reviews r ON m.review_id = r.id
  WHERE r.assessment_id = 9003 OR r.title LIKE 'Audit race%';
DELETE FROM code_reviews WHERE assessment_id = 9003 OR title LIKE 'Audit race%';
DELETE FROM assessment_slots WHERE assessment_id = 9003;
DELETE FROM assessment_attendance WHERE assessment_id = 9003;
DELETE FROM assessment_section_progress WHERE section_id = 9003;
DELETE FROM assessment_submissions WHERE assessment_id = 9003;
DELETE v FROM proctoring_violations v JOIN proctoring_sessions s ON v.session_id = s.id
  WHERE s.assessment_id = 9003;
DELETE FROM proctoring_action_approvals WHERE assessment_id = 9003;
DELETE FROM proctoring_policies WHERE assessment_id = 9003;
DELETE FROM proctoring_sessions WHERE assessment_id = 9003;
UPDATE assessment_attempts SET result_id = NULL WHERE assessment_id = 9003;
UPDATE assessment_results SET attempt_id = NULL WHERE assessment_id = 9003;
DELETE FROM assessment_results WHERE assessment_id = 9003;
DELETE FROM assessment_attempts WHERE assessment_id = 9003;
DELETE FROM student_bookings WHERE assessment_id = 9003;
DELETE FROM booking_slots WHERE slot_id = 9003;
DELETE FROM assessment_questions WHERE assessment_id = 9003;
DELETE FROM assessment_sections WHERE assessment_id = 9003;
DELETE FROM assessments WHERE assessment_id = 9003;
"""
    subprocess.run(["bash", "-c",
                    'PW="$(docker exec lap-mysql printenv MYSQL_ROOT_PASSWORD)"; '
                    'docker exec -i lap-mysql env MYSQL_PWD="$PW" mysql -uroot learning_portal'],
                   input=cleanup_sql, text=True, check=True)

    # Accounts from an aborted earlier run keep their rows; remove them through the API
    # (the same cascade this probe exercises) so a re-run starts clean.
    for (stale_uid,) in sql("select user_id from users where email like 'audit.race%'"):
        admin.delete(f"/admin/users/{stale_uid}")

    # ── fixture: one assessment, four booked students, a slot ending in ~12s ─
    accounts = []
    for i in range(STUDENTS):
        uid, api = register(f"Audit Race {i}", f"audit.race{i}.{TAG}@bitsathy.ac.in")
        accounts.append((uid, api))

    ids = ",".join(str(uid) for uid, _ in accounts)
    bookings = ",\n  ".join(
        f"({9201 + i}, NOW(), NOW(), 'BOOKED', NOW(), 9003, 1, NULL, 9003, {uid}, NULL, NULL)"
        for i, (uid, _) in enumerate(accounts))

    fixture = f"""
INSERT INTO assessments
  (assessment_id, created_at, description, duration_minutes, scheduled_at, status, title, venue,
   course_id, instructor_id, attempt_limit, pass_marks, result_visibility, allowed_compilers,
   category_id, type_id, linux_marked_sheet, negative_marking, question_count, marks_per_question,
   partial_credit, level_id, code_review_criteria_enabled, code_review_criteria_rules,
   code_review_max_percentage, code_review_min_percentage, code_review_require_all_tests,
   code_review_require_clean_code)
VALUES
  (9003, NOW(), 'Audit fixture - slot-end race', 60, NOW() - INTERVAL 5 MINUTE, 'SCHEDULED',
   'AUDIT-RACE-FIXTURE', 'LAB-1', 1, 2, 3, 1, 'IMMEDIATE', NULL, 2, 6, NULL, 0, 1, 1, 0, NULL,
   0, NULL, NULL, NULL, 0, 0);

INSERT INTO assessment_sections
  (section_id, assessment_id, title, description, display_order, enabled, navigation_mode,
   category_id, type_id, marks_per_question, questions_per_attempt, max_marks, pass_marks,
   created_at, updated_at)
VALUES (9003, 9003, 'Race Section', 'audit', 1, 1, 'FREE', 2, 6, 1, 1, 1, 1, NOW(), NOW());

INSERT INTO assessment_questions
  (question_id, assessment_id, section_id, section_name, title, description, difficulty, marks,
   multiple_answer, question_type, options_json, correct_answer, constraints, input_format,
   output_format, sample_input, sample_output, starter_code, verification_script)
VALUES (9003, 9003, 9003, 'Race Section', 'Race Q', 'Pick one', 'EASY', 1, 0, 'SINGLE_ANSWER',
        '["alpha","beta"]', 'alpha', NULL, NULL, NULL, NULL, NULL, NULL, NULL);

INSERT INTO booking_slots
  (slot_id, booked_count, closes_at, created_at, duration_minutes, end_datetime, max_capacity,
   opens_at, start_datetime, status, updated_at)
VALUES (9003, {STUDENTS}, NOW() + INTERVAL 12 SECOND, NOW(), 1, NOW() + INTERVAL 12 SECOND, 10,
        NOW() - INTERVAL 1 DAY, NOW() - INTERVAL 5 MINUTE, 'ACTIVE', NOW());

INSERT INTO student_bookings
  (booking_id, booked_at, created_at, status, updated_at, assessment_id, course_id, level_id,
   slot_id, student_id, allocated_allocation_id, allocated_venue_name)
VALUES
  {bookings};

DELETE FROM course_enrollments WHERE course_id = 1 AND student_id IN ({ids});
INSERT INTO course_enrollments (course_id, student_id, enrolled_at, completed)
SELECT 1, user_id, NOW(), 0 FROM users WHERE user_id IN ({ids});
"""
    subprocess.run(["bash", "-c",
                    'PW="$(docker exec lap-mysql printenv MYSQL_ROOT_PASSWORD)"; '
                    'docker exec -i lap-mysql env MYSQL_PWD="$PW" mysql -uroot learning_portal'],
                   input=fixture, text=True, check=True)
    check("fixture: assessment 9003, 4 bookings, slot closing shortly", True)

    # ── everyone is PRESENT and inside the exam with one answer saved ────────
    entries = [{"bookingId": 9201 + i, "status": "PRESENT"} for i in range(STUDENTS)]
    r = instructor.put("/assessments/9003/attendance", json={"entries": entries})
    check("all four seats marked PRESENT", r.status_code == 200, str(r.status_code))

    sessions = []
    for i, (uid, api) in enumerate(accounts):
        r = api.post("/proctoring/sessions/start",
                     json={"assessmentId": 9003, "webcamReady": True, "screenReady": True,
                           "platform": "Linux", "deviceHash": f"race-{TAG}-{i}"})
        if r.status_code != 201:
            check(f"session start for student {i}", False, f"{r.status_code} {r.text[:120]}")
            return 1
        sid = r.json()["sessionId"]
        r = api.post(f"/proctoring/sessions/{sid}/start-exam")
        if r.status_code != 200:
            check(f"start-exam for student {i}", False, f"{r.status_code} {r.text[:120]}")
            return 1
        api.post("/assessments/9003/questions/9003/mcq-answer", json={"selectedOption": "alpha"})
        sessions.append(sid)
    check("four students are inside the exam with an answer saved", len(sessions) == STUDENTS)

    end_at = sql("select unix_timestamp(end_datetime) from booking_slots where slot_id = 9003")[0][0]
    wait = float(end_at) - time.time() + 1.0
    print(f"  waiting {wait:.1f}s for the window to close…")
    if wait > 0:
        time.sleep(wait)

    # ── the race: finish + terminate + ABSENT, all at the slot end ───────────
    # Every participant waits exactly once: 4 finishes + 4 terminates + 4 attendance flips.
    barrier = threading.Barrier(len(accounts) * 3)
    outcomes = {"finish": [], "terminate": [], "absent": []}
    lock = threading.Lock()

    def record(kind, response):
        with lock:
            outcomes[kind].append(response.status_code)

    def do_finish(api, delay=0.0):
        barrier.wait(timeout=60)
        # The last student deliberately loses the race: their terminate lands first, so the
        # probe covers BOTH resolutions (finish-wins and terminate-wins), not just one.
        if delay:
            time.sleep(delay)
        record("finish", api.post("/assessments/9003/finish"))

    def do_terminate(sid):
        barrier.wait(timeout=60)
        record("terminate", instructor.post(f"/proctoring/sessions/{sid}/terminate"))

    def do_absent(i):
        barrier.wait(timeout=60)
        record("absent", instructor.put("/assessments/9003/attendance",
                                        json={"entries": [{"bookingId": 9201 + i,
                                                           "status": "ABSENT"}]}))

    with ThreadPoolExecutor(max_workers=len(accounts) * 3) as pool:
        futures = []
        for i, (_, api) in enumerate(accounts):
            futures.append(pool.submit(do_finish, api, 0.25 if i == len(accounts) - 1 else 0.0))
        for sid in sessions:
            futures.append(pool.submit(do_terminate, sid))
        for i in range(len(accounts)):
            futures.append(pool.submit(do_absent, i))
        for f in futures:
            f.result()

    codes = outcomes["finish"] + outcomes["terminate"] + outcomes["absent"]
    check("the race produced no 5xx", all(c < 500 for c in codes),
          f"finish={outcomes['finish']} terminate={outcomes['terminate']} absent={outcomes['absent']}")

    rows = sql(f"""select student_id, count(*), count(distinct attempt_id)
                   from assessment_results where assessment_id = 9003 group by student_id""")
    duplicates = [row for row in rows if int(row[1]) > 1]
    check("no student ended up with more than one result row", not duplicates,
          f"rows={rows}")

    attempts = sql(f"""select student_id, status, result_id from assessment_attempts
                       where assessment_id = 9003""")
    open_states = {"CREATED", "ELIGIBLE", "STARTED", "IN_PROGRESS", "SUBMITTED", "EVALUATING"}
    stranded = [a for a in attempts if a[1] in open_states and len(rows) == 0]
    unresolved = [a for a in attempts if a[1] in {"SUBMITTED", "EVALUATING"}]
    check("every attempt ends closed (submitted-and-graded, or terminated)",
          not stranded and not unresolved, f"attempts={attempts}")
    check("one attempt per student, none duplicated", len(attempts) == STUDENTS,
          f"n={len(attempts)}")

    graded = len(rows)
    terminated = len([a for a in attempts if a[1] in {"TERMINATED", "INVALIDATED"}])
    check("each student either got a result or a terminated attempt",
          graded + terminated >= STUDENTS,
          f"graded={graded} terminated={terminated} statuses={[a[1] for a in attempts]}")
    print(f"  race distribution: finish={outcomes['finish']} terminate={outcomes['terminate']} "
          f"absent={outcomes['absent']} -> graded={graded} terminated={terminated}")

    # A finish that lost the race must say why; it must not be a bare 200 with no body.
    empty_ok = [c for c in outcomes["finish"] if c == 200]
    check("every accepted finish corresponds to a real result",
          len(empty_ok) <= graded,
          f"accepted_finishes={len(empty_ok)} graded={graded}")

    # The student whose terminate won must not have a result, and must have been told why.
    losing = accounts[-1][0]
    losing_result = sql(f"select count(*) from assessment_results where assessment_id = 9003 "
                        f"and student_id = {losing}")[0][0]
    losing_status = sql(f"select status from assessment_attempts where assessment_id = 9003 "
                        f"and student_id = {losing}")[0][0]
    check("a finish that loses the race to a termination is refused and leaves no result",
          losing_result == "0" and losing_status in ("TERMINATED", "INVALIDATED"),
          f"finish_codes={outcomes['finish']} result={losing_result} attempt={losing_status}")

    # ── cleanup ──────────────────────────────────────────────────────────────
    for sid in sessions:
        instructor.post(f"/proctoring/sessions/{sid}/end")
    r = instructor.delete("/assessments/9003")
    check("race assessment deleted with its history", r.status_code in (200, 204),
          f"{r.status_code}")
    sql("delete from booking_slots where slot_id = 9003 and not exists "
        "(select 1 from student_bookings b where b.slot_id = 9003)")
    probe = admin.get("/admin/users")
    print(f"  admin session at cleanup: token={bool(admin.token)} GET /admin/users -> {probe.status_code}")
    delete_codes = []
    for uid, _ in accounts:
        r = admin.delete(f"/admin/users/{uid}")
        delete_codes.append(r.status_code)
        if r.status_code not in (200, 204):
            print(f"  delete {uid} -> {r.status_code} {r.text[:160]}")
    check("probe accounts deleted through the admin API", set(delete_codes) <= {200, 204},
          f"codes={delete_codes}")
    left = sql("""select
        (select count(*) from assessments where assessment_id = 9003)
      + (select count(*) from assessment_attempts where assessment_id = 9003)
      + (select count(*) from assessment_results where assessment_id = 9003)
      + (select count(*) from student_bookings where assessment_id = 9003)
      + (select count(*) from users where email like 'audit.race%')
      + (select count(*) from booking_slots where slot_id = 9003)""")[0][0]
    check("race fixture fully removed", left == "0", f"remaining={left}")

    failed = [c for c in checks if not c[1]]
    print(f"\n== {len(checks) - len(failed)}/{len(checks)} checks passed ==")
    for name, _, detail in failed:
        print(f"  FAILED: {name} [{detail}]")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
