# LEVEL-WISE LEARNING & ASSESSMENT

## Production Implementation Master Prompt

You are acting as a **Senior Product Architect, Senior Full-Stack Engineer, Backend Architect, Database Architect, UI/UX Engineer, Security Engineer, and Assessment-System Engineer**.

You are working on the **existing Learning & Assessment Portal**, an institutional platform with exactly three application roles:

* **Admin**
* **Instructor**
* **Student**

Your responsibility is to analyze the existing implementation and implement the **complete course → level → learning → quiz → assessment → result → progression flow** using the existing architecture wherever possible.

This is a **production institutional application**. The implementation must prioritize correctness, security, data integrity, maintainability, clear role separation, and regression safety.

---

# 1. IMPLEMENTATION OBJECTIVE

Implement a complete **level-wise learning and assessment system** within the existing Learning & Assessment Portal.

The final student journey must be:

```text
AVAILABLE COURSES
        ↓
COURSE DETAILS
        ↓
VIEW ALL LEVELS
        ↓
REGISTER COURSE
        ↓
MY COURSES
        ↓
CURRENT LEVEL
        ↓
LEARNING
        ↓
QUIZ
        ↓
ASSESSMENT ELIGIBILITY
        ↓
BOOK ASSESSMENT SLOT
        ↓
VALID BOOKED SLOT
        ↓
ASSESSMENT
        ↓
RESULT
        ↓
PASS
        ↓
LEVEL COMPLETED
        ↓
NEXT LEVEL UNLOCKED
```

Failure must keep the student in the current level:

```text
ASSESSMENT
        ↓
FAIL
        ↓
ATTEMPT COUNT UPDATED
        ↓
CURRENT LEVEL REMAINS ACTIVE
        ↓
EXISTING REATTEMPT POLICY
        ↓
REATTEMPT
        ↓
PASS
        ↓
CURRENT LEVEL COMPLETED
        ↓
NEXT LEVEL UNLOCKED
```

A student must never bypass the configured level progression.

---

# 2. STRICT SCOPE

Implement only the following:

1. Course-level structure
2. Level-wise learning flow
3. Level-wise learning completion
4. Level-wise quiz flow
5. Quiz prerequisite enforcement
6. Level-wise assessment eligibility
7. Existing assessment booking integration
8. Existing assessment attempt integration
9. Existing proctoring integration
10. Existing result integration
11. Level completion
12. Next-level unlocking
13. Existing attempt and reattempt behavior
14. Student level-wise navigation
15. Admin course and level configuration
16. Instructor assigned-course/level management
17. Required frontend changes
18. Required backend changes
19. Required database changes
20. Required integrations
21. Security and authorization enforcement
22. Regression, data-integrity, concurrency, and end-to-end validation

### Explicit exclusions

Do **not** implement the Placement Assessment multiple-section flow in this task.

Do **not** redesign unrelated modules.

Do **not** introduce:

* A new course engine
* A new learning engine
* A new quiz engine
* A new assessment engine
* A new booking system
* A new attempt system
* A new result system
* A new proctoring system
* An unrelated dashboard
* Unnecessary analytics
* Unrelated notifications
* Unrelated workflow automation

Reuse the current implementations wherever they already satisfy the requirement.

---

# 3. NON-NEGOTIABLE PRESERVATION RULE

Before changing anything, inspect the existing implementation.

Preserve all working functionality unless a specific change is explicitly required by this specification.

Do not:

* Remove working functionality
* Break existing APIs unnecessarily
* Replace working architecture without technical justification
* Change authentication logic unnecessarily
* Weaken authorization
* Break booking behavior
* Break assessment execution
* Break attempt lifecycle
* Break result processing
* Break proctoring
* Break instructor monitoring
* Break attendance handling
* Delete historical data
* Reset student progress
* Reset assessment attempts
* Reset existing bookings
* Modify the separate Placement Assessment multiple-section flow

When an existing component already supports the requirement, **integrate with it instead of duplicating it**.

---

# 4. REQUIRED PRE-IMPLEMENTATION ANALYSIS

Before implementation, inspect and document the existing:

## Frontend

* Application routing
* Role-based navigation
* Course pages
* Learning pages
* Quiz pages
* Assessment pages
* Booking pages
* Result pages
* Instructor pages
* Admin pages
* Student pages
* Existing state management
* Existing API services
* Existing route guards

## Backend

* Controllers
* Services
* Repositories
* Domain entities
* DTOs
* Validation
* Authorization
* Booking services
* Attempt services
* Result services
* Proctoring services
* Attendance services
* Instructor assignment logic
* Enrollment logic

## Database

Identify existing structures for:

* Courses
* Levels/modules if already present
* Learning/content
* Enrollments
* Quizzes
* Questions
* Quiz attempts
* Assessments
* Assessment attempts
* Bookings
* Slots
* Results
* Progress
* Reattempt requests
* Instructor assignments
* Proctoring records
* Violations
* Attendance

## Existing business rules

Inspect the current implementation for:

* Enrollment
* Course access
* Level/module access
* Learning completion
* Quiz completion
* Quiz passing
* Assessment eligibility
* Slot availability
* Booking restrictions
* Assessment start conditions
* Attendance
* Attempt limits
* Reattempts
* Termination
* Auto-submit
* Result finalization
* Instructor permissions

The final implementation must reuse the current business rules wherever compatible.

---

# 5. CORE DOMAIN STRUCTURE

The conceptual hierarchy is:

```text
COURSE
   ↓
LEVEL 1
   ↓
LEARNING → QUIZ → ASSESSMENT

COURSE
   ↓
LEVEL 2
   ↓
LEARNING → QUIZ → ASSESSMENT

COURSE
   ↓
LEVEL 3
   ↓
LEARNING → QUIZ → ASSESSMENT
```

