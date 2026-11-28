package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.BloomLevel;
import com.miniprojects.learnandassessportal.model.CourseLearningOutcome;
import com.miniprojects.learnandassessportal.model.CourseTopic;
import com.miniprojects.learnandassessportal.model.LearningObjective;
import com.miniprojects.learnandassessportal.model.LearningObjectiveCloMapping;
import com.miniprojects.learnandassessportal.model.QuestionLearningObjective;
import com.miniprojects.learnandassessportal.repository.BloomLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseLearningOutcomeRepository;
import com.miniprojects.learnandassessportal.repository.CourseTopicRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveCloMappingRepository;
import com.miniprojects.learnandassessportal.repository.LearningObjectiveRepository;
import com.miniprojects.learnandassessportal.repository.QuestionLearningObjectiveRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BlueprintQuestionMatcherTest {

    @Mock private QuestionLearningObjectiveRepository questionLearningObjectiveRepository;
    @Mock private LearningObjectiveRepository learningObjectiveRepository;
    @Mock private LearningObjectiveCloMappingRepository objectiveCloMappingRepository;
    @Mock private CourseLearningOutcomeRepository cloRepository;
    @Mock private BloomLevelRepository bloomLevelRepository;
    @Mock private CourseTopicRepository courseTopicRepository;

    private BlueprintQuestionMatcher matcher;

    @BeforeEach
    void setUp() {
        matcher = new BlueprintQuestionMatcher(
                questionLearningObjectiveRepository,
                learningObjectiveRepository,
                objectiveCloMappingRepository,
                cloRepository,
                bloomLevelRepository,
                courseTopicRepository
        );
    }

    @Test
    @DisplayName("resolves and matches CLO, QUESTION_TYPE, SECTION, and DIFFICULTY dimensions")
    void matchesExtendedDimensions() {
        AssessmentSection sec1 = AssessmentSection.builder().sectionId(10L).title("Part A").build();
        AssessmentQuestion q1 = AssessmentQuestion.builder()
                .questionId(1L).title("Q1").difficulty(AssessmentQuestion.Difficulty.EASY)
                .questionType(AssessmentQuestion.QuestionType.SINGLE_ANSWER).section(sec1).build();
        AssessmentQuestion q2 = AssessmentQuestion.builder()
                .questionId(2L).title("Q2").difficulty(AssessmentQuestion.Difficulty.HARD)
                .questionType(AssessmentQuestion.QuestionType.DESCRIPTIVE).sectionName("Part B").build();
        List<AssessmentQuestion> bank = List.of(q1, q2);

        when(bloomLevelRepository.findAllByOrderByLevelOrderAsc()).thenReturn(List.of(
                BloomLevel.builder().bloomId(3L).code("APPLY").name("Apply").active(true).build()));
        when(courseTopicRepository.findByCourseIdOrderByTopicIdAsc(1)).thenReturn(List.of(
                CourseTopic.builder().topicId(20L).courseId(1).name("OOP").active(true).build()));
        when(cloRepository.findByCourseIdOrderByCloIdAsc(1)).thenReturn(List.of(
                CourseLearningOutcome.builder().cloId(30L).courseId(1).code("CLO1").title("Design").active(true).build()));
        when(learningObjectiveRepository.findByCourseIdOrderByObjectiveIdAsc(1)).thenReturn(List.of(
                LearningObjective.builder().objectiveId(40L).courseId(1).topicId(20L).bloomId(3L).code("LO1").title("Build").active(true).build()));
        when(questionLearningObjectiveRepository.findByQuestionIdInOrderByMappingIdAsc(List.of(1L, 2L)))
                .thenReturn(List.of(QuestionLearningObjective.builder().questionId(1L).objectiveId(40L).build()));
        when(objectiveCloMappingRepository.findByObjectiveIdInOrderByMappingIdAsc(any()))
                .thenReturn(List.of(LearningObjectiveCloMapping.builder().objectiveId(40L).cloId(30L).build()));

        BlueprintQuestionMatcher.BankContext ctx = matcher.buildContext(1, bank);

        assertThat(matcher.isResolvable("CLO", null, "CLO1", ctx)).isTrue();
        assertThat(matcher.isResolvable("QUESTION_TYPE", null, "DESCRIPTIVE", ctx)).isTrue();
        assertThat(matcher.isResolvable("SECTION", 10L, "Part A", ctx)).isTrue();

        assertThat(matcher.candidates("CLO", null, "CLO1", bank, ctx)).containsExactly(q1);
        assertThat(matcher.candidates("QUESTION_TYPE", null, "DESCRIPTIVE", bank, ctx)).containsExactly(q2);
        assertThat(matcher.candidates("SECTION", 10L, "Part A", bank, ctx)).containsExactly(q1);
        assertThat(matcher.candidates("DIFFICULTY", null, "EASY", bank, ctx)).containsExactly(q1);
    }
}

