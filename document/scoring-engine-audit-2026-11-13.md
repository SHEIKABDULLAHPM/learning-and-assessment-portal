# Assessment Scoring, Weightage and Calculation Engine — Complete Code-Level Audit

**Project:** Learning and Assessment Portal
**Branch:** `vengat` (uncommitted working tree)
**Audit date:** 2026-11-13
**Auditor role:** architecture / Spring Boot / MySQL / React / QA
**Subject:** the whole scoring chain — configuration → category → section → question → test case →
question score → section score → overall score → result → database → frontend — the three mandatory
category/section scenarios, every rounding/precision/divide-by-zero path, and the transaction
boundaries that make a stored result reproducible.

---

## 0. Verdict

The scoring engine is **one coherent, server-authoritative pipeline** and it is **explicable end to
end**: every mark a student can see or be graded on resolves through a single set of helpers
(`marksOf`, `gradeQuestion`, `accumulateSection`, `SectionScore.max`, `percentageOf`), and the live
in-exam panel, the persisted result, the instructor report and the student result page are all
derived from that same core.

Four defects were found and fixed, each with a targeted regression test that failed before the fix
and passes after it:

| # | Severity | Defect | Class |
|---|---|---|---|
| **D1** | HIGH | A section's DRAWN_SUM denominator was priced `firstQuestionMarks × count` instead of Σ each drawn question's own marks (20 + 10 was worth 40) | wrong denominator |
| **D2** | MEDIUM | The **persisted** result percentage had no 0–100 clamp while every display path did, so a CONFIGURED maximum below the drawn sum could store 400 %/600 % | inconsistency |
| **D3** | MEDIUM | A served, answerable question with `section_id NULL` was dropped from every section card, so a paper whose questions are all unsectioned graded 0 % regardless of the answers | silent loss |
| **D4** | LOW | `determineStatus` compared `passed == total`, so **0 of 0** test cases reported `PASSED` while the scorer priced it 0 | false positive |

**No formula was invented, and nothing that was already correct was changed.** The category layer was
investigated and found to carry **no weightage of any kind** (§C.3) — that requirement is reported as
a feature that does not exist rather than implemented from a guess.

One integrity limitation (**D5**, §D.5) was **documented, not fixed** in this defect-only pass: a
graded result was re-derived from *live* section/question configuration on every read, so a
post-grading configuration edit changed what a completed attempt was displayed as.

**D5 is now resolved** (category-scoring pass, §D.5 follow-up): `finishAssessment` freezes the graded
totals, category thresholds and statuses into `assessment_results.grading_snapshot_json` +
`snapshot_version`, and every read (`buildResultResponse`, `getStudentResultStatus`) is snapshot-first
with the live derivation only as a fallback for rows graded before the snapshot existed. No
pre-existing row was backfilled or recalculated.

**Gates:** targeted `./mvnw -o test -Dtest=AssessmentSectionScoringCoreTest` **17/17**;
full `./mvnw -o clean test` **694/694 BUILD SUCCESS** (691 R4 baseline + 3 new tests, one test
rewritten in place); `corepack pnpm lint` EXIT 0; `corepack pnpm build` EXIT 0;
`git diff --check` clean apart from the two pre-existing user edits (`AuthController.java:48`,
`CourseManagerPage.jsx:118`). No schema change, no migration, no new dependency, no historical row
touched.

---

## A. Scope, method, and working-tree discipline

### A.1 What the brief asked for, mapped to what exists

| Brief item | Present in the codebase? | Where |
|---|---|---|
| Configuration layer | Yes | `assessments` + `assessment_sections` columns (§B.1) |
| Category layer | Yes, **metadata only** | `assessment_categories`, `assessment_types` (§B.2, §C.3) |
| Section layer | Yes | `assessment_sections` + `AssessmentSectionProgress` |
| Question layer | Yes | `assessment_questions` |
| Test-case layer | Yes (coding) | `assessment_test_cases` |
| Question score | Yes | `gradeQuestion` |
| Section score | Yes | `accumulateSection` / `SectionScore` |
| Category score | **No such concept** | — |
| Overall score | Yes | `accumulateScores` |
| Result + DB | Yes | `assessment_results`, `assessment_submissions` |
| Frontend | Yes | `SectionBreakdown`, `AssessmentResultPage`, `AssessmentReportPage`, `SecureAssessmentPage` |
| Category weightage | **Not implemented** | — (§C.3) |

### A.2 Method

1. Read `AssessmentService.java` end to end where it scores (7 558 lines; the scoring core is
   ~2 990–3 470, ~4 200–4 450, ~4 800–4 990, ~7 350–7 460).
2. Read every entity and DTO the numbers pass through (`Assessment`, `AssessmentSection`,
   `AssessmentQuestion`, `AssessmentTestCase`, `AssessmentSubmission`, `AssessmentResult`,
   `AssessmentCategory`, `AssessmentType`, `SectionProgressResponse`,
   `AssessmentResultResponse.SectionResult`).
3. Read every frontend consumer (`SectionBreakdown.jsx`, `AssessmentResultPage.jsx`,
   `AssessmentReportPage.jsx`, `SecureAssessmentPage.jsx`, `LinuxProgress.jsx`) and confirmed which
   field each renders.
4. Cross-checked the schema in the live database (`SHOW COLUMNS`) rather than trusting the entities.
5. Derived expected values **by hand** for each finding and each scenario (§E), never from the method
   under test.

### A.3 Working-tree discipline

