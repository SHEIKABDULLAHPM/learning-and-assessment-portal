package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AssessmentSectionRequest;
import com.miniprojects.learnandassessportal.dto.SectionResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentCategoryRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTypeRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Per-section settings must be INDEPENDENT.
 *
 * <p>A multi-section assessment is ONE assessment containing MULTIPLE INDEPENDENTLY
 * CONFIGURED SECTIONS. Before this change {@code assessment_sections} carried no
 * settings at all (marks, negative marking, questions-per-attempt, time limit,
 * passing criteria, randomization all lived only on the assessment), so every section
 * silently shared one global configuration.
 *
 * <p>These tests pin the two properties the spec calls out:
 * <ol>
 *   <li>settings round-trip onto the section that was created/updated;</li>
 *   <li>updating one section NEVER mutates another section's settings (acceptance
 *       point 12: "No section's settings overwrite another section's settings").</li>
 * </ol>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionSettingsIndependenceTest {

    private static final String OWNER = "owner@example.com";
    private static final Long ASSESSMENT_ID = 6098L;

    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentCategoryRepository categoryRepository;
    @Mock private AssessmentTypeRepository typeRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private AssessmentSectionService service;
    private Assessment assessment;

    @BeforeEach
    void setUp() {
        // Ownership is now checked unconditionally, so the fixture carries a real
        // instructor and the caller lookup is stubbed. Previously this assessment had
        // no course, which silently SKIPPED the ownership check entirely (the
        // authorization bypass fixed in AssessmentSectionService#getOwnedAssessment).
        User owner = User.builder().userId(2).email(OWNER).role(User.Role.INSTRUCTOR).build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Full Stack Assessment")
                .instructor(owner).build();
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(userRepository.findByEmail(OWNER)).thenReturn(Optional.of(owner));
        when(sectionRepository.save(any(AssessmentSection.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private AssessmentSectionRequest settings(Double maxMarks, Double negative, Integer perAttempt,
            Integer timeLimit, Double passMarks, Boolean randomize) {
        AssessmentSectionRequest req = new AssessmentSectionRequest();
        req.setTitle("Section");
        // Per-section settings are all-or-nothing on UPDATE, so a settings payload must
        // carry EVERY key (explicit null = inherit). These three were previously omitted,
        // which under the new contract would be rejected as a partial payload.
        req.setMaxMarks(maxMarks);
        req.setNegativeMarking(negative);
        req.setMarksPerQuestion(perAttempt == null ? null : 5);
        req.setQuestionsPerAttempt(perAttempt);
        req.setTimeLimitMinutes(timeLimit);
        req.setPassMarks(passMarks);
        req.setQuestionRandomizationEnabled(randomize);
        req.setAvailableFrom(null);
        req.setAvailableTo(null);
        return req;
    }

    @Test
    void createSectionPersistsThatSectionsOwnSettings() {
        when(sectionRepository.findMaxDisplayOrder(ASSESSMENT_ID)).thenReturn(0);

        SectionResponse created = service.createSection(
                ASSESSMENT_ID, settings(40.0, 5.0, 5, 30, 24.0, true), OWNER);

        ArgumentCaptor<AssessmentSection> captor = ArgumentCaptor.forClass(AssessmentSection.class);
        org.mockito.Mockito.verify(sectionRepository).save(captor.capture());
        AssessmentSection saved = captor.getValue();

        assertEquals(40.0, saved.getMaxMarks());
        assertEquals(5.0, saved.getNegativeMarking());
        assertEquals(5, saved.getQuestionsPerAttempt());
        assertEquals(30, saved.getTimeLimitMinutes());
        assertEquals(24.0, saved.getPassMarks());
        assertEquals(Boolean.TRUE, saved.getQuestionRandomizationEnabled());

        // and they are echoed back on the response for this section only
        assertEquals(40.0, created.getMaxMarks());
        assertEquals(5, created.getQuestionsPerAttempt());
    }

    @Test
    void nullSettingsMeanInheritSoSingleSectionAssessmentsAreUnchanged() {
        when(sectionRepository.findMaxDisplayOrder(ASSESSMENT_ID)).thenReturn(0);

        SectionResponse created = service.createSection(ASSESSMENT_ID, settings(null, null, null, null, null, null), OWNER);

        ArgumentCaptor<AssessmentSection> captor = ArgumentCaptor.forClass(AssessmentSection.class);
        org.mockito.Mockito.verify(sectionRepository).save(captor.capture());
        AssessmentSection saved = captor.getValue();

        assertNull(saved.getMaxMarks(), "null maxMarks must mean 'inherit the assessment value'");
        assertNull(saved.getNegativeMarking());
        assertNull(saved.getQuestionsPerAttempt());
        assertNull(saved.getTimeLimitMinutes());
        assertNull(saved.getPassMarks());
        assertNull(saved.getQuestionRandomizationEnabled());
        assertNull(created.getMaxMarks());
    }

    /**
     * Acceptance point 12 — updating the Coding section must leave the MCQ section
     * completely untouched. The two sections are distinct managed instances and the
     * settings are written only to the instance being updated.
     */
    @Test
    void updatingOneSectionNeverOverwritesAnotherSectionsSettings() {
        AssessmentSection coding = AssessmentSection.builder()
                .sectionId(1L).assessment(assessment).title("Coding").displayOrder(1)
                .maxMarks(40.0).negativeMarking(5.0).questionsPerAttempt(5)
                .timeLimitMinutes(45).passMarks(24.0).questionRandomizationEnabled(true)
                .build();
        AssessmentSection mcq = AssessmentSection.builder()
                .sectionId(2L).assessment(assessment).title("MCQ").displayOrder(2)
                .maxMarks(15.0).negativeMarking(1.0).questionsPerAttempt(20)
                .timeLimitMinutes(20).passMarks(9.0).questionRandomizationEnabled(false)
                .build();

        when(sectionRepository.findById(1L)).thenReturn(Optional.of(coding));
        when(sectionRepository.findById(2L)).thenReturn(Optional.of(mcq));

        // Retune the Coding section only.
        AssessmentSectionRequest retune = settings(50.0, 10.0, 3, 60, 30.0, false);
        retune.setTitle(null); // structural fields stay partial-update
        service.updateSection(1L, retune, OWNER);

        assertEquals(50.0, coding.getMaxMarks());
        assertEquals(3, coding.getQuestionsPerAttempt());
        assertEquals("Coding", coding.getTitle(), "title was not sent, so it must be preserved");

        // The MCQ section must be byte-for-byte unchanged.
        assertEquals(15.0, mcq.getMaxMarks());
        assertEquals(1.0, mcq.getNegativeMarking());
        assertEquals(20, mcq.getQuestionsPerAttempt());
        assertEquals(20, mcq.getTimeLimitMinutes());
        assertEquals(9.0, mcq.getPassMarks());
        assertEquals(Boolean.FALSE, mcq.getQuestionRandomizationEnabled());
    }

    /**
     * A settings payload that omits a field clears that section's override back to
     * "inherit", and again touches no other section.
     */
    @Test
    void clearingAnOverrideRevertsThatSectionToInheritOnly() {
        AssessmentSection coding = AssessmentSection.builder()
                .sectionId(1L).assessment(assessment).title("Coding").displayOrder(1)
                .maxMarks(40.0).negativeMarking(5.0).questionsPerAttempt(5).build();
        when(sectionRepository.findById(1L)).thenReturn(Optional.of(coding));

        AssessmentSectionRequest clearAll = settings(null, null, null, null, null, null);
        clearAll.setTitle(null);
        SectionResponse updated = service.updateSection(1L, clearAll, OWNER);

        assertNull(coding.getMaxMarks());
        assertNull(coding.getQuestionsPerAttempt());
        assertNull(updated.getMaxMarks());
        assertNotNull(updated.getSectionId());
    }
}
