package com.olivelover.vela.domain.booking.service;

import com.olivelover.vela.domain.booking.dto.BookingGroupNoteResponse;
import com.olivelover.vela.domain.booking.dto.BookingGroupResponse;
import com.olivelover.vela.domain.booking.dto.BookingResponse;
import com.olivelover.vela.domain.booking.dto.CreateBookingGroupRequest;
import com.olivelover.vela.domain.booking.dto.CreateBookingGroupVisitRequest;
import com.olivelover.vela.domain.booking.dto.CreateBookingRequest;
import com.olivelover.vela.domain.booking.dto.GroupPaymentVisitRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemResponse;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemUpdateRequest;
import com.olivelover.vela.domain.booking.dto.ProcessGroupPaymentRequest;
import com.olivelover.vela.domain.booking.dto.ProcessPaymentRequest;
import com.olivelover.vela.domain.booking.dto.UpdateBookingRequest;
import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingGroup;
import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPayment;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.booking.entity.PaymentStatus;
import com.olivelover.vela.domain.booking.repository.BookingGroupPaymentRepository;
import com.olivelover.vela.domain.booking.repository.BookingGroupRepository;
import com.olivelover.vela.domain.booking.repository.BookingItemRepository;
import com.olivelover.vela.domain.booking.repository.BookingPaymentRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.customer.entity.CreditTransaction;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CreditTransactionRepository;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import com.olivelover.vela.domain.membership.entity.MembershipTransaction;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.repository.CustomerMembershipRepository;
import com.olivelover.vela.domain.membership.repository.MembershipTransactionRepository;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
import com.olivelover.vela.domain.subscription.entity.SubscriptionTransaction;
import com.olivelover.vela.domain.subscription.repository.CustomerSubscriptionItemRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionTransactionRepository;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Transactional
public class BookingService {

    private static final List<BookingStatus> OVERLAP_EXCLUDED_STATUSES =
            List.of(BookingStatus.CANCELLED, BookingStatus.NO_SHOW);

    private final BookingRepository bookingRepository;
    private final BookingGroupRepository bookingGroupRepository;
    private final BookingItemRepository bookingItemRepository;
    private final BookingPaymentRepository bookingPaymentRepository;
    private final BookingGroupPaymentRepository bookingGroupPaymentRepository;
    private final ShopRepository shopRepository;
    private final CustomerRepository customerRepository;
    private final CreditTransactionRepository creditTransactionRepository;
    private final CustomerMembershipRepository customerMembershipRepository;
    private final MembershipTransactionRepository membershipTransactionRepository;
    private final CustomerSubscriptionItemRepository customerSubscriptionItemRepository;
    private final SubscriptionTransactionRepository subscriptionTransactionRepository;
    private final ServiceRepository serviceRepository;
    private final ShopUserRepository shopUserRepository;

    public BookingResponse createBooking(UUID shopId, CreateBookingRequest request, UUID actorUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findByUserId(actorUserId).orElse(null);

        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        BookingCreationResult created = createSingleBooking(shopId, shop, customer, request.serviceId(),
                request.shopUserId(), request.date(), request.startTime(), request.note(), actor, null);
        recalculateUnpaidStats(customer);

        return BookingResponse.from(created.booking(), created.item(), customer, created.booking().getShopUser());
    }

    // 한 고객이 한 번 방문해서 시간/서비스/담당자가 각각 다른 여러 건을 한 번에 예약할 때 씀(2026-10-07)
    // — "그룹 결제" 화면에서 한 번에 수납하기 위해 BookingGroup으로 묶음
    public BookingGroupResponse createBookingGroup(UUID shopId, CreateBookingGroupRequest request, UUID actorUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findByUserId(actorUserId).orElse(null);

        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        BookingGroup group = BookingGroup.builder()
                .shop(shop)
                .customer(customer)
                .createdBy(actor)
                .build();
        bookingGroupRepository.save(group);

        List<BookingResponse> responses = new ArrayList<>();
        for (CreateBookingGroupVisitRequest visit : request.visits()) {
            BookingCreationResult created = createSingleBooking(shopId, shop, customer, visit.serviceId(),
                    visit.shopUserId(), visit.date(), visit.startTime(), visit.note(), actor, group);
            responses.add(BookingResponse.from(created.booking(), created.item(), customer, created.booking().getShopUser()));
        }
        recalculateUnpaidStats(customer);

        return new BookingGroupResponse(group.getId(), responses, List.of());
    }