* The branch already carried a large uncommitted body of work from earlier sessions (student audit
  R4, instructor/admin audits, booking, notifications). This audit touched **three files** and only
  the scoring paths inside them (§H.2).
* `git stash`-based A/B comparison is **not** usable here (it reverts the whole uncommitted stack).
  Verification is therefore by (a) targeted test failures captured *before* each fix, and (b) the
  full suite afterwards.
* No historical `assessment_results` row exists in the live database right now (`0` rows), so no
  stored grade could be perturbed by the fixes. See §G.

---

## B. The implemented scoring pipeline

### B.1 The configuration surface — every number, and where it lives

**`assessments`** (live schema, `SHOW COLUMNS`):

| Column | Type | Unit | Meaning |
|---|---|---|---|
| `pass_marks` | `int NOT NULL DEFAULT 50` | **percent** (clamped 0–100) | Overall pass threshold |
| `negative_marking` | `double NOT NULL DEFAULT 0` | **percent of that question's marks** | Assessment-wide fallback |
| `question_count` | `int NULL` | count | Per-attempt draw size from the whole bank |
| `marks_per_question` | `int NULL` | marks | Assessment-level display/scoring default |
| `partial_credit` | `int NULL` | **raw marks** | Fixed award for a `PARTIAL` Linux outcome |
| `duration_minutes` | `int NOT NULL` | minutes | Paper timer |
| `attempt_limit` | `int NULL` | count | Attempts allowed |
| `result_visibility` | `enum('IMMEDIATE','MANUAL')` | — | Publication gate |
| `allowed_compilers` | `text NULL` | CSV | Compiler whitelist (not scoring) |

**`assessment_sections`** — every column is a **nullable override** of the assessment value:

| Column | Type | Unit |
|---|---|---|
| `max_marks` | `double NULL` | raw marks (highest-precedence denominator) |
| `marks_per_question` | `int NULL` | marks |
| `questions_per_attempt` | `int NULL` | count |
| `negative_marking` | `double NULL` | **percent of that question's marks** |
| `pass_marks` | `double NULL` | **percent** |
| `time_limit_minutes` | `int NULL` | minutes |
| `question_randomization_enabled` | `bit NULL` | — |
| `navigation_mode` | `enum('FREE','SEQUENTIAL')` | — (gating, not scoring) |
| `category_id`, `type_id` | FK NULL | — (**labels only**) |

**`assessment_questions`**: `marks int NOT NULL DEFAULT 1`, `difficulty`, `question_type`,
`options_json`, `correct_answer`, `multiple_answer`, `section_id` (**nullable**), `verification_script`.

**`assessment_test_cases`**: `test_case_order`, `input`, `expected_output`, `is_hidden`. All cases are
**equal weight** — there is no per-case weighting column.

> **Unit discipline.** The single most dangerous ambiguity in this engine is percent-vs-marks.
> The implemented rule is: **`negative_marking` and every `pass_marks` are percentages**;
> **`marks`, `max_marks` and `partial_credit` are raw marks**; **`AssessmentSubmission.score` is a
> percentage-like value in 0–100** (MCQ writes `100` or `−negativeMarking`; coding writes
> `passed/evaluated × 100`). `rawMarksFor` is the only converter between the last two.

### B.2 Layer 1 — category / type

`AssessmentCategory` and `AssessmentType` carry `name`, `description`, `enabled`, `display_order`,
`allowed_compilers` and `config_json`. Live data: 3 categories (Programming / MCQs / Linux), 7 types
(C, C++, Java, Python, JavaScript, Standard MCQ, Linux Scripting).

**`configJson` is never parsed by scoring code.** A codebase-wide grep finds it only in
`AssessmentType.java:43` (the field) and `AdminController.java:1127/1143/1183/1184` (the admin
create/update echo). No scoring, drawing or denominator path reads it.

The category is therefore a **classification label** that (a) drives which question formats the
editor/uploader accepts and (b) colours the UI. It contributes **0 marks**.

### B.3 Layer 2 — assessment

The assessment owns the fallbacks (pass mark, negative marking, marks/question, partial credit) and
the two draw knobs (`question_count`, and the `ProctoringPolicy.question_randomization_enabled`
flag). It does **not** carry a weight and does **not** aggregate multiple sections by weight — the
overall is the plain **sum** of the sections (§B.9).

### B.4 Layer 3 — section

A paper is "sectioned" the moment it has at least one `assessment_sections` row — which
`ensureDefaultSection` guarantees on creation, so in practice **every** paper has one section and the
"section-less" branch is a legacy-compatibility path.

Section semantics, all resolved **per section, never leaking into a sibling**:

* `marksOf(question, section)` returns `section.marksPerQuestion` when configured (> 0), else the
  question's own `marks`, else `1.0`. The section's value therefore **wins over the question row** for
  both scoring *and* display (`effectiveMarksOf`), so the number a card announces is the number that
  was applied.
* `negativeMarkingPercentFor(assessment, question)` returns the question's own section value when
  non-null, else the assessment value, clamped 0–100.
* `SectionScore.passMarks(assessment)` returns the section's own pass percentage when non-null, else
  the assessment's.

### B.5 Layer 4 — question

`marksOf` is the single source of truth for "what is this question worth". Note the fallback chain:
a null/zero/negative `marks` is worth **1**, not 0 — so a question can never silently become
free-scoring or unscorable.

### B.6 Layer 5 — test case (coding only)

`executeAgainstTestCases` runs each case through Judge0 and counts `passed`. The submission score is