Each level must belong to exactly one course.

Each level must have, where supported by the existing architecture:

* Unique identifier
* Course relationship
* Stable ordering
* Name
* Description
* Publication/status state
* Learning content relationship
* Quiz relationship
* Assessment relationship
* Completion requirement
* Attempt configuration where supported
* Access/progression state

The backend must own level ordering and progression.

Never rely on frontend ordering or client-controlled status.

---

# 6. LEVEL-WISE STATE MODEL

Use the project's existing status conventions where available.

The conceptual lifecycle is:

```text
LOCKED
   ↓
AVAILABLE
   ↓
IN_PROGRESS
   ↓
COMPLETED
```

Failure-related state may be:

```text
FAILED
   ↓
REATTEMPT_REQUIRED
```

Only valid backend operations may change these states.

Never allow:

```text
LOCKED → COMPLETED
LOCKED → QUIZ_STARTED
LOCKED → ASSESSMENT_BOOKED
LOCKED → ASSESSMENT_STARTED
FAILED → NEXT_LEVEL_UNLOCKED
```

through client-side manipulation.

---

# 7. COMPLETE LEVEL-WISE STUDENT FLOW

Every course must follow this sequence:

```text
COURSE
   ↓
CURRENT LEVEL
   ↓
LEARNING
   ↓
LEARNING COMPLETED
   ↓
QUIZ
   ↓
QUIZ PASSED
   ↓
ASSESSMENT ELIGIBLE
   ↓
BOOKING
   ↓
VALID BOOKED SLOT
   ↓
ASSESSMENT
   ↓
RESULT
   ↓
PASS
   ↓
LEVEL COMPLETED
   ↓
NEXT LEVEL UNLOCKED
```

No later stage may be accessible before its prerequisite is satisfied.

---

# 8. LEARNING LEVEL — COMPLETE REQUIREMENTS

## 8.1 Learning entry

A student may access learning only when:

```text
Student enrolled
AND
Level is the student's currently eligible level
AND
Level is published/available
```

The backend must verify eligibility.

---

## 8.2 Learning states

The system must persist learning state server-side.

Conceptual states:

```text
NOT_STARTED
IN_PROGRESS
COMPLETED
```

Use the existing learning/content progress mechanism where available.

Do not create a duplicate learning progress system if an equivalent implementation already exists.

---

## 8.3 Learning UI

The level page must clearly show:

```text
Level 1

✓/● Learning
🔒 Quiz
🔒 Assessment
```

The UI must communicate:

* Current step
* Completed step
* Locked step
* Reason for lock
* Next valid action

The primary action must be obvious.

Examples:

```text
[Continue Learning]
```

or

```text
[Complete Learning]
```

according to actual backend state.

---

## 8.4 Learning completion

Learning completion must be determined by the existing server-side learning rules.

Do not allow the frontend to send:

```text
completed = true
```

and treat that as authoritative.

The backend must derive or validate completion.

---

# 9. LEARNING → QUIZ TRANSITION

The quiz must remain locked until the configured learning prerequisite is satisfied.

Required default behavior:

```text
Learning incomplete
        ↓
Quiz LOCKED
```

```text
Learning completed
        ↓
Quiz AVAILABLE
```

The backend must enforce the prerequisite.

Direct requests attempting to start or load a restricted quiz must be rejected server-side.

Frontend locking is only a UX layer.

---

# 10. QUIZ LEVEL — COMPLETE REQUIREMENTS

## 10.1 Quiz entry

The student may access the level quiz only when the learning prerequisite is satisfied.

The existing quiz implementation must be reused.

Do not create a second quiz engine.

---

## 10.2 Quiz lifecycle

```text
QUIZ AVAILABLE
      ↓
START QUIZ
      ↓
ANSWER
      ↓
SUBMIT
      ↓
EVALUATE
      ↓
PASS / FAIL
```

Reuse the current:

* Questions
* Question retrieval
* Question ordering/randomization
* Scoring
* Submission
* Attempt storage
* Result calculation

where already supported.

---

## 10.3 Quiz attempts

Do not overwrite previous attempts.

Each attempt must remain associated with the correct:

* Student
* Course
* Level
* Quiz
* Attempt number
* Start time
* End time
* Score
* Status
* Result

Use the existing attempt model where possible.

---

## 10.4 Quiz failure

If the quiz fails:

```text
QUIZ FAILED
     ↓
ASSESSMENT REMAINS LOCKED
     ↓
EXISTING QUIZ RETRY POLICY
```

Do not unlock assessment based solely on quiz submission.

The actual configured prerequisite must be satisfied.

---

## 10.5 Quiz passing

When the required quiz condition is satisfied:

```text
QUIZ PASSED
     ↓
ASSESSMENT ELIGIBLE
```

The backend must determine this state.

---

# 11. ASSESSMENT ELIGIBILITY LEVEL

Assessment eligibility must be calculated by the backend.

Default eligibility:

```text
Course Registered
AND
Correct Current Level
AND
Learning Completed
AND
Required Quiz Condition Satisfied
AND
Assessment Attempt Policy Allows
```

Only then:

```text
ASSESSMENT = ELIGIBLE
```

The student must not bypass eligibility by modifying:

* Level ID
* Assessment ID
* Status
* Completion flags
* Quiz result
* Attempt number
* Client-side storage
* Request payload

---

# 12. ASSESSMENT BOOKING LEVEL

Use the existing booking and slot implementation.

Do not build another booking engine.

The flow must remain:

```text
Assessment Eligible
       ↓
View Available Slots
       ↓
Select Slot
       ↓
Confirm
       ↓
Booking Created
       ↓
View Booking Details
```

---

# 13. BOOKING VALIDATION

Every booking request must be validated server-side.

Validate:

