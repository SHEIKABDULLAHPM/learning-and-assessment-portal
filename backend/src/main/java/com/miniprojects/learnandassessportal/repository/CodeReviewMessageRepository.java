package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CodeReviewMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CodeReviewMessageRepository extends JpaRepository<CodeReviewMessage, Long> {

    /** Messages reference their sender, and must go before the query they belong to. */
    void deleteBySender_UserId(Integer userId);

    List<CodeReviewMessage> findByReviewQuery_IdOrderByCreatedAtAsc(Long reviewId);

    long countByReviewQuery_Id(Long reviewId);
}
