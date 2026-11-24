package com.olivelover.vela.domain.billing.service;

import com.olivelover.vela.domain.billing.dto.PaginatedSubscriptionsResponse;
import com.olivelover.vela.domain.billing.dto.SubscriptionHistoryResponse;
import com.olivelover.vela.domain.billing.dto.SubscriptionResponse;
import com.olivelover.vela.domain.billing.dto.UpdateSubscriptionRequest;
import com.olivelover.vela.domain.billing.entity.BillingCycle;
import com.olivelover.vela.domain.billing.entity.ShopSubscription;
import com.olivelover.vela.domain.billing.entity.ShopSubscriptionHistory;
import com.olivelover.vela.domain.billing.entity.SubscriptionStatus;
import com.olivelover.vela.domain.billing.repository.ShopSubscriptionHistoryRepository;
import com.olivelover.vela.domain.billing.repository.ShopSubscriptionRepository;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.plan.service.ShopPlanAssignmentService;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 37호 — SUPER_ADMIN "구독 관리" 화면(2026-11-23 신규). 플랜 배정 자체는
// ShopPlanAssignmentService에 위임하므로(다운그레이드 캐스케이드 포함, 모킹해서 위임만 확인),
// 여기서는 상태/기간 갱신과 "실제로 바뀐 경우에만 이력을 남긴다"는 조건이 핵심.
@ExtendWith(MockitoExtension.class)
class AdminSubscriptionServiceTest {

    @Mock private ShopSubscriptionRepository shopSubscriptionRepository;
    @Mock private ShopSubscriptionHistoryRepository shopSubscriptionHistoryRepository;
    @Mock private ShopPlanAssignmentService shopPlanAssignmentService;

    private AdminSubscriptionService service;

    private UUID subscriptionId;
    private UUID actorShopUserId;
    private Shop shop;
    private ShopSubscription subscription;

    @BeforeEach
    void setUp() {
        service = new AdminSubscriptionService(shopSubscriptionRepository, shopSubscriptionHistoryRepository, shopPlanAssignmentService);

        subscriptionId = UUID.randomUUID();
        actorShopUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", UUID.randomUUID());

        subscription = ShopSubscription.builder().shop(shop).status(SubscriptionStatus.TRIALING).billingCycle(BillingCycle.MONTHLY).build();
        ReflectionTestUtils.setField(subscription, "id", subscriptionId);
    }

    private Plan planOf(String name) {
        Plan plan = Plan.builder().name(name).sortOrder(1).price(0).annualPrice(0).isActive(true).build();
        ReflectionTestUtils.setField(plan, "id", UUID.randomUUID());
        return plan;
    }

    @Nested
    class ListSubscriptions {

        // ADM-SUB-01-S01
        @Test
        void 검색결과를_페이지_응답으로_변환한다() {
            Page<ShopSubscription> page = new PageImpl<>(List.of(subscription));
            when(shopSubscriptionRepository.search(eq("테스트"), eq(SubscriptionStatus.ACTIVE), any())).thenReturn(page);

            PaginatedSubscriptionsResponse response = service.list(0, 16, "테스트", "active");

            assertThat(response.items()).hasSize(1);
            assertThat(response.items().get(0).status()).isEqualTo("trialing");
            assertThat(response.total()).isEqualTo(1);
        }

        // ADM-SUB-01-S02
        @Test
        void status가_없으면_필터없이_조회한다() {
            Page<ShopSubscription> page = new PageImpl<>(List.of(subscription));
            when(shopSubscriptionRepository.search(isNull(), isNull(), any())).thenReturn(page);

            PaginatedSubscriptionsResponse response = service.list(0, 16, null, null);

            assertThat(response.items()).hasSize(1);
        }

        // ADM-SUB-01-S03
        @Test
        void status값이_잘못되면_INVALID_INPUT() {
            assertThatThrownBy(() -> service.list(0, 16, null, "invalid-status"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
            verify(shopSubscriptionRepository, never()).search(any(), any(), any());
        }
    }

    @Nested
    class ListHistories {

        // ADM-SUB-02-S01
        @Test
        void 이력을_최신순으로_반환한다() {
            ShopSubscriptionHistory history = ShopSubscriptionHistory.builder()
                    .shopSubscription(subscription).previousPlanName(null).newPlanName("테스트 플랜")
                    .previousStatus("trialing").newStatus("active").reason("수동 전환").build();
            when(shopSubscriptionRepository.existsById(subscriptionId)).thenReturn(true);
            when(shopSubscriptionHistoryRepository.findByShopSubscriptionIdOrderByCreatedAtDesc(subscriptionId))
                    .thenReturn(List.of(history));

            List<SubscriptionHistoryResponse> result = service.listHistories(subscriptionId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).newPlanName()).isEqualTo("테스트 플랜");
            assertThat(result.get(0).reason()).isEqualTo("수동 전환");
        }

        // ADM-SUB-02-S02
        @Test
        void 구독이_없으면_SHOP_SUBSCRIPTION_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(shopSubscriptionRepository.existsById(unknownId)).thenReturn(false);

            assertThatThrownBy(() -> service.listHistories(unknownId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_SUBSCRIPTION_NOT_FOUND);
        }
    }

