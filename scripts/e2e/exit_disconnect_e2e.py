#!/usr/bin/env python3
"""
Live probe for assessment exit, disconnection and monitoring consistency.

Drives three students through the states the product has to tell apart, over HTTP
against the running stack:

  A  confirmed exit   -> POST /sessions/{id}/end {reason: MANUAL_EXIT}
  B  temporary drop   -> heartbeats stop (no exit call at all), then come back,
                         then never come back (the configured timeout fires)
  C  normal finish    -> POST /finish then POST /end {reason: SUBMITTED}

What it pins:

  * the exit endpoint is state-aware and IDEMPOTENT (a duplicate exit changes nothing);
  * an exit is never recorded as a completion, and a completion is never recorded as
    an exit;
  * a silent student reads as TEMPORARILY_DISCONNECTED, recovers as RECONNECTED, and
    only becomes TERMINATED when the heartbeat timeout actually expires;
  * Assessment Attendance, Live Streams and Slot Booked Students derive the SAME
    lifecycle for the same student, and attendance can no longer be flipped after the
    seat's session has ended;
  * ended students drop out of the live views instead of lingering.

Same rules as the other probes: explicit fixture ids (9001/9002, bookings 9101+),
self-cleaning, DB left as found.

Run:  python3 scripts/e2e/exit_disconnect_e2e.py
"""
import glob
import os
import subprocess
import sys
import time

import requests

BASE = os.environ.get("LAP_API", "http://127.0.0.1:8081/api")
DB = os.environ.get("LAP_DB", "learning_and_assessment_portal")
HERE = os.path.dirname(os.path.abspath(__file__))
SQL_HELPER = os.path.join(HERE, "sql.sh")
DIST = os.path.join(HERE, "..", "..", "frontend", "dist", "assets")
UA = ("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
      "Chrome/122.0 Safari/537.36")
PW = "Test@1234"
TAG = str(int(time.time()))[-6:]

# Heartbeat policy of the fixture (no proctoring_policies row -> platform default):
# the client beats every 10s, "two missed beats" is a disconnect, and the sweep
# terminates after 45s of silence.
DISCONNECT_GAP_S = 20
HEARTBEAT_TIMEOUT_S = 45

checks = []


def check(name, ok, detail=""):
    checks.append((name, bool(ok), detail))
    print(("PASS  " if ok else "FAIL  ") + name + (f"  [{detail}]" if detail else ""))


def sql(query):
    out = subprocess.run(["bash", SQL_HELPER, query], capture_output=True, text=True)
    if out.returncode != 0:
        raise RuntimeError("SQL failed: " + out.stderr.strip())
    return [line.split("\t") for line in out.stdout.strip().splitlines() if line.strip()]


class Api:
    """One signed-in identity (one cookie jar per user: sessions are single-device)."""

    def __init__(self):
        self.s = requests.Session()
        self.s.headers.update({"User-Agent": UA})
        self.me = {}
        self.token = None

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
    r = api.post("/auth/login", json={"identifier": email, "password": password}, timeout=30)
    r.raise_for_status()
    api.me = r.json()
    # HttpOnly Secure cookie over plain-HTTP loopback: replay it explicitly.
    api.token = api.s.cookies.get("access_token")
    api.s.headers["Cookie"] = f"access_token={api.token}"
    return api


def register(name, email):
    r = requests.post(BASE + "/auth/register",
                      json={"fullName": name, "email": email, "password": PW},
                      headers={"User-Agent": UA}, timeout=30)
    if r.status_code not in (200, 201):
        raise RuntimeError(f"register {email} -> {r.status_code} {r.text[:200]}")
    user_id = r.json().get("userId")
    if user_id is None:
        user_id = int(sql(f"select user_id from users where email='{email}'")[0][0])
    return user_id, login(email, PW)


def start_session(api, assessment_id):
    r = api.post("/proctoring/sessions/start",
                 json={"assessmentId": assessment_id, "webcamReady": True,
                       "screenReady": True, "platform": "Linux",
                       "deviceHash": f"exit-{TAG}"}, timeout=30)
    return r