```
score = evaluated == 0 ? 0.0 : (visiblePassed + hiddenPassed) / evaluated * 100.0
```

Capped by `proctoring.maxTestsPerExecution` (`maxTests`): cases beyond the cap are marked
`skipped=true` and are **excluded from `evaluated`**, so a capped run cannot depress the score below
what was actually evaluated. Compile errors, runtime errors, timeouts and Judge0 infrastructure
failures all arrive as *not passed* for that case (they do not throw), so they reduce the numerator
and never the denominator. Hidden cases are evaluated only when `hiddenTestCasesEnabled`; the
expected output is never sent to the client (`"Hidden"` is substituted) and is stripped from every
student-facing assessment payload by `stripHiddenTestCases`.

### B.7 Layer 6 — question score (`gradeQuestion`)

`gradeQuestion(assessment, question, submission)` is the **only** per-question grading rule. It
returns an immutable `QuestionMark(outcome, positiveMarks, negativeMarks, netMarks, maxMarks,
inDenominator)`:

| Case | outcome | net | in denominator |
|---|---|---|---|
| No submission, **non-Linux** | `UNANSWERED` | 0 | **yes** |
| No submission, **Linux** | `UNANSWERED` | 0 | **no** |
| Script submission still `PENDING` (never auto-evaluated) | `UNGRADED` | 0 | **no** |
| MCQ, correct | `CORRECT` | `+m` | yes |
| MCQ, wrong | `WRONG` | `−(neg%/100)·m` | yes |
| Coding/graded script, `score > 0` | `CORRECT` | `(score/100)·m` | yes |
| Coding/graded script, `score == 0` | `WRONG` | 0 | yes |
| Coding/graded script, negative stored score (MCQ legacy) | `WRONG` | `(score/100)·m` (negative) | yes |

Two properties matter and are both verified:

1. **MCQ correctness is re-derived, never trusted.** `gradeQuestion` calls `isMcqAnswerCorrect`
   against `correct_answer`; the persisted `score` is *not* read for MCQ. `rescoreMcqSubmissions`
   rewrites the stored score to `100`/`−negativeMarking` so historical rows stay self-consistent,
   and the single deduction happens exactly once in `gradeQuestion` (§E.3).
2. **`negativeMarks` is stored as a positive deduction** while `netMarks` is already net, so every
   consumer can render "earned 10 / deducted 2.5" without re-deriving signs.

### B.8 Layer 7 — section score (`accumulateSection`)

```
obtained   = Σ graded.netMarks
positive   = Σ graded.positiveMarks
negative   = Σ graded.negativeMarks        (positive magnitude)
drawnMax   = Σ graded.maxMarks  for graded.inDenominator only
```

and the section maximum is decided by `SectionScore.max()` in this precedence:

