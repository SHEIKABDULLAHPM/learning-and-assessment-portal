package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CodeReviewMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CodeReviewMessageRepository extends JpaRepository<CodeReviewMessage, Long> {

    List<CodeReviewMessage> findByReviewQuery_IdOrderByCreatedAtAsc(Long reviewId);

    long countByReviewQuery_Id(Long reviewId);
}
