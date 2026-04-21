# Learning and Assessment Portal
## Role-Based Access, Workflows, and Control Document

Version: 1.0  
Date: 2026-04-13  
Scope: Frontend (React), Backend (Spring Boot), Proctoring Engine integration

---

## 1. Purpose

This document defines how role-based access control (RBAC) is implemented in the Learning and Assessment Portal, including:
- Role definitions and responsibilities
- Access permissions for UI routes and backend APIs
- Authentication and session controls
- Data ownership and object-level authorization checks
- Operational controls and governance recommendations

This is the baseline reference for development, testing, audit, and release sign-off.

---

## 2. Roles and Responsibilities

The platform currently defines three roles in the user model:
- INSTRUCTOR
- FACULTY
- STUDENT

### 2.1 INSTRUCTOR
- Creates and manages courses, modules, lessons, quizzes, practice problems, and assessments
- Manages assessment settings, questions, slots, results, and review workflows
- Owns resources they create (course/assessment ownership checks apply)

### 2.2 FACULTY
- Monitors proctoring sessions
- Approves/rejects sessions and performs monitoring actions (warn, flag, terminate, mark invalid)
- Does not own course authoring features by default

### 2.3 STUDENT
- Accesses learning content, quizzes, practice, and assessments
- Books slots, starts/submits/finishes assessments
- Starts and participates in proctoring sessions for exam attempts

### 2.4 AI Proctoring Operational Roles (System)
These are operational roles in the proctoring pipeline (not login roles in the user model):

- AI Detection Engine
  - Runs frame/audio analysis and emits structured events (identity mismatch, no-face, multi-face, noise, suspicious activity)
  - Produces confidence scores and severity labels for each event

- AI Risk Scorer
  - Aggregates event stream into session-level risk score
  - Applies configurable thresholds for alerting and escalation

- Faculty Reviewer (Human-in-the-loop)
  - Reviews AI alerts and evidence
  - Decides warn/flag/terminate/mark-invalid actions
  - Final authority remains human reviewer, not AI

- Audit Logger
  - Stores all AI detections, model outputs, reviewer actions, and timestamps for traceability

---

## 3. Identity, Authentication, and Session Controls

## 3.1 Authentication Modes
- Email/password login
- Google login (when configured)
- Role-specific login by authId for faculty/instructor endpoints

## 3.2 Token Model
- Access token: JWT with claims
  - subject: email
  - role
  - userId
  - issuer and expiry
- Refresh token: rotating token managed by refresh service

## 3.3 Token Transport and Storage
- Access token is stored in HTTP-only cookie: access_token
- Refresh token is stored in HTTP-only cookie: refresh_token
- Legacy fallback cookie: jwt (backward compatibility)
- Cookie security behavior configurable:
  - secure flag
  - SameSite policy
  - domain

## 3.4 Session Safety Controls
- Refresh token rotation is enabled
- Concurrent login guard revokes older active sessions
- Concurrent login incidents are fed to proctoring reporting
- Logout revokes refresh token and clears auth cookies

---

## 4. Authorization Architecture

Authorization is enforced in three layers:
- Layer 1: Backend route-level RBAC in security filter chain
- Layer 2: Frontend route guards (ProtectedRoute by allowed role)
- Layer 3: Service-level ownership and business-rule checks

### 4.1 Backend Enforcement Pattern
- Stateless security session policy
- JWT auth filter extracts token from cookie/header
- Role converted to granted authority with ROLE_ prefix
- Unmatched routes require authentication by default

### 4.2 Frontend Enforcement Pattern
- ProtectedRoute validates authenticated user role
- Unauthorized role is redirected to role home dashboard
- Student, instructor, and faculty route trees are separated

---

## 5. Role-to-Resource Access Matrix (High Level)

Legend:
- ALLOW: role can access
- DENY: role cannot access
- OWN: role can access only owned resources