| `maxMarksSource` | Rule | When |
|---|---|---|
| `CONFIGURED` | `section.maxMarks` | section sets it > 0 |
| `AUTO_CALCULATED` | `marksPerQuestion × questionsPerAttempt` (qpa falls back to the section's question count) | both set > 0, no `maxMarks` |
| `DRAWN_SUM` | `Σ graded.maxMarks` (in-denominator only) | otherwise — **this is what D1 corrected** |

Section percentage = `obtained / max × 100`, `null` (not 0) when `max == 0`.

### B.9 Layer 8 — overall score

`accumulateScores` is deliberately two-branch:

* **Sectioned paper** (`scoreSections` returns ≥ 1 card): `obtained = Σ section.obtained`,
  `max = Σ section.max()`. Nothing else contributes.
* **Section-less paper**: the historical flat per-question rule, byte-identical to pre-section
  behaviour (Σ net over Σ marks of in-denominator questions).

Then `percentage = percentageOf(obtained, max)`:
`0` when `max ≤ 0`; otherwise clamped **0–100**. A negative obtained (negative marking) floors at
0 %, and an obtained above the maximum (a CONFIGURED maximum smaller than the drawn sum) ceilings at
100 %.

`passed = percentage ≥ resolvePassPercentage(assessment)`, where that resolver clamps
`pass_marks` 0–100 and falls back to `Assessment.DEFAULT_PASS_PERCENTAGE` when null. **Section pass
marks do not gate the overall** — they are per-card annotations only.

### B.10 Layer 9 — result persistence and reproducibility

`finishAssessment` is **two-phase by design** (documented at the method):

* **Phase A** — outside any transaction: resolve the attempt, persist `SUBMITTED`, run the Linux
  marked-sheet evaluation (Docker, up to 120 s), re-score MCQ, compute totals and `percentage`. Each
  save auto-commits.
* **Phase B** — `TransactionTemplate`: the attempt-limit re-check, booking → `COMPLETED`, the result
  row (`total_score`, `max_score`, `percentage`, `final_status`, `published`, `attempt_number`), the
  attempt → `EVALUATING`, best-effort progression.

Stored columns are `double` (`percentage`, `total_score`, `max_score` — verified live), i.e. **full
double precision, no rounding at rest**. The 2-dp appearance is presentation only (`round2` in
`SectionBreakdown.jsx`).

### B.11 Layer 10 — frontend

| Surface | Field | Source |
|---|---|---|
| `SectionBreakdown` header total | `Σ sections.obtainedMarks` / `Σ sections.maxMarks` | computed from the cards, **not** a separate backend total |
| `SectionBreakdown` per-card | `obtainedMarks`, `maxMarks`, `percentage`, `passMarks`, `positiveMarks`, `negativeMarks`, counts | `SectionResult` |
| `AssessmentResultPage` | score circle, `percentage`, `passed`, `passMarks` | `result` |
| `AssessmentReportPage` | per-question rows grouped by `sectionId ?? 'unsectioned'` | `report.questions` |
| `SecureAssessmentPage` (live) | running section marks, **no verdict** | `GET /section-progress` (`passed: null`) |

Because the header is summed from the cards, and the backend's overall is summed from the same
`SectionScore` objects, the header and the cards are structurally incapable of disagreeing — that is
asserted by `overallTotalIsExactlyTheSumOfTheSectionScores`.

### B.12 Time allocation

* Paper timer: `assessments.duration_minutes`, persisted per attempt as `deadline_at`
  (`started_at + duration`); `effective_deadline_at` carries an instructor extension.
* Submission after `deadline + FINISH_GRACE_SECONDS` is graded from the **persisted** answers
  (client payload discarded) with `timeExpired: true` — no free time.
* Section clocks: `assessment_sections.time_limit_minutes`, falling back to
  `assessments.duration_minutes`, enforced server-side by
  `AssessmentSectionProgressService.assertSectionTimeAvailable`, which **accrues** elapsed time from
  the stored `lastEnteredAt`, throws `409 "Time is up for section …"` on exhaustion, and is called by
  every answer-write path (`runCode`, `submitCode`, `saveMcqAnswer`, `saveScriptAnswer`). A settled
  attempt is short-circuited so a frozen clock can never be rewritten.
* Time limits carry **no marks** — they gate writes only.

### B.13 Question draw

`computeDraw` precedence: **per-section draw** (when any section sets `questionsPerAttempt`) →
**assessment `questionCount`** (whole bank, shuffled) → **everything** (MCQ/Linux/mixed, or with
randomization off). Within a section, randomization resolves per section (section flag → policy flag
→ default on). The legacy 1-EASY + 1-MEDIUM coding draw has been removed, so **difficulty has no
effect on selection or marks** — it is a display attribute.

The draw is **frozen per attempt** into `attempt.question_set_json`
(`{"sections":[{"sectionId":…,"questionIds":[…]}]}`), and that frozen set is authoritative for the
exam view, the scoring denominator, the result breakdown and the report (`parseFrozenQuestionIds`
still reads the legacy flat array). Seeded per student/attempt, so re-entry cannot re-draw.

### B.14 Rounding, precision, divide-by-zero

* No rounding inside the engine; all arithmetic is `double`. `Math.round` appears only in
  `effectiveMarksOf` (display integer).
* Division is guarded everywhere:
  `percentageOf` returns 0 when `max ≤ 0`; section percentage is `null` when `max == 0`;
  `executeAgainstTestCases` returns 0 when `evaluated == 0`; `partialCreditScore` divides by
  `marksOf` which is never ≤ 0 (floors at 1).
* `clampNegativeMarking` clamps 0–100; `resolvePassPercentage` clamps 0–100.

### B.15 Transaction boundaries

Grading (Phase A) is intentionally untransacted so a 120 s Docker call cannot pin a pooled
connection; the atomic commit (Phase B) is a `TransactionTemplate`. The attempt-limit check runs in
**both** phases and the DB unique `(assessment_id, student_id, attempt_number)` is the cross-instance
backstop. `scoreSections` reads through `readOnlyAssignedQuestions` on the report/result paths so
rendering a result can never freeze a question set as a side effect.

---

## C. The three mandatory scenarios

### C.1 S1 — a single flat paper (the legacy shape)

One section (the auto-created default) holding all questions, no `maxMarks`, no `marksPerQuestion`,
no `questionsPerAttempt`. Result: denominator = `DRAWN_SUM` = Σ each question's own marks; the
section card equals the whole paper. Verified as unchanged by `aSectionlessPaperIsUnchanged`, and
end to end in §E.1.

### C.2 S2 — a mixed multi-section paper with per-section overrides

Three sections (Coding / MCQ / Linux) with different `maxMarks` sources, a section-level negative
marking, a section pass mark, different per-question marks, an unanswered Linux task and a wrongly
answered MCQ. Verified in §E.2: the cards sum exactly to the overall, the section negative marking
prices only its own questions, and the Linux task stays out of the denominator.

### C.3 S3 — category-level weightage → **NOT IMPLEMENTED**

The brief's third scenario asks how marks are distributed by **category weightage** (e.g. "Coding
40 %, MCQ 40 %, Linux 20 %"). **No such mechanism exists anywhere in the system:**

* `assessment_categories` has **no weight column** (verified live: `category_id`, `name`,
  `description`, `enabled`, `display_order`, timestamps).
* `assessment_types` has **no weight column** either; only `allowed_compilers` and `config_json`.
* `Assessment` has **no category-weight map** and no per-category total.
* `config_json` is stored and echoed by `AdminController` and read by **nothing** else.
* A section may reference a category (`section.category_id`) but that is a **label** for the format
  of its questions; it is never multiplied by anything.

**Reported as a feature that does not exist — deliberately not implemented.** Inventing a weight
model would change every student's grade and was explicitly out of scope. If weightage is wanted, the
smallest coherent design would be a nullable `weight` on `assessment_sections` (default = its own
maximum, so today's behaviour is preserved) with the overall computed as a weighted mean; that is a
product decision plus a schema change, not a bug fix.

---

## D. Findings register

### D.1 — D1 — HIGH — a section's DRAWN_SUM denominator was priced from the first question only

**Root cause.** `scoreSections` computed

```java
Integer sectionMarksPerQuestion = section.getMarksPerQuestion();
boolean hasSectionMarks = sectionMarksPerQuestion != null && sectionMarksPerQuestion > 0;
double effectiveMarksPerQuestion = hasSectionMarks
        ? sectionMarksPerQuestion.doubleValue()
        : this.marksOf(sectionQuestions.isEmpty() ? null : sectionQuestions.get(0));
...
if (graded.inDenominator) drawnMax += effectiveMarksPerQuestion;
```

so the drawn sum multiplied the **first** question's marks by the number of in-denominator questions.
That is correct only when every question in the section is worth the same. As soon as marks differ it
is wrong in both directions:

* 20-mark + 10-mark question, both answered correctly → denominator **40**, obtained 30 → the student
  reads **75 %** for a perfect section.
* 1-mark + 10-mark question → denominator **2**, obtained 11 → **550 %**, i.e. obtained > maximum.

It also contradicted the documented rule (`DRAWN_SUM` = Σ each drawn question's own marks) and the
marks the per-question rows *disclose* while the paper is being served.

**Fix.** Extracted `accumulateSection(section, questions, grader)` and replaced the loop with

```java
if (graded.inDenominator) {
    drawnMax += graded.maxMarks;
}
```

`graded.maxMarks` comes from `marksOf(question)`, which is already section-aware (`section.marksPerQuestion`
first), so the AUTO and DRAWN_SUM paths now agree by construction. The now-dead
`sectionMarksPerQuestion` / `hasSectionMarks` / `effectiveMarksPerQuestion` locals were deleted.

**Test.** `aSectionsDrawnSumIsEachQuestionsOwnMarksNotTheFirstQuestions` — a 20-mark and a 10-mark
question both fully correct must yield `drawnMax = 30`, `obtained = 30`, section `max = 30` (i.e.
100 %). **Pre-fix evidence: `expected: <30.0> but was: <40.0>`.**

### D.2 — D2 — MEDIUM — the persisted percentage was the one figure without the 0–100 clamp

**Root cause.** Every display path clamps (`buildResultResponse`, `getStudentResultStatus`,
`buildSectionResults`), but the value written to `assessment_results.percentage` was

```java
double percentage = maxScore > 0.0 ? Math.max(0.0, totalScore / maxScore * 100.0) : 0.0;
```

— a floor only. When a section declares a CONFIGURED `maxMarks` **smaller** than the marks the drawn
questions actually carry, the section (correctly) reports 100 %, while the result row could store
`obtained/max × 100` = 400 % or 600 %. The DB then disagreed with every surface that read it.

**Fix.** New single rule `percentageOf(obtained, max)` — `0` when `max ≤ 0`, else clamped 0–100 —
used at the persist site, so the stored percentage, the result page, the section cards, the execution
summary and the live panel all apply the identical clamp.

**Test.** `thePercentageRuleClampsToTheHundredPercentCeilingAndGuardsZero` pins four cases: the
ordinary case unchanged (5/10 → 50), obtained > max (20/5 → 100), zero max (3/0 → 0, no division by
zero), negative total (−4/10 → 0). **Pre-fix evidence: `Method not found: percentageOf`** (the test
failed because the rule did not exist).

### D.3 — D3 — MEDIUM — questions served without a section FK were silently dropped from scoring

**Root cause.** `scoreSections` began with

```java
for (AssessmentQuestion question : questions) {
    AssessmentSection section = question.getSection();
    if (section == null || section.getSectionId() == null) continue;   // ← dropped
    ...
}
if (bySection.isEmpty()) return List.of();
```

The question modal offers "— No section (unassigned) —"; both draws return such questions whole; the
answer-write paths accept them (the frozen id set contains them). But the scorer `continue`d past
them, so:

* a paper whose questions are all unsectioned but which owns a default section → `bySection` empty →
  the legacy flat path → which uses a **different** denominator, and the section cards then flow from
  `buildSectionResults` over an empty set → the student saw **0 %** however they answered;
* on a mixed paper, an unsectioned question was invisible in the breakdown and its marks vanished
  from the total, so `overall ≠ Σ cards`.

**Fix.** Unsectioned questions are collected instead of skipped and scored by **exactly the same**
rule, producing **one synthetic `"Unsectioned"` card** (`sectionId = null`, appended last,
`displayOrder = null`, `maxMarksSource = DRAWN_SUM`, the assessment's pass criterion). `SectionScore`
and `buildSectionResults` became null-section-safe (`section != null ? … : …` everywhere).
The genuinely section-less legacy paper still returns `List.of()` and keeps its historical
per-question path untouched. `SectionBreakdown.jsx` uses `key={sec.sectionId ?? 'unsectioned'}`, and
the report page already buckets by `q.sectionId ?? 'unsectioned'`, so the card and its questions stay
together.

**Test.** `anUnsectionedQuestionGetsItsOwnCardAndIsCountedInTheTotal` — two sectioned cards plus one
synthetic card, `drawnMax = 20`, `obtained = 20`, and `overall == Σ cards` with `cardMax = 30`.
**Pre-fix evidence: `expected: <3> but was: <2>` (cards) — and the total was 10, not 30.**

### D.4 — D4 — LOW — a submission with no executed test case reported `PASSED`

**Root cause.**

```java
if (submission.getTotalPassed().equals(submission.getTotalTestCases())) { return PASSED; }
```

For a coding answer that never executed a case both counters are `0`, and `0 == 0`, so it was stored
`PASSED` — counted in `executionSummary.fullyPassed`, rendered green — while `score` was 0 and the
scorer priced it 0. It also dropped `totalScore/totalPassed` null-safety.

**Fix.**

```java
int totalTestCases = submission.getTotalTestCases() != null ? … : 0;
int totalPassed    = submission.getTotalPassed()    != null ? … : 0;
if (totalTestCases <= 0) return FAILED;
if (totalPassed == totalTestCases) return PASSED;
if (totalPassed > 0) return PARTIAL;
return FAILED;
```

The only caller is the `submitCode` test-case path (`AssessmentService.java:4146`); no other status
writer is affected.

**Test.** `aSubmissionWithNoExecutedTestCaseIsNotPassed` pins `0/0 → FAILED`, `3/3 → PASSED`,
`1/3 → PARTIAL`, `0/3 → FAILED`. **Pre-fix evidence: `expected: FAILED but was: PASSED`.**

### D.5 — D5 — originally documented, NOT changed (now resolved by the grading snapshot)

| Item | Why not fixed in this pass | Impact |
|---|---|---|
| A completed result is re-derived from **live** section/question configuration on read (`buildSectionResults` uses the current `marksPerQuestion`, `maxMarks`, `negativeMarking`; `buildResultResponse` overwrites the persisted totals with the card sums) | A correct fix needs a **configuration snapshot** stored with the result — a schema change plus a backfill decision, and it must not recalculate anything already graded | Editing a section's marks **after** grading changes what an already-graded attempt is *displayed* as. The persisted `total_score`/`max_score`/`percentage` row is still the authoritative record and is not rewritten. Documented as a known limitation. |

**Follow-up (category-scoring pass) — resolved:** `assessment_results` gained
`grading_snapshot_json` (LONGTEXT, nullable) and `snapshot_version` (INT, nullable), written in Phase B
of `finishAssessment` (migration `V090__category_criteria_and_grading_snapshot.sql`). The snapshot
freezes the overall obtained/maximum/percentage, `passed`, the derived overall status, every category's
obtained/maximum/threshold/minimum/status, and a `configFingerprint` +
`capturedAt` — so a later edit to section marks, category thresholds or the overall pass mark cannot
change what a finalized result reports. Reads are **snapshot-first**; rows graded before the snapshot
existed keep the live derivation and were deliberately **not** backfilled. `snapshot_version` is the
snapshot *format* version (`1`); the scoring-configuration version is the fingerprint inside the
snapshot. Pinned by `AssessmentCategoryScoringTest.configurationChangedAfterGradingDoesNotRewriteTheFrozenResult`
and proven live (clearing all criteria left the graded verdict and the frozen `20 % / min 1` unchanged).

Remaining items in this table were **deliberately not changed** and are unaffected by the snapshot:

| Item | Why not fixed | Impact |
|---|---|---|
| `buildExecutionSummary.totalMarks` / `finalScore` are computed independently of `SectionScore.max()`, so they can disagree with the section cards under CONFIGURED/AUTO_CALCULATED maxima | Changing it would alter an existing display contract; `executionSummary.totalMarks` has **no frontend consumer** | Cosmetic/API-only. Noted for a future consistency pass. |
| `buildSectionResults(Assessment, Double assessmentMaxMarks, …)` ignores its `assessmentMaxMarks` parameter | Dead parameter; removing it would touch every caller for no behavioural change | None. Recorded so it is not mistaken for a rule. |
| Historical rows are not recalculated | By instruction | Zero rows existed at audit time (§G). |

---

## E. Worked examples (independently computed)

All expected values below were computed by hand from the documented rules, **not** from a run of the
method under test.

### E.1 — S1, flat paper

Assessment: `pass_marks = 50`, `negative_marking = 0`. One default section, no overrides.

| Q | Kind | Marks | Student | Per-question |
|---|---|---|---|---|
| Q1 | coding | 10 | 60 % of cases pass | `6.0` |
| Q2 | MCQ | 5 | correct | `+5.0` |
| Q3 | MCQ | 5 | wrong | `0.0` (0 % negative) |
| Q4 | coding | 10 | not answered | `0.0`, **in** denominator |

* obtained = 6 + 5 + 0 + 0 = **11**
* max = 10 + 5 + 5 + 10 = **30**
* percentage = 11/30 × 100 = **36.67 %** (stored as 36.666…, displayed 36.67)
* passed = 36.67 ≥ 50 → **false**

### E.2 — S2, mixed paper with overrides

Assessment `pass_marks = 50`. Section negative marking overrides the assessment.

**S1 “Coding”** — `max_marks` NULL, `marks_per_question` NULL (so `DRAWN_SUM`).
Q1 20 marks, 100 %; Q2 10 marks, 50 % of cases.

* obtained = 20 + 5 = **25**; max = 20 + 10 = **30** → **83.33 %**, source `DRAWN_SUM`

**S2 “MCQ”** — `max_marks = 40` (`CONFIGURED`), `negative_marking = 25` (%).
Q3 10 marks correct; Q4 10 marks wrong.

* Q4 deduction = 25/100 × 10 = **2.5**
* obtained = 10 − 2.5 = **7.5**; max = **40** → **18.75 %**, source `CONFIGURED`
* positive = 10, negative = 2.5 (rendered as "earned 10 / deducted 2.5")

**S3 “Linux”** — `max_marks` NULL, `marks_per_question` NULL.
Q5 10 marks, verifier `PASSED`; Q6 10 marks, never touched.

* Q6 is Linux with no submission → **excluded from the denominator**
* obtained = **10**; max = **10** → **100 %**

**Overall**

* obtained = 25 + 7.5 + 10 = **42.5**
* max = 30 + 40 + 10 = **80**
* percentage = **53.125 %** → passed (≥ 50) = **true**
* check: 42.5 / 80 == (25 + 7.5 + 10) / (30 + 40 + 10) → the cards and the total are the same
  computation, asserted by `overallTotalIsExactlyTheSumOfTheSectionScores`

### E.3 — negative marking is deducted exactly once

MCQ worth **2** marks, section `negative_marking = 50`, student answers wrongly.

* `rescoreMcqSubmissions` persists `score = −50` (a percentage-like value).
* `gradeQuestion` **ignores the stored score for MCQ** and re-derives correctness, then
  `deduction = 50/100 × 2 = 1.0`, `net = −1.0`, `negative = 1.0`.
* A second deduction would need something to read `score` again — nothing does for MCQ. Section
  obtained falls by exactly **1.0**, so a 10-mark section with this one wrong answer reads 9.0, not
  7.0 or 8.0.

Pinned by `anAlreadyNegativelyScoredAnswerIsNotDeductedTwice` and `negativeMarkingIsSectionFirstThenAssessment`.

### E.4 — a CONFIGURED maximum below the drawn sum (D2's reachable shape)

Section `max_marks = 5`, two questions worth 20 and 10, both fully correct.

* obtained = **30**, max = **5** → raw ratio 600 %
* `percentageOf` → **100.0** (pre-fix the result row stored **600.0**)
* section card also renders 100 % → DB and UI now agree

### E.5 — Linux tasks and the denominator

Three Linux tasks, 10 marks each; the student touches only the first and earns `PASSED`.

* obtained = **10**; denominator = **10** (the two untouched tasks are excluded) → **100 %**
* under a naive "every question counts" rule it would have been 10/30 = 33.3 %, making an
  all-Linux paper unpassable by design. Pinned by `anUnansweredLinuxTaskIsExcludedFromTheDenominator`
  and `aPendingLinuxScriptIsUngradedRatherThanWrong`.

---

## F. Verification results

### F.1 Automated

Targeted:

```
./mvnw -o test -Dtest=AssessmentSectionScoringCoreTest
Tests run: 17, Failures: 0, Errors: 0 — BUILD SUCCESS
```

The class covers, in 17 tests: section-configured pricing vs the stale question row, AUTO_CALCULATED
maxima, section-first negative marking, single deduction, full-marks correctness, overall == Σ cards,
unanswered non-Linux in denominator, unanswered Linux out, PENDING script ungraded, graded Linux
contributes, zero-scoring coding = WRONG, section-less unchanged, **unsectioned card (D3)**,
**drawn-sum per-question marks (D1)**, **percentage clamp (D2)**, **zero test cases not PASSED (D4)**.

Each of the four new/rewritten tests was executed against the **unfixed** code first and captured a
failure (§D). That is the evidence the tests actually assert the defect rather than describing the
implementation.

Full suite:

```
./mvnw -o clean test
Tests run: 694, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS
```

691 (R4 baseline) + 3 new tests; the fourth finding rewrote an existing test in place
(`aSectionlessQuestionInASectionedPaperIsNotSilentlyDropped` →
`anUnsectionedQuestionGetsItsOwnCardAndIsCountedInTheTotal`), so the net count is +3.

Frontend:

```
corepack pnpm lint   → EXIT 0
corepack pnpm build  → EXIT 0 (✓ built)
```

`git diff --check` reports only the two **pre-existing** user edits
(`backend/.../AuthController.java:48`, `frontend/src/pages/Instructor/CourseManagerPage.jsx:118`) —
untouched by this audit.

### F.2 Live facts verified against the database (not assumed)

* `assessment_results.percentage` / `total_score` / `max_score` are MySQL **`double`** → the 2-dp
  presentation is frontend-only; no precision is lost at rest.
* `assessment_results` currently holds **0 rows** → no historical grade could be affected.
* `assessment_categories` **3** rows, **no weight column**; `assessment_types` **7** rows, columns are
  exactly `allowed_compilers`, `config_json`, etc.; `config_json` is read by no scoring code.
* `assessment_sections` exposes the nullable overrides the engine reads (`max_marks`,
  `marks_per_question`, `questions_per_attempt`, `negative_marking`, `pass_marks`,
  `time_limit_minutes`, `question_randomization_enabled`) and the two label FKs (`category_id`,
  `type_id`).
* `assessment_questions.marks` is `int NOT NULL DEFAULT 1`.

### F.3 What was **not** proven live, and why

* **The unsectioned defect (D3) is latent live, not observable.** The live database has
  `assessment_questions = 0`, so no paper currently exists whose questions lack a section FK. The
  defect was proven by the unit test against the real method, and the fix is covered there.
* **D1/D2/D4 needed no live HTTP proof**: each is a pure function of data already in the request
  (`scoreSections`, `percentageOf`, `determineStatus`). Driving them through HTTP would require
  fabricating a graded attempt and would add no evidence beyond the assertions — and would mutate
  fixture rows. Recorded as a deliberate choice rather than presented as verified.
* **No scoring probe was run against the live stack** because the engine changes are confined to code
  paths a probe would have to fabricate state for (section maxima of differing values, a CONFIGURED
  maximum below the drawn sum, a zero-test-case submission). Creating those rows and then deleting
  them risks the exact class of fixture damage this project has hit before (see the retention
  incident in `AGENTS.md`). The unit tests use the real methods on the real object graph.

---

## G. Historical-data integrity

* **No historical row was recalculated, recomputed or rewritten.** `assessment_results` holds **0**
  rows; nothing was touched. No `UPDATE` was issued against `assessment_results`,
  `assessment_submissions`, `assessment_attempts` or any section/question row.
* **No schema change, no migration, no backfill.** The fixes are pure code. There is nothing to apply
  on deploy.
* **Configuration edits still do not silently re-grade**, with the caveat in §D.5: a *displayed*
  result re-derives from live configuration. That is pre-existing behaviour, unchanged by this pass.
* **Direction of every fix is monotone-safe for historical data**: D1 can only *raise* a section's
  denominator to the truthful sum, D2 can only *cap* a percentage that should never have exceeded
  100, D3 can only *recover* marks that were being dropped, D4 can only *stop* calling an empty run a
  pass. None of them lowers a correct score.
* The persisted row remains the authoritative record of a grade; the display is a projection of it
  plus live configuration.

---

## H. Feature classification matrix and conclusion

### H.1 Matrix

| Requirement | Status | Evidence |
|---|---|---|
| Server-authoritative scoring (client never supplies a score/status) | **Implemented, correct** | `AssessmentCodeSubmitRequest` carries no score; MCQ/script endpoints read only `selectedOption`/`script`; every save resets `status=PENDING, score=0` |
| MCQ scoring (single + multiple answer, order-insensitive) | **Implemented, correct** | `isMcqAnswerCorrect` (set equality for multi), re-derived at grade time |
| Coding scoring (visible + hidden cases, equal weight) | **Implemented, correct** | `executeAgainstTestCases`; hidden cases never disclosed |
| Partial marking on coding | **Implemented** (proportional `passed/evaluated`) | `submitCode` |
| Partial marking on Linux `PARTIAL` | **Implemented** (fixed `partial_credit` marks) | `partialCreditScore` |
| Compile / runtime / timeout / infra failure handling | **Implemented** (counts as not-passed, never throws) | Judge0 result mapping |
| Negative marking (percent of that question's marks) | **Implemented, correct, applied once** | `negativeMarkingPercentFor`, `gradeQuestion` |
| Difficulty as a scoring input | **Not a scoring input** (display/ordering only; legacy draw removed) | `computeDraw` |
| Question draw (global / per-section / per-attempt, frozen) | **Implemented, correct** | `computeDraw`, `freezeQuestionSet`, `parseFrozenQuestionIds` |
| Time allocation (paper + per-section, server-enforced) | **Implemented, correct** | `deadline_at`, `assertSectionTimeAvailable` |
| Rounding / precision | **Implemented** (doubles, no engine rounding, display-only 2 dp) | §B.14 |
| Divide-by-zero | **Guarded at every site** | §B.14 |
| DB reproducibility (identical inputs → identical stored result) | **Implemented**, D5 closed by the grading snapshot | two-phase finish, frozen draw, `grading_snapshot_json` |
| Transaction boundaries | **Correct by design** | Phase A untransacted, Phase B `TransactionTemplate`, attempt-limit in both |
| Section-wise score | **Implemented, correct after D1/D3** | `accumulateSection`, `SectionScore` |
| Overall score = Σ sections | **Implemented, correct** | `accumulateScores`, asserted by test |
| Category-wise score | **Does not exist** | §C.3 |
| Category **weightage** | **Does not exist — not implemented** | §C.3 |
| Hidden-answer confidentiality | **Implemented** | `stripHiddenTestCases`, `"Hidden"` substitution, no `correctAnswer` in student payloads |

### H.2 Files modified by this audit

| File | Change |
|---|---|
| `backend/src/main/java/com/miniprojects/learnandassessportal/service/AssessmentService.java` | `scoreSections` collects unsectioned questions; new `accumulateSection`; `SectionScore` null-section-safe; `percentageOf`; `finishAssessment` uses it; `buildSectionResults` emits the `"Unsectioned"` card; `determineStatus` requires `totalTestCases > 0` + null-safety |
| `backend/src/test/java/com/miniprojects/learnandassessportal/service/AssessmentSectionScoringCoreTest.java` | +3 tests (D1, D2, D4); 1 test rewritten (D3) |
| `frontend/src/components/assessment/SectionBreakdown.jsx` | card key `key={sec.sectionId ?? 'unsectioned'}` |

No controller, DTO shape, security matcher, entity, repository, migration or dependency was changed.

### H.3 Deliberate non-changes

* **No new formula.** Every rule in this report already existed in code; the fixes restore the
  documented rule where a computation deviated from it.
* **No category weightage invented** (§C.3).
* **No historical recalculation, no snapshot backfill** (§D.5, §G).
* **No refactor of the dead `assessmentMaxMarks` parameter** (§D.5).
* **No change to `executionSummary`** (§D.5).
* **No change to time allocation, draw, gating or publication** — verified correct and left alone.
* **No change to the two pre-existing user edits** in `AuthController.java:48` and
  `CourseManagerPage.jsx:118`.

### H.4 Conclusion

The scoring engine is **sound, single-sourced and explicable**. Its four deviations from its own
documented rules were defects, not design choices, and all four are now closed with tests that fail
on the old code. The one requirement that the brief anticipates and the system does not have —
**category-level weightage** — is reported honestly as absent rather than fabricated, and the one
integrity limitation (a result's *display* re-deriving from live configuration) is documented with
the precise reason it needs a snapshot rather than a patch.

Nothing a student has already been graded on was recalculated, and no stored figure was rewritten.
