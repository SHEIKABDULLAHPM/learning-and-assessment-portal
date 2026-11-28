package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.BloomLevel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BloomLevelRepository extends JpaRepository<BloomLevel, Long> {

    List<BloomLevel> findAllByOrderByLevelOrderAsc();
}