* Authentication
* Student identity
* Enrollment
* Course ownership
* Current level
* Level eligibility
* Learning completion
* Quiz prerequisite
* Assessment eligibility
* Attempt availability
* Slot availability
* Slot capacity
* Duplicate booking
* Conflicting active booking
* Booking window
* Assessment configuration

Frontend validation must not be considered authoritative.

---

# 14. BOOKING → ASSESSMENT FLOW

After successful booking:

```text
MY COURSES
   ↓
CURRENT LEVEL
   ↓
ASSESSMENT
   ↓
BOOKING DETAILS
   ↓
VALID BOOKED SLOT
   ↓
START ASSESSMENT
```

The student must see the relevant booking details inside the current level/course experience.

Example:

```text
Assessment: Level 2 Assessment

Status: Booked
Date: [configured date]
Time: [configured time]
Duration: [configured duration]

[View Booking]
```

During the valid configured window:

```text
[Start Assessment]
```

Outside the valid window, the assessment must not be startable.

---

# 15. ATTENDANCE INTEGRATION

Use the existing attendance implementation.

If manual attendance is supported:

```text
BOOKED
   ↓
WAITING FOR ATTENDANCE
   ↓
ATTENDANCE CONFIRMED
   ↓
ASSESSMENT AVAILABLE
```

If automatic attendance is configured:

```text
BOOKED
   ↓
VALID SLOT
   ↓
ASSESSMENT AVAILABLE
```

Do not introduce a second attendance system.

---

# 16. ASSESSMENT EXECUTION LEVEL

Reuse the existing assessment engine and interface.

Preserve all existing supported functionality:

* Questions
* Question ordering/randomization
* Attempt creation
* Timer
* Submission
* Auto-submission
* Proctoring
* Violation tracking
* Instructor monitoring
* Time extension
* Termination
* Result processing
* Attempt history

Only make the minimum integration changes required to associate the existing assessment with the appropriate course level.

---

# 17. ASSESSMENT ATTEMPT MODEL

An attempt must remain correctly associated with:

```text
Student
Course
Level
Assessment
Booking
Attempt Number
Start Time
End Time
Submission
Result
Proctoring Session
Violations
```

where applicable within the current data model.

Do not create a new attempt when a student merely:

* Refreshes the browser
* Reopens the page
* Navigates back
* Reconnects according to existing resume rules

Use the existing attempt lifecycle.

---

# 18. PROCTORING INTEGRATION

The level-wise implementation must integrate with the existing proctoring system.

Required relationship:

```text
LEVEL ASSESSMENT
      ↓
BOOKING
      ↓
ASSESSMENT ATTEMPT
      ↓
PROCTORING SESSION
      ↓
MONITORING / VIOLATIONS
      ↓
RESULT
```

Do not create a new proctoring workflow.

Preserve existing:

* Identity verification
* Webcam
* Screen sharing
* AI monitoring
* Non-AI assessment protection
* Violation ingestion
* Monitoring
* Termination
* Time extension
* Attempt finalization

The level-wise implementation must not weaken or bypass these controls.

---

# 19. ASSESSMENT RESULT LEVEL

Level progression must be updated only after the assessment result is finalized.

## PASS

```text
ASSESSMENT COMPLETED
       ↓
RESULT FINALIZED
       ↓
PASS
       ↓
CURRENT LEVEL COMPLETED
       ↓
COURSE PROGRESS UPDATED
       ↓
NEXT LEVEL UNLOCKED
```

## FAIL

```text
ASSESSMENT COMPLETED
       ↓
RESULT FINALIZED
       ↓
FAIL
       ↓
ATTEMPT COUNT UPDATED
       ↓
CURRENT LEVEL REMAINS ACTIVE
       ↓
EXISTING REATTEMPT POLICY
```

Never unlock the next level merely because:

* Assessment was started
* Assessment was submitted
* Student navigated away
* Frontend displayed completion
* A booking existed

---

# 20. LEVEL COMPLETION RULE

Default level completion is:

```text
Learning = COMPLETED
AND
Required Quiz Condition = SATISFIED
AND
Assessment = PASSED
```

Then:

```text
LEVEL = COMPLETED
```

If the existing platform already supports configurable completion criteria, preserve and integrate those rules rather than replacing them.

The backend is authoritative.

---

# 21. NEXT LEVEL UNLOCKING

Only successful completion of the current level may unlock the next sequential level.

Example:

```text
Level 1 → COMPLETED
             ↓
Level 2 → AVAILABLE
```

```text
Level 2 → COMPLETED
             ↓
Level 3 → AVAILABLE
```

All later levels remain locked.

The backend must determine the next level from the persisted course order.

The frontend must display the backend-provided progression state.

---

# 22. COURSE REGISTRATION

Student flow:

```text
Available Courses
      ↓
Select Course
      ↓
View Course Details
      ↓
View All Levels
      ↓
Register
```

On registration:

1. Validate course availability.
2. Validate student eligibility.
3. Use the existing enrollment mechanism.
4. Persist enrollment.
5. Add the course to My Courses.
6. Determine the first eligible level.
7. Unlock only the first valid level.
8. Keep all later levels locked.

Do not require separate level registration unless the existing institutional configuration explicitly requires it.

---

# 23. AVAILABLE COURSES — STUDENT UI

The page must show:

* Course name
* Course description
* Level sequence
* Level names
* Basic level information
* Registration state
* Registration action

All levels may be visible for course structure awareness.

However:

```text
Current/eligible level → actionable
Future levels → locked
```

Locked levels must not expose protected content or assessment information.

---

# 24. MY COURSES — STUDENT UI

My Courses must show only enrolled courses.

Each course must clearly display:

* Course name
* Overall progress
* Current level
* Completed levels
* Locked levels
* Learning status
* Quiz status
* Assessment status
* Booking status where applicable
* Attempt status where applicable
* One primary next action

