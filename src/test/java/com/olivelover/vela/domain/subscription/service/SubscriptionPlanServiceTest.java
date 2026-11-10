package com.olivelover.vela.domain.subscription.service;

import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.subscription.dto.CreateSubscriptionPlanRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionPlanItemRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionPlanResponse;
import com.olivelover.vela.domain.subscription.dto.UpdateSubscriptionPlanRequest;
import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanItemRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 9호 — 회원권 상품과 같은 CRUD 골격이지만, 구독은 한 상품에 항목(서비스별
// 주기/이월 구성)이 여러 개라 입력 검증 분기(validateItemValues)가 더 복잡함(금액형/횟수형 +
// 이월 허용 여부까지 3축) — 이 교차 검증 전부를 핵심으로 커버.
@ExtendWith(MockitoExtension.class)
class SubscriptionPlanServiceTest {

    @Mock
    private SubscriptionPlanRepository subscriptionPlanRepository;
    @Mock
    private SubscriptionPlanItemRepository subscriptionPlanItemRepository;
    @Mock
    private ShopRepository shopRepository;
    @Mock
    private ServiceRepository serviceRepository;
    @Mock
    private ShopUserRepository shopUserRepository;
    @Mock
    private ShopActivityService shopActivityService;

    private SubscriptionPlanService subscriptionPlanService;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        subscriptionPlanService = new SubscriptionPlanService(
                subscriptionPlanRepository, subscriptionPlanItemRepository, shopRepository, serviceRepository, shopUserRepository,
                shopActivityService
        );

        shopId = UUID.randomUUID();
        otherShopId = UUID.randomUUID();
        actorUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private Service serviceOf(UUID id, Shop owningShop) {
        Service service = Service.builder().shop(owningShop).name("커트").price(20000).durationMinutes(30).build();
        ReflectionTestUtils.setField(service, "id", id);
        return service;
    }

    private SubscriptionPlan planOf(UUID id, Shop owningShop, boolean isActive, boolean isDeleted) {
        SubscriptionPlan plan = SubscriptionPlan.builder().shop(owningShop).name("구독권").price(30000).durationMonths(1).build();
        ReflectionTestUtils.setField(plan, "id", id);
        ReflectionTestUtils.setField(plan, "isActive", isActive);
        ReflectionTestUtils.setField(plan, "isDeleted", isDeleted);
        return plan;
    }

    private SubscriptionPlanItemRequest amountItem(String name, int amountPerCycle, Boolean allowRollover, Integer rolloverCap) {
        return new SubscriptionPlanItemRequest(null, name, SubscriptionItemType.AMOUNT, null, amountPerCycle, CycleUnit.MONTH, allowRollover, rolloverCap);
    }

    private SubscriptionPlanItemRequest countItem(UUID serviceId, int countPerCycle) {
        return new SubscriptionPlanItemRequest(serviceId, null, SubscriptionItemType.COUNT, countPerCycle, null, CycleUnit.MONTH, null, null);
    }

    private SubscriptionPlanItem countPlanItem(SubscriptionPlan plan, Service service) {
        return SubscriptionPlanItem.builder()
                .subscriptionPlan(plan).service(service).type(SubscriptionItemType.COUNT).countPerCycle(2).cycleUnit(CycleUnit.MONTH)
                .build();
    }

    private SubscriptionPlanItem amountPlanItem(SubscriptionPlan plan) {
        return SubscriptionPlanItem.builder()
                .subscriptionPlan(plan).name("포인트").type(SubscriptionItemType.AMOUNT).amountPerCycle(10000).cycleUnit(CycleUnit.MONTH)
                .build();
    }

    @Nested
    class CreatePlan {

        @BeforeEach
        void stubShop() {
            // shopRepository.findById()는 createPlan() 맨 앞에서 항상 호출되므로 전부 공유.
            // subscriptionPlanItemRepository.save()는 실제로 항목까지 생성되는 성공 케이스에서만
            // 쓰여서(검증 실패 테스트는 그 전에 예외가 터짐) 여기 안 두고 각 테스트에 따로 둠 —
            // 안 그러면 strict stubbing이 "안 쓰인 스텁"으로 실패시킴
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
        }

        // SUB-01-S01
        @Test
        void 금액형_항목을_포함해_정상_생성한다() {
            when(subscriptionPlanItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest(
                    "포인트구독", 30000, 1, List.of(amountItem("포인트", 10000, false, null)));

            SubscriptionPlanResponse response = subscriptionPlanService.createPlan(shopId, request, actorUserId);

            assertThat(response.name()).isEqualTo("포인트구독");
            assertThat(response.items()).hasSize(1);
            verify(subscriptionPlanRepository).save(any(SubscriptionPlan.class));
        }

        // SUB-01-S02
        @Test
        void 횟수형_항목을_포함해_정상_생성한다() {
            UUID serviceId = UUID.randomUUID();
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceOf(serviceId, shop)));
            when(subscriptionPlanItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest(
                    "커트구독", 30000, 1, List.of(countItem(serviceId, 2)));

            SubscriptionPlanResponse response = subscriptionPlanService.createPlan(shopId, request, actorUserId);

            assertThat(response.items()).hasSize(1);
        }

        // SUB-01-S03
        @Test
        void 금액형_항목에_서비스를_지정하면_INVALID_INPUT() {
            SubscriptionPlanItemRequest invalid = new SubscriptionPlanItemRequest(
                    UUID.randomUUID(), "포인트", SubscriptionItemType.AMOUNT, null, 10000, CycleUnit.MONTH, false, null);
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest("구독", 30000, 1, List.of(invalid));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S04
        @Test
        void 금액형_항목에_이름이_없으면_INVALID_INPUT() {
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest(
                    "구독", 30000, 1, List.of(amountItem(null, 10000, false, null)));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S05
        @Test
        void 금액형_항목에_주기당_금액이_없으면_INVALID_INPUT() {
            // amountPerCycle=0은 @Min 유효성 레벨에서 걸러지므로, 서비스 레이어 검증(null 체크)만
            // 따로 보기 위해 null을 직접 구성
            SubscriptionPlanItemRequest noAmount = new SubscriptionPlanItemRequest(
                    null, "포인트", SubscriptionItemType.AMOUNT, null, null, CycleUnit.MONTH, false, null);
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest("구독", 30000, 1, List.of(noAmount));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S06
        @Test
        void 금액형_항목에_주기당_횟수를_넣으면_INVALID_INPUT() {
            SubscriptionPlanItemRequest invalid = new SubscriptionPlanItemRequest(
                    null, "포인트", SubscriptionItemType.AMOUNT, 5, 10000, CycleUnit.MONTH, false, null);
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest("구독", 30000, 1, List.of(invalid));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S07
        @Test
        void 이월_허용인데_한도가_없으면_INVALID_INPUT() {
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest(
                    "구독", 30000, 1, List.of(amountItem("포인트", 10000, true, null)));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S08
        @Test
        void 이월_비허용인데_한도를_넣으면_INVALID_INPUT() {
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest(
                    "구독", 30000, 1, List.of(amountItem("포인트", 10000, false, 50000)));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S09
        @Test
        void 횟수형_항목에_서비스가_없으면_INVALID_INPUT() {
            SubscriptionPlanItemRequest invalid = new SubscriptionPlanItemRequest(
                    null, null, SubscriptionItemType.COUNT, 2, null, CycleUnit.MONTH, null, null);
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest("구독", 30000, 1, List.of(invalid));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S10
        @Test
        void 횟수형_항목에_이름을_넣으면_INVALID_INPUT() {
            UUID serviceId = UUID.randomUUID();
            SubscriptionPlanItemRequest invalid = new SubscriptionPlanItemRequest(
                    serviceId, "이름있음", SubscriptionItemType.COUNT, 2, null, CycleUnit.MONTH, null, null);
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest("구독", 30000, 1, List.of(invalid));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S11
        @Test
        void 횟수형_항목에_주기당_금액을_넣으면_INVALID_INPUT() {
            UUID serviceId = UUID.randomUUID();
            SubscriptionPlanItemRequest invalid = new SubscriptionPlanItemRequest(
                    serviceId, null, SubscriptionItemType.COUNT, 2, 10000, CycleUnit.MONTH, null, null);
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest("구독", 30000, 1, List.of(invalid));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S12
        @Test
        void 횟수형_항목에_이월을_설정하면_INVALID_INPUT() {
            UUID serviceId = UUID.randomUUID();
            SubscriptionPlanItemRequest invalid = new SubscriptionPlanItemRequest(
                    serviceId, null, SubscriptionItemType.COUNT, 2, null, CycleUnit.MONTH, true, 10000);
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest("구독", 30000, 1, List.of(invalid));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // SUB-01-S13
        @Test
        void 횟수형_서비스가_다른_매장_소속이면_SERVICE_NOT_FOUND() {
            UUID serviceId = UUID.randomUUID();
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceOf(serviceId, otherShop)));
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest(
                    "구독", 30000, 1, List.of(countItem(serviceId, 2)));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }

        // SUB-01-S14
        @Test
        void 매장이_없으면_SHOP_NOT_FOUND() {
            when(shopRepository.findById(shopId)).thenReturn(Optional.empty());
            CreateSubscriptionPlanRequest request = new CreateSubscriptionPlanRequest(
                    "구독", 30000, 1, List.of(amountItem("포인트", 10000, false, null)));

            assertThatThrownBy(() -> subscriptionPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);
        }
    }

    @Nested
    class ListPlans {

        // SUB-02-S01
        @Test
        void 삭제되지_않은_매장_상품을_항목과_함께_반환한다() {
            SubscriptionPlan plan = planOf(UUID.randomUUID(), shop, true, false);
            when(subscriptionPlanRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(plan));
            when(subscriptionPlanItemRepository.findBySubscriptionPlanIdIn(List.of(plan.getId()))).thenReturn(List.of());

            List<SubscriptionPlanResponse> result = subscriptionPlanService.listPlans(shopId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).planId()).isEqualTo(plan.getId());
        }

        // SUB-02-S02
        @Test
        void 구성_항목_중_하나라도_서비스가_비활성화되어_있으면_serviceInactive가_true다() {
            UUID serviceId = UUID.randomUUID();
            Service inactiveService = serviceOf(serviceId, shop);
            ReflectionTestUtils.setField(inactiveService, "isActive", false);
            SubscriptionPlan plan = planOf(UUID.randomUUID(), shop, true, false);
            SubscriptionPlanItem countItem = countPlanItem(plan, inactiveService);
            SubscriptionPlanItem amountItem = amountPlanItem(plan);
            when(subscriptionPlanRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(plan));
            when(subscriptionPlanItemRepository.findBySubscriptionPlanIdIn(List.of(plan.getId())))
                    .thenReturn(List.of(countItem, amountItem));

            List<SubscriptionPlanResponse> result = subscriptionPlanService.listPlans(shopId);

            assertThat(result.get(0).serviceInactive()).isTrue();
        }

        // SUB-02-S03
        @Test
        void 금액형_항목만_있으면_serviceInactive가_항상_false다() {
            SubscriptionPlan plan = planOf(UUID.randomUUID(), shop, true, false);
            SubscriptionPlanItem amountItem = amountPlanItem(plan);
            when(subscriptionPlanRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(plan));
            when(subscriptionPlanItemRepository.findBySubscriptionPlanIdIn(List.of(plan.getId()))).thenReturn(List.of(amountItem));

            List<SubscriptionPlanResponse> result = subscriptionPlanService.listPlans(shopId);

            assertThat(result.get(0).serviceInactive()).isFalse();
        }
    }

    @Nested
    class UpdatePlan {

        // SUB-03-S01
        @Test
        void 정상_수정하면_기존_항목을_지우고_새로_만든다() {
            UUID planId = UUID.randomUUID();
            SubscriptionPlan plan = planOf(planId, shop, true, false);
            UpdateSubscriptionPlanRequest request = new UpdateSubscriptionPlanRequest(
                    "새이름", 50000, 2, List.of(amountItem("포인트", 20000, false, null)), false);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(subscriptionPlanItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            SubscriptionPlanResponse response = subscriptionPlanService.updatePlan(shopId, planId, request, actorUserId);

            assertThat(response.name()).isEqualTo("새이름");
            assertThat(response.price()).isEqualTo(50000);
            assertThat(response.isActive()).isFalse();
            assertThat(response.items()).hasSize(1);
            verify(subscriptionPlanItemRepository).deleteBySubscriptionPlanId(planId);
        }

        // SUB-03-S02
        @Test
        void 상품이_없으면_SUBSCRIPTION_PLAN_NOT_FOUND() {
            UUID planId = UUID.randomUUID();
            UpdateSubscriptionPlanRequest request = new UpdateSubscriptionPlanRequest(
                    "새이름", 50000, 2, List.of(amountItem("포인트", 20000, false, null)), true);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> subscriptionPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);
        }

        // SUB-03-S03
        @Test
        void 다른_매장_소속이면_SUBSCRIPTION_PLAN_NOT_FOUND로_가린다() {
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop-2").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            UUID planId = UUID.randomUUID();
            SubscriptionPlan foreignPlan = planOf(planId, otherShop, true, false);
            UpdateSubscriptionPlanRequest request = new UpdateSubscriptionPlanRequest(
                    "새이름", 50000, 2, List.of(amountItem("포인트", 20000, false, null)), true);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(foreignPlan));

            assertThatThrownBy(() -> subscriptionPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);
        }

        // SUB-03-S04
        @Test
        void 이미_삭제된_상품이면_SUBSCRIPTION_PLAN_NOT_FOUND() {
            UUID planId = UUID.randomUUID();
            SubscriptionPlan deleted = planOf(planId, shop, false, true);
            UpdateSubscriptionPlanRequest request = new UpdateSubscriptionPlanRequest(
                    "새이름", 50000, 2, List.of(amountItem("포인트", 20000, false, null)), true);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(deleted));

            assertThatThrownBy(() -> subscriptionPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);
        }

        // SUB-03-S05
        @Test
        void 구성_항목에_비활성_서비스가_있는_상태에서_활성화하려면_SUBSCRIPTION_PLAN_SERVICE_INACTIVE() {
            UUID planId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Service inactiveService = serviceOf(serviceId, shop);
            ReflectionTestUtils.setField(inactiveService, "isActive", false);
            SubscriptionPlan plan = planOf(planId, shop, false, false);
            UpdateSubscriptionPlanRequest request = new UpdateSubscriptionPlanRequest(
                    "새이름", 50000, 2, List.of(countItem(serviceId, 2)), true);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(inactiveService));
            when(subscriptionPlanItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            assertThatThrownBy(() -> subscriptionPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_SERVICE_INACTIVE);

            assertThat(plan.isActive()).isFalse();
        }

        // SUB-03-S06
        @Test
        void 구성_항목에_삭제된_서비스가_있는_상태에서_활성화하려면_SUBSCRIPTION_PLAN_SERVICE_INACTIVE() {
            UUID planId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Service deletedService = serviceOf(serviceId, shop);
            ReflectionTestUtils.setField(deletedService, "isActive", false);
            ReflectionTestUtils.setField(deletedService, "isDeleted", true);
            SubscriptionPlan plan = planOf(planId, shop, false, false);
            UpdateSubscriptionPlanRequest request = new UpdateSubscriptionPlanRequest(
                    "새이름", 50000, 2, List.of(countItem(serviceId, 2)), true);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(deletedService));
            when(subscriptionPlanItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            assertThatThrownBy(() -> subscriptionPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_SERVICE_INACTIVE);
        }

        // SUB-03-S07
        @Test
        void 구성_항목에_비활성_서비스가_있어도_비활성_상태를_유지하는_수정은_허용된다() {
            UUID planId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Service inactiveService = serviceOf(serviceId, shop);
            ReflectionTestUtils.setField(inactiveService, "isActive", false);
            SubscriptionPlan plan = planOf(planId, shop, false, false);
            UpdateSubscriptionPlanRequest request = new UpdateSubscriptionPlanRequest(
                    "새이름", 50000, 2, List.of(countItem(serviceId, 2)), false);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(inactiveService));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(subscriptionPlanItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            SubscriptionPlanResponse response = subscriptionPlanService.updatePlan(shopId, planId, request, actorUserId);

            assertThat(response.name()).isEqualTo("새이름");
            assertThat(response.isActive()).isFalse();
        }
    }

    @Nested
    class DeletePlan {

        // SUB-04-S01
        @Test
        void 활성_상태면_삭제를_거부한다() {
            UUID planId = UUID.randomUUID();
            SubscriptionPlan active = planOf(planId, shop, true, false);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(active));

            assertThatThrownBy(() -> subscriptionPlanService.deletePlan(shopId, planId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_STILL_ACTIVE);

            assertThat(active.isDeleted()).isFalse();
        }

        // SUB-04-S02
        @Test
        void 비활성_상태면_소프트_삭제된다() {
            UUID planId = UUID.randomUUID();
            SubscriptionPlan inactive = planOf(planId, shop, false, false);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(inactive));

            subscriptionPlanService.deletePlan(shopId, planId);

            assertThat(inactive.isDeleted()).isTrue();
            assertThat(inactive.isActive()).isFalse();
        }

        // SUB-04-S03
        @Test
        void 다른_매장_소속이면_SUBSCRIPTION_PLAN_NOT_FOUND로_가린다() {
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop-3").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            UUID planId = UUID.randomUUID();
            SubscriptionPlan foreignPlan = planOf(planId, otherShop, false, false);
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(foreignPlan));

            assertThatThrownBy(() -> subscriptionPlanService.deletePlan(shopId, planId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);

            assertThat(foreignPlan.isDeleted()).isFalse();
        }
    }
}
