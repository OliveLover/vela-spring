package com.olivelover.vela.domain.consultation.service;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.consultation.dto.ConsultationResponse;
import com.olivelover.vela.domain.consultation.dto.CreateConsultationRequest;
import com.olivelover.vela.domain.consultation.dto.UpdateConsultationRequest;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.consultation.repository.ConsultationRepository;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 16호 — 상담 4개(생성/목록/수정/삭제). checkOverlap()의 "자기 테이블(상담) 2개 +
// Booking 테이블 교차검사 2개, 총 4번" 겹침 로직이 핵심이라 각 분기를 shopUserId=null로 둬서
// 담당자 체크를 건너뛰게 만드는 방식으로 하나씩 독립적으로 고정(불필요한 stub 없이).
@ExtendWith(MockitoExtension.class)
class ConsultationServiceTest {

    @Mock private ConsultationRepository consultationRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private ShopRepository shopRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private S3PhotoUrlService s3PhotoUrlService;

    private ConsultationService service;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        service = new ConsultationService(consultationRepository, bookingRepository, shopRepository, customerRepository, shopUserRepository, s3PhotoUrlService);

        shopId = UUID.randomUUID();
        otherShopId = UUID.randomUUID();
        actorUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private Customer customerOf(UUID id, Shop owningShop) {
        Customer customer = Customer.builder().shop(owningShop).name("고객").phone("010-0000-0000").build();
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private ShopUser shopUserOf(UUID id, Shop owningShop) {
        User user = User.builder().email("staff@vela.test").password("x").name("직원").phone("010").role(Role.STAFF).build();
        ShopUser shopUser = ShopUser.builder().shop(owningShop).user(user).role(Role.STAFF).createdBy(null).build();
        ReflectionTestUtils.setField(shopUser, "id", id);
        return shopUser;
    }

    private Consultation consultationOf(UUID id, Shop owningShop, Customer customer, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        Consultation consultation = Consultation.builder()
                .shop(owningShop).customer(customer).shopUser(null)
                .startsAt(startsAt).endsAt(endsAt).note(null).createdBy(null)
                .build();
        ReflectionTestUtils.setField(consultation, "id", id);
        return consultation;
    }

    private Booking bookingOf(Shop owningShop, Customer customer, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        Booking booking = Booking.builder()
                .shop(owningShop).customer(customer).shopUser(null)
                .startsAt(startsAt).endsAt(endsAt).totalAmount(10000).note(null).createdBy(null)
                .bookingGroup(null).consultation(null)
                .build();
        ReflectionTestUtils.setField(booking, "id", UUID.randomUUID());
        return booking;
    }

    @Nested
    class CreateConsultation {

        // CONSULT-01-S01
        @Test
        void 상담을_생성한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), "메모");
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customerId), any(), any(), any())).thenReturn(Optional.empty());
            when(bookingRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customerId), any(), any(), any())).thenReturn(Optional.empty());

            ConsultationResponse response = service.createConsultation(shopId, request, actorUserId);

            assertThat(response.customerId()).isEqualTo(customerId);
            assertThat(response.note()).isEqualTo("메모");
        }

        // CONSULT-01-S02
        @Test
        void 종료시간이_시작시간보다_빠르면_INVALID_INPUT() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, null, LocalDate.now(), LocalTime.of(10, 30), LocalTime.of(10, 0), null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.createConsultation(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // CONSULT-01-S03
        @Test
        void 매장이_없으면_SHOP_NOT_FOUND() {
            CreateConsultationRequest request = new CreateConsultationRequest(
                    UUID.randomUUID(), null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createConsultation(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);
        }

        // CONSULT-01-S04
        @Test
        void 고객이_없으면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createConsultation(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // CONSULT-01-S05
        @Test
        void 고객이_다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);
            when(shopRepository.findById(otherShopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.createConsultation(otherShopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // CONSULT-01-S06
        @Test
        void 상담자가_다른_매장_소속이면_STAFF_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            User otherOwner = User.builder().email("other-owner@vela.test").password("x").name("사장2").phone("010").role(Role.OWNER).build();
            Shop otherShop = Shop.builder().owner(otherOwner).name("다른샵").slug("other-shop").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            Customer customer = customerOf(customerId, shop);
            ShopUser staffOfOtherShop = shopUserOf(shopUserId, otherShop);
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, shopUserId, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(staffOfOtherShop));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createConsultation(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }

        // CONSULT-01-S07
        @Test
        void 담당자가_같은_시간에_다른_상담이_있으면_CONSULTATION_TIME_CONFLICT() {
            UUID customerId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            ShopUser shopUser = shopUserOf(shopUserId, shop);
            OffsetDateTime conflictStart = OffsetDateTime.now();
            Consultation existing = consultationOf(UUID.randomUUID(), shop, customer, conflictStart, conflictStart.plusMinutes(30));
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, shopUserId, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(consultationRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(shopUserId), any(), any(), any())).thenReturn(Optional.of(existing));

            assertThatThrownBy(() -> service.createConsultation(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_TIME_CONFLICT);
        }

        // CONSULT-01-S08
        @Test
        void 담당자가_같은_시간에_예약이_있으면_교차검사로_CONSULTATION_TIME_CONFLICT() {
            UUID customerId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            ShopUser shopUser = shopUserOf(shopUserId, shop);
            OffsetDateTime conflictStart = OffsetDateTime.now();
            Booking conflictingBooking = bookingOf(shop, customer, conflictStart, conflictStart.plusMinutes(30));
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, shopUserId, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(consultationRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(shopUserId), any(), any(), any())).thenReturn(Optional.empty());
            when(bookingRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(shopUserId), any(), any(), any())).thenReturn(Optional.of(conflictingBooking));

            assertThatThrownBy(() -> service.createConsultation(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_TIME_CONFLICT);
        }

        // CONSULT-01-S09
        @Test
        void 고객이_같은_시간에_다른_상담이_있으면_CONSULTATION_TIME_CONFLICT() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            OffsetDateTime conflictStart = OffsetDateTime.now();
            Consultation existing = consultationOf(UUID.randomUUID(), shop, customer, conflictStart, conflictStart.plusMinutes(30));
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customerId), any(), any(), any())).thenReturn(Optional.of(existing));

            assertThatThrownBy(() -> service.createConsultation(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_TIME_CONFLICT);
        }

        // CONSULT-01-S10
        @Test
        void 고객이_같은_시간에_예약이_있으면_교차검사로_CONSULTATION_TIME_CONFLICT() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            OffsetDateTime conflictStart = OffsetDateTime.now();
            Booking conflictingBooking = bookingOf(shop, customer, conflictStart, conflictStart.plusMinutes(30));
            CreateConsultationRequest request = new CreateConsultationRequest(
                    customerId, null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customerId), any(), any(), any())).thenReturn(Optional.empty());
            when(bookingRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customerId), any(), any(), any())).thenReturn(Optional.of(conflictingBooking));

            assertThatThrownBy(() -> service.createConsultation(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_TIME_CONFLICT);
        }
    }

    @Nested
    class ListConsultations {

        // CONSULT-02-S01
        @Test
        void 기간_내_상담_목록을_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Consultation consultation = consultationOf(UUID.randomUUID(), shop, customer, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));
            LocalDate from = LocalDate.now();
            LocalDate to = LocalDate.now().plusDays(1);
            when(consultationRepository.findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(eq(shopId), any(), any()))
                    .thenReturn(java.util.List.of(consultation));

            var result = service.listConsultations(shopId, from, to);

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class UpdateConsultation {

        // CONSULT-03-S01
        @Test
        void 상담을_수정한다() {
            UUID customerId = UUID.randomUUID();
            UUID consultationId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Consultation consultation = consultationOf(consultationId, shop, customer, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));
            UpdateConsultationRequest request = new UpdateConsultationRequest(
                    null, LocalDate.now(), LocalTime.of(11, 0), LocalTime.of(11, 30), "in_progress", "수정메모");
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.of(consultation));
            when(consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                    eq(customerId), any(), any(), any(), eq(consultationId))).thenReturn(Optional.empty());
            when(bookingRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customerId), any(), any(), any())).thenReturn(Optional.empty());

            ConsultationResponse response = service.updateConsultation(shopId, consultationId, request, actorUserId);

            assertThat(response.note()).isEqualTo("수정메모");
            assertThat(response.status()).isEqualTo("in_progress");
        }

        // CONSULT-03-S02
        @Test
        void 종료시간이_시작시간보다_빠르면_INVALID_INPUT() {
            UUID customerId = UUID.randomUUID();
            UUID consultationId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Consultation consultation = consultationOf(consultationId, shop, customer, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));
            UpdateConsultationRequest request = new UpdateConsultationRequest(
                    null, LocalDate.now(), LocalTime.of(11, 30), LocalTime.of(11, 0), "confirmed", null);
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.of(consultation));

            assertThatThrownBy(() -> service.updateConsultation(shopId, consultationId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // CONSULT-03-S03
        @Test
        void 상담이_없으면_CONSULTATION_NOT_FOUND() {
            UUID consultationId = UUID.randomUUID();
            UpdateConsultationRequest request = new UpdateConsultationRequest(
                    null, LocalDate.now(), LocalTime.of(11, 0), LocalTime.of(11, 30), "confirmed", null);
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateConsultation(shopId, consultationId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_NOT_FOUND);
        }

        // CONSULT-03-S04
        @Test
        void 다른_매장_소속이면_CONSULTATION_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            UUID consultationId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Consultation consultation = consultationOf(consultationId, shop, customer, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));
            UpdateConsultationRequest request = new UpdateConsultationRequest(
                    null, LocalDate.now(), LocalTime.of(11, 0), LocalTime.of(11, 30), "confirmed", null);
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.of(consultation));

            assertThatThrownBy(() -> service.updateConsultation(otherShopId, consultationId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_NOT_FOUND);
        }
    }

    @Nested
    class DeleteConsultation {

        // CONSULT-04-S01
        @Test
        void 상담을_삭제한다() {
            UUID customerId = UUID.randomUUID();
            UUID consultationId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Consultation consultation = consultationOf(consultationId, shop, customer, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.of(consultation));
            when(bookingRepository.existsByConsultationId(consultationId)).thenReturn(false);

            service.deleteConsultation(shopId, consultationId);

            verify(consultationRepository).delete(consultation);
        }

        // CONSULT-04-S02
        @Test
        void 상담에서_나온_예약이_있으면_CONSULTATION_HAS_BOOKINGS() {
            UUID customerId = UUID.randomUUID();
            UUID consultationId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Consultation consultation = consultationOf(consultationId, shop, customer, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.of(consultation));
            when(bookingRepository.existsByConsultationId(consultationId)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteConsultation(shopId, consultationId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_HAS_BOOKINGS);
        }

        // CONSULT-04-S03
        @Test
        void 상담이_없으면_CONSULTATION_NOT_FOUND() {
            UUID consultationId = UUID.randomUUID();
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.deleteConsultation(shopId, consultationId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_NOT_FOUND);
        }

        // CONSULT-04-S04
        @Test
        void 다른_매장_소속이면_CONSULTATION_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            UUID consultationId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Consultation consultation = consultationOf(consultationId, shop, customer, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.of(consultation));

            assertThatThrownBy(() -> service.deleteConsultation(otherShopId, consultationId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_NOT_FOUND);
        }
    }
}
