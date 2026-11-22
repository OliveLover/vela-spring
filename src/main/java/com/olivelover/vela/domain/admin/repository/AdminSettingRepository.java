package com.olivelover.vela.domain.admin.repository;

import com.olivelover.vela.domain.admin.entity.AdminSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdminSettingRepository extends JpaRepository<AdminSetting, String> {

    Optional<AdminSetting> findByKey(String key);
}