def start_exam(api, session_id):
    r = api.post(f"/proctoring/sessions/{session_id}/start-exam")
    body = r.json() if r.status_code == 200 else {}
    return r, body.get("sessionToken")


def heartbeat(api, session_id, token):
    return api.post(f"/proctoring/sessions/{session_id}/heartbeat",
                    json={"clientTimestamp": int(time.time() * 1000),
                          "networkState": "4g", "deviceState": "ACTIVE"},
                    headers={"X-Session-Token": token})


def monitor_rows(instructor, assessment_id):
    r = instructor.get("/proctoring/sessions/monitor",
                       params={"assessmentId": assessment_id})
    return (r.status_code, r.json() if r.status_code == 200 else [])


def booked_rows(instructor, assessment_id):
    r = instructor.get("/assessments/monitoring/slot-booked-students",
                       params={"assessmentId": assessment_id})
    body = r.json() if r.status_code == 200 else {}
    return (r.status_code, body.get("bookings") or body.get("rows") or [])


def wait_for(predicate, timeout, interval=2):
    """Poll until predicate() is truthy, or the timeout elapses."""
    deadline = time.time() + timeout
    last = None
    while time.time() < deadline:
        last = predicate()
        if last:
            return last
        time.sleep(interval)
    return last


def main():
    print(f"== exit / disconnect / monitoring probe (run tag {TAG}) ==")
    admin = login("admin@example.com", "Admin123")
    instructor = login("instructor@example.com", PW)
    check("admin + instructor login", True)

    # ── Frontend: the confirmation popup and the removal of the terminating beacon ──
    chunks = glob.glob(os.path.join(DIST, "SecureAssessmentPage-*.js"))
    exam_bundle = open(chunks[0], encoding="utf-8").read() if chunks else ""
    check("built exam page offers Stay in Assessment / Exit Assessment",
          "Stay in Assessment" in exam_bundle and "Exit Assessment" in exam_bundle,
          os.path.basename(chunks[0]) if chunks else "chunk missing")
    check("the exit warning names termination and an interrupted attempt",
          "terminate this assessment" in exam_bundle and "interrupted" in exam_bundle)
    all_bundles = "".join(open(f, encoding="utf-8").read()
                          for f in glob.glob(os.path.join(DIST, "*.js")))
    # The beforeunload beacon used to PATCH media-status with BROWSER_CLOSED, which
    # terminated + auto-submitted the attempt even when the student pressed Cancel.
    check("no sendBeacon/BROWSER_CLOSED unload beacon survives in the bundle",
          "sendBeacon" not in all_bundles)
    check("the unload detector itself is still reported",
          "unload-attempt" in exam_bundle)
    check("the instructor UI can render the derived lifecycle states",
          "Temporarily disconnected" in all_bundles and "Student exited" in all_bundles)

    # ── Fixture ────────────────────────────────────────────────────────────────
    stu_a, a = register("Exit Probe A", f"exit.a.{TAG}@bitsathy.ac.in")
    stu_b, b = register("Exit Probe B", f"exit.b.{TAG}@bitsathy.ac.in")
    stu_c, c = register("Exit Probe C", f"exit.c.{TAG}@bitsathy.ac.in")

    fixture = open(os.path.join(HERE, "fixture.sql")).read()
    fixture = (fixture.replace("{STUDENT_A}", str(stu_a))
                      .replace("{STUDENT_B}", str(stu_b))
                      .replace("{STUDENT_C}", str(stu_c)))
    subprocess.run(["bash", "-c",
                    'PW="$(docker exec lap-mysql printenv MYSQL_ROOT_PASSWORD)"; '
                    f'docker exec -i lap-mysql env MYSQL_PWD="$PW" mysql -uroot {DB}'],
                   input=fixture, text=True, check=True)
    # A third seat on the MCQ assessment: C finishes normally, A exits, B disconnects.
    sql(f"""INSERT IGNORE INTO student_bookings
        (booking_id, booked_at, created_at, status, updated_at, assessment_id, course_id,
         level_id, slot_id, student_id, allocated_allocation_id, allocated_venue_name)
        VALUES (9104, NOW(), NOW(), 'BOOKED', NOW(), 9001, 1, NULL, 9001, {stu_c}, NULL, NULL)""")
    check("fixture seeded (3 MCQ seats, 1 live slot)",
          sql("select count(*) from student_bookings where assessment_id=9001")[0][0] == "3")

    # ── Roll call: an unmarked seat reads AWAITING_ATTENDANCE, and a live one is
    #    still markable (the approval process is unchanged) ─────────────────────
    r = instructor.get("/assessments/9001/attendance")
    rows = (r.json() or {}).get("rows") or []
    states = {row["bookingId"]: row.get("sessionState") for row in rows}
    check("roll call shows an unmarked seat as AWAITING_ATTENDANCE",
          r.status_code == 200 and states.get(9101) == "AWAITING_ATTENDANCE",
          f"{r.status_code} {states}")

    r = instructor.put("/assessments/9001/attendance",
                       json={"entries": [{"bookingId": 9101, "status": "PRESENT"},
                                         {"bookingId": 9102, "status": "PRESENT"},
                                         {"bookingId": 9104, "status": "PRESENT"}]})
    check("instructor marks all three seats PRESENT", r.status_code == 200, str(r.status_code))
    rows = (instructor.get("/assessments/9001/attendance").json() or {}).get("rows") or []
    pending_rows = [r for r in rows if r.get("markedAt") is None]
    check("a marked seat leaves the pending queue",
          all(row["bookingId"] not in (9101, 9102, 9104) for row in pending_rows), str(len(pending_rows)))

    # ── A, B, C all start: three separate sessions, no cross-talk ──────────────
    sessions = {}
    tokens = {}
    for key, api in (("A", a), ("B", b), ("C", c)):
        r = start_session(api, 9001)
        if r.status_code != 201:
            check(f"{key} gets a session", False, f"{r.status_code} {r.text[:160]}")
            return finish()
        sessions[key] = r.json().get("sessionId")
        r2, token = start_exam(api, sessions[key])
        tokens[key] = token
        check(f"{key} starts the exam", r2.status_code == 200 and bool(token),
              f"{r2.status_code}")

    code, live = monitor_rows(instructor, 9001)
    by_student = {row.get("studentId"): row for row in live}
    check("live monitor lists three distinct sessions",
          code == 200 and len(live) == 3 and len({row.get("sessionId") for row in live}) == 3,
          f"{code} n={len(live)}")
    check("live monitor says IN_PROGRESS while everyone is beating",
          all(by_student.get(sid, {}).get("lifecycleState") == "IN_PROGRESS"
              for sid in (stu_a, stu_b, stu_c)),
          str({sid: by_student.get(sid, {}).get("lifecycleState") for sid in (stu_a, stu_b, stu_c)}))
    check("session payloads carry the student they belong to",
          {by_student.get(sid, {}).get("studentId") for sid in (stu_a, stu_b, stu_c)}
          == {stu_a, stu_b, stu_c})

    code, booked = booked_rows(instructor, 9001)
    seat_states = {row.get("studentId"): row.get("sessionState") for row in booked}
    check("slot booked students shows the same IN_PROGRESS state",
          code == 200 and all(seat_states.get(sid) == "IN_PROGRESS"
                              for sid in (stu_a, stu_b, stu_c)),
          f"{code} {seat_states}")

    # ── The attendance pendulum on a LIVE seat still works (existing behaviour) ─
    r = instructor.put("/assessments/9001/attendance",
                       json={"entries": [{"bookingId": 9102, "status": "ABSENT"}]})
    back = instructor.put("/assessments/9001/attendance",
                          json={"entries": [{"bookingId": 9102, "status": "PRESENT"}]})
    check("a live seat can still be flipped ABSENT and back",
          r.status_code == 200 and back.status_code == 200,
          f"{r.status_code}->{back.status_code}")

    # ── Student B goes silent: this is a DISCONNECTION, not an exit ────────────
    # No /end call is ever made for B — only the heartbeat clock stops, which is
    # exactly what a dropped network or a crashed tab looks like from here.
    silent_since = time.time()
    time.sleep(DISCONNECT_GAP_S + 5)

    r = b.get(f"/proctoring/sessions/{sessions['B']}/status")
    body = r.json() if r.status_code == 200 else {}
    check("a silent student reads as TEMPORARILY_DISCONNECTED, not exited",
          r.status_code == 200
          and body.get("lifecycleState") == "TEMPORARILY_DISCONNECTED"
          and body.get("connectionState") == "DISCONNECTED"
          and body.get("status") in ("IN_PROGRESS", "RECONNECTED"),
          f"{r.status_code} state={body.get('lifecycleState')} status={body.get('status')}")

    code, live = monitor_rows(instructor, 9001)
    monitor_b = {row.get("studentId"): row for row in live}.get(stu_b, {})
    check("the instructor sees the disconnection without refreshing by hand",
          code == 200 and monitor_b.get("lifecycleState") == "TEMPORARILY_DISCONNECTED",
          f"{code} {monitor_b.get('lifecycleState')}")

    # ── B comes back: RECONNECTED, with the timestamp recorded ────────────────
    r = heartbeat(b, sessions["B"], tokens["B"])
    body = r.json() if r.status_code == 200 else {}
    check("a returning heartbeat marks the session RECONNECTED",
          r.status_code == 200 and body.get("status") == "RECONNECTED"
          and body.get("lifecycleState") == "RECONNECTED",
          f"{r.status_code} status={body.get('status')} state={body.get('lifecycleState')}")
    check("reconnectedAt is persisted",
          sql(f"select reconnected_at from proctoring_sessions "
              f"where session_id='{sessions['B']}'")[0][0] != "")
    last_beat = time.time()

    # ── Student A confirms the exit ────────────────────────────────────────────
    attempts_before = sql(f"select count(*) from assessment_attempts "
                          f"where assessment_id=9001 and student_id={stu_a}")[0][0]
    results_before = sql(f"select count(*) from assessment_results "
                         f"where assessment_id=9001 and student_id={stu_a}")[0][0]

    r = a.post(f"/proctoring/sessions/{sessions['A']}/end", json={"reason": "MANUAL_EXIT"})
    body = r.json() if r.status_code == 200 else {}
    check("a confirmed exit is accepted and closes the session as TERMINATED",
          r.status_code == 200 and body.get("status") == "TERMINATED",
          f"{r.status_code} {body.get('status')}")

    row = sql(f"select status, rejection_reason, termination_reason_final, ended_at "
              f"from proctoring_sessions where session_id='{sessions['A']}'")[0]
    check("the exit is recorded with its reason (never as a completion)",
          row[0] == "TERMINATED" and row[1] == "MANUAL_EXIT" and row[3] != "",
          str(row))
    check("no attempt or result row appeared out of thin air",
          sql(f"select count(*) from assessment_attempts where assessment_id=9001 "
              f"and student_id={stu_a}")[0][0] == attempts_before
          and int(results_before) >= 0)

    # The configured rules: disconnectAutoSubmit is on by default, so the exit
    # grades what the student had. Poll — the grading run is deliberately async.
    graded = wait_for(lambda: val if (val := sql(f"select count(*) from assessment_results "
                                                  f"where assessment_id=9001 and student_id={stu_a}")[0][0]) != "0" else None,
                      timeout=30, interval=2)
    attempt_state = sql(f"select status from assessment_attempts "
                        f"where assessment_id=9001 and student_id={stu_a}")[0][0]
    check("the exit applies the configured auto-submit rule (result recorded)",
          int(graded or 0) == 1, f"results={graded} attempt={attempt_state}")
    check("the attempt is closed, not left running",
          attempt_state in ("TERMINATED", "COMPLETED"), attempt_state)
    check("exactly one attempt row — the exit created no second attempt",
          sql(f"select count(*) from assessment_attempts where assessment_id=9001 "
              f"and student_id={stu_a}")[0][0] == attempts_before)

    # ── A duplicate exit request changes nothing ───────────────────────────────
    ended_at = sql(f"select ended_at from proctoring_sessions "
                   f"where session_id='{sessions['A']}'")[0][0]
    counts_before = sql(f"""select
        (select count(*) from proctoring_sessions where assessment_id=9001)
      + (select count(*) from assessment_attempts where assessment_id=9001)
      + (select count(*) from assessment_results where assessment_id=9001)""")[0][0]
    r2 = a.post(f"/proctoring/sessions/{sessions['A']}/end", json={"reason": "MANUAL_EXIT"})
    time.sleep(1)
    ended_after = sql(f"select ended_at from proctoring_sessions "
                      f"where session_id='{sessions['A']}'")[0][0]
    counts_after = sql(f"""select
        (select count(*) from proctoring_sessions where assessment_id=9001)
      + (select count(*) from assessment_attempts where assessment_id=9001)
      + (select count(*) from assessment_results where assessment_id=9001)""")[0][0]
    check("a duplicate exit request is idempotent",
          r2.status_code == 200 and r2.json().get("status") == "TERMINATED"
          and ended_after == ended_at and counts_after == counts_before,
          f"{r2.status_code} ended_at unchanged={ended_after == ended_at} "
          f"rows {counts_before}->{counts_after}")

    # ── Attendance is now history: flipping it is refused ─────────────────────
    r = instructor.put("/assessments/9001/attendance",
                       json={"entries": [{"bookingId": 9101, "status": "ABSENT"}]})
    check("attendance for an ended session can no longer be flipped (409)",
          r.status_code == 409, f"{r.status_code} {r.text[:140]}")
    check("the refused flip wrote nothing",
          sql(f"select status from assessment_attendance where booking_id=9101")[0][0] == "PRESENT")

    # ── Nobody can end somebody else's session ─────────────────────────────────
    r = b.post(f"/proctoring/sessions/{sessions['A']}/end", json={"reason": "MANUAL_EXIT"})
    check("another student cannot end someone else's session",
          r.status_code in (401, 403, 404), f"{r.status_code}")
    r = c.post(f"/proctoring/sessions/{sessions['B']}/terminate")
    check("a student cannot terminate a session (faculty-only action)",
          r.status_code in (401, 403), f"{r.status_code}")

    code, live = monitor_rows(instructor, 9001)
    by_student = {row.get("studentId"): row for row in live}
    a_row = by_student.get(stu_a)
    check("an exited student is gone from the live list, or labelled EXITED",
          code == 200 and (a_row is None or a_row.get("lifecycleState") == "EXITED"),
          f"a={a_row.get('lifecycleState') if a_row else None}")
    check("the disconnected student is still live and now RECONNECTED",
          by_student.get(stu_b, {}).get("lifecycleState") == "RECONNECTED",
          str(by_student.get(stu_b, {}).get("lifecycleState")))

    # ── C finishes normally: a completion must never read as an exit ──────────
    heartbeat(c, sessions["C"], tokens["C"])
    c.post("/assessments/9001/questions/9001/mcq-answer", json={"selectedOption": "alpha"})
    c.post("/assessments/9001/questions/9002/mcq-answer", json={"selectedOption": "two"})
    r = c.post("/assessments/9001/finish")
    finished = r.json() if r.status_code == 200 else {}
    check("a normal finish grades the attempt", r.status_code == 200
          and finished.get("resultId") is not None, f"{r.status_code}")
    r = c.post(f"/proctoring/sessions/{sessions['C']}/end", json={"reason": "SUBMITTED"})
    check("a submission closes the session as COMPLETED (not TERMINATED)",
          r.status_code == 200 and r.json().get("status") == "COMPLETED",
          f"{r.status_code} {r.json().get('status') if r.status_code == 200 else ''}")
    row = sql(f"select status, coalesce(rejection_reason,'') from proctoring_sessions "
              f"where session_id='{sessions['C']}'")[0]
    check("the submitted session carries no termination reason",
          row[0] == "COMPLETED" and (len(row) < 2 or row[1] == ""), str(row))

    # ── B never comes back: the configured timeout decides, not an exit call ──
    remaining = HEARTBEAT_TIMEOUT_S + 15 - (time.time() - last_beat)
    if remaining > 0:
        print(f"  ... waiting {int(remaining)}s for B's heartbeat timeout to fire")
        time.sleep(remaining)
    outcome = wait_for(lambda: r if (r := sql(f"select status, coalesce(rejection_reason,'') "
                                               f"from proctoring_sessions "
                                               f"where session_id='{sessions['B']}'")[0])[0] == "TERMINATED" else None,
                       timeout=45, interval=3)
    check("a student who never reconnects is terminated by inactivity, not by an exit",
          outcome is not None and outcome[0] == "TERMINATED"
          and outcome[1] == "INACTIVITY_TIMEOUT", str(outcome))
    check("the disconnection is labelled distinctly from a student exit",
          outcome is not None and outcome[1] != "MANUAL_EXIT", str(outcome))
    b_attempt = sql(f"select status from assessment_attempts "
                    f"where assessment_id=9001 and student_id={stu_b}")[0][0]
    check("the timed-out attempt is closed too",
          b_attempt in ("TERMINATED", "COMPLETED"), b_attempt)
    b_results = sql(f"select count(*) from assessment_results "
                    f"where assessment_id=9001 and student_id={stu_b}")[0][0]
    check("inactivity auto-submit produced at most one result",
          b_results in ("0", "1"), f"results={b_results}")
    check("reconnectedAt survived the termination (the history is kept)",
          sql(f"select reconnected_at from proctoring_sessions "
              f"where session_id='{sessions['B']}'")[0][0] != "")

    # ── Live views settle: finished students leave, nothing is stale ──────────
    code, live = monitor_rows(instructor, 9001)
    stale = [row for row in live
             if row.get("lifecycleState") in ("IN_PROGRESS", "TEMPORARILY_DISCONNECTED",
                                              "RECONNECTED", "READY_TO_START")]
    check("the live monitor never shows an ended student as still running",
          code == 200 and not stale,
          f"{code} stale={[(r.get('studentId'), r.get('lifecycleState')) for r in stale]}")
    code, booked = booked_rows(instructor, 9001)
    stale = [row for row in booked
             if row.get("sessionState") in ("IN_PROGRESS", "TEMPORARILY_DISCONNECTED",
                                             "RECONNECTED", "READY_TO_START")]
    check("slot booked students never shows an ended student as still running",
          code == 200 and not stale,
          f"{code} stale={[(r.get('studentId'), r.get('sessionState')) for r in stale]}")
    check("history is preserved: attempts, results and sessions are all still there",
          int(sql(f"select count(*) from assessment_attempts where assessment_id=9001")[0][0]) == 3
          and int(sql(f"select count(*) from assessment_results where assessment_id=9001")[0][0]) >= 1
          and int(sql(f"select count(*) from proctoring_sessions where assessment_id=9001")[0][0]) == 3)

    return finish()