Example:

```text
Java Programming

✓ Level 1 — Completed
● Level 2 — In Progress
🔒 Level 3 — Locked
🔒 Level 4 — Locked

[Continue Level 2]
```

The current level must always be the primary actionable level.

---

# 25. LEVEL DASHBOARD — STUDENT

When the student opens the current level:

```text
LEVEL 2

1. Learning
2. Quiz
3. Assessment
```

Display the actual state:

```text
Learning      ✓ Completed
Quiz          ✓ Passed
Assessment    ● Available
```

The page must show:

* Current step
* Completed steps
* Locked steps
* Booking status where applicable
* Attempt state where applicable
* Failure/reattempt status where applicable
* Reason for any locked state
* One clear next action

---

# 26. ONE-NEXT-ACTION UX

The interface must guide the student to one logical next action.

Examples:

```text
Learning incomplete
→ [Continue Learning]
```

```text
Learning complete
→ [Take Quiz]
```

```text
Quiz failed and retry permitted
→ [Retry Quiz]
```

```text
Quiz passed
→ [Book Assessment]
```

```text
Assessment booked
→ [View Booking]
```

```text
Assessment window active
→ [Start Assessment]
```

```text
Assessment failed
→ Existing reattempt action
```

```text
Assessment passed
→ [Continue to Next Level]
```

Never expose actions that the backend says are currently invalid.

---

# 27. FAILURE AND REATTEMPT FLOW

Use the existing institutional reattempt rules.

## Automatic reattempt

```text
FAILED
   ↓
ATTEMPT COUNT UPDATED
   ↓
REATTEMPT AVAILABLE
   ↓
BOOK VALID SLOT
   ↓
REATTEMPT
```

## Instructor-controlled reattempt

```text
FAILED
   ↓
REQUEST REATTEMPT
   ↓
PENDING
   ↓
INSTRUCTOR REVIEW
   ↓
APPROVE / REJECT
```

Approved:

```text
APPROVED
   ↓
BOOK VALID SLOT
   ↓
REATTEMPT
```

Rejected:

```text
REJECTED
   ↓
CURRENT LEVEL REMAINS ACTIVE
```

Never unlock the next level because of failure.

---

# 28. ATTEMPT LIMITS

Use the existing configured attempt policy.

Example:

```text
Maximum Attempts = 3

Attempt 1 → Failed
Attempt 2 → Failed
Attempt 3 → Failed
```

Then:

```text
ATTEMPTS EXHAUSTED
```

The student must not receive an unauthorized additional attempt.

Do not create a new hard-coded attempt policy.

---

# 29. ROLE-BASED NAVIGATION — REQUIRED UI DISPOSITION

The application must have exactly these three role scopes:

```text
ADMIN
INSTRUCTOR
STUDENT
```

Existing menus should be retained where already valid.

Only change them where required for the level-wise flow.

---

# 30. ADMIN MENU AND PAGE REQUIREMENTS

## Keep

Retain existing Admin functionality that is already working and relevant to:

* Dashboard
* Courses
* Students
* Instructors
* Assessments
* Settings where currently required

## Add

Add only the pages required to support level-wise course configuration:

```text
Courses
   ↓
Course Structure
   ↓
Levels
```

The level-management experience must be part of the existing course-management flow wherever possible.

## Update/Rename

Where an existing course-management page already performs equivalent functionality, update or rename it rather than creating a duplicate page.

Examples:

```text
Existing Course Management
        ↓
Course + Level Structure
```

Use the project's existing naming conventions where they are already established.

## Restrict

Admin-only operations must remain restricted to Admin.

Admin must be able to manage:

* Course
* Level order
* Level publication
* Learning association
* Quiz association
* Assessment association
* Completion configuration where already supported
* Attempt configuration where already supported
* Reattempt configuration where already supported
* Instructor assignment

## Remove

Remove only obsolete or duplicated navigation entries created by the old implementation.

Do not remove an existing menu merely because it is not part of this change.

---

# 31. ADMIN COURSE → LEVEL FLOW

Required navigation:

```text
Admin Dashboard
      ↓
Courses
      ↓
Select Course
      ↓
Course Structure
      ↓
Levels
      ↓
Select Level
      ↓
Learning
Quiz
Assessment
```

The level list must clearly show:

* Level number/order
* Name
* Publication status
* Configuration completeness
* Assignment state where relevant

Admin must be able to understand the full progression without navigating through unrelated areas.

---

# 32. ADMIN VALIDATION

Before publishing a level, validate that all required configuration is complete according to the existing system.

Do not allow publication of a structurally incomplete level when required components are missing.

Examples of required integrity validation:

```text
Course exists
Level belongs to course
Level order is valid
Learning configuration is valid
Quiz configuration is valid where required
Assessment configuration is valid where required
```

Use existing validation and authorization patterns.

---

# 33. INSTRUCTOR MENU AND PAGE REQUIREMENTS

Instructor access must remain limited to assigned courses/levels according to existing permissions.

Required navigation:

```text
Instructor Dashboard
      ↓
Assigned Courses
      ↓
Course
      ↓
Levels
      ↓
Students
      ↓
Progress / Assessments / Bookings / Attempts / Reattempts
```

## Keep

Preserve existing Instructor functions that already work.

## Add/Update

Only update the Instructor experience where required to display or manage the level-wise lifecycle.

Instructor must be able to understand:

```text
Course
   ↓
Level
   ↓
Student
   ↓
Learning
   ↓
Quiz
   ↓
Assessment
   ↓
Attempt
   ↓
Result
```

## Restrict

Instructor must never access or modify:

* Unassigned courses
* Unassigned levels
* Unauthorized students
* Unauthorized assessment data

## Remove

Remove only duplicate or obsolete menu entries directly caused by the old level-management flow.

