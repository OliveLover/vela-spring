package com.olivelover.vela.domain.admin.service;

import tools.jackson.databind.ObjectMapper;
import com.olivelover.vela.domain.admin.dto.MaintenanceStatusResponse;
import com.olivelover.vela.domain.admin.dto.UpdateMaintenanceRequest;
import com.olivelover.vela.domain.admin.entity.AdminSetting;
import com.olivelover.vela.domain.admin.repository.AdminSettingRepository;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminSettingsService {

    private static final String MAINTENANCE_MODE_KEY = "maintenance_mode";

    private final AdminSettingRepository adminSettingRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public MaintenanceStatusResponse getMaintenanceStatus() {
        return readMaintenanceStatus();
    }

    public MaintenanceStatusResponse updateMaintenanceStatus(UpdateMaintenanceRequest request, UUID actorUserId) {
        AdminSetting setting = adminSettingRepository.findByKey(MAINTENANCE_MODE_KEY)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR));
        String value = writeMaintenanceValue(request.enabled(), request.message());
        setting.update(value, userRepository.findById(actorUserId).orElse(null));
        return new MaintenanceStatusResponse(request.enabled(), request.message());
    }

    private MaintenanceStatusResponse readMaintenanceStatus() {
        AdminSetting setting = adminSettingRepository.findByKey(MAINTENANCE_MODE_KEY)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR));
        try {
            return objectMapper.readValue(setting.getValue(), MaintenanceStatusResponse.class);
        } catch (Exception e) {
            return new MaintenanceStatusResponse(false, "");
        }
    }

    private String writeMaintenanceValue(boolean enabled, String message) {
        try {
            return objectMapper.writeValueAsString(new MaintenanceStatusResponse(enabled, message));
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR);
        }
    }
}
