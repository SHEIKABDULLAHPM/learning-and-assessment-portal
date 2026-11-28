package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.LearningObjectiveCloMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface LearningObjectiveCloMappingRepository extends JpaRepository<LearningObjectiveCloMapping, Long> {

    List<LearningObjectiveCloMapping> findByObjectiveIdInOrderByMappingIdAsc(Collection<Long> objectiveIds);

    List<LearningObjectiveCloMapping> findByObjectiveIdOrderByMappingIdAsc(Long objectiveId);

    long countByCloId(Long cloId);

    long countByObjectiveId(Long objectiveId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM LearningObjectiveCloMapping m WHERE m.objectiveId = :objectiveId")
    void deleteByObjectiveIdBulk(@Param("objectiveId") Long objectiveId);
}
