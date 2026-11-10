package com.olivelover.vela.domain.service.service;

import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.repository.MembershipPlanRepository;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.service.dto.CreateServiceRequest;
import com.olivelover.vela.domain.service.dto.ServiceResponse;
import com.olivelover.vela.domain.service.dto.UpdateServiceRequest;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanItemRepository;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 1호 — 매장 범위(shop-scope) 검증이 이 세션 내내 반복적으로 버그 원인이었던
// 패턴이라(다른 매장 소속 데이터에 접근 가능한지), ServiceService의 findOwnedService() 가드를
// 가장 먼저 커버함. 실제 DB 없이 리포지토리를 전부 목(mock)으로 대체한 순수 단위 테스트.
@ExtendWith(MockitoExtension.class)
class ServiceServiceTest {

    @Mock
    private ServiceRepository serviceRepository;
    @Mock
    private ShopRepository shopRepository;
    @Mock
    private ShopUserRepository shopUserRepository;
    @Mock
    private MembershipPlanRepository membershipPlanRepository;
    @Mock
    private SubscriptionPlanItemRepository subscriptionPlanItemRepository;
    @Mock
    private ShopActivityService shopActivityService;

    private ServiceService serviceService;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        serviceService = new ServiceService(
                serviceRepository, shopRepository, shopUserRepository, membershipPlanRepository, subscriptionPlanItemRepository,
                shopActivityService
        );

        shopId = UUID.randomUUID();
        otherShopId = UUID.randomUUID();
        actorUserId = UUID.randomUUID();