    // 서비스별 메모 대신 방문(그룹) 전체에 메모 하나만 남기는 용도 — 결제/금액 로직과 완전히
    // 분리된 단순 업데이트(2026-10-08)
    public BookingGroupNoteResponse updateGroupNote(UUID shopId, UUID groupId, String note) {
        BookingGroup group = bookingGroupRepository.findById(groupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!group.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        group.updateNote(note);
        return new BookingGroupNoteResponse(group.getId(), group.getNote());
    }

    private record BookingCreationResult(Booking booking, BookingItem item) {
    }

    // 예약 하나(서비스 1건) 생성의 공통 로직 — 단건 생성(createBooking)과 그룹 생성(createBookingGroup)
    // 양쪽에서 재사용. group이 null이면 기존 단건 예약과 완전히 동일하게 동작
    private BookingCreationResult createSingleBooking(UUID shopId, Shop shop, Customer customer, UUID serviceId,
                                                        UUID shopUserId, LocalDate date, LocalTime startTime,
                                                        String note, ShopUser actor, BookingGroup group) {
        Service service = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SERVICE_NOT_FOUND));
        if (!service.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.SERVICE_NOT_FOUND);
        }

        ShopUser shopUser = null;
        if (shopUserId != null) {
            shopUser = shopUserRepository.findById(shopUserId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));
            if (!shopUser.getShop().getId().equals(shopId)) {
                throw new BusinessException(ErrorCode.STAFF_NOT_FOUND);
            }
        }

        OffsetDateTime startsAt = toOffsetDateTime(date.atTime(startTime));
        OffsetDateTime endsAt = startsAt.plusMinutes(service.getDurationMinutes());

        if (shopUser != null) {
            Optional<Booking> conflict = bookingRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    shopUser.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt
            );
            if (conflict.isPresent()) {
                throw conflictException(shopUser, conflict.get());
            }
        }

        Optional<Booking> customerConflict = bookingRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                customer.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt
        );
        if (customerConflict.isPresent()) {
            throw customerConflictException(customer, customerConflict.get());
        }

        Booking booking = Booking.builder()
                .shop(shop)
                .customer(customer)
                .shopUser(shopUser)
                .startsAt(startsAt)
                .endsAt(endsAt)
                .totalAmount(service.getPrice())
                .note(note)
                .createdBy(actor)
                .bookingGroup(group)
                .build();
        bookingRepository.save(booking);

        BookingItem item = BookingItem.builder()
                .booking(booking)
                .service(service)
                .name(service.getName())
                .priceAtBooking(service.getPrice())
                .durationMinutes(service.getDurationMinutes())
                .build();
        bookingItemRepository.save(item);

        return new BookingCreationResult(booking, item);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> listBookings(UUID shopId, LocalDate from, LocalDate to) {
        OffsetDateTime rangeStart = toOffsetDateTime(from.atStartOfDay());
        OffsetDateTime rangeEnd = toOffsetDateTime(to.plusDays(1).atStartOfDay());

        List<Booking> bookings = bookingRepository.findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, rangeStart, rangeEnd);
        if (bookings.isEmpty()) {
            return List.of();
        }

        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        Map<UUID, BookingItem> itemByBookingId = bookingItemRepository.findByBookingIdIn(bookingIds).stream()
                .collect(Collectors.toMap(bi -> bi.getBooking().getId(), bi -> bi));

        return bookings.stream()
                .map(b -> {
                    BookingItem item = itemByBookingId.get(b.getId());
                    return BookingResponse.from(b, item, b.getCustomer(), b.getShopUser());
                })
                .toList();
    }

    // "예약 이력" 페이지(매장 전체)에서 씀 — 회원권/구독 현황(GET /memberships, GET /subscriptions)과
    // 같은 패턴으로 날짜 범위 없이 전부 내려주고 프론트에서 검색/필터/페이지네이션 처리
    @Transactional(readOnly = true)
    public List<BookingResponse> listAllForShop(UUID shopId) {
        List<Booking> bookings = bookingRepository.findByShopIdOrderByStartsAtDesc(shopId);
        if (bookings.isEmpty()) {
            return List.of();
        }

        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        Map<UUID, BookingItem> itemByBookingId = bookingItemRepository.findByBookingIdIn(bookingIds).stream()
                .collect(Collectors.toMap(bi -> bi.getBooking().getId(), bi -> bi));

        return bookings.stream()
                .map(b -> {
                    BookingItem item = itemByBookingId.get(b.getId());
                    return BookingResponse.from(b, item, b.getCustomer(), b.getShopUser());
                })
                .toList();
    }

    // "수납 이력" 페이지용 — 결제 확인을 한 번이라도 누른 예약만, 결제 처리 시점 최근순. 결제수단
    // 내역(payments)도 같이 보여줘야 해서 listAllForShop과 달리 BookingPayment도 배치 조회함
    @Transactional(readOnly = true)
    public List<BookingResponse> listPaymentHistoryForShop(UUID shopId) {
        List<Booking> bookings = bookingRepository.findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId);
        if (bookings.isEmpty()) {
            return List.of();
        }

        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        Map<UUID, BookingItem> itemByBookingId = bookingItemRepository.findByBookingIdIn(bookingIds).stream()
                .collect(Collectors.toMap(bi -> bi.getBooking().getId(), bi -> bi));

        // 그룹에 속한 예약은 서비스별로 쪼개지 않고 한 줄로 합쳐서 보여줌(2026-10-09) — 그룹이
        // 아닌 예약은 기존처럼 한 줄씩 그대로
        Map<UUID, List<Booking>> groupedByGroupId = bookings.stream()
                .filter(b -> b.getBookingGroup() != null)
                .collect(Collectors.groupingBy(b -> b.getBookingGroup().getId()));
        List<Booking> ungrouped = bookings.stream().filter(b -> b.getBookingGroup() == null).toList();

        Map<UUID, List<BookingPayment>> paymentsByBookingId = ungrouped.isEmpty()
                ? Map.of()
                : bookingPaymentRepository.findByBookingIdInOrderByCreatedAtAsc(ungrouped.stream().map(Booking::getId).toList()).stream()
                        .collect(Collectors.groupingBy(p -> p.getBooking().getId()));

        List<BookingResponse> responses = new ArrayList<>();
        for (Booking b : ungrouped) {
            BookingItem item = itemByBookingId.get(b.getId());
            List<BookingPayment> payments = paymentsByBookingId.getOrDefault(b.getId(), List.of());
            responses.add(BookingResponse.from(b, item, b.getCustomer(), b.getShopUser(), payments));
        }
        for (Map.Entry<UUID, List<Booking>> entry : groupedByGroupId.entrySet()) {
            List<Booking> groupBookings = entry.getValue().stream()
                    .sorted(Comparator.comparing(Booking::getStartsAt))
                    .toList();
            List<BookingGroupPayment> groupPayments = bookingGroupPaymentRepository
                    .findByBookingGroupIdOrderByCreatedAtAsc(entry.getKey());
            responses.add(BookingResponse.fromGroup(groupBookings, itemByBookingId, groupPayments));
        }

        // 개별/그룹 섞여도 결제 처리 시각 최근순 유지(그룹은 결제 시각 중 가장 늦은 값으로 정렬 기준 삼음)
        responses.sort(Comparator.comparing(
                (BookingResponse r) -> r.paidAt() != null ? r.paidAt() : OffsetDateTime.MIN
        ).reversed());
        return responses;
    }

    // 고객 상세/수납 화면에서 이 고객의 예약 이력을 조회할 때 씀 (미수금 수납 대상 찾기 등)
    @Transactional(readOnly = true)
    public List<BookingResponse> listBookingsByCustomer(UUID shopId, UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        List<Booking> bookings = bookingRepository.findByCustomerIdOrderByStartsAtDesc(customerId);
        if (bookings.isEmpty()) {
            return List.of();
        }

        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        Map<UUID, BookingItem> itemByBookingId = bookingItemRepository.findByBookingIdIn(bookingIds).stream()
                .collect(Collectors.toMap(bi -> bi.getBooking().getId(), bi -> bi));

        return bookings.stream()
                .map(b -> {
                    BookingItem item = itemByBookingId.get(b.getId());
                    return BookingResponse.from(b, item, customer, b.getShopUser());
                })
                .toList();
    }

    public BookingResponse updateBooking(UUID shopId, UUID bookingId, UpdateBookingRequest request, UUID actorUserId) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        BookingItem item = bookingItemRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        ShopUser actor = shopUserRepository.findByUserId(actorUserId).orElse(null);

        Service service = serviceRepository.findById(request.serviceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.SERVICE_NOT_FOUND));
        if (!service.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.SERVICE_NOT_FOUND);
        }

        ShopUser shopUser = null;
        if (request.shopUserId() != null) {
            shopUser = shopUserRepository.findById(request.shopUserId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));
            if (!shopUser.getShop().getId().equals(shopId)) {
                throw new BusinessException(ErrorCode.STAFF_NOT_FOUND);
            }
        }

        OffsetDateTime startsAt = toOffsetDateTime(request.date().atTime(request.startTime()));
        OffsetDateTime endsAt = startsAt.plusMinutes(service.getDurationMinutes());

        if (shopUser != null) {
            Optional<Booking> conflict = bookingRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                    shopUser.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt, bookingId
            );
            if (conflict.isPresent()) {
                throw conflictException(shopUser, conflict.get());
            }
        }

        Optional<Booking> customerConflict = bookingRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                booking.getCustomer().getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt, bookingId
        );
        if (customerConflict.isPresent()) {
            throw customerConflictException(booking.getCustomer(), customerConflict.get());
        }

        int totalAmount = request.totalAmount();
        int paidAmount = request.paidAmount();
        int billedAmount = Math.max(totalAmount - booking.getDiscountAmount(), 0);
        BookingStatus previousStatus = booking.getStatus();
        BookingStatus status = toBookingStatus(request.status());
        // 이 일반 수정 경로(날짜/담당자/메모 등)는 회원권·구독·선결제 차감을 건드리지 않으므로,
        // 결제 상태를 다시 계산할 때도 실결제(paidAmount)뿐 아니라 이미 적용돼 있던 차감분까지
        // 합쳐서 판단해야 함 — 안 그러면 회원권/구독/크레딧만으로 전액 커버된(paidAmount=0)
        // 완납 예약을 메모만 고쳐도 미수금으로 잘못 떨어짐(processPayment()의 effectiveCovered와 동일 규칙)
        int effectiveCovered = paidAmount + Math.max(booking.getCreditDelta(), 0)
                + Math.max(booking.getMembershipDelta(), 0) + Math.max(booking.getSubscriptionDelta(), 0);
        PaymentStatus paymentStatus = toPaymentStatus(status, billedAmount, effectiveCovered);

        booking.update(shopUser, startsAt, endsAt, status, paymentStatus, totalAmount, paidAmount, request.note(), actor);
        item.update(service, service.getName(), service.getPrice(), service.getDurationMinutes());
        adjustCustomerStatusCounters(booking.getCustomer(), previousStatus, status);
        recalculateUnpaidStats(booking.getCustomer());

        return BookingResponse.from(booking, item, booking.getCustomer(), shopUser);
    }

    // 카드/현금 등으로 나눠 결제한 내역을 추가하고 총 결제액을 다시 계산 (일정/담당자/예약상태는 건드리지 않음)
    public BookingResponse processPayment(UUID shopId, UUID bookingId, ProcessPaymentRequest request, UUID actorUserId) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        BookingItem item = bookingItemRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        ShopUser actor = shopUserRepository.findByUserId(actorUserId).orElse(null);

        // 저장돼 있던 결제 내역의 삭제/수정을 먼저 반영 (같은 예약의 내역만 허용)
        List<UUID> deletedIds = request.deletedPaymentIds() != null ? request.deletedPaymentIds() : List.of();
        for (UUID paymentId : deletedIds) {
            BookingPayment payment = bookingPaymentRepository.findByIdAndBookingId(paymentId, bookingId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
            bookingPaymentRepository.delete(payment);
        }
        List<PaymentLineItemUpdateRequest> updates = request.updatedPayments() != null ? request.updatedPayments() : List.of();
        for (PaymentLineItemUpdateRequest update : updates) {
            if (deletedIds.contains(update.paymentId())) continue;
            BookingPayment payment = bookingPaymentRepository.findByIdAndBookingId(update.paymentId(), bookingId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
            payment.update(toPaymentMethod(update.method()), update.amount());
        }

        List<PaymentLineItemRequest> lineItems = request.payments() != null ? request.payments() : List.of();
        for (PaymentLineItemRequest line : lineItems) {
            BookingPayment payment = BookingPayment.builder()
                    .booking(booking)
                    .method(toPaymentMethod(line.method()))
                    .amount(line.amount())
                    .build();
            bookingPaymentRepository.save(payment);
        }

        List<BookingPayment> payments = bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId);
        int totalAmount = request.totalAmount();
        int discountAmount = request.discountAmount() != null ? request.discountAmount() : 0;
        int billedAmount = Math.max(totalAmount - discountAmount, 0);
        int realPaidAmount = payments.stream().mapToInt(BookingPayment::getAmount).sum();
        boolean wasConfirmed = booking.getPaymentConfirmedAt() != null;

        // 프론트가 '결제 삭제' 버튼을 눌렀을 때만 true로 보냄 — 결제 내역 한 줄만 지우고
        // '결제 확인'을 누르는 일반적인 경우(그래도 결제 확인은 확인이니 미수금으로 남아야 함)와
        // 구분하기 위해, "남은 결제가 없으면 리셋"처럼 추측하지 않고 이 플래그만 믿음
        boolean isFullReset = Boolean.TRUE.equals(request.resetConfirmation());

        // 크레딧 계산: 이 예약이 전에 끼쳤던 영향(creditDelta)을 먼저 고객 잔액에 되돌린 뒤
        // 다시 계산 — 그래야 같은 예약을 여러 번 수정해도 잔액이 안 어긋남
        Customer customer = booking.getCustomer();
        int creditBefore = customer.getCreditAmount();
        customer.adjustCredit(-booking.getCreditDelta());

        // 리버스 전에 "이전에 뭘 쓰고 있었는지" 먼저 캡처 — 재적용 때 똑같은 걸 그대로 유지하는
        // 거면(새로 고른 게 아니면) 그 사이 만료됐거나 다른 예약이 소진시켰어도 막으면 안 됨
        // (이미 과거에 정당하게 썼던 소비를 재확인하는 것뿐이라, 리버스+재적용으로 수치는 항상
        // 제자리로 돌아옴 — 결제 모달에서 멤버십/메모 등 무관한 걸 고치려다 "만료돼서 수정 자체가
        // 안 되는" 상황을 막기 위함)
        UUID previousMembershipId = booking.getMembershipId();
        UUID previousSubscriptionItemId = booking.getSubscriptionItemId();

        // 회원권도 같은 패턴: 이 예약이 전에 사용했던 회원권 반영분을 먼저 되돌림
        reverseMembershipUsage(booking);
        // 구독도 같은 패턴
        reverseSubscriptionUsage(booking);

        int remainingDue = Math.max(billedAmount - realPaidAmount, 0);
        MembershipUsageResult membershipUsage = isFullReset
                ? MembershipUsageResult.NONE
                : applyMembershipUsage(customer, booking, item, request.useMembershipId(), previousMembershipId, remainingDue);

        int remainingDueAfterMembership = Math.max(remainingDue - membershipUsage.amountCovered(), 0);
        SubscriptionUsageResult subscriptionUsage = isFullReset
                ? SubscriptionUsageResult.NONE
                : applySubscriptionUsage(customer, booking, item, request.useSubscriptionItemId(), previousSubscriptionItemId, remainingDueAfterMembership);

        int requestedApply = (!isFullReset && request.applyCreditAmount() != null) ? Math.max(request.applyCreditAmount(), 0) : 0;
        int remainingDueAfterSubscription = Math.max(remainingDueAfterMembership - subscriptionUsage.amountCovered(), 0);
        int appliedCredit = Math.min(requestedApply, Math.min(customer.getCreditAmount(), remainingDueAfterSubscription));
        // 크레딧을 다 써도 못 채우는 remainingDue는 없게 clamp해놔서, 실결제만으로 이미 청구액을
        // 넘긴 경우(원래도 있던 초과결제 케이스)에만 여기서 초과분이 생김
        int excess = isFullReset ? 0 : Math.max(realPaidAmount - billedAmount, 0);
        int creditDelta = appliedCredit - excess;
        customer.adjustCredit(-creditDelta);
        logCreditChange(customer, booking, creditBefore,
                isFullReset ? "결제 삭제로 선결제 잔액 반영분 되돌림" : null);

        int effectiveCovered = realPaidAmount + appliedCredit + membershipUsage.amountCovered() + subscriptionUsage.amountCovered();
        PaymentStatus paymentStatus = toPaymentStatus(booking.getStatus(), billedAmount, effectiveCovered);

        if (isFullReset) {
            booking.resetPaymentConfirmation(totalAmount, discountAmount, realPaidAmount, paymentStatus, request.note(), actor);
        } else {
            booking.processPayment(totalAmount, discountAmount, realPaidAmount, creditDelta,
                    membershipUsage.membershipId(), membershipUsage.amountCovered(),
                    subscriptionUsage.subscriptionItemId(), subscriptionUsage.amountCovered(), paymentStatus, request.note(), actor);
        }
        adjustVisitCounter(customer, wasConfirmed, booking.getPaymentConfirmedAt() != null);
        recalculateUnpaidStats(customer);

        return BookingResponse.from(booking, item, booking.getCustomer(), booking.getShopUser(), payments);
    }

    // 그룹(한 방문·여러 서비스)에 속한 예약들을 한 번에 결제 — 할인/회원권/구독 차감은 기존 로직
    // 그대로 예약 하나하나에 적용하고, 카드/현금/계좌이체/선결제처럼 "어느 서비스 돈인지 안 가리는"
    // 결제수단만 예약 순서대로 워터폴(waterfall) 방식으로 남은 청구액에 채워 넣음(2026-10-07)
    public BookingGroupResponse processGroupPayment(UUID shopId, UUID groupId, ProcessGroupPaymentRequest request, UUID actorUserId) {
        BookingGroup group = bookingGroupRepository.findById(groupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!group.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        ShopUser actor = shopUserRepository.findByUserId(actorUserId).orElse(null);
        Customer customer = group.getCustomer();

        List<GroupPaymentVisitRequest> visitRequests = request.perBooking();
        int n = visitRequests.size();
        List<Booking> bookings = new ArrayList<>(n);
        List<BookingItem> items = new ArrayList<>(n);
        for (GroupPaymentVisitRequest v : visitRequests) {
            Booking booking = findOwnedBooking(shopId, v.bookingId());
            if (booking.getBookingGroup() == null || !booking.getBookingGroup().getId().equals(groupId)) {
                throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
            }
            BookingItem item = bookingItemRepository.findByBookingId(booking.getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
            bookings.add(booking);
            items.add(item);
        }

        boolean isFullReset = Boolean.TRUE.equals(request.resetConfirmation());

        // 이 그룹이 전에 썼던 회원권/구독/크레딧 반영분을 전부 되돌림 — 단건 결제와 같은
        // idempotent reverse-then-reapply 패턴. 그룹 레벨 초과분(group.creditDelta)도 같이 되돌림
        int creditBefore = customer.getCreditAmount();
        customer.adjustCredit(-group.getCreditDelta());
        for (Booking booking : bookings) {
            customer.adjustCredit(-booking.getCreditDelta());
            reverseMembershipUsage(booking);
            reverseSubscriptionUsage(booking);
        }

        if (isFullReset) {
            List<BookingResponse> responses = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                Booking booking = bookings.get(i);
                Integer requestedDiscount = visitRequests.get(i).discountAmount();
                int discountAmount = requestedDiscount != null ? requestedDiscount : booking.getDiscountAmount();
                boolean wasConfirmed = booking.getPaymentConfirmedAt() != null;
                booking.resetPaymentConfirmation(booking.getTotalAmount(), discountAmount, 0, PaymentStatus.UNPAID, request.note(), actor);
                adjustVisitCounter(customer, wasConfirmed, false);
                responses.add(BookingResponse.from(booking, items.get(i), customer, booking.getShopUser(), List.of()));
            }
            bookingGroupPaymentRepository.deleteByBookingGroupId(groupId);
            group.updateCreditDelta(0);
            logCreditChange(customer, null, creditBefore, "그룹 결제 삭제로 선결제 잔액 반영분 되돌림");
            recalculateUnpaidStats(customer);
            return new BookingGroupResponse(group.getId(), responses, List.of());
        }

        // 그룹 레벨에 저장돼 있던 결제 내역의 삭제/수정을 먼저 반영 — 단건 processPayment와 동일한
        // 패턴인데 대상이 예약(Booking)이 아니라 그룹(BookingGroup) 자신의 결제 내역임
        List<UUID> deletedIds = request.deletedPaymentIds() != null ? request.deletedPaymentIds() : List.of();
        for (UUID paymentId : deletedIds) {
            BookingGroupPayment payment = bookingGroupPaymentRepository.findByIdAndBookingGroupId(paymentId, groupId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
            bookingGroupPaymentRepository.delete(payment);
        }
        List<PaymentLineItemUpdateRequest> updates = request.updatedPayments() != null ? request.updatedPayments() : List.of();
        for (PaymentLineItemUpdateRequest update : updates) {
            if (deletedIds.contains(update.paymentId())) continue;
            BookingGroupPayment payment = bookingGroupPaymentRepository.findByIdAndBookingGroupId(update.paymentId(), groupId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND));
            payment.update(toPaymentMethod(update.method()), update.amount());
        }

        // 예약별 할인 적용 후 청구액(billedAmount)부터 구함(회원권/구독 적용 전)
        int[] discountAmounts = new int[n];
        int[] billedAmounts = new int[n];
        for (int i = 0; i < n; i++) {
            Booking booking = bookings.get(i);
            GroupPaymentVisitRequest v = visitRequests.get(i);
            int discountAmount = v.discountAmount() != null ? v.discountAmount() : 0;
            discountAmounts[i] = discountAmount;
            billedAmounts[i] = Math.max(booking.getTotalAmount() - discountAmount, 0);
        }

        // 예약별로 회원권/구독 차감(기존 로직 그대로, 서비스 매칭 등 검증 전부 유지) — 이미 받은
        // 카드/현금 금액과는 무관하게 서비스 원래 청구액(billedAmount) 기준으로 먼저 계산해야 함.
        // "이 예약이 그룹 결제수단 중 얼마를 이미 받았는지"는 예약 순서대로 나눈 추정치일 뿐이라,
        // 그 추정치로 회원권/구독 한도부터 깎으면 "이미 카드로 다 받은 걸로 계산된" 예약엔 나중에
        // 회원권/구독을 추가로 못 쓰게 되는 모순이 생김(재수정 시 회원권/구독 금액이 0으로 막히는 버그)
        int[] remainingDue = new int[n];
        MembershipUsageResult[] membershipResults = new MembershipUsageResult[n];
        SubscriptionUsageResult[] subscriptionResults = new SubscriptionUsageResult[n];

        for (int i = 0; i < n; i++) {
            Booking booking = bookings.get(i);
            BookingItem item = items.get(i);
            GroupPaymentVisitRequest v = visitRequests.get(i);

            UUID previousMembershipId = booking.getMembershipId();
            UUID previousSubscriptionItemId = booking.getSubscriptionItemId();

            MembershipUsageResult membershipUsage = applyMembershipUsage(customer, booking, item,
                    v.useMembershipId(), previousMembershipId, billedAmounts[i]);
            int dueAfterMembership = Math.max(billedAmounts[i] - membershipUsage.amountCovered(), 0);

            SubscriptionUsageResult subscriptionUsage = applySubscriptionUsage(customer, booking, item,
                    v.useSubscriptionItemId(), previousSubscriptionItemId, dueAfterMembership);
            int dueAfterSubscription = Math.max(dueAfterMembership - subscriptionUsage.amountCovered(), 0);

            membershipResults[i] = membershipUsage;
            subscriptionResults[i] = subscriptionUsage;
            remainingDue[i] = dueAfterSubscription;
        }

        // 그룹에 이미 저장돼 있던 결제줄 합계 + 이번에 새로 받은 결제줄을, 회원권/구독 차감까지
        // 끝낸 remainingDue[]에 예약 순서대로 하나의 연속된 워터폴로 채움(기존 금액을 먼저 채우고
        // 새 줄이 포인터를 이어받아 그 뒤를 채움 — 같은 몫을 두 번 채우지 않음). 예약 자신의
        // paidAmount 캐시를 그냥 믿지 않는 이유: 방금 이 호출에서 그룹 결제줄 자체를 고쳤을 수
        // 있어서 다시 분배해야 정확함(기존 단건/그룹 로직의 "기존 결제 합계부터 구하고 시작" 패턴과 동일)
        int groupExistingPaidTotal = bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId).stream()
                .mapToInt(BookingGroupPayment::getAmount).sum();
        int[] existingPaidAmounts = new int[n];
        int[] newlyPaid = new int[n];
        int ptr = 0;
        int groupExcess = 0;
        {
            int left = groupExistingPaidTotal;
            while (left > 0) {
                while (ptr < n && remainingDue[ptr] <= 0) ptr++;
                if (ptr >= n) {
                    groupExcess += left;
                    break;
                }
                int take = Math.min(left, remainingDue[ptr]);
                existingPaidAmounts[ptr] += take;
                remainingDue[ptr] -= take;
                left -= take;
            }
        }

        // 그룹 전체 합계에 대한 카드/현금/계좌이체 — 예약별로 쪼개지 않고 그룹(BookingGroup)
        // 자신의 결제 내역으로 그대로 저장(한 줄 입력하면 한 줄만 생김). 각 예약이 실제로 얼마나
        // 커버됐는지는 위 워터폴 포인터를 이어받아서 계산(저장 자체는 안 쪼갬)
        List<PaymentLineItemRequest> lines = request.payments() != null ? request.payments() : List.of();
        for (PaymentLineItemRequest line : lines) {
            bookingGroupPaymentRepository.save(BookingGroupPayment.builder()
                    .bookingGroup(group)
                    .method(toPaymentMethod(line.method()))
                    .amount(line.amount())
                    .build());

            int left = line.amount();
            while (left > 0) {
                while (ptr < n && remainingDue[ptr] <= 0) ptr++;
                if (ptr >= n) {
                    groupExcess += left;
                    break;
                }
                int take = Math.min(left, remainingDue[ptr]);
                newlyPaid[ptr] += take;
                remainingDue[ptr] -= take;
                left -= take;
            }
        }

        // 선결제(크레딧) 차감도 같은 워터풀 방식 — 고객 지갑은 한 번만 깎음
        int requestedCredit = request.applyCreditAmount() != null ? Math.max(request.applyCreditAmount(), 0) : 0;
        int groupRemainingAfterLines = 0;
        for (int due : remainingDue) groupRemainingAfterLines += due;
        int appliedCreditTotal = Math.min(requestedCredit, Math.min(customer.getCreditAmount(), groupRemainingAfterLines));
        int[] creditPerBooking = new int[n];
        int creditPtr = 0;
        int leftCredit = appliedCreditTotal;
        while (leftCredit > 0 && creditPtr < n) {
            while (creditPtr < n && remainingDue[creditPtr] <= 0) creditPtr++;
            if (creditPtr >= n) break;
            int take = Math.min(leftCredit, remainingDue[creditPtr]);
            creditPerBooking[creditPtr] += take;
            remainingDue[creditPtr] -= take;
            leftCredit -= take;
        }

        // 그룹 레벨 초과분(실결제가 그룹 전체 청구액보다 많이 들어온 경우)만 고객 크레딧으로 적립 —
        // 특정 예약 하나의 몫이 아니라 group.creditDelta에 보관(재수정 시 되돌리기 위함)
        int netGroupCreditDelta = appliedCreditTotal - groupExcess;
        customer.adjustCredit(-netGroupCreditDelta);
        group.updateCreditDelta(netGroupCreditDelta);

        List<BookingResponse> responses = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Booking booking = bookings.get(i);
            BookingItem item = items.get(i);
            int finalPaid = existingPaidAmounts[i] + newlyPaid[i];
            int effectiveCovered = finalPaid + creditPerBooking[i]
                    + membershipResults[i].amountCovered() + subscriptionResults[i].amountCovered();
            boolean wasConfirmed = booking.getPaymentConfirmedAt() != null;
            PaymentStatus paymentStatus = toPaymentStatus(booking.getStatus(), billedAmounts[i], effectiveCovered);

            booking.processPayment(booking.getTotalAmount(), discountAmounts[i], finalPaid, creditPerBooking[i],
                    membershipResults[i].membershipId(), membershipResults[i].amountCovered(),
                    subscriptionResults[i].subscriptionItemId(), subscriptionResults[i].amountCovered(),
                    paymentStatus, visitRequests.get(i).note(), actor);
            adjustVisitCounter(customer, wasConfirmed, booking.getPaymentConfirmedAt() != null);

            responses.add(BookingResponse.from(booking, item, customer, booking.getShopUser(), List.of()));
        }

        logCreditChange(customer, null, creditBefore, null);
        recalculateUnpaidStats(customer);

        List<PaymentLineItemResponse> groupPayments = bookingGroupPaymentRepository
                .findByBookingGroupIdOrderByCreatedAtAsc(groupId).stream()
                .map(PaymentLineItemResponse::from)
                .toList();
        return new BookingGroupResponse(group.getId(), responses, groupPayments);
    }

    @Transactional(readOnly = true)
    public List<PaymentLineItemResponse> listPayments(UUID shopId, UUID bookingId) {
        findOwnedBooking(shopId, bookingId);
        return bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId).stream()
                .map(PaymentLineItemResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentLineItemResponse> listGroupPayments(UUID shopId, UUID groupId) {
        BookingGroup group = bookingGroupRepository.findById(groupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!group.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        return bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId).stream()
                .map(PaymentLineItemResponse::from)
                .toList();
    }

    private PaymentMethod toPaymentMethod(String method) {
        try {
            return PaymentMethod.valueOf(method.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "잘못된 결제 방법이에요: " + method);
        }
    }

    public void deleteBooking(UUID shopId, UUID bookingId) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        Customer customer = booking.getCustomer();
        // 삭제되는 예약이 고객 집계(방문/취소/노쇼/크레딧)에 반영돼 있었다면 같이 되돌려 놓음
        adjustCustomerStatusCounters(customer, booking.getStatus(), BookingStatus.CONFIRMED);
        adjustVisitCounter(customer, booking.getPaymentConfirmedAt() != null, false);
        int creditBefore = customer.getCreditAmount();
        customer.adjustCredit(-booking.getCreditDelta());
        logCreditChange(customer, booking, creditBefore, "예약 삭제로 선결제 잔액 반영분 되돌림");
        bookingItemRepository.deleteByBookingId(bookingId);
        bookingRepository.delete(booking);
        recalculateUnpaidStats(customer);
    }

    // 예약 상태가 취소/노쇼로 바뀌거나 그 반대로 되돌아갈 때 고객의 취소/노쇼 집계를 같이 맞춤
    private void adjustCustomerStatusCounters(Customer customer, BookingStatus previous, BookingStatus next) {
        if (previous == next) return;
        if (previous == BookingStatus.CANCELLED) customer.revertCancel();
        if (previous == BookingStatus.NO_SHOW) customer.revertNoShow();
        if (next == BookingStatus.CANCELLED) customer.recordCancel();
        if (next == BookingStatus.NO_SHOW) customer.recordNoShow();
    }

    // 방문 집계는 결제 금액이 아니라 결제 확인(체크아웃) 여부로 판단 — 0원 결제 확인(전액 미수금)도
    // 손님이 실제로 방문해서 시술받은 것이므로 방문 1회로 쳐야 함
    private void adjustVisitCounter(Customer customer, boolean wasConfirmed, boolean nowConfirmed) {
        if (!wasConfirmed && nowConfirmed) {
            customer.recordVisit();
        } else if (wasConfirmed && !nowConfirmed) {
            customer.revertVisit();
        }
    }

    // 할인/결제 수정 등 미수금이 바뀌는 경로가 여러 곳이라 증감 대신 그 고객의 예약을 전부 다시
    // 훑어서 합계/건수를 맞춤(취소/노쇼 예약은 빚으로 안 침). 소규모 매장 기준 예약 수가 많지 않아
    // 매번 다시 계산해도 부담 없음
    private void recalculateUnpaidStats(Customer customer) {
        List<Booking> activeBookings = bookingRepository.findByCustomerIdAndStatusNotIn(
                customer.getId(), OVERLAP_EXCLUDED_STATUSES
        );
        // 아직 결제 확인(체크아웃)을 안 거친 예약은 '미수금'이 아니라 그냥 예정된 매출이라, 집계에서
        // 뺌 — 안 그러면 아직 시술도 안 한 확정 예약들까지 밀린 돈처럼 보여서 오해를 줌
        List<Booking> confirmedBookings = activeBookings.stream()
                .filter(b -> b.getPaymentConfirmedAt() != null)
                .toList();
        // 예전엔 한 예약의 초과결제가 다른 예약 미수금을 "암묵적으로" 상쇄하게 클램프 전 원값을
        // 합산했는데, 그러면 이 예약만 따로 봤을 때도 여전히 미수금으로 보여서 직원이 또 받으려 할
        // 위험이 있었음(이중 수금). 이제 초과분은 processPayment에서 고객 크레딧 잔액으로 명시적으로
        // 적립되고, 다른 예약에 쓰려면 직원이 '선결제 잔액 사용'을 직접 선택해야 하므로, 여기선
        // 예약별로 이미 클램프된 unpaidAmount를 그냥 더하면 됨(상쇄는 더 이상 암묵적으로 안 일어남)
        int totalUnpaid = confirmedBookings.stream().mapToInt(Booking::getUnpaidAmount).sum();
        int unpaidCount = (int) confirmedBookings.stream().filter(b -> b.getUnpaidAmount() > 0).count();
        customer.updateUnpaidStats(totalUnpaid, unpaidCount);
    }

    // 크레딧 잔액이 실제로 바뀌었을 때만(0이면 기록 안 함) 장부에 한 줄 남김. forcedNote가 있으면
    // 그걸 쓰고, 없으면 변화 방향(적립/사용)에 따라 기본 문구를 붙임
    private void logCreditChange(Customer customer, Booking booking, int creditBefore, String forcedNote) {
        int change = customer.getCreditAmount() - creditBefore;
        if (change == 0) return;
        String note = forcedNote != null
                ? forcedNote
                : (change > 0 ? "예약 결제 처리로 선결제 잔액 적립" : "예약 결제에 선결제 잔액 사용");
        creditTransactionRepository.save(CreditTransaction.builder()
                .customer(customer)
                .booking(booking)
                .amount(change)
                .balanceAfter(customer.getCreditAmount())
                .note(note)
                .build());
    }

    private record MembershipUsageResult(UUID membershipId, int amountCovered) {
        static final MembershipUsageResult NONE = new MembershipUsageResult(null, 0);
    }

    // 이 예약이 전에 사용했던 회원권(booking.membershipId/membershipDelta)이 있으면 그 반영분을
    // 먼저 회원권 잔액/횟수에 되돌림 — creditDelta 되돌리기와 같은 '리버스 후 재적용' 패턴
    private void reverseMembershipUsage(Booking booking) {
        if (booking.getMembershipId() == null || booking.getMembershipDelta() == 0) return;
        customerMembershipRepository.findById(booking.getMembershipId()).ifPresent(membership -> {
            int restoreAmount = membership.getType() == MembershipType.COUNT ? 1 : booking.getMembershipDelta();
            membership.adjustRemaining(restoreAmount);
            logMembershipChange(membership, booking, restoreAmount, "결제 수정으로 복구");
        });
    }

    // 직원이 선택한 회원권을 검증하고 차감 — 금액형은 남은 청구액(remainingDue)과 잔액 중 작은
    // 만큼만, 횟수형은 이 예약의 시술과 연결된 회원권만 허용하고 1회 차감으로 남은 청구액 전부를 커버
    private MembershipUsageResult applyMembershipUsage(Customer customer, Booking booking, BookingItem item,
                                                         UUID requestedMembershipId, UUID previousMembershipId, int remainingDue) {
        // 이미 청구액이 다 채워졌으면(remainingDue 0원) 회원권을 골랐어도 아무것도 안 씀 — 특히
        // 횟수형은 고정 1회 차감이라, 쓸 필요가 없는데 괜히 횟수를 태우는 걸 막음
        if (requestedMembershipId == null || remainingDue <= 0) return MembershipUsageResult.NONE;

        CustomerMembership membership = customerMembershipRepository.findById(requestedMembershipId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND));
        if (!membership.getCustomer().getId().equals(customer.getId())) {
            throw new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        // 새로 고른 게 아니라 이 예약에 이미 적용돼 있던 걸 그대로 유지하는 거면, 만료/소진 검증을
        // 건너뜀 — 바로 위에서 리버스로 이 예약 몫을 복구해놨으니 그대로 다시 차감해도 수치는
        // 항상 제자리(reverse+reapply 합이 0)라 안전하고, 과거에 정당했던 소비를 지금 와서
        // 막을 이유가 없음. 서비스 일치 여부만큼은 그대로 검증(예약 시술 자체가 바뀌었을 수 있어서)
        boolean isSameAsBefore = requestedMembershipId.equals(previousMembershipId);
        if (!isSameAsBefore && membership.isExpired()) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_EXPIRED);
        }

        if (membership.getType() == MembershipType.COUNT) {
            UUID bookingServiceId = item.getService() != null ? item.getService().getId() : null;
            UUID membershipServiceId = membership.getService() != null ? membership.getService().getId() : null;
            if (bookingServiceId == null || !bookingServiceId.equals(membershipServiceId)) {
                throw new BusinessException(ErrorCode.MEMBERSHIP_SERVICE_MISMATCH);
            }
            if (!isSameAsBefore && (membership.getRemainingCount() == null || membership.getRemainingCount() <= 0)) {
                throw new BusinessException(ErrorCode.MEMBERSHIP_NO_REMAINING);
            }
            membership.adjustRemaining(-1);
            logMembershipChange(membership, booking, -1, "예약 결제에 사용");
            return new MembershipUsageResult(membership.getId(), remainingDue);
        }

        int remaining = membership.getRemainingAmount() == null ? 0 : membership.getRemainingAmount();
        if (!isSameAsBefore && remaining <= 0) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_NO_REMAINING);
        }
        int amountCovered = Math.min(remaining, remainingDue);
        membership.adjustRemaining(-amountCovered);
        logMembershipChange(membership, booking, -amountCovered, "예약 결제에 사용");
        return new MembershipUsageResult(membership.getId(), amountCovered);
    }

    // amount가 0이면(남은 청구액이 0원이라 실제로 아무것도 안 바뀐 경우 등) 장부에 안 남김
    private void logMembershipChange(CustomerMembership membership, Booking booking, int amount, String note) {
        if (amount == 0) return;
        membershipTransactionRepository.save(MembershipTransaction.builder()
                .customerMembership(membership)
                .booking(booking)
                .amount(amount)
                .balanceAfter(membership.getRemainingValue())
                .note(note)
                .build());
    }

    private record SubscriptionUsageResult(UUID subscriptionItemId, int amountCovered) {
        static final SubscriptionUsageResult NONE = new SubscriptionUsageResult(null, 0);
    }

    // 이 예약이 전에 사용했던 구독 항목(booking.subscriptionItemId/subscriptionDelta)이 있으면
    // 그 반영분을 먼저 되돌림 — 회원권 되돌리기와 같은 '리버스 후 재적용' 패턴. 횟수형은 항상 1회
    // 고정 차감이라 복구도 항상 +1, 금액형은 실제 차감됐던 금액(subscriptionDelta)만큼 복구
    // (단, adjustRemaining() 내부에서 이번 주기 한도를 넘지 않게 clamp)
    private void reverseSubscriptionUsage(Booking booking) {
        if (booking.getSubscriptionItemId() == null || booking.getSubscriptionDelta() == 0) return;
        customerSubscriptionItemRepository.findById(booking.getSubscriptionItemId()).ifPresent(item -> {
            int restoreAmount = item.getType() == SubscriptionItemType.COUNT ? 1 : booking.getSubscriptionDelta();
            item.adjustRemaining(restoreAmount);
            logSubscriptionChange(item, booking, restoreAmount, "결제 수정으로 복구");
        });
    }

    // 직원이 선택한 구독 항목을 검증하고 차감 — 회원권과 같은 패턴: 금액형은 남은 청구액과 잔액 중
    // 작은 만큼만, 횟수형은 고정 1회 차감으로 남은 청구액 전부를 커버(항목은 특정 서비스에만
    // 묶여 있어서 그 예약의 시술과 일치해야 함)
    private SubscriptionUsageResult applySubscriptionUsage(Customer customer, Booking booking, BookingItem item,
                                                             UUID requestedSubscriptionItemId, UUID previousSubscriptionItemId, int remainingDue) {
        if (requestedSubscriptionItemId == null || remainingDue <= 0) return SubscriptionUsageResult.NONE;

        CustomerSubscriptionItem subscriptionItem = customerSubscriptionItemRepository.findById(requestedSubscriptionItemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND));
        if (!subscriptionItem.getCustomerSubscription().getCustomer().getId().equals(customer.getId())) {
            throw new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND);
        }

        // 회원권과 같은 이유 — 새로 고른 게 아니라 이미 적용돼 있던 걸 유지하는 거면 만료/소진
        // 검증을 건너뜀(바로 위에서 리버스로 이 예약 몫을 복구해놨으니 재적용해도 수치는 제자리)
        boolean isSameAsBefore = requestedSubscriptionItemId.equals(previousSubscriptionItemId);
        if (!isSameAsBefore && subscriptionItem.getCustomerSubscription().isExpired()) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_EXPIRED);
        }

        // 금액형(서비스 없음)은 회원권 금액형처럼 아무 시술에나 쓸 수 있어서 서비스 일치 검증을
        // 건너뜀 — 횟수형만 특정 서비스에 묶여 있어서 예약 시술과 맞는지 확인
        if (subscriptionItem.getService() != null) {
            UUID bookingServiceId = item.getService() != null ? item.getService().getId() : null;
            UUID subscriptionServiceId = subscriptionItem.getService().getId();
            if (bookingServiceId == null || !bookingServiceId.equals(subscriptionServiceId)) {
                throw new BusinessException(ErrorCode.SUBSCRIPTION_SERVICE_MISMATCH);
            }
        }

        // 조회 때와 같은 지연 리필 — 결제 시점에 이미 다음 주기로 넘어가 있었다면 반영 후 검사
        int beforeRefill = subscriptionItem.getRemainingValue();
        boolean refilled = subscriptionItem.refillIfDue(OffsetDateTime.now(), subscriptionItem.getCustomerSubscription().getExpiresAt());
        if (refilled) {
            logSubscriptionChange(subscriptionItem, null, subscriptionItem.getRemainingValue() - beforeRefill, "정기 리필");
        }

        if (!isSameAsBefore && subscriptionItem.getRemainingValue() <= 0) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_NO_REMAINING);
        }

        if (subscriptionItem.getType() == SubscriptionItemType.COUNT) {
            subscriptionItem.adjustRemaining(-1);
            logSubscriptionChange(subscriptionItem, booking, -1, "예약 결제에 사용");
            return new SubscriptionUsageResult(subscriptionItem.getId(), remainingDue);
        }

        int amountCovered = Math.min(subscriptionItem.getRemainingValue(), remainingDue);
        subscriptionItem.adjustRemaining(-amountCovered);
        logSubscriptionChange(subscriptionItem, booking, -amountCovered, "예약 결제에 사용");
        return new SubscriptionUsageResult(subscriptionItem.getId(), amountCovered);
    }

    // amount가 0이면 장부에 안 남김
    private void logSubscriptionChange(CustomerSubscriptionItem item, Booking booking, int amount, String note) {
        if (amount == 0) return;
        subscriptionTransactionRepository.save(SubscriptionTransaction.builder()
                .customerSubscriptionItem(item)
                .booking(booking)
                .amount(amount)
                .balanceAfter(item.getRemainingValue())
                .note(note)
                .build());
    }

    private Booking findOwnedBooking(UUID shopId, UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!booking.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        return booking;
    }

    // 프론트가 아직 예약상태/결제상태를 하나로 합친 옛 모델을 씀 (BookingResponse.toFrontendStatus와 반대 방향 매핑)
    private BookingStatus toBookingStatus(String frontendStatus) {
        return switch (frontendStatus) {
            case "cancelled" -> BookingStatus.CANCELLED;
            case "noshow" -> BookingStatus.NO_SHOW;
            case "in_progress" -> BookingStatus.IN_PROGRESS;
            default -> BookingStatus.CONFIRMED;
        };
    }

    private PaymentStatus toPaymentStatus(BookingStatus status, int totalAmount, int paidAmount) {
        if (status == BookingStatus.CANCELLED || status == BookingStatus.NO_SHOW) {
            return PaymentStatus.UNPAID;
        }
        if (paidAmount <= 0) return PaymentStatus.UNPAID;
        if (paidAmount < totalAmount) return PaymentStatus.PARTIAL;
        return PaymentStatus.PAID;
    }

    // 매장 타임존 개념이 아직 없어 서버 시스템 타임존 기준으로 고정 (단일 지역 운영 가정)
    private OffsetDateTime toOffsetDateTime(LocalDateTime localDateTime) {
        return OffsetDateTime.of(localDateTime, ZoneId.systemDefault().getRules().getOffset(Instant.now()));
    }

    // 담당 직원의 시간대 겹침 충돌을 구체적으로 안내 (몇 시~몇 시에 이미 예약이 있는지)
    private BusinessException conflictException(ShopUser shopUser, Booking conflict) {
        OffsetDateTime conflictStart = conflict.getStartsAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
        OffsetDateTime conflictEnd = conflict.getEndsAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
        String message = String.format(
                "%s 담당자는 %02d:%02d~%02d:%02d에 이미 다른 예약이 있어요.",
                shopUser.getUser().getName(),
                conflictStart.getHour(), conflictStart.getMinute(),
                conflictEnd.getHour(), conflictEnd.getMinute()
        );
        return new BusinessException(ErrorCode.BOOKING_TIME_CONFLICT, message);
    }

    // 같은 고객의 시간대 겹침 충돌을 구체적으로 안내 (담당자가 다르거나 미배정이어도 체크 대상)
    private BusinessException customerConflictException(Customer customer, Booking conflict) {
        OffsetDateTime conflictStart = conflict.getStartsAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
        OffsetDateTime conflictEnd = conflict.getEndsAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
        String message = String.format(
                "%s 고객님은 %02d:%02d~%02d:%02d에 이미 다른 예약이 있어요.",
                customer.getName(),
                conflictStart.getHour(), conflictStart.getMinute(),
                conflictEnd.getHour(), conflictEnd.getMinute()
        );
        return new BusinessException(ErrorCode.BOOKING_TIME_CONFLICT, message);
    }
}