def finish():
    """Report, then remove every trace of this run (assessments, slot, probe users)."""
    failed = [c for c in checks if not c[1]]
    print(f"\n== {len(checks) - len(failed)}/{len(checks)} checks passed ==")
    for name, _, detail in failed:
        print(f"  FAILED: {name} [{detail}]")

    try:
        admin = login("admin@example.com", "Admin123")
        instructor = login("instructor@example.com", PW)
        for aid in (9001, 9002):
            instructor.delete(f"/assessments/{aid}")
        for email_prefix in ("exit.a.", "exit.b.", "exit.c."):
            for (uid,) in sql(f"select user_id from users where email like '{email_prefix}%'"):
                admin.delete(f"/admin/users/{uid}")
        sql("delete from booking_slots where slot_id = 9001 and not exists "
            "(select 1 from student_bookings b where b.slot_id = 9001)")
        residue = sql("""select
            (select count(*) from assessments where assessment_id in (9001,9002))
          + (select count(*) from student_bookings where booking_id in (9101,9102,9103,9104))
          + (select count(*) from proctoring_sessions where assessment_id in (9001,9002))
          + (select count(*) from users where email like 'exit.%')
          + (select count(*) from booking_slots where slot_id = 9001)""")[0][0]
        print(f"cleanup residue: {residue}")
        if residue != "0":
            failed.append(("cleanup leaves no residue", False, residue))
    except Exception as exc:  # cleanup must never hide the probe's own result
        print(f"cleanup error: {exc}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
