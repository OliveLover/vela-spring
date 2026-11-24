package com.olivelover.vela.domain.shop.service;

import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.shop.dto.ShopSettingsResponse;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 39호 — "매장 설정" 화면(SHOP-01), 처음 테스트 작성(2026-11-24). 플랜 한도
// 노출 로직이 핵심: 플랜 자체가 없으면 두 한도 모두 null(=무제한)이고, 플랜은 있는데 개별 값이
// null이면 그 항목만 0(=불가)을 의미함 — 이 둘을 구분하는 게 planName의 존재 여부임
// (StaffService.assertStaffLimitNotExceeded/BookingPhotoService.assertPhotoLimitNotExceeded와
// 동일한 서버 측 제한 의미를 프론트에도 그대로 노출하기 위함)
@ExtendWith(MockitoExtension.class)
class ShopServiceTest {

    @Mock private ShopRepository shopRepository;
    @Mock private S3Client s3Client;
    @Mock private S3PhotoUrlService s3PhotoUrlService;
    private final S3Properties s3Properties = new S3Properties("test-bucket");

    private ShopService shopService;

    private UUID shopId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        shopService = new ShopService(shopRepository, s3Client, s3Properties, s3PhotoUrlService);

        shopId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    @Nested
    class GetSettings {

        // SHOP-01-S01
        @Test
        void 플랜이_없으면_두_한도_모두_null로_무제한을_의미한다() {
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            ShopSettingsResponse response = shopService.getSettings(shopId);

            assertThat(response.planName()).isNull();
            assertThat(response.maxStaff()).isNull();
            assertThat(response.maxPhotoPerSession()).isNull();
        }

        // SHOP-01-S02
        @Test
        void 플랜이_있으면_그_플랜의_한도를_그대로_내려준다() {
            Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).maxStaff(2).maxPhotoPerSession(3).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            ShopSettingsResponse response = shopService.getSettings(shopId);

            assertThat(response.planName()).isEqualTo("테스트 플랜");
            assertThat(response.maxStaff()).isEqualTo(2);
            assertThat(response.maxPhotoPerSession()).isEqualTo(3);
        }

        // SHOP-01-S03
        @Test
        void 플랜은_있는데_한도_값이_null이면_0_불가를_의미하며_무제한과_구분된다() {
            Plan plan = Plan.builder().name("무제한 아님 플랜").sortOrder(1).price(0).annualPrice(0).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            ShopSettingsResponse response = shopService.getSettings(shopId);

            // planName이 채워져 있다는 것 자체가 "플랜 있음"의 신호 — 이게 없으면 maxStaff/
            // maxPhotoPerSession이 null일 때 "플랜 없음(무제한)"과 구분이 안 됨
            assertThat(response.planName()).isEqualTo("무제한 아님 플랜");
            assertThat(response.maxStaff()).isNull();
            assertThat(response.maxPhotoPerSession()).isNull();
        }
    }
}
