#!/usr/bin/env python3
"""
Live lifecycle E2E for the security audit follow-up.

Proves, over HTTP against the running stack:
  * booking -> roll call -> proctoring session -> attempt -> answers -> finish -> result
  * F-03: the Linux terminal is gated by the instructor's PRESENT mark
  * F-07: the server owns violation severity (a client cannot downgrade it)
  * F-08: a stray finish with no attempt is refused and mutates nothing
  * container network isolation: one network per environment, platform services
    unreachable, no lateral route to another student's container
  * deletion cascades: assessment delete and admin account delete succeed with
    real attempts/results/attendance/proctoring rows attached

Idempotent: it cleans its own fixture and probe users, and stops the env it started.
"""
import json
import os
import subprocess
import sys
import time

import requests
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("LAP_API", "http://127.0.0.1:8081/api")
HERE = os.path.dirname(os.path.abspath(__file__))
SQL_HELPER = os.path.join(HERE, "sql.sh")
UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0 Safari/537.36"
PW = "Test@1234"
TAG = str(int(time.time()))[-6:]

checks = []


def check(name, ok, detail=""):
    checks.append((name, bool(ok), detail))
    print(("PASS  " if ok else "FAIL  ") + name + (f"  [{detail}]" if detail else ""))


def sql(query):
    out = subprocess.run([ "bash", SQL_HELPER, query ],
                         capture_output=True, text=True)
    if out.returncode != 0:
        raise RuntimeError("SQL failed: " + out.stderr.strip())
    return [line.split("\t") for line in out.stdout.strip().splitlines() if line.strip()]


def headers(token):
    return {"Authorization": f"Bearer {token}", "User-Agent": UA}


class Api:
    """One signed-in identity. The access token is an HttpOnly cookie, so each
    identity keeps its own cookie jar (single-session enforcement per user)."""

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
    # The access token is an HttpOnly, Secure cookie (SECURITY_COOKIE_SECURE=true) and this
    # probe talks plain HTTP to loopback, so a cookie jar would never send it. Replay it
    # explicitly; it is the same signed JWT the browser would present.
    api.token = api.s.cookies.get("access_token")
    api.s.headers["Cookie"] = f"access_token={api.token}"
    return api


def register(name, email):
    r = requests.post(BASE + "/auth/register",
                      json={"fullName": name, "email": email, "password": PW},
                      headers={"User-Agent": UA}, timeout=30)
    if r.status_code not in (200, 201):
        raise RuntimeError(f"register {email} -> {r.status_code} {r.text[:200]}")
    body = r.json()
    user_id = body.get("userId")
    if user_id is None:
        user_id = int(sql(f"select user_id from users where email='{email}'")[0][0])
    return user_id, login(email, PW)


