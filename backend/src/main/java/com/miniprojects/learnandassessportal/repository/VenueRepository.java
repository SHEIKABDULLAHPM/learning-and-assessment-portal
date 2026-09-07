package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Venue;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface VenueRepository extends JpaRepository<Venue, Long> {

    List<Venue> findByEnabledTrueOrderByPriorityAsc();

    List<Venue> findAllByOrderByPriorityAsc();

    boolean existsByNameIgnoreCase(String name);
}
