# S6 Mini Project Review Presentation Content

## Slide 1: Project Title, Team Members, Guide Details
- Project Title: Learning and Assessment Portal with AI-Based Proctoring
- Academic Year/Semester: [Enter details]
- Team Members:
  - [Name 1] - [Roll Number]
  - [Name 2] - [Roll Number]
  - [Name 3] - [Roll Number]
  - [Name 4] - [Roll Number]
- Guide/Mentor:
  - Name: [Guide Name]
  - Designation: [Designation]
  - Department: [Department]
  - Institution: [Institution Name]

## Slide 2: Aim & Objectives (Problem Statement)
- Problem Statement:
  - Conventional online assessments face challenges in integrity, identity verification, and scalable monitoring.
  - Existing systems often separate learning management and exam monitoring, causing operational complexity.
- Aim:
  - To design and implement a unified learning and assessment platform with secure, AI-assisted proctoring.
- Objectives:
  - Build an end-to-end portal for course delivery, assessment, and student submissions.
  - Integrate real-time AI proctoring (face, head pose, person detection, audio cues).
  - Enforce policy-driven exam controls (heartbeat, tab switch limits, session lifecycle rules).
  - Provide faculty monitoring, alerting, and violation logs for fair evaluation.

## Slide 3: Literature Survey
- Surveyed Areas:
  - Online assessment systems and LMS integration models.
  - AI-driven invigilation using computer vision and behavioral analytics.
  - Browser/session security for remote examinations.
  - Real-time event delivery in distributed web applications.
- Key Findings:
  - Multi-modal monitoring (video + behavior + audio) improves malpractice detection reliability.
  - Single-model approaches are prone to false positives under varied lighting/network conditions.
  - Policy-based proctoring with role-based overrides provides better practical usability.
- Gap Identified:
  - Need for an integrated, modular, production-lean architecture combining learning workflows and robust proctoring.

## Slide 4: Scope of the Project
- In Scope:
  - Three-role system: Student, Instructor, and Faculty with distinct access and workflows.
  - Course and assessment management by instructors.
  - AI-enabled proctoring pipeline with violation reporting.
  - Real-time monitoring dashboard (faculty) with WebSocket events.
  - Containerized deployment for reproducible environments.
- Out of Scope (Current Phase):
  - Full-scale cloud auto-scaling and multi-region failover.
  - Extensive benchmark datasets for model retraining.
  - Formal third-party penetration testing and compliance certification.

## Slide 5: Need for the Current Study
- Academic assessments are increasingly remote/hybrid, requiring trustable verification.
- Manual invigilation does not scale for large student batches.
- Institutions require traceable and reviewable evidence for malpractice decisions.
- A unified platform reduces fragmented tooling and operational overhead.

## Slide 6: Proposed Methodology (Flowchart)
- Methodology Flow (for visual flowchart):
  - User Authentication -> Role Validation -> Assessment Enrollment -> Proctoring Session Start
  - Device/Media Checks -> Face Registration -> Session Approval/Auto-Approval
  - Live Exam Monitoring (Frame + Audio + Heartbeat + Browser Signals)
  - AI Violation Analysis -> Backend Risk/Policy Engine -> Real-time Faculty Alerts
  - Session End/Termination -> Violation Log Aggregation -> Result Review and Reporting

## Slide 7: Proposed Methodology (Gantt Chart)
- Suggested Timeline (12 Weeks):
  - Week 1-2: Requirement Analysis and Literature Survey
  - Week 3-4: System Design (Architecture, DB schema, API contracts)
  - Week 5-6: Backend Core Modules and Authentication
  - Week 7-8: Frontend Integration and Assessment Workflows
  - Week 9-10: AI Proctoring Integration and Policy Enforcement
  - Week 11: Testing, Debugging, and Deployment Validation
  - Week 12: Documentation, Report, and Presentation Preparation

## Slide 8: Choice of Components / Modules / Techniques / Tools Used
- Frontend:
  - React + Vite, Axios, STOMP/SockJS, three-role UI modules (Student, Instructor, Faculty).
- Backend:
  - Spring Boot (Java 21), Spring Security, JPA/Hibernate, WebSocket messaging.
- Database:
  - MySQL for transactional persistence (users, assessments, sessions, violations).
- AI Engine:
  - Flask-based microservice with YOLOv8, DeepFace, MediaPipe, OpenCV, NumPy.
- Infrastructure:
  - Docker Compose orchestration for frontend, backend, database, and AI service.
- Techniques:
  - Policy snapshotting, heartbeat-based session control, threshold-based violation aggregation, event-driven alerts.

## Slide 9: System Design (Architecture - Hardware/Software)
- Logical Layers:
  - Presentation Layer: React-based learning and exam interfaces.
  - Application Layer: Spring Boot APIs, security, business rules, session policy enforcement.
  - Intelligence Layer: Python AI service for frame/audio analysis.
  - Data Layer: MySQL repositories for users, assessments, policies, sessions, violations.
- Integration Design:
  - Frontend -> Backend REST + WebSocket.
  - Backend -> AI REST calls with service-key authentication.
  - AI -> Backend violation ingest callback with shared secret.