    @Nested
    class UpdateSubscription {

        // ADM-SUB-03-S01
        @Test
        void 플랜_배정을_ShopPlanAssignmentService에_위임한다() {
            UUID planId = UUID.randomUUID();
            when(shopSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(planId, "active", null, null, null, null);

            service.update(subscriptionId, request, actorShopUserId);

            verify(shopPlanAssignmentService).assign(shop, planId, actorShopUserId);
        }

        // ADM-SUB-03-S02
        @Test
        void 상태와_기간을_갱신한다() {
            when(shopSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            LocalDate start = LocalDate.of(2026, 11, 1);
            LocalDate end = LocalDate.of(2026, 12, 1);
            UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(null, "active", start, end, null, null);

            SubscriptionResponse response = service.update(subscriptionId, request, actorShopUserId);

            assertThat(response.status()).isEqualTo("active");
            assertThat(response.currentPeriodStart()).isEqualTo(start);
            assertThat(response.currentPeriodEnd()).isEqualTo(end);
        }

        // ADM-SUB-03-S03
        @Test
        void 상태가_바뀌면_이력을_남긴다() {
            when(shopSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(null, "active", null, null, null, "수동 전환");

            service.update(subscriptionId, request, actorShopUserId);

            ArgumentCaptor<ShopSubscriptionHistory> captor = ArgumentCaptor.forClass(ShopSubscriptionHistory.class);
            verify(shopSubscriptionHistoryRepository).save(captor.capture());
            assertThat(captor.getValue().getPreviousStatus()).isEqualTo("trialing");
            assertThat(captor.getValue().getNewStatus()).isEqualTo("active");
            assertThat(captor.getValue().getReason()).isEqualTo("수동 전환");
        }

        // ADM-SUB-03-S04
        @Test
        void 플랜이_바뀌면_이력에_이름_스냅샷을_남긴다() {
            Plan newPlan = planOf("새 플랜");
            ReflectionTestUtils.setField(shop, "plan", null);
            when(shopSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            // ShopPlanAssignmentService는 모킹돼 있어 실제로 shop.plan을 안 바꿔주므로,
            // 배정 이후 상태를 흉내 내기 위해 doAnswer로 직접 반영
            org.mockito.Mockito.doAnswer(invocation -> {
                ReflectionTestUtils.setField(shop, "plan", newPlan);
                return null;
            }).when(shopPlanAssignmentService).assign(eq(shop), eq(newPlan.getId()), eq(actorShopUserId));
            UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(newPlan.getId(), "trialing", null, null, null, null);

            service.update(subscriptionId, request, actorShopUserId);

            ArgumentCaptor<ShopSubscriptionHistory> captor = ArgumentCaptor.forClass(ShopSubscriptionHistory.class);
            verify(shopSubscriptionHistoryRepository).save(captor.capture());
            assertThat(captor.getValue().getPreviousPlanName()).isNull();
            assertThat(captor.getValue().getNewPlanName()).isEqualTo("새 플랜");
        }

        // ADM-SUB-03-S05
        @Test
        void 아무것도_안_바뀌면_이력을_안_남긴다() {
            when(shopSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(null, "trialing", null, null, null, null);

            service.update(subscriptionId, request, actorShopUserId);

            verify(shopSubscriptionHistoryRepository, never()).save(any());
        }

        // ADM-SUB-03-S06
        @Test
        void 구독이_없으면_SHOP_SUBSCRIPTION_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(shopSubscriptionRepository.findById(unknownId)).thenReturn(Optional.empty());
            UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(null, "active", null, null, null, null);

            assertThatThrownBy(() -> service.update(unknownId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_SUBSCRIPTION_NOT_FOUND);
        }

        // ADM-SUB-03-S07
        @Test
        void status값이_잘못되면_플랜_배정도_건드리지_않고_INVALID_INPUT() {
            when(shopSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(UUID.randomUUID(), "invalid-status", null, null, null, null);

            assertThatThrownBy(() -> service.update(subscriptionId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
            // status 파싱이 플랜 배정보다 먼저 일어나야 "잘못된 요청인데 플랜만 바뀌는" 반쪽
            // 실패를 막을 수 있음 — 그 순서를 여기서 고정
            verify(shopPlanAssignmentService, never()).assign(any(), any(), any());
        }
    }
}
