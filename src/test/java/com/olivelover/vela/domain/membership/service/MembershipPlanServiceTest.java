package com.olivelover.vela.domain.membership.service;

import com.olivelover.vela.domain.membership.dto.CreateMembershipPlanRequest;
import com.olivelover.vela.domain.membership.dto.MembershipPlanResponse;
import com.olivelover.vela.domain.membership.dto.UpdateMembershipPlanRequest;
import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.repository.MembershipPlanRepository;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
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

// 핵심 로직 테스트 5호 — 회원권 상품 CRUD. 금액형/횟수형 2갈래 입력 검증(validateGrantedValues
// +resolveService)이 이 서비스의 핵심 분기라 전부 커버, 매장 범위 가드는 지금까지와 동일한 패턴.
@ExtendWith(MockitoExtension.class)
class MembershipPlanServiceTest {

    @Mock
    private MembershipPlanRepository membershipPlanRepository;
    @Mock
    private ShopRepository shopRepository;
    @Mock
    private ServiceRepository serviceRepository;
    @Mock
    private ShopUserRepository shopUserRepository;
    @Mock
    private ShopActivityService shopActivityService;

    private MembershipPlanService membershipPlanService;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        membershipPlanService = new MembershipPlanService(
                membershipPlanRepository, shopRepository, serviceRepository, shopUserRepository, shopActivityService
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

    private MembershipPlan countPlanOf(UUID id, Shop owningShop, Service service, boolean isActive) {
        MembershipPlan plan = MembershipPlan.builder()
                .shop(owningShop).name("발관리 6회권").type(MembershipType.COUNT).service(service)
                .price(270000).grantedCount(6)
                .build();
        ReflectionTestUtils.setField(plan, "id", id);
        ReflectionTestUtils.setField(plan, "isActive", isActive);
        return plan;
    }

    private MembershipPlan planOf(UUID id, Shop owningShop, boolean isActive, boolean isDeleted) {
        MembershipPlan plan = MembershipPlan.builder()
                .shop(owningShop).name("회원권").type(MembershipType.AMOUNT).price(100000).grantedAmount(100000)
                .build();
        ReflectionTestUtils.setField(plan, "id", id);
        ReflectionTestUtils.setField(plan, "isActive", isActive);
        ReflectionTestUtils.setField(plan, "isDeleted", isDeleted);
        return plan;
    }

    @Nested
    class CreatePlan {

        // MBR-01-S01
        @Test
        void 금액형_회원권을_정상_생성한다() {
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("토탈회원권", MembershipType.AMOUNT, null, 100000, 100000, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            MembershipPlanResponse response = membershipPlanService.createPlan(shopId, request, actorUserId);

            assertThat(response.name()).isEqualTo("토탈회원권");
            assertThat(response.type()).isEqualTo(MembershipType.AMOUNT);
            assertThat(response.serviceId()).isNull();
            verify(membershipPlanRepository).save(any(MembershipPlan.class));
        }

        // MBR-01-S02
        @Test
        void 횟수형_회원권을_정상_생성한다() {
            UUID serviceId = UUID.randomUUID();
            Service service = serviceOf(serviceId, shop);
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("발관리 6회권", MembershipType.COUNT, serviceId, 270000, null, 6, 180);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(service));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            MembershipPlanResponse response = membershipPlanService.createPlan(shopId, request, actorUserId);

            assertThat(response.type()).isEqualTo(MembershipType.COUNT);
            assertThat(response.serviceId()).isEqualTo(serviceId);
            assertThat(response.grantedCount()).isEqualTo(6);
        }

        // MBR-01-S03
        @Test
        void 매장이_없으면_SHOP_NOT_FOUND() {
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("토탈회원권", MembershipType.AMOUNT, null, 100000, 100000, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> membershipPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);
        }

        // MBR-01-S04
        @Test
        void 횟수형인데_서비스를_안_고르면_INVALID_INPUT() {
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("발관리 6회권", MembershipType.COUNT, null, 270000, null, 6, 180);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            assertThatThrownBy(() -> membershipPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // MBR-01-S05
        @Test
        void 횟수형_서비스가_다른_매장_소속이면_SERVICE_NOT_FOUND() {
            UUID serviceId = UUID.randomUUID();
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            Service foreignService = serviceOf(serviceId, otherShop);
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("발관리 6회권", MembershipType.COUNT, serviceId, 270000, null, 6, 180);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(foreignService));

            assertThatThrownBy(() -> membershipPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }

        // MBR-01-S06
        @Test
        void 금액형인데_서비스를_같이_고르면_INVALID_INPUT() {
            UUID serviceId = UUID.randomUUID();
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("토탈회원권", MembershipType.AMOUNT, serviceId, 100000, 100000, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            assertThatThrownBy(() -> membershipPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // MBR-01-S07
        @Test
        void 금액형인데_충전금액이_없으면_INVALID_INPUT() {
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("토탈회원권", MembershipType.AMOUNT, null, 100000, null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            assertThatThrownBy(() -> membershipPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // MBR-01-S08
        @Test
        void 금액형인데_충전횟수를_같이_입력하면_INVALID_INPUT() {
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("토탈회원권", MembershipType.AMOUNT, null, 100000, 100000, 6, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            assertThatThrownBy(() -> membershipPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // MBR-01-S09
        @Test
        void 횟수형인데_충전횟수가_없으면_INVALID_INPUT() {
            UUID serviceId = UUID.randomUUID();
            Service service = serviceOf(serviceId, shop);
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("발관리 6회권", MembershipType.COUNT, serviceId, 270000, null, null, 180);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(service));

            assertThatThrownBy(() -> membershipPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // MBR-01-S10
        @Test
        void 횟수형인데_충전금액을_같이_입력하면_INVALID_INPUT() {
            UUID serviceId = UUID.randomUUID();
            Service service = serviceOf(serviceId, shop);
            CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("발관리 6회권", MembershipType.COUNT, serviceId, 270000, 100000, 6, 180);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(service));

            assertThatThrownBy(() -> membershipPlanService.createPlan(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }
    }

    @Nested
    class ListPlans {

        // MBR-02-S01
        @Test
        void 삭제되지_않은_매장_상품_목록을_반환한다() {
            MembershipPlan plan = planOf(UUID.randomUUID(), shop, true, false);
            when(membershipPlanRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(plan));

            List<MembershipPlanResponse> result = membershipPlanService.listPlans(shopId);

            assertThat(result).hasSize(1);
        }

        // MBR-02-S02
        @Test
        void 연결된_서비스가_비활성화되어_있으면_serviceInactive가_true다() {
            UUID serviceId = UUID.randomUUID();
            Service inactiveService = serviceOf(serviceId, shop);
            ReflectionTestUtils.setField(inactiveService, "isActive", false);
            MembershipPlan plan = countPlanOf(UUID.randomUUID(), shop, inactiveService, false);
            when(membershipPlanRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(plan));

            List<MembershipPlanResponse> result = membershipPlanService.listPlans(shopId);

            assertThat(result.get(0).serviceInactive()).isTrue();
        }

        // MBR-02-S03
        @Test
        void 금액형_회원권은_서비스가_없어_serviceInactive가_항상_false다() {
            MembershipPlan plan = planOf(UUID.randomUUID(), shop, true, false);
            when(membershipPlanRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(plan));

            List<MembershipPlanResponse> result = membershipPlanService.listPlans(shopId);

            assertThat(result.get(0).serviceInactive()).isFalse();
        }
    }

    @Nested
    class UpdatePlan {

        // MBR-03-S01
        @Test
        void 정상_수정하면_변경된_값으로_응답한다() {
            UUID planId = UUID.randomUUID();
            MembershipPlan existing = planOf(planId, shop, true, false);
            UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", null, 150000, 150000, null, null, false);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(existing));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            MembershipPlanResponse response = membershipPlanService.updatePlan(shopId, planId, request, actorUserId);

            assertThat(response.name()).isEqualTo("새이름");
            assertThat(response.price()).isEqualTo(150000);
            assertThat(response.isActive()).isFalse();
        }

        // MBR-03-S02
        @Test
        void 상품이_없으면_MEMBERSHIP_PLAN_NOT_FOUND() {
            UUID planId = UUID.randomUUID();
            UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", null, 150000, 150000, null, null, true);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> membershipPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND);
        }

        // MBR-03-S03
        @Test
        void 다른_매장_소속_상품이면_MEMBERSHIP_PLAN_NOT_FOUND로_가린다() {
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop-2").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            UUID planId = UUID.randomUUID();
            MembershipPlan foreignPlan = planOf(planId, otherShop, true, false);
            UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", null, 150000, 150000, null, null, true);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(foreignPlan));

            assertThatThrownBy(() -> membershipPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND);
        }

        // MBR-03-S04
        @Test
        void 이미_삭제된_상품이면_MEMBERSHIP_PLAN_NOT_FOUND() {
            UUID planId = UUID.randomUUID();
            MembershipPlan deleted = planOf(planId, shop, false, true);
            UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", null, 150000, 150000, null, null, true);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(deleted));

            assertThatThrownBy(() -> membershipPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND);
        }

        // MBR-03-S05
        @Test
        void 연결된_서비스가_비활성화된_상태에서_활성화하려면_MEMBERSHIP_PLAN_SERVICE_INACTIVE() {
            UUID planId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Service inactiveService = serviceOf(serviceId, shop);
            ReflectionTestUtils.setField(inactiveService, "isActive", false);
            MembershipPlan existing = countPlanOf(planId, shop, inactiveService, false);
            UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", serviceId, 270000, null, 6, 180, true);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(existing));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(inactiveService));

            assertThatThrownBy(() -> membershipPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_SERVICE_INACTIVE);

            assertThat(existing.isActive()).isFalse();
        }

        // MBR-03-S06
        @Test
        void 연결된_서비스가_삭제된_상태에서_활성화하려면_MEMBERSHIP_PLAN_SERVICE_INACTIVE() {
            UUID planId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Service deletedService = serviceOf(serviceId, shop);
            ReflectionTestUtils.setField(deletedService, "isActive", false);
            ReflectionTestUtils.setField(deletedService, "isDeleted", true);
            MembershipPlan existing = countPlanOf(planId, shop, deletedService, false);
            UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", serviceId, 270000, null, 6, 180, true);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(existing));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(deletedService));

            assertThatThrownBy(() -> membershipPlanService.updatePlan(shopId, planId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_SERVICE_INACTIVE);
        }

        // MBR-03-S07
        @Test
        void 연결된_서비스가_비활성이어도_비활성_상태를_유지하는_수정은_허용된다() {
            UUID planId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Service inactiveService = serviceOf(serviceId, shop);
            ReflectionTestUtils.setField(inactiveService, "isActive", false);
            MembershipPlan existing = countPlanOf(planId, shop, inactiveService, false);
            UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", serviceId, 270000, null, 6, 180, false);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(existing));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(inactiveService));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            MembershipPlanResponse response = membershipPlanService.updatePlan(shopId, planId, request, actorUserId);

            assertThat(response.name()).isEqualTo("새이름");
            assertThat(response.isActive()).isFalse();
        }
    }

    @Nested
    class DeletePlan {

        // MBR-04-S01
        @Test
        void 활성_상태면_삭제를_거부한다() {
            UUID planId = UUID.randomUUID();
            MembershipPlan active = planOf(planId, shop, true, false);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(active));

            assertThatThrownBy(() -> membershipPlanService.deletePlan(shopId, planId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_STILL_ACTIVE);

            assertThat(active.isDeleted()).isFalse();
        }

        // MBR-04-S02
        @Test
        void 비활성_상태면_소프트_삭제된다() {
            UUID planId = UUID.randomUUID();
            MembershipPlan inactive = planOf(planId, shop, false, false);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(inactive));

            membershipPlanService.deletePlan(shopId, planId);

            assertThat(inactive.isDeleted()).isTrue();
            assertThat(inactive.isActive()).isFalse();
        }

        // MBR-04-S03
        @Test
        void 다른_매장_소속이면_MEMBERSHIP_PLAN_NOT_FOUND로_가린다() {
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop-3").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            UUID planId = UUID.randomUUID();
            MembershipPlan foreignPlan = planOf(planId, otherShop, false, false);
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(foreignPlan));

            assertThatThrownBy(() -> membershipPlanService.deletePlan(shopId, planId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND);

            assertThat(foreignPlan.isDeleted()).isFalse();
        }
    }
}
