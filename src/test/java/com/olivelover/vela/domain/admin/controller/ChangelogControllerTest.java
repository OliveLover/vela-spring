package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.ChangelogEntryResponse;
import com.olivelover.vela.domain.admin.dto.CreateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UpdateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UploadChangelogImageResponse;
import com.olivelover.vela.domain.admin.entity.ChangelogType;
import com.olivelover.vela.domain.admin.service.ChangelogService;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.config.SecurityConfig;
import com.olivelover.vela.global.security.CustomUserDetails;
import com.olivelover.vela.global.security.JwtProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 핵심 로직 테스트 32호 — 공지사항. GET/seen은 모든 매장 role(+SUPER_ADMIN)이 허용되고, 생성/수정/
// 삭제/이미지 업로드는 SUPER_ADMIN 전용이라는 비대칭 권한, 그리고 본문 <img>가 직접 때리는
// 공개 리다이렉트 엔드포인트가 핵심 확인 지점.
@WebMvcTest(ChangelogController.class)
@Import(SecurityConfig.class)
class ChangelogControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private ChangelogService changelogService;
    @MockitoBean private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private ChangelogEntryResponse sampleResponse() {
        return new ChangelogEntryResponse(UUID.randomUUID(), ChangelogType.NOTICE, null, "제목", "설명", LocalDate.now(), true);
    }

    // CHLG-C01
    @ParameterizedTest
    @EnumSource(Role.class)
    void 목록조회는_SUPER_ADMIN을_포함한_모든_role이_허용된다(Role role) throws Exception {
        when(changelogService.list()).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/changelog").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // CHLG-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 생성은_SUPER_ADMIN이_아니면_거부한다(Role role) throws Exception {
        CreateChangelogEntryRequest request = new CreateChangelogEntryRequest(
                ChangelogType.NOTICE, null, "제목", "설명", LocalDate.now(), true);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/admin/changelog")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // CHLG-C03
    @Test
    void 생성은_SUPER_ADMIN이면_201() throws Exception {
        when(changelogService.create(any(), any())).thenReturn(sampleResponse());
        CreateChangelogEntryRequest request = new CreateChangelogEntryRequest(
                ChangelogType.NOTICE, null, "제목", "설명", LocalDate.now(), true);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/admin/changelog")
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    // CHLG-C04
    @Test
    void 삭제는_STAFF를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/admin/changelog/" + UUID.randomUUID()).with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // CHLG-C07
    @Test
    void 수정은_SUPER_ADMIN이면_200() throws Exception {
        when(changelogService.update(any(), any())).thenReturn(sampleResponse());
        UpdateChangelogEntryRequest request = new UpdateChangelogEntryRequest(
                ChangelogType.NOTICE, null, "제목", "설명", LocalDate.now(), true);

        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/admin/changelog/" + UUID.randomUUID())
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // CHLG-C08
    @ParameterizedTest
    @EnumSource(Role.class)
    void 읽음처리는_SUPER_ADMIN을_포함한_모든_role이_허용된다(Role role) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/changelog/seen").with(as(role)))
                .andExpect(status().isNoContent());
    }

    // CHLG-C05
    @Test
    void 이미지_업로드는_SUPER_ADMIN이면_201과_파일명을_돌려준다() throws Exception {
        when(changelogService.uploadImage(any())).thenReturn(new UploadChangelogImageResponse("abc.png"));
        MockMultipartFile file = new MockMultipartFile("file", "x.png", "image/png", "bytes".getBytes());

        mockMvc.perform(MockMvcRequestBuilders.multipart("/api/v1/admin/changelog/images")
                        .file(file)
                        .with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.filename").value("abc.png"));
    }

    // CHLG-C06
    @Test
    void 이미지_리다이렉트는_인증_없이_302로_응답한다() throws Exception {
        when(changelogService.presignImageUrl("abc.png")).thenReturn("https://signed-url/abc.png");

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/changelog/images/abc.png"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://signed-url/abc.png"));
    }
}