- Deployment Model:
  - Containerized multi-service setup with shared Docker network and health checks.

## Slide 10: Analysis of Results and Discussion
- Verification Results:
  - Backend tests executed successfully (exit code 0).
  - Frontend lint and production build completed successfully.
  - AI service modules compiled successfully in container runtime.
  - Dockerized stack services reached healthy state.
- Observed Strengths:
  - Clean modular separation: frontend, backend, AI engine.
  - Strong policy-driven proctoring workflow and real-time alerting pipeline.
  - Good integration consistency for API keys, callback secrets, and service URLs.
- Discussion Points:
  - Build warning indicates large frontend bundle requiring chunk optimization.
  - Duplicate alias endpoints exist for compatibility but should be documented to avoid API sprawl.

## Slide 11: Conclusion
- The project successfully demonstrates an integrated, role-aware learning and assessment ecosystem.
- AI-assisted proctoring adds measurable integrity controls over standard online tests.
- The architecture is modular and deployment-ready for institutional pilot usage.
- Current implementation forms a strong base for scaling, analytics, and publication-grade evaluation.

## Slide 12: Individual Contributions
- Member 1:
  - Frontend UI workflows, exam interface, proctoring hooks integration.
- Member 2:
  - Backend API design, security, assessment/session management.
- Member 3:
  - AI proctoring pipeline, detection tuning, violation reporting.
- Member 4:
  - DevOps, Docker orchestration, testing, and documentation.
- Guide Contribution:
  - Architecture review, milestone validation, and technical feedback.

## Slide 13: Pending Work and Completion Plan
- Pending Work:
  - Improve frontend bundle split and lazy-loading strategy.
  - Expand automated test coverage (frontend and AI service).
  - Add observability dashboards for proctoring metrics.
  - Fine-tune thresholds to reduce false positives in edge cases.
- Completion Plan:
  - Week 1: Performance and code-structure refactoring.
  - Week 2: Additional automated tests and QA scenarios.
  - Week 3: Final validation, report polishing, and viva preparation.

## Slide 14: Publication Plan (Journal/Conference)
- Target Themes:
  - AI-enabled remote assessment integrity.
  - Multi-modal violation detection in educational systems.
- Planned Venues:
  - [Conference Name - to be finalized]
  - [Journal Name - to be finalized]
- Manuscript Structure:
  - Problem context -> system architecture -> AI pipeline -> evaluation metrics -> outcomes.
- Expected Submission Window:
  - [Month, Year]

## Slide 15: Project Report Submission Status
- Report Writing Status: [e.g., 80% complete]
- Completed Sections:
  - Abstract, Introduction, Literature Survey, Methodology, Architecture.
- In Progress Sections:
  - Results discussion, limitations, future work.
- Finalization Target Date: [Enter date]

## Slide 16: Publications (if any)
- Current Status:
  - No publication accepted yet / Under preparation.
- If applicable, add:
  - Title, Authors, Venue, Status (Submitted/Accepted/Published).

## Slide 17: Originality Score
- Similarity/Originality Tool Used: [Turnitin/Institution Tool]
- Current Similarity Score: [Enter percentage]
- Target Compliance:
  - Maintain similarity within institutional guideline limits.
- Action Taken:
  - Technical paraphrasing, citation normalization, and proper referencing.

## Slide 18: Any Other Relevant Details
- Notable Engineering Decisions:
  - Session ownership validation by authenticated principal.
  - Heartbeat timeout enforcement for disconnect handling.
  - AI callback secret validation for trusted violation ingestion.
- Risk Controls:
  - Role-based authorization for sensitive proctoring views (Student, Instructor, Faculty — no Admin role).
  - Policy snapshot persistence for auditability.
- Scalability Direction:
  - Container profiles for production services and media infrastructure.

## Slide 19: References (IEEE Format)
- [1] J. Redmon and A. Farhadi, "YOLOv3: An incremental improvement," arXiv preprint arXiv:1804.02767, 2018.
- [2] G. Bradski, "The OpenCV Library," Dr. Dobb's Journal of Software Tools, 2000.
- [3] S. Serengil and A. Ozpinar, "LightFace: A Hybrid Deep Face Recognition Framework," in 2020 Innovations in Intelligent Systems and Applications Conference (ASYU), Istanbul, Turkey, 2020.
- [4] Spring Team, "Spring Boot Reference Documentation," [Online]. Available: https://docs.spring.io/spring-boot/docs/current/reference/html/.
- [5] Docker Inc., "Docker Documentation," [Online]. Available: https://docs.docker.com/.
- [6] Flask Development Team, "Flask Documentation," [Online]. Available: https://flask.palletsprojects.com/.
- [7] M. Abadi et al., "TensorFlow: A System for Large-Scale Machine Learning," in 12th USENIX Symposium on Operating Systems Design and Implementation, 2016.

## Slide 20: Thank You / Q&A (Optional Closing)
- Thank you.
- We welcome suggestions and technical questions from the review panel.
