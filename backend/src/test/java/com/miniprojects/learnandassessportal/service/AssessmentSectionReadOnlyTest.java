package com.miniprojects.learnandassessportal.service;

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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Reading sections must not write (INS-12).
 *
 * <p>{@code GET /api/assessments/{id}/sections} used to create the assessment's default
 * section when it found none, so the endpoint could not be served from a read-only
 * transaction or a read-only replica and the insert appeared in no audit trail. The
 * invariant is now established on the write path and by the V087 backfill; these tests
 * pin the read side so the lazy write cannot return unnoticed.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionReadOnlyTest {

    private static final String OWNER = "owner@example.com";
    private static final Long ASSESSMENT_ID = 6098L;

    @Mock private AssessmentSectionRepository sectionRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentCategoryRepository categoryRepository;
    @Mock private AssessmentTypeRepository typeRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private AssessmentSectionService service;

    @BeforeEach
    void setUp() {
        User owner = User.builder().userId(2).email(OWNER).role(User.Role.INSTRUCTOR).build();
        Assessment assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID).title("Backend Assessment").instructor(owner).build();
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(userRepository.findByEmail(OWNER)).thenReturn(Optional.of(owner));
        when(questionRepository.countBySection_SectionId(anyLong())).thenReturn(3L);
    }

    private static AssessmentSection section(long id, int order) {
        return AssessmentSection.builder()
                .sectionId(id)
                .title("Section " + order)
                .displayOrder(order)
                .enabled(true)
                .navigationMode(AssessmentSection.NavigationMode.FREE)
                .build();
    }

    @Test
    void listingSectionsNeverInsertsATemplateRow() {
        when(sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(section(11L, 1)));

        List<SectionResponse> sections = service.getSections(ASSESSMENT_ID, OWNER);

        assertEquals(1, sections.size());
        verify(sectionRepository, never()).save(any(AssessmentSection.class));
        verify(sectionRepository, never()).saveAll(any());
    }

    /**
     * The old behaviour turned an empty list into a row on the FIRST read, so a caller
     * polling the configuration page saw the count grow. Two reads now agree, and the
     * empty list is reported as-is (the backfill is a deployment concern, not a request's).
     */
    @Test
    void readingTwiceIsStableAndWritesNothing() {
        when(sectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of());

        assertTrue(service.getSections(ASSESSMENT_ID, OWNER).isEmpty());
        assertTrue(service.getSections(ASSESSMENT_ID, OWNER).isEmpty());

        verify(sectionRepository, times(2))
                .findByAssessment_AssessmentIdOrderByDisplayOrderAsc(ASSESSMENT_ID);
        verify(sectionRepository, never()).save(any(AssessmentSection.class));
    }

    @Test
    void enabledSectionsReadIsAlsoWriteFree() {
        when(sectionRepository.findByAssessment_AssessmentIdAndEnabledTrueOrderByDisplayOrderAsc(ASSESSMENT_ID))
                .thenReturn(List.of(section(11L, 1)));

        assertEquals(1, service.getEnabledSections(ASSESSMENT_ID, OWNER).size());
        verify(sectionRepository, never()).save(any(AssessmentSection.class));
    }

    /**
     * Pins the transaction attribute itself: a read-only transaction makes an accidental
     * write fail loudly instead of silently mutating the database during a GET.
     */
    @Test
    void sectionListingIsDeclaredReadOnly() throws Exception {
        for (String name : List.of("getSections", "getEnabledSections")) {
            Method method = AssessmentSectionService.class.getMethod(name, Long.class, String.class);
            Transactional transactional = method.getAnnotation(Transactional.class);
            assertNotNull(transactional, name + " must be transactional");
            assertTrue(transactional.readOnly(), name + " must be a read-only transaction");
        }
    }
}