Do not remove unrelated working Instructor functionality.

---

# 34. INSTRUCTOR REATTEMPT MANAGEMENT

Where instructor-controlled reattempts already exist:

```text
Assigned Course
      ↓
Level
      ↓
Student
      ↓
Failed Assessment
      ↓
Attempt History
      ↓
Reattempt Request
      ↓
Approve / Reject
```

Instructor must see enough information to make an authorization decision without exposing unnecessary internal system information.

Approval and rejection must use existing audit mechanisms.

---

# 35. STUDENT MENU AND PAGE REQUIREMENTS

Required navigation:

```text
Student Dashboard
      ↓
Available Courses
      ↓
Course Details
      ↓
All Levels
      ↓
Register
      ↓
My Courses
      ↓
Current Level
      ↓
Learning
      ↓
Quiz
      ↓
Assessment Booking
      ↓
Assessment
      ↓
Result
      ↓
Next Level
```

## Keep

Retain all existing Student functionality that remains valid.

## Update

Update existing course and progression pages to support the level-wise flow.

## Add

Add only missing level-wise pages required to complete the flow.

Where an existing page can be extended, extend it instead of adding a duplicate route.

## Restrict

Student can access only their own:

* Enrollment
* Learning progress
* Quiz attempts
* Assessment bookings
* Assessment attempts
* Results
* Reattempt requests

---

# 36. LOCKED LEVEL UI

Example:

```text
✓ Level 1 — Completed
● Level 2 — Current
🔒 Level 3 — Locked
🔒 Level 4 — Locked
```

Locked levels may be displayed for progression visibility.

However, a locked level must not allow:

* Learning access
* Quiz start
* Assessment booking
* Assessment start
* Protected assessment content access

The UI must state the prerequisite.

Example:

```text
Complete Level 2 to unlock Level 3.
```

The backend must enforce the same restriction.

---

# 37. UI → BACKEND → DATABASE FLOW

Every important student action must follow:

```text
UI
 ↓
Authenticated API Request
 ↓
Controller
 ↓
Authentication
 ↓
Authorization
 ↓
Business Rule / Eligibility Service
 ↓
Database
 ↓
Persist / Query
 ↓
Backend Response
 ↓
UI State
```

Example:

```text
Student opens Level 2
        ↓
Request current level state
        ↓
Backend validates enrollment
        ↓
Backend validates level eligibility
        ↓
Backend evaluates learning/quiz/assessment state
        ↓
Database returns persisted data
        ↓
Backend returns authoritative state
        ↓
Frontend renders state
```

The frontend must never become the source of truth.

---

# 38. CENTRALIZED PROGRESSION AND ELIGIBILITY LOGIC

Create or reuse a centralized backend service responsible for level progression and eligibility.

The service must determine, as appropriate:

* Current level
* Previous-level completion
* Learning status
* Quiz eligibility
* Quiz result
* Assessment eligibility
* Booking eligibility
* Attempt availability
* Reattempt eligibility
* Level completion
* Next-level unlock status
* Course completion

Do not duplicate progression logic across multiple controllers.

Controllers should remain thin and delegate business rules to the service layer.

---

# 39. API SECURITY REQUIREMENTS

Every relevant API must validate:

* Authentication
* Role
* Resource ownership
* Enrollment
* Instructor assignment
* Level access
* Assessment eligibility
* Attempt policy
* Booking ownership
* Result ownership

Do not trust client-supplied:

* Completion state
* Level state
* Attempt count
* Attempt number
* Score
* Student ID
* Booking ownership
* Course ID
* Level ID
* Assessment ID

Where required, derive values from authenticated identity and persisted relationships.

---

# 40. STUDENT OWNERSHIP SECURITY

The backend must prevent a student from accessing another student's:

* Course progress
* Learning progress
* Quiz attempts
* Booking
* Assessment attempt
* Result
* Reattempt request

Changing an ID in a request must never grant access.

---

# 41. INSTRUCTOR SCOPE SECURITY

The backend must enforce Instructor assignment scope.

An Instructor must not access data simply because they know:

* Course ID
* Level ID
* Student ID
* Assessment ID
* Booking ID

Authorization must be checked against the actual assignment relationship.

---

# 42. DATABASE IMPLEMENTATION

First inspect the existing schema.

Do not introduce new tables simply because conceptual entities are listed in this prompt.

Reuse equivalent existing entities wherever possible.

Possible missing concepts may include:

* Course → Level relationship
* Level order
* Student level progression
* Level access state
* Reattempt relationship

Introduce a new database structure only when the existing schema cannot safely support the required behavior.

---

# 43. DATABASE RELATIONSHIP

Logical model:

```text
COURSE
  │
  ├── LEVEL
  │     │
  │     ├── LEARNING
  │     │
  │     ├── QUIZ
  │     │     └── QUIZ ATTEMPTS
  │     │
  │     └── ASSESSMENT
  │           ├── BOOKINGS
  │           ├── ATTEMPTS
  │           ├── RESULTS
  │           └── PROCTORING
  │
  └── ENROLLMENT
        │
        └── LEVEL PROGRESS
```

The actual implementation must follow the existing domain model.

Do not force new entity names when equivalent existing entities already exist.

---

# 44. DATABASE MIGRATION SAFETY

All schema changes must use the project's existing migration strategy.

Requirements:

* No destructive migration
* No production data reset
* No truncation
* No deletion of historical attempts
* No deletion of existing results
* No deletion of existing bookings
* No deletion of existing proctoring records
* No invalid foreign-key migration
* Maintain backward compatibility where required

Existing student progress must remain intact.

---

# 45. EXISTING DATA COMPATIBILITY

After implementation, verify that existing:

* Enrollments
* Learning progress
* Quiz attempts
* Assessment attempts
* Bookings
* Results
* Instructor assignments
* Proctoring sessions
* Violations

