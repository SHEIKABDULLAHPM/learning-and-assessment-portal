package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentBlueprintRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AssessmentBlueprintRowRepository extends JpaRepository<AssessmentBlueprintRow, Long> {

    List<AssessmentBlueprintRow> findByBlueprintIdOrderByDisplayOrderAscRowIdAsc(Long blueprintId);

    List<AssessmentBlueprintRow> findByBlueprintIdInOrderByBlueprintIdAscDisplayOrderAscRowIdAsc(
            Collection<Long> blueprintIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AssessmentBlueprintRow r WHERE r.blueprintId = :blueprintId")
    void deleteByBlueprintIdBulk(@Param("blueprintId") Long blueprintId);
}
