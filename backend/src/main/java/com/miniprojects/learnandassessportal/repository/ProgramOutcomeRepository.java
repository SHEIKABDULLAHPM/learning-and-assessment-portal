package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.ProgramOutcome;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProgramOutcomeRepository extends JpaRepository<ProgramOutcome, Long> {

    List<ProgramOutcome> findAllByOrderByPoIdAsc();

    Optional<ProgramOutcome> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndPoIdNot(String code, Long poId);
}