| Capability Domain | INSTRUCTOR | FACULTY | STUDENT |
|---|---|---|---|
| Authentication APIs | ALLOW | ALLOW | ALLOW |
| Public course/module reads | ALLOW | ALLOW | ALLOW |
| Course create/update/delete | ALLOW (route + OWN checks) | DENY | DENY |
| Module/Lesson/Quiz authoring | ALLOW | DENY | DENY |
| Practice problem authoring | ALLOW | DENY | DENY |
| Instructor assessment management | ALLOW (OWN checks) | DENY | DENY |
| Student assessment participation | DENY | DENY | ALLOW |
| Proctoring student actions | DENY | DENY | ALLOW |
| Proctoring monitor/faculty actions | ALLOW | ALLOW | DENY |

Important note:
- Instructor-only authoring and ownership checks are enforced in services in addition to route-level RBAC.

### 5.1 AI Proctoring Responsibility Matrix

| AI Proctoring Capability | AI Detection Engine | AI Risk Scorer | Faculty Reviewer | Student |
|---|---|---|---|---|
| Frame/audio analysis | ALLOW | DENY | DENY | DENY |
| Risk score computation | DENY | ALLOW | DENY | DENY |
| Alert generation | ALLOW | ALLOW | DENY | DENY |
| Warn/flag/terminate/invalid decision | DENY | DENY | ALLOW | DENY |
| Session evidence visibility | OWN (service) | OWN (service) | ALLOW | OWN (self-session only) |

---

## 6. Backend API Access Controls (Route-Level)

This section reflects the current security mapping in backend security configuration.

## 6.1 Public/Unauthenticated Endpoints
- /api/auth/**
- /error
- /ws/**
- /api/proctoring/violations/report
- OPTIONS /**
- GET /api/courses/**
- GET /api/modules/**
- GET /api/code/languages
- GET /api/assessments/available

## 6.2 INSTRUCTOR Endpoints
- POST/PUT/DELETE /api/courses/**
- POST /api/courses/*/modules
- PUT/DELETE /api/modules/**
- POST/PUT/DELETE /api/modules/*/lessons/**
- POST /api/modules/*/quizzes/upload/**
- POST /api/modules/*/quizzes
- DELETE /api/modules/*/quizzes/**
- POST/PUT/DELETE /api/practice-problems/**
- POST /api/assessments
- POST /api/assessments/ensure-for-course/**
- PUT /api/assessments/*/settings
- PUT /api/assessments/questions/**
- PUT /api/assessments/slots/**
- DELETE /api/assessments/**
- POST /api/assessments/*/questions
- POST /api/assessments/*/questions/upload-csv
- POST /api/assessments/review/feedback
- GET /api/courses/mine
- GET /api/assessments/mine
- GET /api/assessments/review/submissions
- GET /api/assessments/*/results
- GET /api/assessments/*/slots
- GET /api/modules/*/quizzes/*/attempts

## 6.3 STUDENT Endpoints
- POST /api/assessments/*/book
- POST /api/assessments/run
- POST /api/assessments/submit
- POST /api/assessments/*/finish
- POST /api/assessments/review/request
- GET /api/assessments/*/my-questions
- GET /api/assessments/my-slots
- GET /api/assessments/my-results

Student proctoring actions:
- /api/proctoring/sessions/start
- /api/proctoring/sessions/my-active
- /api/proctoring/sessions/*/status
- /api/proctoring/sessions/*/start-exam
- /api/proctoring/sessions/*/register-face
- /api/proctoring/sessions/*/media-status
- /api/proctoring/sessions/*/end
- /api/proctoring/sessions/*/heartbeat
- /api/proctoring/sessions/*/analyze-frame
- /api/proctoring/sessions/*/analyze-audio

## 6.4 FACULTY or INSTRUCTOR Endpoints
- /api/proctoring/sessions/pending
- /api/proctoring/sessions/monitor
- /api/proctoring/sessions/*/approve
- /api/proctoring/sessions/*/reject
- /api/proctoring/sessions/*/warn
- /api/proctoring/sessions/*/terminate
- /api/proctoring/sessions/*/flag
- /api/proctoring/sessions/*/mark-invalid
- /api/proctoring/assessments/*/logs
- /api/proctoring/assessments/*/summary

