package com.miniprojects.learnandassessportal.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The legacy {@code code_reviews} / {@code code_review_messages} / {@code assessment_slots}
 * tables carry NO ACTION keys but no JPA entity, so they are cleaned by explicit JDBC.
 *
 * <p>Order matters: {@code code_review_messages.review_id} references the review with NO
 * ACTION, and {@code code_reviews.result_id} references the result the delete cascade
 * removes later — so both must be gone before the review (and the result) can go.</p>
 */
@ExtendWith(MockitoExtension.class)
class LegacyTableCleanupRepositoryTest {

    @Mock private JdbcTemplate jdbcTemplate;

    @InjectMocks private LegacyTableCleanupRepository repository;

    private void tablesExist() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any())).thenReturn(1);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
    }

    @Test
    void messagesAreDeletedBeforeTheReviewTheyBelongTo() {
        tablesExist();

        int removed = repository.deleteForAssessment(6098L);

        InOrder order = inOrder(jdbcTemplate);
        order.verify(jdbcTemplate).update(contains("DELETE m FROM code_review_messages"),
                any(Object[].class));
        order.verify(jdbcTemplate).update(contains("DELETE FROM code_reviews"), any(Object[].class));
        order.verify(jdbcTemplate).update(contains("DELETE FROM assessment_slots"), any(Object[].class));
        assertEquals(3, removed, "each statement's row count is summed for the caller's audit log");
    }

    @Test
    void aCourseDeleteRemovesCourseScopedReviewsAndSlots() {
        tablesExist();

        repository.deleteForCourse(7);

        verify(jdbcTemplate).update(contains("WHERE r.course_id = ?"), any(Object[].class));
        verify(jdbcTemplate).update(contains("DELETE FROM code_reviews WHERE course_id = ?"),
                any(Object[].class));
        verify(jdbcTemplate).update(contains("JOIN assessments a"), any(Object[].class));
    }

    @Test
    void aUserDeleteRemovesBothSidesOfAReview() {
        tablesExist();

        repository.deleteForUser(42);

        verify(jdbcTemplate).update(contains("r.student_id = ? OR r.instructor_id = ?"),
                any(Object[].class));
        verify(jdbcTemplate).update(contains("WHERE student_id = ? OR instructor_id = ?"),
                any(Object[].class));
    }

    @Test
    void aSchemaWithoutTheLegacyTablesIsANormalNoOp() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any())).thenReturn(0);

        assertEquals(0, repository.deleteForAssessment(6098L));
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void aMissingTableDoesNotStopTheOnesThatDoExist() {
        // code_reviews exists, assessment_slots does not.
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any()))
                .thenAnswer(invocation -> "code_reviews".equals(invocation.getArgument(2)) ? 0 : 1);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);

        repository.deleteForAssessment(6098L);

        verify(jdbcTemplate, times(1)).update(contains("DELETE FROM assessment_slots"),
                any(Object[].class));
        verify(jdbcTemplate, never()).update(contains("DELETE FROM code_reviews WHERE"),
                any(Object[].class));
    }
}
