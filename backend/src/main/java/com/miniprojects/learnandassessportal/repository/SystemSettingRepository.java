package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.SystemSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemSettingRepository extends JpaRepository<SystemSetting, Integer> {
}