## 6.5 Default Rule
- All endpoints not explicitly listed above require authenticated user.

## 6.6 AI Proctoring Processing Controls
- AI analysis endpoints must be scoped to active proctoring session context.
- Session telemetry endpoints require valid X-Session-Token bound to session + student.
- AI monitor/review endpoints are readable by FACULTY/INSTRUCTOR only.
- Student cannot access other students' evidence, risk scores, or review actions.
- Any faculty action after AI alert must reference sessionId and actor identity for audit.

---

## 7. Frontend Route Access Control

## 7.1 Public Routes
- /login
- /instructor/login
- /faculty/login
- /register

## 7.2 STUDENT Protected Routes
- /student/** route tree
- /student/courses/:courseId/learn
- /student/courses/:courseId/modules/:moduleId/quiz
- /student/practice
- /student/assessment/:assessmentId/guidelines
- /student/assessment/:assessmentId/exam
- /student/assessment/:assessmentId/proctoring

## 7.3 INSTRUCTOR Protected Routes
- /instructor/** route tree
- Includes courses, assessments, settings, students, results, reviews, and practice authoring pages

## 7.4 FACULTY Protected Routes
- /faculty/** route tree for monitoring dashboards

## 7.5 Frontend Mismatch Handling
If a user lands on a route not allowed by role:
- Route guard redirects to role-specific home dashboard

---

## 8. Object-Level and Business-Level Controls

Route RBAC is not enough by itself. The application also uses ownership checks and role checks inside services.

## 8.1 Course Controls
- Course create requires user role == INSTRUCTOR in service logic
- Course update/delete requires instructor email ownership match
- Deleting course cascades and removes dependent data in controlled order

## 8.2 Assessment Controls
- Assessment create requires user role == INSTRUCTOR in service logic
- Assessment update/delete requires instructor ownership match
- Instructor review submissions are filtered by instructor-owned assessments
- Student review request requires score threshold conditions in business logic

## 8.3 Proctoring Controls
- Student and faculty identities are validated before sensitive actions
- Session token header (X-Session-Token) required for heartbeat/frame/audio analysis paths
- Service denies unauthorized access to sessions not belonging to caller context

## 8.4 Auth Controls
- Role-specific login endpoints validate required role
- New users default to STUDENT unless explicitly assigned another role by system flows

## 8.5 AI Proctoring Control Policies
- Confidence and Threshold Controls
  - Minimum confidence threshold must be configured per detector category.
  - Low-confidence detections should be retained as advisory, not auto-penalty.

- Human-in-the-loop Enforcement
  - AI can recommend actions; only FACULTY/INSTRUCTOR can execute punitive actions.
  - No automatic session invalidation without reviewer decision.

- Token and Context Binding
  - Every analyze-frame/analyze-audio/heartbeat call must include valid session token.
  - Token must map to active attempt, student, and session status.

- Data Integrity and Non-Repudiation
  - Persist detection payload hash, model version, timestamp, and actor metadata.
  - Preserve immutable event timeline for post-exam review.

- Privacy and Data Minimization
  - Store only required media/evidence for policy and audit window.
  - Apply retention policy and purge expired artifacts on schedule.

- Fail-safe Behavior
  - On AI outage, system degrades to monitored/manual mode with explicit status.
  - Outage state must be surfaced to faculty dashboard and audit log.

---

## 9. Workflows by Role

## 9.1 Student Workflow
1. Login (email/password or Google)
2. Browse learning content and practice
3. Book assessment slot
4. Enter proctoring setup and start session
5. Start exam, submit answers, finish attempt
6. View results and, if eligible, request review

## 9.2 Instructor Workflow
1. Login via instructor or common login
2. Create/manage courses, modules, lessons, quizzes
3. Create assessment and configure settings/questions/slots
4. View results and review submissions
5. Optionally monitor proctoring where permitted

## 9.3 Faculty Workflow
1. Login via faculty portal
2. View pending/active monitoring sessions
3. Approve or reject sessions
4. Observe live status and violations
5. Warn, flag, terminate, or mark invalid as needed

## 9.4 AI Proctoring Workflow
1. Student starts proctoring session and receives scoped session token.
2. Client sends heartbeat, frame, and audio telemetry to proctoring endpoints.
3. AI Detection Engine evaluates incoming telemetry and emits violations with confidence.
4. AI Risk Scorer updates cumulative risk and triggers alerts on threshold breach.
5. Faculty dashboard receives alerts and linked evidence timeline.
6. Reviewer performs human decision (warn/flag/terminate/mark-invalid).
7. All detections and actions are written to audit trail with actor + timestamp.
8. At exam end, summary report is generated for result/review lifecycle.

## 10. Security Controls Summary

Implemented controls:
- Stateless JWT auth
- HTTP-only cookies for access and refresh tokens
- Refresh rotation with concurrent session invalidation
- Role-based route authorization on backend and frontend
- Ownership checks for critical updates/deletes
- Session token enforcement for proctoring telemetry endpoints
- Role-aware login endpoint variants

Configuration controls:
- CORS origin patterns configurable
- Cookie security flags configurable
- JWT secret, issuer, and lifetime configurable

---

## 11. Known Risks and Control Recommendations

## 11.1 Role Consistency Risk
Observation:
- Instructor authoring endpoints are restricted to INSTRUCTOR and also validated by ownership/service checks.

Impact:
- Any future role additions may drift if route-level and service-level checks are not updated together.

Recommendation:
- Keep endpoint RBAC and service-level checks synchronized whenever authorization changes are introduced.

## 11.2 Public Read Scope Risk
Observation:
- GET /api/courses/** and GET /api/modules/** are permitAll.

Impact:
- Course/module data is publicly accessible without authentication.

Recommendation:
- Confirm this is intended for product requirements.
- If not intended, move these endpoints to authenticated or role-scoped access.

## 11.3 Fine-Grained Permission Growth
Observation:
- RBAC is currently role-centric without explicit permission entities.

Recommendation:
- For enterprise growth, add permission-level policy model:
  - COURSE_CREATE, COURSE_DELETE, ASSESSMENT_REVIEW, PROCTORING_TERMINATE, etc.
- Optionally implement method-level policies using annotations and centralized policy service.

## 11.4 Auditability
Recommendation:
- Add structured audit log for sensitive actions:
  - role login, session revocation, assessment setting updates, proctoring termination/invalidations.
- Include actor, target resource, before/after, IP, user-agent, timestamp.

---

## 12. Control Testing Checklist

Use this checklist for QA and release verification.

Role-login and redirect checks:
- Student cannot access /instructor/** or /faculty/**
- Instructor cannot access /faculty/** routes
- Faculty cannot access authoring pages

API authorization checks:
- Unauthorized caller receives 401
- Wrong role receives 403 where role-restricted
- Non-owner instructor receives 403 for ownership-protected resources

Session/token checks:
- Access cookie is HTTP-only and follows configured SameSite/secure rules
- Refresh rotates and old token is invalidated
- Concurrent login revokes old session and returns metadata
- Logout clears both access and refresh cookies

Proctoring checks:
- Student frame/audio/heartbeat requires valid X-Session-Token
- Faculty actions are rejected for student role
- Session access denied when caller is outside allowed context

AI-proctoring checks:
- AI detections include confidence, severity, and model metadata
- Risk threshold alerts are visible to faculty with evidence linkage
- No automatic punitive action without reviewer decision
- Audit trail contains AI event + reviewer decision chain

---

## 13. Governance and Maintenance

- Keep this document updated whenever security mappings change.
- Treat SecurityConfig and ProtectedRoute updates as security-impacting changes requiring review.
- Add regression tests whenever a new endpoint is introduced.

---

## 14. Source Mapping (Code Areas)

Backend:
- Security route mapping and auth filter chain
- JWT auth filter and token utility
- Auth controller/session cookie behavior
- Course/assessment/proctoring service ownership and role checks

Frontend:
- Protected route role gates
- App route role trees and role-based redirect behavior
- Login role redirect behavior

End of document.
