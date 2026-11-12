# Live end-to-end probes

Three probes that drive the running stack over HTTP against real fixtures, for the paths
that unit tests cannot cover: the assessment lifecycle, the slot-end race, and deadline
load. They were written for the security/integrity audit (see
[security-audit-2026-10-24.md](../../docs/security-audit-2026-10-24.md), §12) and are kept
because each one caught a defect that code review had missed.

Every probe follows the same rules:

- **explicit fixture ids** (`9001+` for assessments/slots, `92xx` for bookings) so cleanup is
  exact;
- **it cleans up after itself** — assessment delete, slot delete, probe accounts deleted
  through the admin API — and asserts zero residue before it reports success, so a re-run
  starts from the same state;
- **the database is left as it was found**; nothing outside its own id range is touched.

## Requirements

- the compose stack running (`docker compose up -d`), backend healthy;
- `python3` with `requests`;
- the MySQL container's root password readable via `docker exec <container> printenv
  MYSQL_ROOT_PASSWORD` (the compose file provides it).

Override the defaults with environment variables:

| Variable | Default | Meaning |
|----------|---------|---------|
| `LAP_API` | `http://127.0.0.1:8081/api` | backend base URL (the container publishes on loopback; use `http://localhost:3000/assessment/api` through nginx if you prefer) |
| `LAP_MYSQL` | `lap-mysql` | MySQL container name |
| `LAP_DB` | `learning_portal` | database name |

## The probes

### `lifecycle_e2e.py` — the whole lifecycle, 45 checks

Registers probe students, seeds an MCQ assessment and a Linux-capable assessment, then:
booking → instructor roll call → proctoring session → exam start → questions → answers →
live section progress → finish → result → attempt history, followed by the delete cascades
and the Linux terminal gate. It is also the live proof for the attendance launch gate, the
server-owned violation severity, the per-environment container network, and the legacy-table
cleanup.

### `slot_end_race.py` — the slot-end race, 13 checks

Four students are inside an exam when the window closes; finishing, the instructor
terminating the session, and an attendance flip all fire on the same barrier. Asserts no
5xx, no duplicate results, no attempt left open, and both race resolutions: finish-wins
(graded) and terminate-wins (`409`, attempt `TERMINATED`, no result).

### `load_finish.py [N]` — deadline load, 11 checks

Seeds N students inside one exam and fires N finishes at the same instant, then measures
wall time and latency percentiles, and runs a second wave to prove repeat finishes create no
extra rows. Default N=1000; start with 100 when you only want to check the probe.

Measured on the audit host (8 vCPU, MySQL in Docker):

| N | wall | p50 | p95 | max | errors | duplicate rows |
|---|------|-----|-----|-----|--------|----------------|
| 100 | 1.4 s | 0.95 s | 1.29 s | 1.34 s | 0 | 0 |
| 1000 | 14.3 s | 7.7 s | 13.7 s | 14.1 s | 0 | 0 |

## Gotchas worth knowing before you write another probe

- **Auth is a cookie, not a body token.** `/auth/login` returns `token: null`; the access
  token is an HttpOnly **Secure** cookie, so over plain-HTTP loopback a cookie jar will never
  send it. The probes replay it as an explicit `Cookie` header.
- **One session per user.** Logging in twice invalidates the earlier token; use one
  `requests.Session` per identity.
- **Probe accounts must be `@bitsathy.ac.in`** (the login-domain filter) and **enrolled in the
  course**, or every student read is `403 Not enrolled in this course`.
- **Sessions need a desktop User-Agent** — `requireDesktop` rejects anything else.
- **`/finish` needs a live slot.** Seed a slot whose window contains `now`; a probe student
  with no attempt gets a deliberate `409`.
- **The slot is not assessment-scoped**, so the assessment delete cascade cannot remove it —
  delete it explicitly (the probes do).