remain valid and properly linked.

Do not migrate historical records unnecessarily.

When legacy data does not contain new level information, introduce only the minimum safe mapping necessary to maintain compatibility.

---

# 46. API RESPONSE REQUIREMENTS

Where the current architecture supports a progression-state response, return enough authoritative information for the frontend to render the current state.

Relevant information may include:

* Current level
* Level status
* Learning status
* Quiz status
* Assessment status
* Booking status
* Attempt status
* Reattempt status
* Lock reason
* Next valid action

Do not expose internal implementation details.

Do not return unnecessary database entities directly when DTOs are already used.

---

# 47. UI STATE CONSISTENCY

The UI must always reflect persisted backend state.

Example:

```text
Backend:
Level 2 = COMPLETED
Level 3 = AVAILABLE
```

The frontend must display:

```text
✓ Level 2
● Level 3
```

After browser refresh, the same state must be returned from the backend.

Do not depend on:

* Local storage
* Browser cache
* Temporary frontend state
* Client-only flags

for authoritative progression.

---

# 48. ERROR HANDLING

Use clear institutional language.

Examples:

```text
Complete the required learning content to continue.

Pass the quiz to unlock the assessment.

This level is currently locked.

You are not eligible to book this assessment.

This assessment slot is full.

You already have an active booking.

You have reached the maximum number of attempts.

Your reattempt request is awaiting instructor review.

The assessment is not available at this time.
```

Never expose:

* Stack traces
* SQL errors
* Internal service errors
* Infrastructure details
* Sensitive implementation information

Log technical details server-side according to the existing logging strategy.

---

# 49. ASSESSMENT START RULES

Booking does not mean assessment has started.

The correct sequence is:

```text
ELIGIBLE
   ↓
BOOKED
   ↓
VALID SLOT
   ↓
START CONDITIONS SATISFIED
   ↓
ATTEMPT CREATED/RESUMED
   ↓
ASSESSMENT
```

Existing start conditions must remain authoritative.

The student must not start:

* Before the valid window
* Without required booking
* Without required attendance
* Without required eligibility
* After the configured expiry

according to the existing system rules.

---

# 50. COURSE COMPLETION

When all required levels are successfully completed:

```text
Level 1 ✓
Level 2 ✓
Level 3 ✓
Level 4 ✓
```

then:

```text
COURSE = COMPLETED
```

according to the existing course-completion architecture.

Course completion must be backend-derived.

Viewing a level is not completion.

Opening a level is not completion.

Booking is not completion.

Starting an assessment is not completion.

Only the configured completion criteria can produce completion.

---

# 51. ROLE-WISE FINAL PAGE STRUCTURE

## ADMIN

```text
Dashboard
Courses
 └── Course Structure
      └── Levels
           ├── Learning
           ├── Quiz
           └── Assessment
Students / Progress
```

Use existing Admin pages wherever possible.

Add only the missing level-management structure.

---

## INSTRUCTOR

```text
Dashboard
Assigned Courses
 └── Course
      └── Levels
           ├── Students
           ├── Learning Progress
           ├── Quiz Status
           ├── Assessments
           ├── Bookings
           ├── Attempts
           ├── Results
           └── Reattempt Requests
```

Only assigned scope is accessible.

---

## STUDENT

```text
Dashboard
Available Courses
 └── Course
      └── All Levels
           └── Register

My Courses
 └── Registered Course
      └── Current Level
           ├── Learning
           ├── Quiz
           ├── Assessment Booking
           ├── Assessment
           └── Result
```

Future levels remain visible only as locked progression context.

---

# 52. MENU DISPOSITION RULE

For every existing page/menu discovered during implementation, classify it as exactly one of:

```text
KEEP
UPDATE
RENAME
ADD
RESTRICT
REMOVE
```

Apply these rules:

### KEEP

When the existing menu/page already works and remains valid.

### UPDATE

When the current page can support the required level-wise flow with changes.

### RENAME

Only when the existing name conflicts with the new institutional flow and renaming improves clarity.

### ADD

Only when a required level-wise capability does not exist anywhere in the current system.

### RESTRICT

When an existing page must remain but must be limited by role, assignment, enrollment, ownership, or progression.

### REMOVE

Only when the page is obsolete, duplicated, or directly contradicted by the new required flow.

Never remove a working page merely because it is not mentioned in this specification.

---

# 53. END-TO-END STUDENT HAPPY PATH

Verify the complete path:

```text
AVAILABLE COURSES
       ↓
SELECT COURSE
       ↓
VIEW COURSE + ALL LEVELS
       ↓
REGISTER
       ↓
MY COURSES
       ↓
LEVEL 1
       ↓
LEARNING
       ↓
COMPLETE LEARNING
       ↓
QUIZ
       ↓
PASS QUIZ
       ↓
ASSESSMENT ELIGIBLE
       ↓
BOOK SLOT
       ↓
WAIT UNTIL VALID SLOT
       ↓
START ASSESSMENT
       ↓
COMPLETE ASSESSMENT
       ↓
RESULT FINALIZED
       ↓
PASS
       ↓
LEVEL 1 COMPLETED
       ↓
LEVEL 2 UNLOCKED
       ↓
CONTINUE LEVEL 2
```

No unnecessary navigation should be introduced.

---

# 54. END-TO-END FAILURE PATH

Verify:

```text
LEVEL
  ↓
LEARNING
  ↓
QUIZ
  ↓
PASS
  ↓
ASSESSMENT
  ↓
FAIL
  ↓
ATTEMPT COUNT + 1
  ↓
CURRENT LEVEL REMAINS ACTIVE
  ↓
EXISTING REATTEMPT POLICY
  ↓
BOOK VALID SLOT
  ↓
REATTEMPT
  ↓
PASS
  ↓
LEVEL COMPLETED
  ↓
NEXT LEVEL UNLOCKED
```

