package com.olivelover.vela.domain.booking.service;

import com.olivelover.vela.domain.booking.dto.BookingGroupNoteResponse;
import com.olivelover.vela.domain.booking.dto.BookingGroupResponse;
import com.olivelover.vela.domain.booking.dto.BookingResponse;
import com.olivelover.vela.domain.booking.dto.CreateBookingGroupRequest;
import com.olivelover.vela.domain.booking.dto.CreateBookingGroupVisitRequest;
import com.olivelover.vela.domain.booking.dto.CreateBookingRequest;
import com.olivelover.vela.domain.booking.dto.GroupPaymentVisitRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemUpdateRequest;
import com.olivelover.vela.domain.booking.dto.ProcessGroupPaymentRequest;
import com.olivelover.vela.domain.booking.dto.ProcessPaymentRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.booking.dto.UpdateBookingRequest;
import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingGroup;
import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import com.olivelover.vela.domain.booking.entity.BookingGroupRefund;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPayment;
import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import com.olivelover.vela.domain.booking.entity.BookingRefund;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.booking.entity.PaymentStatus;
import com.olivelover.vela.domain.booking.entity.PhotoType;
import com.olivelover.vela.domain.booking.repository.BookingGroupPaymentRepository;
import com.olivelover.vela.domain.booking.repository.BookingGroupRefundRepository;
import com.olivelover.vela.domain.booking.repository.BookingGroupRepository;
import com.olivelover.vela.domain.booking.repository.BookingItemRepository;
import com.olivelover.vela.domain.booking.repository.BookingNumberCounterRepository;
import com.olivelover.vela.domain.booking.repository.BookingPaymentRepository;
import com.olivelover.vela.domain.booking.repository.BookingPhotoRepository;
import com.olivelover.vela.domain.booking.repository.BookingRefundRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.booking.repository.ReceiptNumberCounterRepository;
import com.olivelover.vela.domain.consultation.repository.ConsultationRepository;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CreditTransactionRepository;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.repository.CustomerMembershipRepository;
import com.olivelover.vela.domain.membership.repository.MembershipTransactionRepository;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscription;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;
import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
import com.olivelover.vela.domain.subscription.repository.CustomerSubscriptionItemRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionTransactionRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 12호 — BookingService는 생성자 의존성이 20개라 @InjectMocks로 자동 와이어링함
// (다른 서비스 테스트처럼 수동 생성자 호출은 비효율적). 처음엔 GET /customers/{id}/bookings·
// GET /customers/{id}/payment-history 2개만 다뤘고, 이번에 예약 CRUD·결제·환불·그룹 전체
// (10+8개 엔드포인트)를 이어서 채움. processPayment/processGroupPayment의 회원권/구독/크레딧
// 워터폴 분배는 모든 금액 조합을 다 짚지는 않고 대표 시나리오(성공 1회씩)만 고정 — 세부 조합은
// MembershipPlanServiceTest/SubscriptionPlanServiceTest가 이미 입력 검증 쪽을 덮고 있음.
@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private BookingGroupRepository bookingGroupRepository;
    @Mock private BookingItemRepository bookingItemRepository;
    @Mock private BookingPaymentRepository bookingPaymentRepository;
    @Mock private BookingRefundRepository bookingRefundRepository;
    @Mock private BookingGroupPaymentRepository bookingGroupPaymentRepository;
    @Mock private BookingGroupRefundRepository bookingGroupRefundRepository;
    @Mock private BookingPhotoRepository bookingPhotoRepository;
    @Mock private BookingPhotoService bookingPhotoService;
    @Mock private S3PhotoUrlService s3PhotoUrlService;
    @Mock private ConsultationRepository consultationRepository;
    @Mock private ReceiptNumberCounterRepository receiptNumberCounterRepository;
    @Mock private BookingNumberCounterRepository bookingNumberCounterRepository;
    @Mock private ShopRepository shopRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private CreditTransactionRepository creditTransactionRepository;
    @Mock private CustomerMembershipRepository customerMembershipRepository;
    @Mock private MembershipTransactionRepository membershipTransactionRepository;
    @Mock private CustomerSubscriptionItemRepository customerSubscriptionItemRepository;
    @Mock private SubscriptionTransactionRepository subscriptionTransactionRepository;
    @Mock private ServiceRepository serviceRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private ShopActivityService shopActivityService;

    @InjectMocks
    private BookingService service;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        shopId = UUID.randomUUID();
        otherShopId = UUID.randomUUID();
        actorUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
        lenient().when(bookingNumberCounterRepository.incrementAndGet(any(), any())).thenReturn(1);
        lenient().when(receiptNumberCounterRepository.incrementAndGet(any(), any())).thenReturn(1);
    }

    private Shop otherShopOf() {
        User otherOwner = User.builder().email("other-owner@vela.test").password("x").name("사장2").phone("010").role(Role.OWNER).build();
        Shop otherShop = Shop.builder().owner(otherOwner).name("다른샵").slug("other-shop").build();
        ReflectionTestUtils.setField(otherShop, "id", otherShopId);
        return otherShop;
    }

    private Customer customerOf(UUID id, Shop owningShop) {
        Customer customer = Customer.builder().shop(owningShop).name("고객").phone("010-0000-0000").build();
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private Booking bookingOf(UUID id, Customer customer, BookingGroup group) {
        Booking booking = Booking.builder()
                .shop(shop).customer(customer).shopUser(null)
                .startsAt(OffsetDateTime.now()).endsAt(OffsetDateTime.now().plusMinutes(30))
                .totalAmount(20000).note("").createdBy(null).bookingGroup(group).consultation(null)
                .build();
        ReflectionTestUtils.setField(booking, "id", id);
        return booking;
    }

    private BookingItem itemOf(Booking booking) {
        return BookingItem.builder().booking(booking).service(null).name("커트").priceAtBooking(20000).durationMinutes(30).build();
    }

    private BookingGroup groupOf(UUID id, Customer customer) {
        BookingGroup group = BookingGroup.builder().shop(shop).customer(customer).createdBy(null).build();
        ReflectionTestUtils.setField(group, "id", id);
        return group;
    }

    private BookingPhoto photoOf(BookingGroup group, PhotoType type) {
        BookingPhoto photo = BookingPhoto.builder().bookingGroup(group).type(type).s3Key("key/" + UUID.randomUUID()).uploadedBy(null).build();
        ReflectionTestUtils.setField(photo, "id", UUID.randomUUID());
        return photo;
    }

    private ShopUser shopUserOf(UUID id, Shop owningShop) {
        User user = User.builder().email("staff-" + id + "@vela.test").password("x").name("직원").phone("010").role(Role.STAFF).build();
        ShopUser shopUser = ShopUser.builder().shop(owningShop).user(user).role(Role.STAFF).createdBy(null).build();
        ReflectionTestUtils.setField(shopUser, "id", id);
        return shopUser;
    }

    private Service serviceOf(UUID id, Shop owningShop, int price, int durationMinutes) {
        Service serviceEntity = Service.builder().shop(owningShop).name("커트").price(price).durationMinutes(durationMinutes).createdBy(null).build();
        ReflectionTestUtils.setField(serviceEntity, "id", id);
        return serviceEntity;
    }

    private BookingPayment paymentOf(Booking booking, PaymentMethod method, int amount) {
        BookingPayment payment = BookingPayment.builder().booking(booking).method(method).amount(amount).build();
        ReflectionTestUtils.setField(payment, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(payment, "createdAt", OffsetDateTime.now());
        return payment;
    }

    private BookingRefund refundOf(Booking booking, PaymentMethod method, int amount) {
        BookingRefund refund = BookingRefund.builder().booking(booking).method(method).amount(amount).refundedBy(null).note(null).build();
        ReflectionTestUtils.setField(refund, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(refund, "createdAt", OffsetDateTime.now());
        return refund;
    }

    private BookingGroupPayment groupPaymentOf(BookingGroup group, PaymentMethod method, int amount) {
        BookingGroupPayment payment = BookingGroupPayment.builder().bookingGroup(group).method(method).amount(amount).build();
        ReflectionTestUtils.setField(payment, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(payment, "createdAt", OffsetDateTime.now());
        return payment;
    }

    private BookingGroupRefund groupRefundOf(BookingGroup group, PaymentMethod method, int amount) {
        BookingGroupRefund refund = BookingGroupRefund.builder().bookingGroup(group).method(method).amount(amount).refundedBy(null).note(null).build();
        ReflectionTestUtils.setField(refund, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(refund, "createdAt", OffsetDateTime.now());
        return refund;
    }

    private CustomerMembership membershipOf(Customer customer, MembershipType type, Integer totalAmount, Integer totalCount,
                                             Service service, OffsetDateTime expiresAt) {
        CustomerMembership membership = CustomerMembership.builder()
                .customer(customer).plan(null).name("회원권").type(type).service(service)
                .totalAmount(totalAmount).totalCount(totalCount).pricePaid(100000)
                .paymentMethod(PaymentMethod.CARD).expiresAt(expiresAt).checkoutId(null)
                .build();
        ReflectionTestUtils.setField(membership, "id", UUID.randomUUID());
        return membership;
    }

    private CustomerSubscription subscriptionOf(Customer customer, OffsetDateTime expiresAt) {
        CustomerSubscription subscription = CustomerSubscription.builder()
                .customer(customer).plan(null).name("구독").pricePaid(30000)
                .paymentMethod(PaymentMethod.CARD).expiresAt(expiresAt).checkoutId(null)
                .build();
        ReflectionTestUtils.setField(subscription, "id", UUID.randomUUID());
        return subscription;
    }

    private CustomerSubscriptionItem subscriptionItemOf(CustomerSubscription subscription, SubscriptionItemType type,
                                                          Integer countPerCycle, Integer amountPerCycle, Service service) {
        CustomerSubscriptionItem item = CustomerSubscriptionItem.builder()
                .customerSubscription(subscription).service(service).serviceName("커트").type(type)
                .countPerCycle(countPerCycle).amountPerCycle(amountPerCycle).cycleUnit(CycleUnit.MONTH)
                .allowRollover(false).rolloverCapAmount(null).purchasedAt(OffsetDateTime.now())
                .build();
        ReflectionTestUtils.setField(item, "id", UUID.randomUUID());
        return item;
    }

    @Nested
    class CreateBooking {

        // BKG-04-S01
        @Test
        void 예약을_생성한다() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Service serviceEntity = serviceOf(serviceId, shop, 20000, 30);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, serviceId, LocalDate.now().plusDays(1), LocalTime.of(10, 0), null, "메모", null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));

            BookingResponse response = service.createBooking(shopId, request, actorUserId);

            assertThat(response.customerId()).isEqualTo(customerId);
            assertThat(response.totalAmount()).isEqualTo(20000);
            assertThat(response.serviceName()).isEqualTo("커트");
        }

        // BKG-04-S02
        @Test
        void 매장이_없으면_SHOP_NOT_FOUND() {
            CreateBookingRequest request = new CreateBookingRequest(
                    UUID.randomUUID(), null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);
        }

        // BKG-04-S03
        @Test
        void 고객이_없으면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // BKG-04-S04
        @Test
        void 고객이_다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(otherShopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.createBooking(otherShopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // BKG-04-S05
        @Test
        void 상담이_다른_매장_소속이면_CONSULTATION_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID consultationId = UUID.randomUUID();
            Shop otherShop = otherShopOf();
            Customer customer = customerOf(customerId, shop);
            Consultation consultation = Consultation.builder()
                    .shop(otherShop).customer(customer).shopUser(null)
                    .startsAt(OffsetDateTime.now()).endsAt(OffsetDateTime.now().plusMinutes(30)).note(null).createdBy(null)
                    .build();
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, null, consultationId);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(consultationRepository.findById(consultationId)).thenReturn(Optional.of(consultation));

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CONSULTATION_NOT_FOUND);
        }

        // BKG-04-S06
        @Test
        void 서비스가_없으면_SERVICE_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, serviceId, LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }

        // BKG-04-S07
        @Test
        void 서비스가_다른_매장_소속이면_SERVICE_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Shop otherShop = otherShopOf();
            Customer customer = customerOf(customerId, shop);
            Service serviceEntity = serviceOf(serviceId, otherShop, 20000, 30);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, serviceId, LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }

        // BKG-04-S08
        @Test
        void 담당자가_다른_매장_소속이면_STAFF_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            Shop otherShop = otherShopOf();
            Customer customer = customerOf(customerId, shop);
            Service serviceEntity = serviceOf(serviceId, shop, 20000, 30);
            ShopUser otherShopStaff = shopUserOf(shopUserId, otherShop);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, shopUserId, serviceId, LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(otherShopStaff));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }

        // BKG-04-S09
        @Test
        void 담당자_시간이_겹치면_BOOKING_TIME_CONFLICT() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Service serviceEntity = serviceOf(serviceId, shop, 20000, 30);
            ShopUser shopUser = shopUserOf(shopUserId, shop);
            Booking conflict = bookingOf(UUID.randomUUID(), customer, null);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, shopUserId, serviceId, LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(bookingRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(shopUserId), any(), any(), any())).thenReturn(Optional.of(conflict));

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_TIME_CONFLICT);
        }

        // BKG-04-S10
        @Test
        void 고객_시간이_겹치면_BOOKING_TIME_CONFLICT() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Service serviceEntity = serviceOf(serviceId, shop, 20000, 30);
            Booking conflict = bookingOf(UUID.randomUUID(), customer, null);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, serviceId, LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));
            when(bookingRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customerId), any(), any(), any())).thenReturn(Optional.of(conflict));

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_TIME_CONFLICT);
        }

        // BKG-04-S11
        @Test
        void 상담과_시간이_겹치면_BOOKING_TIME_CONFLICT() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Service serviceEntity = serviceOf(serviceId, shop, 20000, 30);
            Consultation conflict = Consultation.builder()
                    .shop(shop).customer(customer).shopUser(null)
                    .startsAt(OffsetDateTime.now()).endsAt(OffsetDateTime.now().plusMinutes(30)).note(null).createdBy(null)
                    .build();
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, serviceId, LocalDate.now(), LocalTime.of(10, 0), null, null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));
            when(consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customerId), any(), any(), any())).thenReturn(Optional.of(conflict));

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_TIME_CONFLICT);
        }

        // BKG-04-S12
        @Test
        void 종료시간을_직접_지정하면_서비스_기본_소요시간_대신_그_시간을_쓴다() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            // 서비스 기본 소요시간은 30분이지만, 직원이 45분으로 직접 늘려서 예약
            Service serviceEntity = serviceOf(serviceId, shop, 20000, 30);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, serviceId, LocalDate.now().plusDays(1),
                    LocalTime.of(10, 0), LocalTime.of(10, 45), null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));

            BookingResponse response = service.createBooking(shopId, request, actorUserId);

            assertThat(response.endTime()).isEqualTo(LocalTime.of(10, 45));
        }

        // BKG-04-S13
        @Test
        void 종료시간이_시작시간보다_늦지_않으면_INVALID_INPUT() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Service serviceEntity = serviceOf(serviceId, shop, 20000, 30);
            CreateBookingRequest request = new CreateBookingRequest(
                    customerId, null, serviceId, LocalDate.now().plusDays(1),
                    LocalTime.of(10, 0), LocalTime.of(10, 0), null, null);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));

            assertThatThrownBy(() -> service.createBooking(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }
    }

    @Nested
    class ListBookings {

        // BKG-01-S01
        @Test
        void 기간_내_예약_목록을_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(UUID.randomUUID(), customer, null);
            BookingItem item = itemOf(booking);
            when(bookingRepository.findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(eq(shopId), any(), any()))
                    .thenReturn(List.of(booking));
            when(bookingItemRepository.findByBookingIdIn(List.of(booking.getId()))).thenReturn(List.of(item));

            List<BookingResponse> result = service.listBookings(shopId, LocalDate.now(), LocalDate.now().plusDays(7));

            assertThat(result).hasSize(1);
        }

        // BKG-01-S02
        @Test
        void 예약이_없으면_빈_목록을_반환한다() {
            when(bookingRepository.findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(eq(shopId), any(), any()))
                    .thenReturn(List.of());

            List<BookingResponse> result = service.listBookings(shopId, LocalDate.now(), LocalDate.now().plusDays(7));

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class ListAllForShop {

        // BKG-02-S01
        @Test
        void 매장_전체_예약을_최근순으로_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(UUID.randomUUID(), customer, null);
            BookingItem item = itemOf(booking);
            when(bookingRepository.findByShopIdOrderByStartsAtDesc(shopId)).thenReturn(List.of(booking));
            when(bookingItemRepository.findByBookingIdIn(List.of(booking.getId()))).thenReturn(List.of(item));

            List<BookingResponse> result = service.listAllForShop(shopId);

            assertThat(result).hasSize(1);
        }

        // BKG-02-S02
        @Test
        void 예약이_없으면_빈_목록을_반환한다() {
            when(bookingRepository.findByShopIdOrderByStartsAtDesc(shopId)).thenReturn(List.of());

            List<BookingResponse> result = service.listAllForShop(shopId);

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class ListPaymentHistoryForShop {

        // BKG-03-S01
        @Test
        void 그룹_없는_예약은_개별_행으로_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(UUID.randomUUID(), customer, null);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            BookingItem item = itemOf(booking);
            when(bookingRepository.findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId))
                    .thenReturn(List.of(booking));
            when(bookingItemRepository.findByBookingIdIn(List.of(booking.getId()))).thenReturn(List.of(item));
            when(bookingPaymentRepository.findByBookingIdInOrderByCreatedAtAsc(List.of(booking.getId()))).thenReturn(List.of());

            List<BookingResponse> result = service.listPaymentHistoryForShop(shopId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).isGroupRow()).isFalse();
        }

        // BKG-03-S02
        @Test
        void 그룹에_예약이_2개_이상이면_한_줄로_합쳐서_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(UUID.randomUUID(), customer);
            Booking booking1 = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking1, "paymentConfirmedAt", OffsetDateTime.now());
            Booking booking2 = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking2, "paymentConfirmedAt", OffsetDateTime.now());
            BookingItem item1 = itemOf(booking1);
            BookingItem item2 = itemOf(booking2);
            when(bookingRepository.findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId))
                    .thenReturn(List.of(booking1, booking2));
            when(bookingItemRepository.findByBookingIdIn(any())).thenReturn(List.of(item1, item2));
            when(bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(group.getId())).thenReturn(List.of());

            List<BookingResponse> result = service.listPaymentHistoryForShop(shopId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).isGroupRow()).isTrue();
            assertThat(result.get(0).groupBookingIds()).hasSize(2);
        }

        // BKG-03-S03
        @Test
        void 그룹에_예약이_1개뿐이면_개별_행으로_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(UUID.randomUUID(), customer);
            Booking booking = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            BookingItem item = itemOf(booking);
            when(bookingRepository.findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId))
                    .thenReturn(List.of(booking));
            when(bookingItemRepository.findByBookingIdIn(List.of(booking.getId()))).thenReturn(List.of(item));
            when(bookingPaymentRepository.findByBookingIdInOrderByCreatedAtAsc(List.of(booking.getId()))).thenReturn(List.of());

            List<BookingResponse> result = service.listPaymentHistoryForShop(shopId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).isGroupRow()).isFalse();
        }

        // BKG-03-S04
        @Test
        void 결제확인된_예약이_없으면_빈_목록을_반환한다() {
            when(bookingRepository.findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId))
                    .thenReturn(List.of());

            List<BookingResponse> result = service.listPaymentHistoryForShop(shopId);

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class ListBookingsByCustomer {

        // CUST-09-S01
        @Test
        void 예약이_없으면_빈_목록을_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(bookingRepository.findByCustomerIdOrderByStartsAtDesc(customerId)).thenReturn(List.of());

            List<BookingResponse> result = service.listBookingsByCustomer(shopId, customerId);

            assertThat(result).isEmpty();
        }

        // CUST-09-S02
        @Test
        void 그룹_없는_예약은_사진_없이_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Booking booking = bookingOf(UUID.randomUUID(), customer, null);
            BookingItem item = itemOf(booking);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(bookingRepository.findByCustomerIdOrderByStartsAtDesc(customerId)).thenReturn(List.of(booking));
            when(bookingItemRepository.findByBookingIdIn(List.of(booking.getId()))).thenReturn(List.of(item));

            List<BookingResponse> result = service.listBookingsByCustomer(shopId, customerId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).beforePhotos()).isEmpty();
            assertThat(result.get(0).afterPhotos()).isEmpty();
        }

        // CUST-09-S03
        @Test
        void 그룹에_속한_예약은_전후_사진을_타입별로_나눠_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            BookingGroup group = groupOf(UUID.randomUUID(), customer);
            Booking booking = bookingOf(UUID.randomUUID(), customer, group);
            BookingItem item = itemOf(booking);
            BookingPhoto before = photoOf(group, PhotoType.BEFORE);
            BookingPhoto after = photoOf(group, PhotoType.AFTER);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(bookingRepository.findByCustomerIdOrderByStartsAtDesc(customerId)).thenReturn(List.of(booking));
            when(bookingItemRepository.findByBookingIdIn(List.of(booking.getId()))).thenReturn(List.of(item));
            when(bookingPhotoRepository.findByBookingGroupIdIn(List.of(group.getId()))).thenReturn(List.of(before, after));
            when(s3PhotoUrlService.presignGetUrl(any())).thenReturn("https://example.com/presigned");

            List<BookingResponse> result = service.listBookingsByCustomer(shopId, customerId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).beforePhotos()).hasSize(1);
            assertThat(result.get(0).afterPhotos()).hasSize(1);
            assertThat(result.get(0).beforePhotos().get(0).url()).isEqualTo("https://example.com/presigned");
        }

        // CUST-09-S04
        @Test
        void 고객이_없으면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listBookingsByCustomer(shopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // CUST-09-S05
        @Test
        void 다른_매장_소속이면_CUSTOMER_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.listBookingsByCustomer(otherShopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class ListPaymentHistoryForCustomer {

        // CUST-10-S01
        @Test
        void 결제확인된_예약들을_최근순으로_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Booking older = bookingOf(UUID.randomUUID(), customer, null);
            ReflectionTestUtils.setField(older, "paymentConfirmedAt", OffsetDateTime.now().minusDays(1));
            Booking newer = bookingOf(UUID.randomUUID(), customer, null);
            ReflectionTestUtils.setField(newer, "paymentConfirmedAt", OffsetDateTime.now());
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            // 레포지토리가 일부러 틀린 순서(older, newer)로 줘도 서비스가 paidAt 기준으로 다시
            // 정렬해서 최근 결제가 먼저 오는지 증명 — 이미 정답 순서로 스텁하면 서비스의
            // responses.sort(...).reversed()가 삭제돼도 우연히 통과해버려서 의미가 없음
            when(bookingRepository.findByCustomerIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(customerId))
                    .thenReturn(List.of(older, newer));
            when(bookingItemRepository.findByBookingIdIn(any())).thenReturn(List.of(itemOf(older), itemOf(newer)));
            when(bookingPaymentRepository.findByBookingIdInOrderByCreatedAtAsc(any())).thenReturn(List.of());

            List<BookingResponse> result = service.listPaymentHistoryForCustomer(shopId, customerId);

            assertThat(result).hasSize(2);
            assertThat(result.get(0).bookingId()).isEqualTo(newer.getId());
            assertThat(result.get(1).bookingId()).isEqualTo(older.getId());
        }

        // CUST-10-S02
        @Test
        void 결제확인된_예약이_없으면_빈_목록을_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(bookingRepository.findByCustomerIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(customerId))
                    .thenReturn(List.of());

            List<BookingResponse> result = service.listPaymentHistoryForCustomer(shopId, customerId);

            assertThat(result).isEmpty();
        }

        // CUST-10-S03
        @Test
        void 고객이_없으면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listPaymentHistoryForCustomer(shopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // CUST-10-S04
        @Test
        void 다른_매장_소속이면_CUSTOMER_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.listPaymentHistoryForCustomer(otherShopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class UpdateBooking {

        // BKG-05-S01
        @Test
        void 예약을_수정한다() {
            UUID bookingId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            Service serviceEntity = serviceOf(serviceId, shop, 30000, 40);
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, serviceId, LocalDate.now().plusDays(1), LocalTime.of(14, 0), null, "confirmed", "수정메모", 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));

            BookingResponse response = service.updateBooking(shopId, bookingId, request, actorUserId);

            assertThat(response.note()).isEqualTo("수정메모");
            assertThat(response.totalAmount()).isEqualTo(30000);
        }

        // BKG-05-S02
        @Test
        void 이미_환불된_예약이면_BOOKING_ALREADY_REFUNDED() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentStatus", PaymentStatus.REFUNDED);
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(14, 0), null, "confirmed", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            assertThatThrownBy(() -> service.updateBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_ALREADY_REFUNDED);
        }

        // BKG-05-S03
        @Test
        void 예약이_없으면_BOOKING_NOT_FOUND() {
            UUID bookingId = UUID.randomUUID();
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(14, 0), null, "confirmed", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKG-05-S04
        @Test
        void 다른_매장_소속이면_BOOKING_NOT_FOUND로_가린다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(14, 0), null, "confirmed", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            assertThatThrownBy(() -> service.updateBooking(otherShopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKG-05-S05
        @Test
        void 서비스가_없으면_SERVICE_NOT_FOUND() {
            UUID bookingId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, serviceId, LocalDate.now(), LocalTime.of(14, 0), null, "confirmed", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SERVICE_NOT_FOUND);
        }

        // BKG-05-S06
        @Test
        void 담당자_시간이_겹치면_BOOKING_TIME_CONFLICT() {
            UUID bookingId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            Service serviceEntity = serviceOf(serviceId, shop, 30000, 40);
            ShopUser shopUser = shopUserOf(shopUserId, shop);
            Booking conflict = bookingOf(UUID.randomUUID(), customer, null);
            UpdateBookingRequest request = new UpdateBookingRequest(
                    shopUserId, serviceId, LocalDate.now(), LocalTime.of(14, 0), null, "confirmed", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(bookingRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                    eq(shopUserId), any(), any(), any(), eq(bookingId))).thenReturn(Optional.of(conflict));

            assertThatThrownBy(() -> service.updateBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_TIME_CONFLICT);
        }

        // BKG-05-S07
        @Test
        void 고객_시간이_겹치면_BOOKING_TIME_CONFLICT() {
            UUID bookingId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            Service serviceEntity = serviceOf(serviceId, shop, 30000, 40);
            Booking conflict = bookingOf(UUID.randomUUID(), customer, null);
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, serviceId, LocalDate.now(), LocalTime.of(14, 0), null, "confirmed", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));
            when(bookingRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                    eq(customer.getId()), any(), any(), any(), eq(bookingId))).thenReturn(Optional.of(conflict));

            assertThatThrownBy(() -> service.updateBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_TIME_CONFLICT);
        }

        // BKG-05-S08
        @Test
        void 상담과_시간이_겹치면_BOOKING_TIME_CONFLICT() {
            UUID bookingId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            Service serviceEntity = serviceOf(serviceId, shop, 30000, 40);
            Consultation conflict = Consultation.builder()
                    .shop(shop).customer(customer).shopUser(null)
                    .startsAt(OffsetDateTime.now()).endsAt(OffsetDateTime.now().plusMinutes(30)).note(null).createdBy(null)
                    .build();
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, serviceId, LocalDate.now(), LocalTime.of(14, 0), null, "confirmed", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));
            when(consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    eq(customer.getId()), any(), any(), any())).thenReturn(Optional.of(conflict));

            assertThatThrownBy(() -> service.updateBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_TIME_CONFLICT);
        }

        // BKG-05-S09
        @Test
        void 결제_확인된_예약을_취소로_바꾸려하면_BOOKING_CANCEL_REQUIRES_REFUND() {
            UUID bookingId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            BookingItem item = itemOf(booking);
            Service serviceEntity = serviceOf(serviceId, shop, 30000, 40);
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, serviceId, LocalDate.now(), LocalTime.of(14, 0), null, "cancelled", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));

            assertThatThrownBy(() -> service.updateBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_CANCEL_REQUIRES_REFUND);
        }

        // BKG-05-S10
        @Test
        void 결제_확인_전_예약은_취소로_바꿀_수_있다() {
            UUID bookingId = UUID.randomUUID();
            UUID serviceId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            Service serviceEntity = serviceOf(serviceId, shop, 30000, 40);
            UpdateBookingRequest request = new UpdateBookingRequest(
                    null, serviceId, LocalDate.now(), LocalTime.of(14, 0), null, "cancelled", null, 30000, 10000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(serviceEntity));

            BookingResponse response = service.updateBooking(shopId, bookingId, request, actorUserId);

            assertThat(response.status()).isEqualTo("cancelled");
        }
    }

    @Nested
    class DeleteBooking {

        // BKG-06-S01
        @Test
        void 예약을_삭제한다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            service.deleteBooking(shopId, bookingId);

            verify(bookingRepository).delete(booking);
        }

        // BKG-06-S02
        @Test
        void 결제_확인된_예약이면_BOOKING_PAYMENT_CONFIRMED() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            assertThatThrownBy(() -> service.deleteBooking(shopId, bookingId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_PAYMENT_CONFIRMED);
        }

        // BKG-06-S03
        @Test
        void 예약이_없으면_BOOKING_NOT_FOUND() {
            UUID bookingId = UUID.randomUUID();
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.deleteBooking(shopId, bookingId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKG-06-S04
        @Test
        void 그룹의_마지막_예약이면_그룹도_같이_삭제된다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(UUID.randomUUID(), customer);
            Booking booking = bookingOf(bookingId, customer, group);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingRepository.countByBookingGroupId(group.getId())).thenReturn(0L);

            service.deleteBooking(shopId, bookingId);

            verify(bookingGroupRepository).delete(group);
        }

        // BKG-06-S05
        @Test
        void 그룹에_다른_예약이_남아있으면_그룹은_유지된다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(UUID.randomUUID(), customer);
            Booking booking = bookingOf(bookingId, customer, group);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingRepository.countByBookingGroupId(group.getId())).thenReturn(1L);

            service.deleteBooking(shopId, bookingId);

            verify(bookingGroupRepository, never()).delete(any());
        }
    }

    @Nested
    class ProcessPayment {

        // BKG-07-S01
        @Test
        void 결제를_등록하고_완납_처리한다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            BookingPayment savedPayment = paymentOf(booking, PaymentMethod.CARD, 20000);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(new PaymentLineItemRequest("CARD", 20000)), null, null, null, null, null, "메모", null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of(savedPayment));

            BookingResponse response = service.processPayment(shopId, bookingId, request, actorUserId);

            assertThat(response.paidAmount()).isEqualTo(20000);
            assertThat(response.status()).isEqualTo("paid");
            assertThat(booking.getReceiptNumber()).isNotNull();
        }

        // BKG-07-S02
        @Test
        void 이미_환불된_예약이면_BOOKING_ALREADY_REFUNDED() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentStatus", PaymentStatus.REFUNDED);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(), null, null, null, null, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            assertThatThrownBy(() -> service.processPayment(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_ALREADY_REFUNDED);
        }

        // BKG-07-S03
        @Test
        void 예약이_없으면_BOOKING_NOT_FOUND() {
            UUID bookingId = UUID.randomUUID();
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(), null, null, null, null, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.processPayment(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKG-07-S04
        @Test
        void 저장된_결제_내역_수정이_반영된다() {
            UUID bookingId = UUID.randomUUID();
            UUID paymentId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            BookingPayment existing = paymentOf(booking, PaymentMethod.CARD, 10000);
            ReflectionTestUtils.setField(existing, "id", paymentId);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(), List.of(new PaymentLineItemUpdateRequest(paymentId, "CASH", 15000)),
                    null, null, null, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByIdAndBookingId(paymentId, bookingId)).thenReturn(Optional.of(existing));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of(existing));

            BookingResponse response = service.processPayment(shopId, bookingId, request, actorUserId);

            assertThat(existing.getAmount()).isEqualTo(15000);
            assertThat(existing.getMethod()).isEqualTo(PaymentMethod.CASH);
            assertThat(response.paidAmount()).isEqualTo(15000);
        }

        // BKG-07-S05
        @Test
        void 저장된_결제_내역_삭제가_반영된다() {
            UUID bookingId = UUID.randomUUID();
            UUID paymentId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            BookingPayment existing = paymentOf(booking, PaymentMethod.CARD, 10000);
            ReflectionTestUtils.setField(existing, "id", paymentId);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(), null, List.of(paymentId), null, null, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByIdAndBookingId(paymentId, bookingId)).thenReturn(Optional.of(existing));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());

            BookingResponse response = service.processPayment(shopId, bookingId, request, actorUserId);

            verify(bookingPaymentRepository).delete(existing);
            assertThat(response.paidAmount()).isEqualTo(0);
        }

        // BKG-07-S06
        @Test
        void 수정할_결제_내역이_없으면_PAYMENT_NOT_FOUND() {
            UUID bookingId = UUID.randomUUID();
            UUID paymentId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(), List.of(new PaymentLineItemUpdateRequest(paymentId, "CASH", 15000)),
                    null, null, null, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByIdAndBookingId(paymentId, bookingId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.processPayment(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PAYMENT_NOT_FOUND);
        }

        // BKG-07-S07
        @Test
        void 결제_삭제로_전체_리셋하면_미확정_상태로_돌아간다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            BookingItem item = itemOf(booking);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(), null, null, null, null, null, null, true, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());

            service.processPayment(shopId, bookingId, request, actorUserId);

            assertThat(booking.getPaymentConfirmedAt()).isNull();
            assertThat(booking.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        }

        // BKG-07-S08
        @Test
        void 선결제_잔액_사용이_반영된다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            customer.adjustCredit(10000);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(), null, null, 15000, null, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());

            BookingResponse response = service.processPayment(shopId, bookingId, request, actorUserId);

            assertThat(response.creditDelta()).isEqualTo(10000);
            assertThat(customer.getCreditAmount()).isEqualTo(0);
        }

        // BKG-07-S09
        @Test
        void 초과결제분이_선결제_잔액으로_적립된다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            BookingPayment savedPayment = paymentOf(booking, PaymentMethod.CARD, 25000);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    20000, 0, List.of(new PaymentLineItemRequest("CARD", 25000)), null, null, null, null, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of(savedPayment));

            BookingResponse response = service.processPayment(shopId, bookingId, request, actorUserId);

            assertThat(response.creditDelta()).isEqualTo(-5000);
            assertThat(customer.getCreditAmount()).isEqualTo(5000);
        }

        // BKG-07-S10
        @Test
        void 회원권_차감이_반영된다() {
            UUID bookingId = UUID.randomUUID();
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            CustomerMembership membership = membershipOf(customer, MembershipType.AMOUNT, 15000, null, null, OffsetDateTime.now().plusDays(30));
            ReflectionTestUtils.setField(membership, "id", membershipId);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    10000, 0, List.of(), null, null, null, membershipId, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            BookingResponse response = service.processPayment(shopId, bookingId, request, actorUserId);

            assertThat(response.membershipAmount()).isEqualTo(10000);
            assertThat(membership.getRemainingAmount()).isEqualTo(5000);
        }

        // BKG-07-S11
        @Test
        void 회원권이_만료됐으면_MEMBERSHIP_EXPIRED() {
            UUID bookingId = UUID.randomUUID();
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            CustomerMembership membership = membershipOf(customer, MembershipType.AMOUNT, 15000, null, null, OffsetDateTime.now().minusDays(1));
            ReflectionTestUtils.setField(membership, "id", membershipId);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    10000, 0, List.of(), null, null, null, membershipId, null, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.processPayment(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_EXPIRED);
        }

        // BKG-07-S12
        @Test
        void 구독_차감이_반영된다() {
            UUID bookingId = UUID.randomUUID();
            UUID itemId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem bookingItem = itemOf(booking);
            CustomerSubscription subscription = subscriptionOf(customer, OffsetDateTime.now().plusDays(30));
            CustomerSubscriptionItem subscriptionItem = subscriptionItemOf(subscription, SubscriptionItemType.COUNT, 3, null, null);
            ReflectionTestUtils.setField(subscriptionItem, "id", itemId);
            ProcessPaymentRequest request = new ProcessPaymentRequest(
                    10000, 0, List.of(), null, null, null, null, itemId, null, null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(bookingItem));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());
            when(customerSubscriptionItemRepository.findById(itemId)).thenReturn(Optional.of(subscriptionItem));

            BookingResponse response = service.processPayment(shopId, bookingId, request, actorUserId);

            assertThat(response.subscriptionAmount()).isEqualTo(10000);
            assertThat(subscriptionItem.getRemainingValue()).isEqualTo(2);
        }
    }

    @Nested
    class ListPayments {

        // BKG-08-S01
        @Test
        void 결제_내역을_반환한다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingPayment payment = paymentOf(booking, PaymentMethod.CARD, 20000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of(payment));

            var result = service.listPayments(shopId, bookingId);

            assertThat(result).hasSize(1);
        }

        // BKG-08-S02
        @Test
        void 예약이_없으면_BOOKING_NOT_FOUND() {
            UUID bookingId = UUID.randomUUID();
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listPayments(shopId, bookingId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }
    }

    @Nested
    class RefundBooking {

        // BKG-09-S01
        @Test
        void 환불을_처리한다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            BookingItem item = itemOf(booking);
            BookingPayment payment = paymentOf(booking, PaymentMethod.CARD, 20000);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 20000)), 0, "변심");
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of(payment));
            when(bookingRefundRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());

            BookingResponse response = service.refundBooking(shopId, bookingId, request, actorUserId);

            assertThat(response.status()).isEqualTo("refunded");
            assertThat(booking.getPaymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
            verify(bookingRefundRepository).save(any());
        }

        // BKG-09-S02
        @Test
        void 그룹에_예약이_2개_이상이면_BOOKING_GROUP_REFUND_NOT_SUPPORTED() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(UUID.randomUUID(), customer);
            Booking booking = bookingOf(bookingId, customer, group);
            BookingItem item = itemOf(booking);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(), null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingRepository.countByBookingGroupId(group.getId())).thenReturn(2L);

            assertThatThrownBy(() -> service.refundBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_GROUP_REFUND_NOT_SUPPORTED);
        }

        // BKG-09-S03
        @Test
        void 이미_환불된_예약이면_BOOKING_ALREADY_REFUNDED() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentStatus", PaymentStatus.REFUNDED);
            BookingItem item = itemOf(booking);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(), null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));

            assertThatThrownBy(() -> service.refundBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_ALREADY_REFUNDED);
        }

        // BKG-09-S04
        @Test
        void 결제_확인_전이면_BOOKING_NOT_REFUNDABLE() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingItem item = itemOf(booking);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(), null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));

            assertThatThrownBy(() -> service.refundBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_REFUNDABLE);
        }

        // BKG-09-S05
        @Test
        void 환불_금액이_받은_금액을_넘으면_BOOKING_REFUND_EXCEEDS_PAID() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            BookingItem item = itemOf(booking);
            BookingPayment payment = paymentOf(booking, PaymentMethod.CARD, 20000);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 30000)), 0, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of(payment));

            assertThatThrownBy(() -> service.refundBooking(shopId, bookingId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_REFUND_EXCEEDS_PAID);
        }

        // BKG-09-S06
        @Test
        void 선결제_환불이_크레딧에_반영된다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            ReflectionTestUtils.setField(booking, "creditDelta", 5000);
            BookingItem item = itemOf(booking);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(), null, null);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());
            when(bookingRefundRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());

            service.refundBooking(shopId, bookingId, request, actorUserId);

            assertThat(customer.getCreditAmount()).isEqualTo(5000);
            assertThat(booking.getCreditDelta()).isEqualTo(0);
        }

        // BKG-09-S07
        @Test
        void 환불하면_회원권_사용분도_복구된다() {
            UUID bookingId = UUID.randomUUID();
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            ReflectionTestUtils.setField(booking, "paymentConfirmedAt", OffsetDateTime.now());
            ReflectionTestUtils.setField(booking, "membershipId", membershipId);
            ReflectionTestUtils.setField(booking, "membershipDelta", 10000);
            BookingItem item = itemOf(booking);
            BookingPayment payment = paymentOf(booking, PaymentMethod.CARD, 20000);
            CustomerMembership membership = membershipOf(customer, MembershipType.AMOUNT, 15000, null, null, OffsetDateTime.now().plusDays(30));
            ReflectionTestUtils.setField(membership, "id", membershipId);
            ReflectionTestUtils.setField(membership, "remainingAmount", 5000);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 20000)), 0, "환불");
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingItemRepository.findByBookingId(bookingId)).thenReturn(Optional.of(item));
            when(bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of(payment));
            when(bookingRefundRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of());
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            service.refundBooking(shopId, bookingId, request, actorUserId);

            assertThat(membership.getRemainingAmount()).isEqualTo(15000);
        }
    }

    @Nested
    class ListRefunds {

        // BKG-10-S01
        @Test
        void 환불_내역을_반환한다() {
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            Booking booking = bookingOf(bookingId, customer, null);
            BookingRefund refund = refundOf(booking, PaymentMethod.CARD, 20000);
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
            when(bookingRefundRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)).thenReturn(List.of(refund));

            var result = service.listRefunds(shopId, bookingId);

            assertThat(result).hasSize(1);
        }

        // BKG-10-S02
        @Test
        void 예약이_없으면_BOOKING_NOT_FOUND() {
            UUID bookingId = UUID.randomUUID();
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listRefunds(shopId, bookingId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }
    }

    @Nested
    class CreateBookingGroup {

        // BKGRP-01-S01
        @Test
        void 그룹_예약을_생성한다() {
            UUID customerId = UUID.randomUUID();
            UUID serviceId1 = UUID.randomUUID();
            UUID serviceId2 = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Service service1 = serviceOf(serviceId1, shop, 20000, 30);
            Service service2 = serviceOf(serviceId2, shop, 30000, 40);
            CreateBookingGroupRequest request = new CreateBookingGroupRequest(customerId, List.of(
                    new CreateBookingGroupVisitRequest(null, serviceId1, LocalDate.now(), LocalTime.of(10, 0), null, null),
                    new CreateBookingGroupVisitRequest(null, serviceId2, LocalDate.now(), LocalTime.of(11, 0), null, null)
            ));
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(serviceRepository.findById(serviceId1)).thenReturn(Optional.of(service1));
            when(serviceRepository.findById(serviceId2)).thenReturn(Optional.of(service2));

            BookingGroupResponse response = service.createBookingGroup(shopId, request, actorUserId);

            assertThat(response.bookings()).hasSize(2);
        }

        // BKGRP-01-S02
        @Test
        void 고객이_없으면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            CreateBookingGroupRequest request = new CreateBookingGroupRequest(customerId, List.of(
                    new CreateBookingGroupVisitRequest(null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, null)
            ));
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createBookingGroup(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // BKGRP-01-S03
        @Test
        void 고객이_다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CreateBookingGroupRequest request = new CreateBookingGroupRequest(customerId, List.of(
                    new CreateBookingGroupVisitRequest(null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, null)
            ));
            when(shopRepository.findById(otherShopId)).thenReturn(Optional.of(shop));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.createBookingGroup(otherShopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class ProcessGroupPayment {

        // BKGRP-02-S01
        @Test
        void 그룹_결제를_카드_한_줄로_처리한다() {
            UUID groupId = UUID.randomUUID();
            UUID bookingId1 = UUID.randomUUID();
            UUID bookingId2 = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            Booking booking1 = bookingOf(bookingId1, customer, group);
            ReflectionTestUtils.setField(booking1, "totalAmount", 20000);
            ReflectionTestUtils.setField(booking1, "unpaidAmount", 20000);
            Booking booking2 = bookingOf(bookingId2, customer, group);
            ReflectionTestUtils.setField(booking2, "totalAmount", 30000);
            ReflectionTestUtils.setField(booking2, "unpaidAmount", 30000);
            BookingItem item1 = itemOf(booking1);
            BookingItem item2 = itemOf(booking2);
            BookingGroupPayment savedPayment = groupPaymentOf(group, PaymentMethod.CARD, 50000);
            ProcessGroupPaymentRequest request = new ProcessGroupPaymentRequest(
                    List.of(
                            new GroupPaymentVisitRequest(bookingId1, 0, null, null, null),
                            new GroupPaymentVisitRequest(bookingId2, 0, null, null, null)
                    ),
                    List.of(new PaymentLineItemRequest("CARD", 50000)),
                    null, null, null, null, false
            );
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingRepository.findById(bookingId1)).thenReturn(Optional.of(booking1));
            when(bookingRepository.findById(bookingId2)).thenReturn(Optional.of(booking2));
            when(bookingItemRepository.findByBookingId(bookingId1)).thenReturn(Optional.of(item1));
            when(bookingItemRepository.findByBookingId(bookingId2)).thenReturn(Optional.of(item2));
            when(bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId))
                    .thenReturn(List.of(), List.of(savedPayment));

            BookingGroupResponse response = service.processGroupPayment(shopId, groupId, request, actorUserId);

            assertThat(response.bookings()).hasSize(2);
            assertThat(booking1.getPaidAmount()).isEqualTo(20000);
            assertThat(booking2.getPaidAmount()).isEqualTo(30000);
            assertThat(booking1.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
            assertThat(booking2.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
            assertThat(group.getReceiptNumber()).isNotNull();
        }

        // BKGRP-02-S02
        @Test
        void 그룹이_없으면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            ProcessGroupPaymentRequest request = new ProcessGroupPaymentRequest(
                    List.of(new GroupPaymentVisitRequest(UUID.randomUUID(), 0, null, null, null)),
                    List.of(), null, null, null, null, null
            );
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.processGroupPayment(shopId, groupId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKGRP-02-S03
        @Test
        void 다른_매장_소속이면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            ProcessGroupPaymentRequest request = new ProcessGroupPaymentRequest(
                    List.of(new GroupPaymentVisitRequest(UUID.randomUUID(), 0, null, null, null)),
                    List.of(), null, null, null, null, null
            );
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

            assertThatThrownBy(() -> service.processGroupPayment(otherShopId, groupId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKGRP-02-S04
        @Test
        void 그룹에_속하지_않은_예약이면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            UUID bookingId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            Booking booking = bookingOf(bookingId, customer, null);
            ProcessGroupPaymentRequest request = new ProcessGroupPaymentRequest(
                    List.of(new GroupPaymentVisitRequest(bookingId, 0, null, null, null)),
                    List.of(), null, null, null, null, null
            );
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

            assertThatThrownBy(() -> service.processGroupPayment(shopId, groupId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKGRP-02-S05
        @Test
        void 전체_삭제하면_미확정_상태로_돌아간다() {
            UUID groupId = UUID.randomUUID();
            UUID bookingId1 = UUID.randomUUID();
            UUID bookingId2 = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            group.assignReceiptNumber("20260101001");
            Booking booking1 = bookingOf(bookingId1, customer, group);
            ReflectionTestUtils.setField(booking1, "paymentConfirmedAt", OffsetDateTime.now());
            Booking booking2 = bookingOf(bookingId2, customer, group);
            ReflectionTestUtils.setField(booking2, "paymentConfirmedAt", OffsetDateTime.now());
            BookingItem item1 = itemOf(booking1);
            BookingItem item2 = itemOf(booking2);
            ProcessGroupPaymentRequest request = new ProcessGroupPaymentRequest(
                    List.of(
                            new GroupPaymentVisitRequest(bookingId1, null, null, null, null),
                            new GroupPaymentVisitRequest(bookingId2, null, null, null, null)
                    ),
                    List.of(), null, null, null, null, true
            );
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingRepository.findById(bookingId1)).thenReturn(Optional.of(booking1));
            when(bookingRepository.findById(bookingId2)).thenReturn(Optional.of(booking2));
            when(bookingItemRepository.findByBookingId(bookingId1)).thenReturn(Optional.of(item1));
            when(bookingItemRepository.findByBookingId(bookingId2)).thenReturn(Optional.of(item2));

            service.processGroupPayment(shopId, groupId, request, actorUserId);

            assertThat(booking1.getPaymentConfirmedAt()).isNull();
            assertThat(booking2.getPaymentConfirmedAt()).isNull();
            assertThat(group.getReceiptNumber()).isNull();
            verify(bookingGroupPaymentRepository).deleteByBookingGroupId(groupId);
        }
    }

    @Nested
    class ListGroupPayments {

        // BKGRP-03-S01
        @Test
        void 그룹_결제_내역을_반환한다() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            BookingGroupPayment payment = groupPaymentOf(group, PaymentMethod.CARD, 50000);
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId)).thenReturn(List.of(payment));

            var result = service.listGroupPayments(shopId, groupId);

            assertThat(result).hasSize(1);
        }

        // BKGRP-03-S02
        @Test
        void 그룹이_없으면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listGroupPayments(shopId, groupId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }
    }

    @Nested
    class UpdateGroupNote {

        // BKGRP-04-S01
        @Test
        void 메모를_수정한다() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

            BookingGroupNoteResponse response = service.updateGroupNote(shopId, groupId, "새 메모");

            assertThat(response.note()).isEqualTo("새 메모");
        }

        // BKGRP-04-S02
        @Test
        void 그룹이_없으면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateGroupNote(shopId, groupId, "메모"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKGRP-04-S03
        @Test
        void 다른_매장_소속이면_BOOKING_NOT_FOUND로_가린다() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

            assertThatThrownBy(() -> service.updateGroupNote(otherShopId, groupId, "메모"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }
    }

    @Nested
    class RefundBookingGroup {

        // BKGRP-05-S01
        @Test
        void 그룹_전체를_환불한다() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            Booking booking1 = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking1, "paymentConfirmedAt", OffsetDateTime.now());
            Booking booking2 = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking2, "paymentConfirmedAt", OffsetDateTime.now());
            BookingGroupPayment payment = groupPaymentOf(group, PaymentMethod.CARD, 50000);
            BookingItem item1 = itemOf(booking1);
            BookingItem item2 = itemOf(booking2);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 50000)), 0, "변심");
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingRepository.findByBookingGroupIdOrderByStartsAtAsc(groupId)).thenReturn(List.of(booking1, booking2));
            when(bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId)).thenReturn(List.of(payment));
            when(bookingItemRepository.findByBookingIdIn(any())).thenReturn(List.of(item1, item2));

            BookingGroupResponse response = service.refundBookingGroup(shopId, groupId, request, actorUserId);

            assertThat(booking1.getPaymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
            assertThat(booking2.getPaymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
            verify(bookingGroupRefundRepository).save(any());
        }

        // BKGRP-05-S02
        @Test
        void 그룹이_없으면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.refundBookingGroup(shopId, groupId, new ProcessRefundRequest(List.of(), null, null), actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKGRP-05-S03
        @Test
        void 이미_환불된_예약이_있으면_BOOKING_ALREADY_REFUNDED() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            Booking booking1 = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking1, "paymentConfirmedAt", OffsetDateTime.now());
            ReflectionTestUtils.setField(booking1, "paymentStatus", PaymentStatus.REFUNDED);
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingRepository.findByBookingGroupIdOrderByStartsAtAsc(groupId)).thenReturn(List.of(booking1));

            assertThatThrownBy(() -> service.refundBookingGroup(shopId, groupId, new ProcessRefundRequest(List.of(), null, null), actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_ALREADY_REFUNDED);
        }

        // BKGRP-05-S04
        @Test
        void 결제_확인_전_예약이_있으면_BOOKING_NOT_REFUNDABLE() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            Booking booking1 = bookingOf(UUID.randomUUID(), customer, group);
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingRepository.findByBookingGroupIdOrderByStartsAtAsc(groupId)).thenReturn(List.of(booking1));

            assertThatThrownBy(() -> service.refundBookingGroup(shopId, groupId, new ProcessRefundRequest(List.of(), null, null), actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_REFUNDABLE);
        }

        // BKGRP-05-S05
        @Test
        void 환불_금액이_받은_금액을_넘으면_BOOKING_REFUND_EXCEEDS_PAID() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            Booking booking1 = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking1, "paymentConfirmedAt", OffsetDateTime.now());
            BookingGroupPayment payment = groupPaymentOf(group, PaymentMethod.CARD, 20000);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 30000)), 0, null);
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingRepository.findByBookingGroupIdOrderByStartsAtAsc(groupId)).thenReturn(List.of(booking1));
            when(bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId)).thenReturn(List.of(payment));

            assertThatThrownBy(() -> service.refundBookingGroup(shopId, groupId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_REFUND_EXCEEDS_PAID);
        }

        // BKGRP-05-S06
        @Test
        void 그룹_환불하면_회원권_사용분도_복구된다() {
            UUID groupId = UUID.randomUUID();
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            Booking booking1 = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking1, "paymentConfirmedAt", OffsetDateTime.now());
            ReflectionTestUtils.setField(booking1, "membershipId", membershipId);
            ReflectionTestUtils.setField(booking1, "membershipDelta", 10000);
            Booking booking2 = bookingOf(UUID.randomUUID(), customer, group);
            ReflectionTestUtils.setField(booking2, "paymentConfirmedAt", OffsetDateTime.now());
            BookingGroupPayment payment = groupPaymentOf(group, PaymentMethod.CARD, 50000);
            BookingItem item1 = itemOf(booking1);
            BookingItem item2 = itemOf(booking2);
            CustomerMembership membership = membershipOf(customer, MembershipType.AMOUNT, 15000, null, null, OffsetDateTime.now().plusDays(30));
            ReflectionTestUtils.setField(membership, "id", membershipId);
            ReflectionTestUtils.setField(membership, "remainingAmount", 5000);
            ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 50000)), 0, "변심");
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingRepository.findByBookingGroupIdOrderByStartsAtAsc(groupId)).thenReturn(List.of(booking1, booking2));
            when(bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId)).thenReturn(List.of(payment));
            when(bookingItemRepository.findByBookingIdIn(any())).thenReturn(List.of(item1, item2));
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            service.refundBookingGroup(shopId, groupId, request, actorUserId);

            assertThat(membership.getRemainingAmount()).isEqualTo(15000);
        }
    }

    @Nested
    class ListGroupRefunds {

        // BKGRP-06-S01
        @Test
        void 그룹_환불_내역을_반환한다() {
            UUID groupId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            BookingGroup group = groupOf(groupId, customer);
            BookingGroupRefund refund = groupRefundOf(group, PaymentMethod.CARD, 50000);
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingGroupRefundRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId)).thenReturn(List.of(refund));

            var result = service.listGroupRefunds(shopId, groupId);

            assertThat(result).hasSize(1);
        }

        // BKGRP-06-S02
        @Test
        void 그룹이_없으면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listGroupRefunds(shopId, groupId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }
    }
}
