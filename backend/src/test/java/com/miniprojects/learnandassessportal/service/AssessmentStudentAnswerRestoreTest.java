package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * STU-018: the student-facing question payload carries the caller's own
 * already-persisted answers so a resume on ANOTHER device restores what they
 * typed instead of showing an empty paper.
 *
 * <p>Pins the contract of the pure attach step (the attempt-scoped row selection
 * lives in {@code getStudentQuestions}): the first (latest) row per question wins,
 * detached and blank rows are skipped so a deleted/cleared answer can never come
 * back, unanswered questions stay untouched, and the transient fields are omitted
 * from JSON entirely when absent (instructor/admin payloads and unanswered
 * questions stay byte-identical to before).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentStudentAnswerRestoreTest {

    @InjectMocks private AssessmentService service;

    private AssessmentQuestion question(Long id) {
        AssessmentQuestion question = new AssessmentQuestion();
        question.setQuestionId(id);
        return question;
    }

    private AssessmentSubmission submission(AssessmentQuestion question, String sourceCode, String language) {
        AssessmentSubmission submission = new AssessmentSubmission();
        submission.setQuestion(question);
        submission.setSourceCode(sourceCode);
        submission.setLanguage(language);
        return submission;
    }

    @Test
    void restoresTheLatestAnswerPerQuestion() {
        AssessmentQuestion mcq = question(11L);
        AssessmentQuestion code = question(12L);
        // submitted-at DESC order: the first row seen per question is the newest.
        List<AssessmentSubmission> saved = List.of(
            submission(mcq, "[\"Python 3\", \"Ruby\"]", "mcq"),
            submission(mcq, "stale earlier selection", "mcq"),
            submission(code, "class Main {}", "java"));

        service.attachSavedAnswers(List.of(mcq, code), saved);

        assertEquals("[\"Python 3\", \"Ruby\"]", mcq.getStudentAnswer());
        assertEquals("mcq", mcq.getStudentAnswerLanguage());
        assertEquals("class Main {}", code.getStudentAnswer());
        assertEquals("java", code.getStudentAnswerLanguage());
    }

    @Test
    void skipsDetachedRowsAndClearedAnswersSoNothingComesBack() {
        AssessmentQuestion live = question(21L);
        AssessmentQuestion deleted = question(22L); // instructor removed it — only detached rows remain
        AssessmentQuestion cleared = question(23L); // the student cleared their answer (blank row)
        AssessmentQuestion detachedRow = new AssessmentQuestion();
        detachedRow.setQuestionId(99L);

        service.attachSavedAnswers(
            List.of(live, deleted, cleared),
            List.of(
                submission(detachedRow, "orphan answer", "script"),
                submission(cleared, "   ", "script"),
                submission(live, "kept", "script")));

        assertEquals("kept", live.getStudentAnswer());
        assertNull(deleted.getStudentAnswer());
        assertNull(deleted.getStudentAnswerLanguage());
        assertNull(cleared.getStudentAnswer());
        assertNull(cleared.getStudentAnswerLanguage());
    }

    @Test
    void questionsWithoutSavedRowsAreUntouchedAndOmittedFromJson() throws Exception {
        AssessmentQuestion unanswered = question(31L);
        AssessmentQuestion answered = question(32L);

        service.attachSavedAnswers(List.of(unanswered, answered), List.of());

        assertNull(unanswered.getStudentAnswer());
        assertNull(unanswered.getStudentAnswerLanguage());

        ObjectMapper mapper = new ObjectMapper();
        String unansweredJson = mapper.writeValueAsString(unanswered);
        assertFalse(unansweredJson.contains("studentAnswer"),
            "an unanswered question must not gain the key at all: " + unansweredJson);

        service.attachSavedAnswers(List.of(answered),
            List.of(submission(answered, "restore me", "python3")));
        String answeredJson = mapper.writeValueAsString(answered);
        assertTrue(answeredJson.contains("\"studentAnswer\":\"restore me\""), answeredJson);
        assertTrue(answeredJson.contains("\"studentAnswerLanguage\":\"python3\""), answeredJson);
    }
}