        User owner = User.builder()
                .email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER)
                .build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private Service serviceOf(UUID id, Shop owningShop, boolean isActive, boolean isDeleted) {
        Service service = Service.builder()
                .shop(owningShop).name("커트").price(20000).durationMinutes(30).createdBy(null)
                .build();
        ReflectionTestUtils.setField(service, "id", id);
        ReflectionTestUtils.setField(service, "isActive", isActive);
        ReflectionTestUtils.setField(service, "isDeleted", isDeleted);
        return service;
    }

    private MembershipPlan countPlanOf(UUID id, Shop owningShop, Service service, boolean isActive) {
        MembershipPlan plan = MembershipPlan.builder()
                .shop(owningShop).name("발관리 6회권").type(MembershipType.COUNT).service(service)
                .price(270000).grantedCount(6)
                .build();
        ReflectionTestUtils.setField(plan, "id", id);
        ReflectionTestUtils.setField(plan, "isActive", isActive);
        return plan;
    }

    private SubscriptionPlan subscriptionPlanOf(UUID id, Shop owningShop, boolean isActive) {
        SubscriptionPlan plan = SubscriptionPlan.builder().shop(owningShop).name("구독권").price(30000).durationMonths(1).build();
        ReflectionTestUtils.setField(plan, "id", id);
        ReflectionTestUtils.setField(plan, "isActive", isActive);
        return plan;
    }

    private SubscriptionPlanItem subscriptionCountItemOf(SubscriptionPlan plan, Service service) {
        return SubscriptionPlanItem.builder()
                .subscriptionPlan(plan).service(service).type(SubscriptionItemType.COUNT).countPerCycle(2).cycleUnit(CycleUnit.MONTH)
                .build();
    }

    @Nested
    class ListServices {

        // SVC-01-S01
        @Test
        void 삭제되지_않은_매장_서비스만_반환한다() {
            Service a = serviceOf(UUID.randomUUID(), shop, true, false);
            Service b = serviceOf(UUID.randomUUID(), shop, false, false);
            when(serviceRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(a, b));

            List<ServiceResponse> result = serviceService.listServices(shopId);

            assertThat(result).hasSize(2);
            assertThat(result).extracting(ServiceResponse::name).containsExactly("커트", "커트");
        }
    }

    @Nested
    class CreateService {

        // SVC-02-S01
        @Test
        void 매장과_요청값으로_서비스를_생성하고_응답한다() {
            CreateServiceRequest request = new CreateServiceRequest("커트", 20000, 30);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            ServiceResponse response = serviceService.createService(shopId, request, actorUserId);

            assertThat(response.name()).isEqualTo("커트");
            assertThat(response.price()).isEqualTo(20000);
            assertThat(response.durationMinutes()).isEqualTo(30);
            assertThat(response.isActive()).isTrue();
            verify(serviceRepository).save(any(Service.class));
        }

        // SVC-02-S02
        @Test
        void 매장이_없으면_SHOP_NOT_FOUND() {
            CreateServiceRequest request = new CreateServiceRequest("커트", 20000, 30);
            when(shopRepository.findById(shopId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> serviceService.createService(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);

            verify(serviceRepository, never()).save(any());
        }

        // SVC-02-S03
        @Test
        void actor로_조회되는_ShopUser가_없어도_createdBy_null로_생성된다() {
            CreateServiceRequest request = new CreateServiceRequest("커트", 20000, 30);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            ServiceResponse response = serviceService.createService(shopId, request, actorUserId);

            assertThat(response.createdByName()).isNull();
        }
    }

    @Nested
    class UpdateService {

        // SVC-03-S01
        @Test
        void 정상_수정하면_변경된_값으로_응답한다() {
            UUID serviceId = UUID.randomUUID();
            Service existing = serviceOf(serviceId, shop, true, false);
            UpdateServiceRequest request = new UpdateServiceRequest("염색", 50000, 90, false);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            ServiceResponse response = serviceService.updateService(shopId, serviceId, request, actorUserId);

            assertThat(response.name()).isEqualTo("염색");
            assertThat(response.price()).isEqualTo(50000);
            assertThat(response.durationMinutes()).isEqualTo(90);
            assertThat(response.isActive()).isFalse();
        }

        // SVC-03-S02
        @Test
        void 존재하지_않는_서비스면_SERVICE_NOT_FOUND() {
            UUID serviceId = UUID.randomUUID();
            UpdateServiceRequest request = new UpdateServiceRequest("염색", 50000, 90, true);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> serviceService.updateService(shopId, serviceId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }

        // SVC-03-S03
        @Test
        void 다른_매장_소속_서비스면_SERVICE_NOT_FOUND로_가린다() {
            // 다른 매장(otherShopId) 소속 서비스를, 지금 요청의 shopId로 수정하려는 시도 — 이
            // 세션에서 반복적으로 수정했던 "actor/리소스가 요청 매장 범위 밖" 버그 패턴과 동일한 축
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            UUID serviceId = UUID.randomUUID();
            Service foreignService = serviceOf(serviceId, otherShop, true, false);
            UpdateServiceRequest request = new UpdateServiceRequest("염색", 50000, 90, true);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(foreignService));

            assertThatThrownBy(() -> serviceService.updateService(shopId, serviceId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }

        // SVC-03-S04
        @Test
        void 이미_삭제된_서비스면_SERVICE_NOT_FOUND() {
            UUID serviceId = UUID.randomUUID();
            Service deleted = serviceOf(serviceId, shop, false, true);
            UpdateServiceRequest request = new UpdateServiceRequest("염색", 50000, 90, true);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(deleted));

            assertThatThrownBy(() -> serviceService.updateService(shopId, serviceId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }

        // SVC-03-S05
        @Test
        void 활성에서_비활성으로_바뀌면_연결된_활성_회원권_상품을_연쇄적으로_비활성화한다() {
            UUID serviceId = UUID.randomUUID();
            Service existing = serviceOf(serviceId, shop, true, false);
            MembershipPlan linkedPlan = countPlanOf(UUID.randomUUID(), shop, existing, true);
            UpdateServiceRequest request = new UpdateServiceRequest("커트", 20000, 30, false);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(membershipPlanRepository.findByServiceIdAndIsActiveTrue(serviceId)).thenReturn(List.of(linkedPlan));

            serviceService.updateService(shopId, serviceId, request, actorUserId);

            assertThat(linkedPlan.isActive()).isFalse();
        }

        // SVC-03-S06
        @Test
        void 비활성_상태를_그대로_유지하면_회원권_상품_조회조차_하지_않는다() {
            UUID serviceId = UUID.randomUUID();
            Service existing = serviceOf(serviceId, shop, false, false);
            UpdateServiceRequest request = new UpdateServiceRequest("커트", 20000, 30, false);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            serviceService.updateService(shopId, serviceId, request, actorUserId);

            verify(membershipPlanRepository, never()).findByServiceIdAndIsActiveTrue(any());
            verify(subscriptionPlanItemRepository, never()).findByServiceIdAndSubscriptionPlan_IsActiveTrue(any());
        }

        // SVC-03-S07
        @Test
        void 비활성에서_활성으로_바뀌는_경우에도_회원권_상품은_건드리지_않는다() {
            UUID serviceId = UUID.randomUUID();
            Service existing = serviceOf(serviceId, shop, false, false);
            UpdateServiceRequest request = new UpdateServiceRequest("커트", 20000, 30, true);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            serviceService.updateService(shopId, serviceId, request, actorUserId);

            verify(membershipPlanRepository, never()).findByServiceIdAndIsActiveTrue(any());
            verify(subscriptionPlanItemRepository, never()).findByServiceIdAndSubscriptionPlan_IsActiveTrue(any());
        }

        // SVC-03-S08
        @Test
        void 활성에서_비활성으로_바뀌면_구성_항목으로_포함한_활성_구독_상품도_연쇄적으로_비활성화한다() {
            UUID serviceId = UUID.randomUUID();
            Service existing = serviceOf(serviceId, shop, true, false);
            SubscriptionPlan linkedPlan = subscriptionPlanOf(UUID.randomUUID(), shop, true);
            SubscriptionPlanItem linkedItem = subscriptionCountItemOf(linkedPlan, existing);
            UpdateServiceRequest request = new UpdateServiceRequest("커트", 20000, 30, false);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(membershipPlanRepository.findByServiceIdAndIsActiveTrue(serviceId)).thenReturn(List.of());
            when(subscriptionPlanItemRepository.findByServiceIdAndSubscriptionPlan_IsActiveTrue(serviceId))
                    .thenReturn(List.of(linkedItem));

            serviceService.updateService(shopId, serviceId, request, actorUserId);

            assertThat(linkedPlan.isActive()).isFalse();
        }

        // SVC-03-S09
        @Test
        void 같은_구독_상품에_걸린_항목이_여러_개여도_그_상품은_한_번만_비활성화된다() {
            UUID serviceId = UUID.randomUUID();
            Service existing = serviceOf(serviceId, shop, true, false);
            SubscriptionPlan linkedPlan = subscriptionPlanOf(UUID.randomUUID(), shop, true);
            SubscriptionPlanItem item1 = subscriptionCountItemOf(linkedPlan, existing);
            SubscriptionPlanItem item2 = subscriptionCountItemOf(linkedPlan, existing);
            UpdateServiceRequest request = new UpdateServiceRequest("커트", 20000, 30, false);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(membershipPlanRepository.findByServiceIdAndIsActiveTrue(serviceId)).thenReturn(List.of());
            when(subscriptionPlanItemRepository.findByServiceIdAndSubscriptionPlan_IsActiveTrue(serviceId))
                    .thenReturn(List.of(item1, item2));

            serviceService.updateService(shopId, serviceId, request, actorUserId);

            assertThat(linkedPlan.isActive()).isFalse();
        }
    }

    @Nested
    class DeleteService {

        // SVC-04-S01
        @Test
        void 활성_상태면_삭제를_거부한다() {
            UUID serviceId = UUID.randomUUID();
            Service active = serviceOf(serviceId, shop, true, false);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(active));

            assertThatThrownBy(() -> serviceService.deleteService(shopId, serviceId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_STILL_ACTIVE);

            assertThat(active.isDeleted()).isFalse();
        }

        // SVC-04-S02
        @Test
        void 비활성_상태면_소프트_삭제된다() {
            UUID serviceId = UUID.randomUUID();
            Service inactive = serviceOf(serviceId, shop, false, false);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(inactive));

            serviceService.deleteService(shopId, serviceId);

            assertThat(inactive.isDeleted()).isTrue();
            assertThat(inactive.isActive()).isFalse();
        }

        // SVC-04-S03
        @Test
        void 다른_매장_소속이면_SERVICE_NOT_FOUND로_가린다() {
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop-2").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            UUID serviceId = UUID.randomUUID();
            Service foreignService = serviceOf(serviceId, otherShop, false, false);
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(foreignService));

            assertThatThrownBy(() -> serviceService.deleteService(shopId, serviceId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }
    }
}