When attempts are exhausted:

```text
CURRENT LEVEL
      ↓
ATTEMPTS EXHAUSTED
      ↓
NO UNAUTHORIZED REATTEMPT
      ↓
NEXT LEVEL REMAINS LOCKED
```

---

# 55. UNAUTHORIZED ACCESS TEST MATRIX

Explicitly test:

1. Student opens Level 2 before Level 1 is complete.
2. Student directly calls Level 2 API.
3. Student modifies level ID.
4. Student modifies course ID.
5. Student modifies assessment ID.
6. Student attempts quiz before learning completion.
7. Student attempts assessment booking before quiz eligibility.
8. Student attempts assessment without booking.
9. Student attempts assessment before valid slot time.
10. Student attempts assessment after expiry.
11. Student accesses another student's result.
12. Student accesses another student's booking.
13. Student accesses another student's attempt.
14. Student modifies completion state.
15. Student modifies attempt number.
16. Student modifies score.
17. Student creates duplicate booking.
18. Instructor accesses an unassigned course.
19. Instructor accesses an unassigned level.
20. Instructor accesses unauthorized student data.

Every unauthorized operation must be rejected server-side.

---

# 56. DATA INTEGRITY TESTS

Verify:

* Existing enrollments remain valid.
* Existing learning progress remains valid.
* Existing quiz attempts remain valid.
* Existing assessment attempts remain valid.
* Existing bookings remain valid.
* Existing results remain valid.
* Existing instructor assignments remain valid.
* Existing proctoring records remain correctly linked.
* Historical attempts are preserved.
* Historical results are preserved.

No existing production data may be reset.

---

# 57. CONCURRENCY TESTING

The current booking implementation must remain concurrency-safe.

Verify:

* Two simultaneous requests cannot consume the same final slot.
* Slot capacity cannot be exceeded.
* Duplicate booking requests are rejected safely.
* Transactions remain consistent.
* Existing locking/constraint mechanisms continue to work.

Do not replace working concurrency controls unnecessarily.

---

# 58. IMPLEMENTATION PHASES

Implement strictly in this order.

## PHASE 1 — Existing-System Analysis

Inspect:

* Frontend structure
* Backend architecture
* Database
* Courses
* Enrollment
* Learning
* Quiz
* Assessment
* Booking
* Attempts
* Results
* Proctoring
* Attendance
* Instructor assignment
* Reattempts
* Authorization

Produce a dependency map before modifying code.

---

## PHASE 2 — Minimal Data Model

Identify the minimum missing structure required for:

```text
Course → Level → Progress
```

Reuse existing data structures whenever possible.

---

## PHASE 3 — Backend Progression Foundation

Implement or reuse centralized:

* Level eligibility
* Learning eligibility
* Quiz eligibility
* Assessment eligibility
* Level completion
* Next-level unlocking
* Attempt/reattempt eligibility

---

## PHASE 4 — Course Registration

Integrate existing student enrollment into:

```text
Available Courses
→ Course
→ Register
→ My Courses
```

---

## PHASE 5 — Available Courses

Implement:

```text
Available Courses
→ Course Details
→ All Levels
→ Registration
```

---

## PHASE 6 — My Courses

Implement:

```text
My Courses
→ Registered Course
→ Current Level
```

---

## PHASE 7 — Learning Level

Integrate:

```text
Current Level
→ Learning
→ Completion
→ Quiz Unlock
```

---

## PHASE 8 — Quiz Level

Integrate:

```text
Learning Completed
→ Quiz
→ Existing Quiz Attempt
→ Pass/Fail
```

---

## PHASE 9 — Assessment Eligibility

Enforce:

```text
Learning
+
Required Quiz Condition
+
Current Level
+
Attempt Policy
=
Assessment Eligibility
```

---

## PHASE 10 — Booking Integration

Integrate existing:

```text
Eligibility
→ Slot
→ Booking
→ Booking Details
```

---

## PHASE 11 — Assessment Integration

Integrate existing:

```text
Booking
→ Valid Slot
→ Attempt
→ Assessment
→ Proctoring
→ Submission
→ Result
```

---

## PHASE 12 — Progression

Implement:

```text
PASS
→ Level Completed
→ Course Progress Updated
→ Next Level Unlocked
```

and:

```text
FAIL
→ Attempt Count Updated
→ Current Level Remains Active
→ Existing Reattempt Policy
```

---

## PHASE 13 — Admin

Update only required:

* Course management
* Level structure
* Level order
* Learning association
* Quiz association
* Assessment association
* Existing configuration

---

## PHASE 14 — Instructor

Update only required:

* Assigned course
* Assigned level
* Student progression
* Booking
* Attempt
* Result
* Existing reattempt management

---

## PHASE 15 — Student UI

Apply required changes to:

* Available Courses
* Course details
* Level visibility
* My Courses
* Current Level
* Learning
* Quiz
* Assessment booking
* Assessment state
* Result
* Next level

---

## PHASE 16 — Security Validation

Test:

* Authentication
* Authorization
* Ownership
* Enrollment checks
* Level restrictions
* Instructor scope
* API manipulation
* Direct URL access
* Modified request payloads

---

## PHASE 17 — Regression and Production Validation

Validate:

* Existing features
* Existing assessments
* Existing bookings
* Existing attempts
* Existing proctoring
* Existing instructor functionality
* Existing student functionality
* Existing database data
* Existing Placement Assessment

The Placement Assessment must remain unchanged.

---

# 59. PRODUCTION ACCEPTANCE CRITERIA

The implementation is complete only when all of the following are true.

## COURSE

* Registration works.
* Registered courses appear in My Courses.
* Levels display in backend-defined order.
* Course completion is backend-derived.