def main():
    print(f"== lifecycle E2E (run tag {TAG}) ==")
    admin = login("admin@example.com", "Admin123")
    instructor = login("instructor@example.com", "Testpass1")
    check("admin + instructor login", True)

    # ── 1. Admin account deletion cascade (leftovers from earlier runs) ──────
    # These accounts own real attempts, results, proctoring sessions and violations.
    stale = sql("select user_id,email from users where email like 'audit.%' or email like 'e2e.%'")
    stale_ids = [int(row[0]) for row in stale]
    before = sql("""select
        (select count(*) from assessment_attempts where student_id in ({}))
      + (select count(*) from assessment_results where student_id in ({}))
      + (select count(*) from proctoring_sessions where student_id in ({}))""".format(
        ",".join(map(str, stale_ids)) or "0",
        ",".join(map(str, stale_ids)) or "0",
        ",".join(map(str, stale_ids)) or "0"))
    for uid in stale_ids:
        r = admin.delete(f"/admin/users/{uid}")
        if r.status_code not in (200, 204):
            check(f"admin delete stale user {uid}", False, f"{r.status_code} {r.text[:160]}")
    remaining = sql("select count(*) from users where email like 'audit.%' or email like 'e2e.%'")
    check("admin account deletion succeeds for users with attempts/results/sessions",
          remaining[0][0] == "0",
          f"{len(stale_ids)} deleted, dependent rows before={before[0][0]}, remaining={remaining[0][0]}")

    # ── 2. Fixture + probe students ─────────────────────────────────────────
    student_a, a = register("Audit Lifecycle A", f"audit.a.{TAG}@bitsathy.ac.in")
    student_b, b = register("Audit Lifecycle B", f"audit.b.{TAG}@bitsathy.ac.in")
    student_c, c = register("Audit Lifecycle C", f"audit.c.{TAG}@bitsathy.ac.in")
    check("three probe students registered", True, f"ids {student_a},{student_b},{student_c}")

    fixture = open(os.path.join(HERE, "fixture.sql")).read()
    fixture = fixture.replace("{STUDENT_A}", str(student_a)) \
                     .replace("{STUDENT_B}", str(student_b)) \
                     .replace("{STUDENT_C}", str(student_c))
    subprocess.run(["bash", "-c",
                    'PW="$(docker exec lap-mysql printenv MYSQL_ROOT_PASSWORD)"; '
                    'docker exec -i lap-mysql env MYSQL_PWD="$PW" mysql -uroot learning_portal'],
                   input=fixture, text=True, check=True)
    check("fixture seeded (2 assessments, 1 live slot, 3 bookings)",
          sql("select count(*) from student_bookings where assessment_id in (9001,9002)")[0][0] == "3")

    # ── 3. F-03 gate: no PRESENT mark, no launch ─────────────────────────────
    r = a.post("/proctoring/sessions/start",
                      json={"assessmentId": 9001, "webcamReady": True, "screenReady": True,
                            "platform": "Linux", "deviceHash": f"audit-{TAG}"}, timeout=30)
    check("F-03: session start refused before the instructor marks PRESENT",
          r.status_code == 403 and "attendance" in r.text.lower(),
          f"{r.status_code} {r.text[:120]}")
    created_by_mark = sql(f"select count(*) from proctoring_sessions where assessment_id=9001 "
                          f"and student_id={student_a}")
    check("F-03: the refusal created no session", created_by_mark[0][0] == "0")

    r = instructor.get("/assessments/9001/attendance")
    body = r.json() if r.status_code == 200 else {}
    rows = body.get("rows") or []
    check("instructor roll call lists the booked seats as ABSENT",
          r.status_code == 200 and len(rows) == 2 and all(e.get("status") == "ABSENT" for e in rows),
          f"{r.status_code} rows={len(rows)} summary={body.get('summary')}")

    r = instructor.put("/assessments/9001/attendance",
                     json={"entries": [{"bookingId": 9101, "status": "PRESENT"},
                                       {"bookingId": 9102, "status": "PRESENT"}]})
    check("instructor marks both MCQ seats PRESENT", r.status_code == 200, str(r.status_code))

    # ── 4. Student A: session -> exam -> answers -> finish ────────────────────
    r = a.post("/proctoring/sessions/start",
                      json={"assessmentId": 9001, "webcamReady": True, "screenReady": True,
                            "platform": "Linux", "deviceHash": f"audit-{TAG}"}, timeout=30)
    check("F-03: PRESENT student gets a proctoring session", r.status_code == 201,
          f"{r.status_code} {r.text[:100]}")
    session_a = r.json().get("sessionId")

    r = a.post(f"/proctoring/sessions/{session_a}/start-exam")
    started = r.json() if r.status_code == 200 else {}
    token_a = started.get("sessionToken")
    check("exam starts and mints a session token",
          r.status_code == 200 and started.get("status") == "IN_PROGRESS" and bool(token_a),
          f"{r.status_code} status={started.get('status')}")

    attempts = sql(f"select attempt_id,status from assessment_attempts "
                   f"where assessment_id=9001 and student_id={student_a}")
    check("start-exam binds exactly one attempt", len(attempts) == 1, str(attempts))

    r = a.get("/assessments/9001/my-questions")
    questions = r.json() if r.status_code == 200 else []
    check("my-questions returns the two fixture questions",
          r.status_code == 200 and len(questions) == 2,
          f"{r.status_code} n={len(questions)}")
    check("my-questions never leaks correctAnswer",
          all("correctAnswer" not in q or q.get("correctAnswer") in (None, "") for q in questions))

    for qid, option in ((9001, "alpha"), (9002, "two")):
        r = a.post(f"/assessments/9001/questions/{qid}/mcq-answer", json={"selectedOption": option})
        check(f"answer saved for question {qid}", r.status_code == 200,
              f"{r.status_code} {r.text[:80]}")

    # ── 5. F-07: server-owned severity ───────────────────────────────────────
    r = a.post("/proctoring/violations/report",
                      json={"sessionId": session_a, "studentId": student_a, "assessmentId": 9001,
                            "violationType": "MULTI_TAB", "severity": "LOW",
                            "confidence": 0.99, "details": "audit downgrade attempt"},
                      headers={"X-Session-Token": token_a})
    sev = (r.json() or {}).get("severity") if r.status_code == 200 else None
    check("F-07: a downgraded MULTI_TAB is stored at canonical HIGH",
          r.status_code == 200 and str(sev).upper() == "HIGH", f"{r.status_code} stored={sev}")

    r = a.post("/proctoring/violations/report",
                      json={"sessionId": session_a, "studentId": student_a, "assessmentId": 9001,
                            "violationType": "FUTURE_UNKNOWN_EVENT", "severity": "LOW",
                            "confidence": 0.5, "details": "audit unknown type"},
                      headers={"X-Session-Token": token_a})
    sev2 = (r.json() or {}).get("severity") if r.status_code == 200 else None
    check("F-07: an unknown type keeps the reported severity (no silent re-grade)",
          r.status_code == 200 and str(sev2).upper() == "LOW", f"{r.status_code} stored={sev2}")

    r = a.get("/assessments/9001/section-progress")
    prog = r.json() if r.status_code == 200 else {}
    overall = (prog.get("overall") or {}) if isinstance(prog, dict) else {}
    check("live section progress matches the two saved answers",
          r.status_code == 200
          and (overall.get("answeredQuestions") == 2)
          and float(overall.get("obtainedMarks") or 0) == 2.0
          and float(overall.get("maxMarks") or 0) == 2.0,
          f"{r.status_code} overall={json.dumps(overall)[:160]}")

    r = a.post("/assessments/9001/finish")
    result_a = r.json() if r.status_code == 200 else {}
    check("finish grades the attempt", r.status_code == 200 and result_a.get("resultId") is not None,
          f"{r.status_code} {json.dumps(result_a)[:150]}")
    check("server-side score is 100% for two correct answers",
          float(result_a.get("percentage") or 0) == 100.0,
          f"percentage={result_a.get('percentage')} status={result_a.get('finalStatus') or result_a.get('status')}")

    r = a.get("/assessments/9001/result-status")
    status_body = r.json() if r.status_code == 200 else {}
    check("result-status reports the recorded result",
          r.status_code == 200 and status_body.get("hasResult") is not False,
          f"{r.status_code} {json.dumps(status_body)[:160]}")

    r = a.get("/assessments/9001/attempts")
    hist = r.json() if r.status_code == 200 else {}
    check("attempt history shows one attempt",
          r.status_code == 200 and len(hist.get("attempts") or []) == 1,
          f"{r.status_code} n={len(hist.get('attempts') or [])}")

    # ── 6. F-08: a stray finish with no attempt mutates nothing ──────────────
    r = c.post("/assessments/9002/finish")
    check("F-08: finish with no attempt is refused with 409",
          r.status_code == 409, f"{r.status_code} {r.text[:120]}")
    booking_c = sql("select status from student_bookings where booking_id=9103")[0][0]
    results_c = sql(f"select count(*) from assessment_results where assessment_id=9002 and student_id={student_c}")[0][0]
    attendance_c = sql("select count(*) from assessment_attendance where assessment_id=9002")[0][0]
    check("F-08: refusal leaves the seat BOOKED, no result, attendance intact",
          booking_c == "BOOKED" and results_c == "0" and attendance_c == "0",
          f"booking={booking_c} results={results_c} attendance={attendance_c}")

    # ── 7. F-03: Linux terminal gate + container isolation ───────────────────
    r = c.post("/linux-env/9002/start")
    check("F-03: Linux environment refused for an ABSENT seat",
          r.status_code == 403 and "attendance" in r.text.lower(), f"{r.status_code} {r.text[:120]}")

    r = instructor.put("/assessments/9002/attendance",
                     json={"entries": [{"bookingId": 9103, "status": "PRESENT"}]})
    check("instructor marks the Linux seat PRESENT", r.status_code == 200, str(r.status_code))

    r = c.post("/linux-env/9002/start")
    env = r.json() if r.status_code == 200 else {}
    check("F-03: PRESENT student gets a working Linux environment",
          r.status_code == 200 and env.get("ready") is True,
          f"{r.status_code} ready={env.get('ready')} container={env.get('containerName')}")

    r = c.post("/linux-env/9002/exec", json={"command": "whoami; pwd"})
    out = r.json() if r.status_code == 200 else {}
    check("commands execute as the unprivileged student user",
          r.status_code == 200 and "student" in str(out.get("output", "")),
          f"{r.status_code} exit={out.get('exitCode')} out={str(out.get('output'))[:60]!r}")

    container = env.get("containerName") or ""
    expected_net = container.replace("lap-linux-", "lap-linux-net-", 1) if container else "(none)"
    netmode = subprocess.run(["docker", "inspect", "-f", "{{.HostConfig.NetworkMode}}", container],
                             capture_output=True, text=True).stdout.strip()
    members = subprocess.run(["docker", "network", "inspect", expected_net, "-f",
                              "{{len .Containers}}"], capture_output=True, text=True).stdout.strip()
    subnet = subprocess.run(["docker", "network", "inspect", expected_net, "-f",
                             "{{range .IPAM.Config}}{{.Subnet}}{{end}}"],
                            capture_output=True, text=True).stdout.strip()
    check("container runs on its own dedicated network, alone",
          netmode == expected_net and members == "1",
          f"net={netmode} members={members} subnet={subnet}")

    # Platform services must be unreachable by name from the student shell.
    probe = "/proc/net/route >/dev/null 2>&1; for h in assessment-backend mysql judge0-server lap-mysql; do " \
            "getent hosts $h >/dev/null 2>&1 && echo \"RESOLVED:$h\"; done; echo DONE"
    r = c.post("/linux-env/9002/exec", json={"command": probe})
    out = str((r.json() or {}).get("output", "")) if r.status_code == 200 else ""
    check("the student shell cannot resolve the backend, MySQL or Judge0",
          r.status_code == 200 and "RESOLVED:" not in out, f"{out.strip()[:80]!r}")

    # No lateral route: this student's network has exactly one member and no other
    # student container shares its subnet.
    others = subprocess.run(["docker", "ps", "--filter", "name=lap-linux-", "--format", "{{.Names}}"],
                            capture_output=True, text=True).stdout.split()
    others = [c for c in others if c != container]
    check("no other student container shares this environment's network",
          all(subprocess.run(["docker", "inspect", "-f", "{{.HostConfig.NetworkMode}}", c],
                             capture_output=True, text=True).stdout.strip() != expected_net
              for c in others),
          f"others={others}")

    r = c.get("/linux-env/9002/status")
    check("environment status is readable", r.status_code == 200, str(r.status_code))

    r = c.post("/linux-env/9002/stop")
    still_net = subprocess.run(["docker", "network", "ls", "--filter", f"name={expected_net}",
                                "--format", "{{.Name}}"], capture_output=True, text=True).stdout.strip()
    check("stop removes the container and its network",
          r.status_code == 200 and still_net == "", f"{r.status_code} leftover_net={still_net!r}")

    # ── 8. Concurrency: parallel finishes must not duplicate results ─────────
    r = b.post("/proctoring/sessions/start",
                      json={"assessmentId": 9001, "webcamReady": True, "screenReady": True,
                            "platform": "Linux", "deviceHash": f"audit-b-{TAG}"}, timeout=30)
    session_b = (r.json() or {}).get("sessionId") if r.status_code == 201 else None
    r = b.post(f"/proctoring/sessions/{session_b}/start-exam")
    token_b = (r.json() or {}).get("sessionToken") if r.status_code == 200 else None
    b.post("/assessments/9001/questions/9001/mcq-answer", json={"selectedOption": "alpha"})
    check("student B is in progress before the parallel finish", bool(session_b and token_b))

    def finish_b(_):
        # A requests.Session is not thread-safe; give each worker its own client.
        worker = Api()
        worker.s.headers["Cookie"] = f"access_token={b.token}"
        return worker.post("/assessments/9001/finish", timeout=180)

    with ThreadPoolExecutor(max_workers=6) as pool:
        responses = list(pool.map(finish_b, range(6)))
    codes = [r.status_code for r in responses]
    ids = {r.json().get("resultId") for r in responses if r.status_code == 200}
    rows = sql(f"select count(*), count(distinct result_id) from assessment_results "
               f"where assessment_id=9001 and student_id={student_b}")[0]
    check("6 parallel finishes never return a 5xx",
          all(c < 500 for c in codes), f"codes={codes}")
    check("parallel finishes produce exactly one result row",
          rows[0] == "1" and len(ids) == 1, f"rows={rows[0]} distinct_ids={len(ids)} codes={codes}")

    # ── 8b. Legacy tables that still block the cascade (no JPA entity) ───────
    # code_reviews holds NO ACTION keys onto the assessment, the course, the student AND
    # the graded result; assessment_slots is the pre-booking per-student table. Both used
    # to make these deletes fail with FK 1451 on real data.
    result_a = sql(f"select result_id from assessment_results "
                   f"where assessment_id=9001 and student_id={student_a}")[0][0]
    sql(f"""INSERT INTO code_reviews
        (student_id, instructor_id, course_id, assessment_id, result_id, title, code_snippet,
         language, reason, status, created_at, updated_at)
        VALUES ({student_a}, 2, 1, 9001, {result_a}, 'Audit review', 'print(1)', 'python',
                'audit', 'OPEN', NOW(), NOW())""")
    sql(f"""INSERT INTO code_review_messages (code_snippet, created_at, message, review_id, sender_id)
        SELECT 'print(1)', NOW(), 'audit message', r.id, {student_a}
        FROM code_reviews r WHERE r.assessment_id = 9001 AND r.student_id = {student_a}""")
    sql(f"""INSERT INTO assessment_slots
        (booked_at, slot_date, slot_index, slot_time, status, assessment_id, student_id)
        VALUES (NOW(), CURDATE(), 1, '09:00:00', 'BOOKED', 9001, {student_a})""")
    # A review with no assessment, owned by student B, proves the USER delete side.
    sql(f"""INSERT INTO code_reviews
        (student_id, course_id, title, code_snippet, language, reason, status, created_at, updated_at)
        VALUES ({student_b}, 1, 'Audit orphan review', 'print(2)', 'python', 'audit', 'OPEN', NOW(), NOW())""")
    legacy_before = sql("""select
        (select count(*) from code_reviews where assessment_id = 9001)
      + (select count(*) from assessment_slots where assessment_id = 9001)
      + (select count(*) from code_reviews where student_id = {} and assessment_id is null)""".format(student_b))[0][0]
    check("legacy review/slot rows seeded", legacy_before == "3", f"rows={legacy_before}")

    # ── 9. Assessment delete cascade (with attempts/attendance/results) ──────
    for aid in (9001, 9002):
        r = instructor.delete(f"/assessments/{aid}")
        check(f"DELETE /assessments/{aid} succeeds with real history attached",
              r.status_code in (200, 204), f"{r.status_code} {r.text[:140]}")

    left = sql("""select
        (select count(*) from assessments where assessment_id in (9001,9002))
      + (select count(*) from assessment_attempts where assessment_id in (9001,9002))
      + (select count(*) from assessment_results where assessment_id in (9001,9002))
      + (select count(*) from assessment_attendance where assessment_id in (9001,9002))
      + (select count(*) from student_bookings where assessment_id in (9001,9002))
      + (select count(*) from proctoring_sessions where assessment_id in (9001,9002))
      + (select count(*) from assessment_section_progress where section_id in (9001,9002))""")[0][0]
    check("assessment delete leaves no orphan rows behind", left == "0", f"remaining={left}")

    legacy_left = sql("""select
        (select count(*) from code_reviews where assessment_id = 9001)
      + (select count(*) from code_review_messages)
      + (select count(*) from assessment_slots where assessment_id = 9001)""")[0][0]
    orphan_left = sql(f"select count(*) from code_reviews where student_id = {student_b} "
                      f"and assessment_id is null")[0][0]
    check("legacy code-review, message and slot rows are removed with the assessment",
          legacy_left == "0" and orphan_left == "1",
          f"assessment_scoped={legacy_left} orphan_kept={orphan_left}")

    # ── 10. Probe users removed, stack back to baseline ─────────────────────
    for uid in (student_a, student_b, student_c):
        r = admin.delete(f"/admin/users/{uid}")
        if r.status_code not in (200, 204):
            check(f"cleanup: delete probe user {uid}", False, f"{r.status_code} {r.text[:120]}")
    gone = sql(f"select count(*) from users where user_id in ({student_a},{student_b},{student_c})")[0][0]
    residue = sql(f"""select
        (select count(*) from assessment_attempts where student_id in ({student_a},{student_b},{student_c}))
      + (select count(*) from assessment_results where student_id in ({student_a},{student_b},{student_c}))
      + (select count(*) from assessment_attendance where student_id in ({student_a},{student_b},{student_c}))
      + (select count(*) from proctoring_sessions where student_id in ({student_a},{student_b},{student_c}))""")[0][0]
    legacy_user_left = sql("select count(*) from code_reviews where student_id in "
                           f"({student_a},{student_b},{student_c})")[0][0]
    check("admin account deletion also clears the user's legacy code-review rows",
          legacy_user_left == "0", f"remaining={legacy_user_left}")
    check("probe users and their dependants are gone", gone == "0" and residue == "0",
          f"users={gone} residue={residue}")

    # The fixture slot is not assessment-scoped, so the assessment cascade cannot remove it.
    sql("delete from booking_slots where slot_id = 9001 and not exists "
        "(select 1 from student_bookings b where b.slot_id = 9001)")
    check("fixture slot removed", sql("select count(*) from booking_slots where slot_id = 9001")[0][0] == "0")

    containers = subprocess.run(["docker", "ps", "-a", "--filter", "name=lap-linux-", "--format", "{{.Names}}"],
                                capture_output=True, text=True).stdout.strip()
    networks = subprocess.run(["docker", "network", "ls", "--filter", "name=lap-linux-net-",
                               "--format", "{{.Name}}"], capture_output=True, text=True).stdout.strip()
    check("no student containers or networks left over", containers == "" and networks == "",
          f"containers={containers!r} networks={networks!r}")

    failed = [c for c in checks if not c[1]]
    print(f"\n== {len(checks) - len(failed)}/{len(checks)} checks passed ==")
    for name, _, detail in failed:
        print(f"  FAILED: {name} [{detail}]")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
