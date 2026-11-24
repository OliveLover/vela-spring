package com.olivelover.vela.domain.admin.service;

import tools.jackson.databind.ObjectMapper;
import com.olivelover.vela.domain.admin.dto.MaintenanceStatusResponse;
import com.olivelover.vela.domain.admin.dto.UpdateMaintenanceRequest;
import com.olivelover.vela.domain.admin.entity.AdminSetting;
import com.olivelover.vela.domain.admin.repository.AdminSettingRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 28호 — 점검모드. admin_settings는 key-value 한 행짜리 단순 설정이라, 값이
// 실제 ObjectMapper로 JSON 왕복되는지와 행이 아예 없을 때(시드 안 됨) 안전하게 기본값으로
// 떨어지는지가 핵심.
@ExtendWith(MockitoExtension.class)
class AdminSettingsServiceTest {

    @Mock private AdminSettingRepository adminSettingRepository;
    @Mock private UserRepository userRepository;

    private AdminSettingsService adminSettingsService;
    private UUID actorUserId;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        adminSettingsService = new AdminSettingsService(adminSettingRepository, userRepository, objectMapper);
        actorUserId = UUID.randomUUID();
    }

    private AdminSetting settingOf(String value) {
        return AdminSetting.builder().key("maintenance_mode").value(value).build();
    }

    // ADM-SET-01-S01
    @Test
    void 저장된_값을_그대로_파싱해서_돌려준다() {
        when(adminSettingRepository.findByKey("maintenance_mode"))
                .thenReturn(Optional.of(settingOf("{\"enabled\":true,\"message\":\"점검 중입니다\"}")));

        MaintenanceStatusResponse response = adminSettingsService.getMaintenanceStatus();

        assertThat(response.enabled()).isTrue();
        assertThat(response.message()).isEqualTo("점검 중입니다");
    }

    // ADM-SET-01-S02
    @Test
    void 깨진_JSON이면_기본값_비활성으로_안전하게_떨어진다() {
        when(adminSettingRepository.findByKey("maintenance_mode")).thenReturn(Optional.of(settingOf("이건 JSON이 아니에요")));

        MaintenanceStatusResponse response = adminSettingsService.getMaintenanceStatus();

        assertThat(response.enabled()).isFalse();
        assertThat(response.message()).isEmpty();
    }

    // ADM-SET-01-S03
    @Test
    void 설정행_자체가_없으면_INTERNAL_ERROR() {
        when(adminSettingRepository.findByKey("maintenance_mode")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminSettingsService.getMaintenanceStatus())
                .isInstanceOf(BusinessException.class);
    }

    // ADM-SET-02-S01
    @Test
    void 켜고_안내문구를_같이_저장한다() {
        AdminSetting setting = settingOf("{\"enabled\":false,\"message\":\"\"}");
        User admin = User.builder().email("admin@vela.test").password("x").name("운영자").phone("010").role(Role.SUPER_ADMIN).build();
        ReflectionTestUtils.setField(admin, "id", actorUserId);
        when(adminSettingRepository.findByKey("maintenance_mode")).thenReturn(Optional.of(setting));
        when(userRepository.findById(actorUserId)).thenReturn(Optional.of(admin));
        UpdateMaintenanceRequest request = new UpdateMaintenanceRequest(true, "서버 점검 중입니다");

        MaintenanceStatusResponse response = adminSettingsService.updateMaintenanceStatus(request, actorUserId);

        assertThat(response.enabled()).isTrue();
        assertThat(response.message()).isEqualTo("서버 점검 중입니다");
        assertThat(setting.getValue()).contains("서버 점검 중입니다");
    }
}