## LEVEL

* Current level is actionable.
* Future levels remain locked.
* Previous levels remain correctly marked completed.
* Level state is server-authoritative.

## LEARNING

* Learning state persists.
* Learning completion is validated by backend.
* Quiz remains locked until prerequisite completion.

## QUIZ

* Existing quiz system is reused.
* Quiz attempts are preserved.
* Pass/fail state is correctly linked to the level.
* Assessment remains locked until required quiz condition is satisfied.

## ASSESSMENT

* Assessment eligibility is backend-enforced.
* Existing booking system is reused.
* Existing slot capacity remains valid.
* Existing assessment engine is reused.
* Existing attendance integration remains valid.
* Existing proctoring remains functional.
* Existing attempt lifecycle remains functional.
* Existing result processing remains functional.

## PROGRESSION

* Passing completes the current level.
* Passing unlocks only the next level.
* Failure does not unlock the next level.
* Attempt count remains level-specific.
* Historical attempts remain intact.
* Reattempt policy is respected.

## ADMIN

* Course structure can be managed.
* Levels can be configured.
* Level order is authoritative.
* Required configuration is validated.
* Existing permissions remain intact.

## INSTRUCTOR

* Only assigned courses are accessible.
* Only authorized levels are accessible.
* Student progression is visible according to permissions.
* Existing booking/assessment workflows remain valid.
* Existing reattempt workflow remains valid.

## STUDENT

* Available Courses is clear.
* Course details are clear.
* Registration is clear.
* My Courses is clear.
* Current level is obvious.
* Locked levels are clear.
* Next action is obvious.
* Booking status is visible.
* Assessment is available only when valid.
* Student cannot bypass prerequisites.

## SECURITY

* Backend authorization is enforced.
* Resource ownership is enforced.
* Locked-level APIs reject unauthorized access.
* Instructor scope is enforced.
* Client-side state cannot override backend decisions.
* Sensitive internal data is not exposed.

## DATA

* Existing data is preserved.
* No destructive migration is introduced.
* Historical attempts are preserved.
* Historical results are preserved.
* Existing bookings remain valid.
* Existing proctoring relationships remain valid.

## REGRESSION

* Existing functionality remains operational.
* Existing assessment functionality remains operational.
* Existing proctoring remains operational.
* Existing Placement Assessment remains unchanged.

---

# 60. FINAL PRODUCT FLOW

The final institutional flow must be:

```text
AVAILABLE COURSES
        ↓
COURSE
        ↓
VIEW ALL LEVELS
        ↓
REGISTER
        ↓
MY COURSES
        ↓
CURRENT LEVEL
        ↓
LEARNING
        ↓
LEARNING COMPLETED
        ↓
QUIZ
        ↓
QUIZ PASSED
        ↓
ASSESSMENT ELIGIBLE
        ↓
BOOKING
        ↓
VALID BOOKED SLOT
        ↓
ASSESSMENT
        ↓
RESULT FINALIZED
        │
        ├── PASS
        │     ↓
        │  LEVEL COMPLETED
        │     ↓
        │  NEXT LEVEL UNLOCKED
        │     ↓
        │  CONTINUE
        │
        └── FAIL
              ↓
          ATTEMPT COUNT UPDATED
              ↓
        EXISTING REATTEMPT POLICY
              ↓
        CURRENT LEVEL REMAINS ACTIVE
              ↓
          VALID REATTEMPT
              ↓
             PASS
              ↓
        LEVEL COMPLETED
              ↓
        NEXT LEVEL UNLOCKED
```

The system must always enforce:

```text
COURSE REGISTRATION
        ↓
LEVEL ELIGIBILITY
        ↓
LEARNING COMPLETION
        ↓
QUIZ REQUIREMENT
        ↓
ASSESSMENT ELIGIBILITY
        ↓
VALID BOOKING
        ↓
VALID ASSESSMENT WINDOW
        ↓
ASSESSMENT ATTEMPT
        ↓
FINAL RESULT
        ↓
LEVEL COMPLETION
        ↓
NEXT LEVEL
```

---

# 61. FINAL IMPLEMENTATION RULES

The implementation must remain strictly within the existing Learning & Assessment Portal.

### MUST

* Reuse existing systems.
* Preserve working functionality.
* Use backend-authoritative progression.
* Enforce all prerequisites server-side.
* Preserve historical data.
* Maintain role-based security.
* Maintain current booking controls.
* Maintain assessment controls.
* Maintain attempt lifecycle.
* Maintain proctoring.
* Maintain result processing.
* Maintain institutional reliability.
* Apply only the UI changes necessary for the required flow.
* Keep navigation simple and logical.
* Always expose the next valid student action.

### MUST NOT

* Modify the separate Placement Assessment multiple-section flow.
* Create duplicate engines.
* Create duplicate booking systems.
* Create duplicate attempt systems.
* Create duplicate proctoring systems.
* Depend on frontend state for authorization.
* Trust client-submitted completion status.
* Trust client-submitted attempt counts.
* Trust client-submitted scores.
* Allow direct-level bypass.
* Introduce unnecessary features.
* Introduce unrelated UI redesigns.
* Remove working functionality without explicit requirement.
* Use destructive production migrations.
* Reset existing data.

---

# 62. IMPLEMENTATION DECISION PRINCIPLE

When an existing implementation and this specification overlap, use this decision order:

```text
1. Preserve working functionality
2. Reuse existing architecture
3. Reuse existing database/domain model
4. Reuse existing business rules
5. Add only the minimum missing logic
6. Centralize progression enforcement
7. Enforce security server-side
8. Update only necessary UI/navigation
9. Regression-test existing functionality
```

The final result must feel like a **cohesive institutional learning progression system built into the existing portal**, not a separate subsystem added beside it.
