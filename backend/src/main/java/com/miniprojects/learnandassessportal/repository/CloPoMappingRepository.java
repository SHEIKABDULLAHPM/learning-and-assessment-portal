package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CloPoMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface CloPoMappingRepository extends JpaRepository<CloPoMapping, Long> {

    List<CloPoMapping> findByCloIdInOrderByMappingIdAsc(Collection<Long> cloIds);

    List<CloPoMapping> findByCloIdOrderByMappingIdAsc(Long cloId);

    long countByPoId(Long poId);

    long countByCloId(Long cloId);

    /**
     * Complete-set replacement support. A bulk delete avoids loading the existing rows
     * (and any association bookkeeping) before inserting the replacement set.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM CloPoMapping m WHERE m.cloId = :cloId")
    void deleteByCloIdBulk(@Param("cloId") Long cloId);
}
