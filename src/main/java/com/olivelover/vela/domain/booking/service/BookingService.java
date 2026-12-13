package com.olivelover.vela.domain.booking.service;

import com.olivelover.vela.domain.booking.dto.BookingGroupNoteResponse;
import com.olivelover.vela.domain.booking.dto.BookingGroupResponse;
import com.olivelover.vela.domain.booking.dto.BookingPhotoResponse;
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
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.booking.dto.RefundLineItemResponse;
import com.olivelover.vela.domain.booking.dto.UpdateBookingRequest;
import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingGroup;
import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import com.olivelover.vela.domain.booking.entity.BookingGroupRefund;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPayment;
import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import com.olivelover.vela.domain.booking.entity.BookingRefund;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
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
import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.consultation.repository.ConsultationRepository;
import com.olivelover.vela.domain.customer.entity.CreditTransaction;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CreditTransactionRepository;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import com.olivelover.vela.domain.membership.entity.MembershipTransaction;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.repository.CustomerMembershipRepository;
import com.olivelover.vela.domain.membership.repository.MembershipTransactionRepository;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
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
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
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
import java.util.Set;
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
    private final BookingRefundRepository bookingRefundRepository;
    private final BookingGroupPaymentRepository bookingGroupPaymentRepository;
    private final BookingGroupRefundRepository bookingGroupRefundRepository;
    private final BookingPhotoRepository bookingPhotoRepository;
    private final BookingPhotoService bookingPhotoService;
    private final S3PhotoUrlService s3PhotoUrlService;
    private final ConsultationRepository consultationRepository;
    private final ReceiptNumberCounterRepository receiptNumberCounterRepository;
    private final BookingNumberCounterRepository bookingNumberCounterRepository;
    private final ShopRepository shopRepository;
    private final CustomerRepository customerRepository;
    private final CreditTransactionRepository creditTransactionRepository;
    private final CustomerMembershipRepository customerMembershipRepository;
    private final MembershipTransactionRepository membershipTransactionRepository;
    private final CustomerSubscriptionItemRepository customerSubscriptionItemRepository;
    private final SubscriptionTransactionRepository subscriptionTransactionRepository;
    private final ServiceRepository serviceRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopActivityService shopActivityService;

    public BookingResponse createBooking(UUID shopId, CreateBookingRequest request, UUID actorShopUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        Consultation consultation = null;
        if (request.consultationId() != null) {
            consultation = consultationRepository.findById(request.consultationId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.CONSULTATION_NOT_FOUND));
            if (!consultation.getShop().getId().equals(shopId)) {
                throw new BusinessException(ErrorCode.CONSULTATION_NOT_FOUND);
            }
        }

        // 서비스 1개짜리(=단건)도 2026-10-13부터 항상 BookingGroup 하위에 생성함 — 그룹 메모/
        // 그룹 결제수단처럼 "방문" 단위 기능을 단건에도 그대로 쓸 수 있게 하기 위함. 결제/환불/
        // 수납이력 쪽은 "그룹이 있다"가 아니라 "그룹에 예약이 2개 이상이다"를 기준으로 분기하도록
        // 같이 고쳐뒀음(BookingResponse.from 영수증번호, listPaymentHistoryForShop, refundBooking)
        BookingGroup group = createGroupShell(shop, customer, actor);
        BookingCreationResult created = createSingleBooking(shopId, shop, customer, request.serviceId(),
                request.shopUserId(), request.date(), request.startTime(), request.endTime(), request.note(), actor, group, consultation);
        recalculateUnpaidStats(customer);
        shopActivityService.record(shopId, actorShopUserId, customer.getName() + "님 예약을 생성했어요",
                ShopActivityTargetType.BOOKING, created.booking().getId(),
                created.booking().getStartsAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDate());

        return BookingResponse.from(created.booking(), created.item(), customer, created.booking().getShopUser(),
                pictureUrlOf(created.booking().getShopUser()));
    }

    // 한 고객이 한 번 방문해서 시간/서비스/담당자가 각각 다른 여러 건을 한 번에 예약할 때 씀(2026-10-07)
    // — "그룹 결제" 화면에서 한 번에 수납하기 위해 BookingGroup으로 묶음
    public BookingGroupResponse createBookingGroup(UUID shopId, CreateBookingGroupRequest request, UUID actorShopUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        BookingGroup group = createGroupShell(shop, customer, actor);

        List<BookingResponse> responses = new ArrayList<>();
        for (CreateBookingGroupVisitRequest visit : request.visits()) {
            BookingCreationResult created = createSingleBooking(shopId, shop, customer, visit.serviceId(),
                    visit.shopUserId(), visit.date(), visit.startTime(), visit.endTime(), visit.note(), actor, group, null);
            responses.add(BookingResponse.from(created.booking(), created.item(), customer, created.booking().getShopUser(),
                    pictureUrlOf(created.booking().getShopUser())));
        }
        recalculateUnpaidStats(customer);
        shopActivityService.record(shopId, actorShopUserId,
                customer.getName() + "님 예약을 " + request.visits().size() + "건 생성했어요",
                ShopActivityTargetType.BOOKING, responses.get(0).bookingId(), responses.get(0).date());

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

    // BookingGroup 생성 + 예약번호 발급 — createBooking(단건)/createBookingGroup(그룹) 양쪽에서 재사용
    private BookingGroup createGroupShell(Shop shop, Customer customer, ShopUser actor) {
        BookingGroup group = BookingGroup.builder()
                .shop(shop)
                .customer(customer)
                .createdBy(actor)
                .build();
        group.assignBookingNumber(issueBookingNumber(shop.getId()));
        bookingGroupRepository.save(group);
        return group;
    }

    private record EndTimeResult(OffsetDateTime endsAt, int durationMinutes) {
    }

    // endTime이 없으면(기존 동작) 서비스 기본 소요시간으로 자동 계산, 있으면 그 시간을 그대로
    // 종료시간으로 씀 — 직원이 "이 손님은 좀 더/덜 걸릴 것 같다"고 직접 조정할 수 있게
    // 함(2026-11-14). createSingleBooking()/updateBooking() 양쪽에서 재사용
    private EndTimeResult resolveEndsAt(LocalDate date, LocalTime startTime, LocalTime endTime,
                                         OffsetDateTime startsAt, int serviceDurationMinutes) {
        if (endTime == null) {
            return new EndTimeResult(startsAt.plusMinutes(serviceDurationMinutes), serviceDurationMinutes);
        }
        if (!endTime.isAfter(startTime)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "종료 시간은 시작 시간보다 늦어야 해요.");
        }
        OffsetDateTime endsAt = toOffsetDateTime(date.atTime(endTime));
        int durationMinutes = (int) Duration.between(startsAt, endsAt).toMinutes();
        return new EndTimeResult(endsAt, durationMinutes);
    }

    // 예약 하나(서비스 1건) 생성의 공통 로직 — 단건 생성(createBooking)과 그룹 생성(createBookingGroup)
    // 양쪽에서 재사용. group이 null이면 기존 단건 예약과 완전히 동일하게 동작
    private BookingCreationResult createSingleBooking(UUID shopId, Shop shop, Customer customer, UUID serviceId,
                                                        UUID shopUserId, LocalDate date, LocalTime startTime, LocalTime endTime,
                                                        String note, ShopUser actor, BookingGroup group, Consultation consultation) {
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
        EndTimeResult endResult = resolveEndsAt(date, startTime, endTime, startsAt, service.getDurationMinutes());
        OffsetDateTime endsAt = endResult.endsAt();

        // 겹침 체크(조회) + 예약 저장 사이의 레이스 컨디션 방지(2026-12-13) — 담당자/고객 행 자체를
        // 트랜잭션 동안 잠가서, 같은 담당자·같은 시간에 동시에 들어온 두 요청이 둘 다 "겹침 없음"을
        // 보고 통과하는 일이 없게 직렬화함. ConsultationService도 같은 행을 잠그므로 예약↔상담
        // 교차 겹침 체크도 같이 직렬화됨. (참고: createBooking()의 경우 이 락이 없어도
        // issueBookingNumber()의 booking_number_counters UPSERT가 같은 매장·같은 날짜의 생성
        // 요청을 우연히 이미 전부 직렬화해버려서, 이 경로만으로는 레이스를 재현하기 어려움 —
        // ConsultationConcurrencyTest가 번호 발급 절차가 없는 상담 생성 경로로 이 락의 효과를
        // 깨끗하게 증명함)
        if (shopUser != null) {
            shopUserRepository.findByIdForUpdate(shopUser.getId());
        }
        customerRepository.findByIdForUpdate(customer.getId());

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

        checkConsultationOverlap(shopUser, customer, startsAt, endsAt);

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
                .consultation(consultation)
                .build();
        // 그룹에 속한 예약이면 번호는 그룹(createBookingGroup)에서 한 번만 발급하고 공유함 —
        // 개별 예약마다 따로 발급하면 그룹 안에서 서비스 수만큼 번호가 따로 생겨버림
        if (group == null) {
            booking.assignBookingNumber(issueBookingNumber(shopId));
        }
        bookingRepository.save(booking);

        BookingItem item = BookingItem.builder()
                .booking(booking)
                .service(service)
                .name(service.getName())
                .priceAtBooking(service.getPrice())
                .durationMinutes(endResult.durationMinutes())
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
                    return BookingResponse.from(b, item, b.getCustomer(), b.getShopUser(), pictureUrlOf(b.getShopUser()));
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
                    return BookingResponse.from(b, item, b.getCustomer(), b.getShopUser(), pictureUrlOf(b.getShopUser()));
                })
                .toList();
    }

    // "수납 이력" 페이지용 — 결제 확인을 한 번이라도 누른 예약만, 결제 처리 시점 최근순. 결제수단
    // 내역(payments)도 같이 보여줘야 해서 listAllForShop과 달리 BookingPayment도 배치 조회함
    @Transactional(readOnly = true)
    public List<BookingResponse> listPaymentHistoryForShop(UUID shopId) {
        List<Booking> bookings = bookingRepository.findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId);
        return buildPaymentHistoryResponses(bookings);
    }

    // 고객 상세 "수납 이력" 탭용 — 위와 같은 그룹 합산 로직을 한 고객으로 좁혀서 재사용(2026-10-13)
    @Transactional(readOnly = true)
    public List<BookingResponse> listPaymentHistoryForCustomer(UUID shopId, UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }
        List<Booking> bookings = bookingRepository.findByCustomerIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(customerId);
        return buildPaymentHistoryResponses(bookings);
    }

    private List<BookingResponse> buildPaymentHistoryResponses(List<Booking> bookings) {
        if (bookings.isEmpty()) {
            return List.of();
        }

        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        Map<UUID, BookingItem> itemByBookingId = bookingItemRepository.findByBookingIdIn(bookingIds).stream()
                .collect(Collectors.toMap(bi -> bi.getBooking().getId(), bi -> bi));

        // 그룹에 예약이 실제로 2개 이상 묶여있을 때만 서비스별로 안 쪼개고 한 줄로 합쳐서 보여줌
        // (2026-10-09, 2026-10-13 조건 수정) — 단건도 이제 항상 1개짜리 그룹을 갖지만, 그런 그룹은
        // 단건 결제(processPayment) 경로를 타서 booking_group_payments가 비어있으므로 그대로 합치면
        // 결제수단이 안 보이는 버그가 생김. 1개짜리 그룹/그룹 없는 예약 둘 다 기존처럼 한 줄씩 그대로
        Map<UUID, List<Booking>> byGroupId = bookings.stream()
                .filter(b -> b.getBookingGroup() != null)
                .collect(Collectors.groupingBy(b -> b.getBookingGroup().getId()));
        Map<UUID, List<Booking>> groupedByGroupId = byGroupId.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Set<UUID> realGroupBookingIds = groupedByGroupId.values().stream()
                .flatMap(List::stream).map(Booking::getId).collect(Collectors.toSet());
        List<Booking> ungrouped = bookings.stream().filter(b -> !realGroupBookingIds.contains(b.getId())).toList();

        Map<UUID, List<BookingPayment>> paymentsByBookingId = ungrouped.isEmpty()
                ? Map.of()
                : bookingPaymentRepository.findByBookingIdInOrderByCreatedAtAsc(ungrouped.stream().map(Booking::getId).toList()).stream()
                        .collect(Collectors.groupingBy(p -> p.getBooking().getId()));

        List<BookingResponse> responses = new ArrayList<>();
        for (Booking b : ungrouped) {
            BookingItem item = itemByBookingId.get(b.getId());
            List<BookingPayment> payments = paymentsByBookingId.getOrDefault(b.getId(), List.of());
            responses.add(BookingResponse.from(b, item, b.getCustomer(), b.getShopUser(), payments, pictureUrlOf(b.getShopUser())));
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
        // 사진은 예약이 아니라 그룹(방문) 단위로 저장됨(2026-10-14) — 같은 그룹에 속한 예약들은
        // 전부 그 그룹의 사진을 동일하게 돌려받음(화면에서 따로 합칠 필요 없이 바로 씀)
        List<UUID> groupIds = bookings.stream()
                .map(Booking::getBookingGroup).filter(g -> g != null).map(BookingGroup::getId).distinct().toList();
        Map<UUID, List<BookingPhoto>> photosByGroupId = groupIds.isEmpty()
                ? Map.of()
                : bookingPhotoRepository.findByBookingGroupIdIn(groupIds).stream()
                        .collect(Collectors.groupingBy(p -> p.getBookingGroup().getId()));

        return bookings.stream()
                .map(b -> {
                    BookingItem item = itemByBookingId.get(b.getId());
                    List<BookingPhoto> photos = b.getBookingGroup() != null
                            ? photosByGroupId.getOrDefault(b.getBookingGroup().getId(), List.of())
                            : List.of();
                    List<BookingPhotoResponse> beforePhotos = photos.stream()
                            .filter(p -> p.getType() == PhotoType.BEFORE)
                            .map(p -> BookingPhotoResponse.from(p, s3PhotoUrlService.presignGetUrl(p.getS3Key())))
                            .toList();
                    List<BookingPhotoResponse> afterPhotos = photos.stream()
                            .filter(p -> p.getType() == PhotoType.AFTER)
                            .map(p -> BookingPhotoResponse.from(p, s3PhotoUrlService.presignGetUrl(p.getS3Key())))
                            .toList();
                    return BookingResponse.from(b, item, customer, b.getShopUser(), List.of(), List.of(), beforePhotos, afterPhotos, pictureUrlOf(b.getShopUser()));
                })
                .toList();
    }

    public BookingResponse updateBooking(UUID shopId, UUID bookingId, UpdateBookingRequest request, UUID actorShopUserId) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        if (booking.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw new BusinessException(ErrorCode.BOOKING_ALREADY_REFUNDED);
        }
        BookingItem item = bookingItemRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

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
        EndTimeResult endResult = resolveEndsAt(request.date(), request.startTime(), request.endTime(), startsAt, service.getDurationMinutes());
        OffsetDateTime endsAt = endResult.endsAt();

        // createSingleBooking()과 동일한 이유로 겹침 체크 전에 담당자/고객 행을 잠금(2026-12-13)
        if (shopUser != null) {
            shopUserRepository.findByIdForUpdate(shopUser.getId());
        }
        customerRepository.findByIdForUpdate(booking.getCustomer().getId());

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

        checkConsultationOverlap(shopUser, booking.getCustomer(), startsAt, endsAt);

        int totalAmount = request.totalAmount();
        int paidAmount = request.paidAmount();
        int billedAmount = Math.max(totalAmount - booking.getDiscountAmount(), 0);
        BookingStatus previousStatus = booking.getStatus();
        BookingStatus status = toBookingStatus(request.status());
        // 이미 수납 완료된(결제 확인을 거친) 예약을 이 일반 수정 경로로 "취소"/"노쇼"로 바꾸면, 카드/
        // 현금으로 받은 돈이 어떻게 처리됐는지 기록이 전혀 안 남고 회원권/구독 차감분도 되돌아가지
        // 않았음(2026-11-09 발견) — deleteBooking()이 결제 확인된 예약의 삭제를 막는 것과 같은
        // 이유로, 상태 변경도 막고 환불(refundBooking/refundBookingGroup, 둘 다 회원권/구독까지
        // 제대로 되돌림)을 먼저 거치도록 유도함
        boolean enteringTerminalStatus = (status == BookingStatus.CANCELLED || status == BookingStatus.NO_SHOW)
                && previousStatus != status;
        if (enteringTerminalStatus && booking.getPaymentConfirmedAt() != null) {
            throw new BusinessException(ErrorCode.BOOKING_CANCEL_REQUIRES_REFUND);
        }
        // 이 일반 수정 경로(날짜/담당자/메모 등)는 회원권·구독·선결제 차감을 건드리지 않으므로,
        // 결제 상태를 다시 계산할 때도 실결제(paidAmount)뿐 아니라 이미 적용돼 있던 차감분까지
        // 합쳐서 판단해야 함 — 안 그러면 회원권/구독/크레딧만으로 전액 커버된(paidAmount=0)
        // 완납 예약을 메모만 고쳐도 미수금으로 잘못 떨어짐(processPayment()의 effectiveCovered와 동일 규칙)
        int effectiveCovered = paidAmount + Math.max(booking.getCreditDelta(), 0)
                + Math.max(booking.getMembershipDelta(), 0) + Math.max(booking.getSubscriptionDelta(), 0);
        PaymentStatus paymentStatus = toPaymentStatus(status, billedAmount, effectiveCovered);

        booking.update(shopUser, startsAt, endsAt, status, paymentStatus, totalAmount, paidAmount, request.note(), actor);
        item.update(service, service.getName(), service.getPrice(), endResult.durationMinutes());
        adjustCustomerStatusCounters(booking.getCustomer(), previousStatus, status);
        recalculateUnpaidStats(booking.getCustomer());

        return BookingResponse.from(booking, item, booking.getCustomer(), shopUser, pictureUrlOf(shopUser));
    }

    // 카드/현금 등으로 나눠 결제한 내역을 추가하고 총 결제액을 다시 계산 (일정/담당자/예약상태는 건드리지 않음)
    public BookingResponse processPayment(UUID shopId, UUID bookingId, ProcessPaymentRequest request, UUID actorShopUserId) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        if (booking.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw new BusinessException(ErrorCode.BOOKING_ALREADY_REFUNDED);
        }
        BookingItem item = bookingItemRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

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
        // 이전에 끼친 영향을 "되돌리는" 거라 부호가 adjustCredit(-creditDelta)(적용할 때)와 반대여야
        // 함 — 같은 부호로 또 적용해버리면 되돌리기가 아니라 중복 적용이 돼서 잔액이 꼬임(2026-10-14
        // 버그 수정: 재수정 시 크레딧이 기하급수적으로 불어나던 문제)
        customer.adjustCredit(booking.getCreditDelta());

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
            // 결제 확인을 처음 누른 순간에만 수납번호 발급 — 재수정이면 이미 번호가 있으니 유지
            if (!wasConfirmed) {
                booking.assignReceiptNumber(issueReceiptNumber(shopId));
            }
            // 수납 처리(CheckoutPage)에서 회원권/구독/크레딧과 한 번에 묶어 결제했을 때만 옴
            if (request.checkoutId() != null) {
                booking.markCheckoutId(request.checkoutId());
            }
        }
        adjustVisitCounter(customer, wasConfirmed, booking.getPaymentConfirmedAt() != null);
        recalculateUnpaidStats(customer);

        shopActivityService.record(shopId, actorShopUserId, isFullReset
                        ? customer.getName() + "님 예약 결제를 취소했어요"
                        : customer.getName() + "님 예약 결제를 완료했어요",
                ShopActivityTargetType.BOOKING, booking.getId(),
                booking.getStartsAt().atZoneSameInstant(ZoneId.systemDefault()).toLocalDate());

        return BookingResponse.from(booking, item, booking.getCustomer(), booking.getShopUser(), payments, pictureUrlOf(booking.getShopUser()));
    }

    // 예약 결제 환불(2026-10-10) — 서비스는 이미 제공된 거라 방문 횟수/회원권/구독 사용 이력은
    // 그대로 두고, 실제로 받은 돈만 돌려줌. 카드/현금/계좌이체는 직원이 결제수단·금액을 직접 골라서
    // booking_refunds에 새 줄로 남김(원래 낸 수단과 다르게, 또는 일부만 돌려줄 수도 있음 — 단
    // 합계는 그 예약이 실제로 받은 금액을 못 넘음). 선결제(크레딧)는 요청의 creditRefundAmount만큼
    // (생략하면 그 예약이 썼던 크레딧 전액) customer.credit_amount로 되돌리고 credit_transactions에
    // 기록. 그룹 예약은 결제수단이 예약별로 안 쪼개져 있어서 여기선 제외하고 refundBookingGroup()으로
    // 그룹 전체를 한 번에 환불함(서비스 하나만 부분 환불하는 건 여전히 지원 안 함)
    public BookingResponse refundBooking(UUID shopId, UUID bookingId, ProcessRefundRequest request, UUID actorShopUserId) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        BookingItem item = bookingItemRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        // 그룹에 예약이 실제로 2개 이상 묶여있을 때만 그룹 환불로 보냄 — 단건도 이제 항상 1개짜리
        // 그룹을 갖지만, 그런 그룹은 단건 결제 경로를 탔으니 단건 환불로 그대로 처리해야 함(2026-10-13)
        if (booking.getBookingGroup() != null && bookingRepository.countByBookingGroupId(booking.getBookingGroup().getId()) > 1) {
            throw new BusinessException(ErrorCode.BOOKING_GROUP_REFUND_NOT_SUPPORTED);
        }
        if (booking.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw new BusinessException(ErrorCode.BOOKING_ALREADY_REFUNDED);
        }
        if (booking.getPaymentConfirmedAt() == null) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_REFUNDABLE);
        }

        List<BookingPayment> payments = bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId);
        int totalPaid = payments.stream().mapToInt(BookingPayment::getAmount).sum();
        // 카드/현금/계좌이체/크레딧이 하나도 없어도, 회원권/구독만으로 전액 결제된 예약은 여전히
        // 환불 대상임(실제 돈은 안 돌려줘도 회원권/구독 사용분은 복구해야 함 — 2026-11-09 라이브
        // 테스트로 발견: 이 가드가 "환불할 게 아예 없다"로 과하게 막고 있었음)
        boolean hasMembershipOrSubscriptionUsage = booking.getMembershipDelta() != 0 || booking.getSubscriptionDelta() != 0;
        if (payments.isEmpty() && Math.max(booking.getCreditDelta(), 0) == 0 && !hasMembershipOrSubscriptionUsage) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_REFUNDABLE);
        }

        List<PaymentLineItemRequest> requestedRefunds = request.refunds() != null ? request.refunds() : List.of();
        int totalRequestedRefund = requestedRefunds.stream().mapToInt(PaymentLineItemRequest::amount).sum();
        if (totalRequestedRefund > totalPaid) {
            throw new BusinessException(ErrorCode.BOOKING_REFUND_EXCEEDS_PAID);
        }

        for (PaymentLineItemRequest line : requestedRefunds) {
            bookingRefundRepository.save(BookingRefund.builder()
                    .booking(booking)
                    .method(toPaymentMethod(line.method()))
                    .amount(line.amount())
                    .refundedBy(actor)
                    .note(request.note())
                    .build());
        }

        Customer customer = booking.getCustomer();
        int maxCreditRefund = Math.max(booking.getCreditDelta(), 0);
        int creditRefundAmount = request.creditRefundAmount() != null
                ? Math.min(Math.max(request.creditRefundAmount(), 0), maxCreditRefund)
                : maxCreditRefund;
        if (creditRefundAmount > 0) {
            int creditBefore = customer.getCreditAmount();
            // adjustCredit(delta)는 "잔액에 더할 값"을 그대로 받음(Booking.creditDelta처럼 부호가
            // 뒤집힌 필드가 아님) — 환불은 잔액을 늘려야 하니 양수 그대로 넘겨야 함
            customer.adjustCredit(creditRefundAmount);
            logCreditChange(customer, booking, creditBefore, "환불로 선결제 잔액 적립");
        }

        // 크레딧처럼 이 예약이 썼던 회원권/구독 차감분도 되돌림(2026-11-09 발견된 누락 — 지금까지는
        // 환불해도 회원권 남은 횟수/금액이 복구되지 않았음). 예약 자신의 membershipId/membershipDelta
        // 필드는 "그 당시 실제로 썼던 기록"으로 그대로 두고(바로 위 markRefunded 주석과 동일한 설계
        // 의도), 실제 CustomerMembership/CustomerSubscriptionItem 잔액만 복구함
        reverseMembershipUsage(booking);
        reverseSubscriptionUsage(booking);

        booking.markRefunded(creditRefundAmount, actor);
        customer.recordRefund();
        recalculateUnpaidStats(customer);

        List<BookingRefund> refunds = bookingRefundRepository.findByBookingIdOrderByCreatedAtAsc(bookingId);
        return BookingResponse.from(booking, item, customer, booking.getShopUser(), payments, refunds, pictureUrlOf(booking.getShopUser()));
    }

    // 그룹(묶음 크기 2+) 전체 환불(2026-10-11) — "서비스 하나만 부분 환불"은 지원 안 하고, 그룹에
    // 속한 예약 전부를 한 번에 REFUNDED로 바꾸는 원자적 동작으로만 지원함(그룹 결제 확인이 항상
    // 그룹 전체를 한 번에 처리하는 것과 대칭). 카드/현금/계좌이체는 그룹 결제가 예약별로 안
    // 쪼개져 있던 것과 같은 이유로 booking_group_refunds에 그룹 단위로 남김. 선결제(크레딧)는
    // 각 예약 자신의 creditDelta(그 예약이 쓴 선결제 몫)만큼만 되돌림 — BookingGroup.creditDelta는
    // "그룹 결제 재수정용 내부 집계값"(그룹 초과분-적용분 순영향)이라 이미 sum(booking.creditDelta)와
    // 겹치는 값이라서 환불 대상에서 더하지 않음(겹쳐서 이중으로 돌려주는 걸 방지)
    public BookingGroupResponse refundBookingGroup(UUID shopId, UUID groupId, ProcessRefundRequest request, UUID actorShopUserId) {
        BookingGroup group = bookingGroupRepository.findById(groupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!group.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }

        List<Booking> bookings = bookingRepository.findByBookingGroupIdOrderByStartsAtAsc(groupId);
        if (bookings.isEmpty()) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        if (bookings.stream().anyMatch(b -> b.getPaymentStatus() == PaymentStatus.REFUNDED)) {
            throw new BusinessException(ErrorCode.BOOKING_ALREADY_REFUNDED);
        }
        if (bookings.stream().anyMatch(b -> b.getPaymentConfirmedAt() == null)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_REFUNDABLE);
        }

        List<BookingGroupPayment> payments = bookingGroupPaymentRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId);
        int totalPaid = payments.stream().mapToInt(BookingGroupPayment::getAmount).sum();
        int maxCreditRefund = bookings.stream().mapToInt(b -> Math.max(b.getCreditDelta(), 0)).sum();
        // 단건 환불과 동일한 이유(2026-11-09) — 회원권/구독만으로 전액 결제된 그룹도 환불 대상임
        boolean hasMembershipOrSubscriptionUsage = bookings.stream()
                .anyMatch(b -> b.getMembershipDelta() != 0 || b.getSubscriptionDelta() != 0);
        if (payments.isEmpty() && maxCreditRefund == 0 && !hasMembershipOrSubscriptionUsage) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_REFUNDABLE);
        }

        List<PaymentLineItemRequest> requestedRefunds = request.refunds() != null ? request.refunds() : List.of();
        int totalRequestedRefund = requestedRefunds.stream().mapToInt(PaymentLineItemRequest::amount).sum();
        if (totalRequestedRefund > totalPaid) {
            throw new BusinessException(ErrorCode.BOOKING_REFUND_EXCEEDS_PAID);
        }

        for (PaymentLineItemRequest line : requestedRefunds) {
            bookingGroupRefundRepository.save(BookingGroupRefund.builder()
                    .bookingGroup(group)
                    .method(toPaymentMethod(line.method()))
                    .amount(line.amount())
                    .refundedBy(actor)
                    .note(request.note())
                    .build());
        }

        Customer customer = bookings.get(0).getCustomer();
        int creditRefundAmount = request.creditRefundAmount() != null
                ? Math.min(Math.max(request.creditRefundAmount(), 0), maxCreditRefund)
                : maxCreditRefund;
        if (creditRefundAmount > 0) {
            int creditBefore = customer.getCreditAmount();
            customer.adjustCredit(creditRefundAmount);
            logCreditChange(customer, null, creditBefore, "그룹 환불로 선결제 잔액 적립");
        }

        // 요청된 크레딧 환불 총액을 각 예약 자신의 creditDelta 몫까지 순서대로 돌려줌(결제 워터풀과
        // 같은 패턴) — 전액이면 각 예약이 썼던 만큼 그대로, 일부만 돌려주면 앞 예약부터 채움
        int leftCredit = creditRefundAmount;
        for (Booking booking : bookings) {
            // 크레딧과 별개로, 이 예약이 썼던 회원권/구독 차감분도 각자 되돌림(단건 환불과 동일한
            // 이유로 2026-11-09 발견된 누락 — 그룹 환불도 지금까지 회원권/구독을 복구하지 않았음)
            reverseMembershipUsage(booking);
            reverseSubscriptionUsage(booking);
            int bookingShare = Math.max(booking.getCreditDelta(), 0);
            int take = Math.min(leftCredit, bookingShare);
            booking.markRefunded(take, actor);
            customer.recordRefund();
            leftCredit -= take;
        }

        recalculateUnpaidStats(customer);

        Map<UUID, BookingItem> itemByBookingId = bookingItemRepository.findByBookingIdIn(
                        bookings.stream().map(Booking::getId).toList()).stream()
                .collect(Collectors.toMap(bi -> bi.getBooking().getId(), bi -> bi));
        List<BookingResponse> responses = bookings.stream()
                .map(b -> BookingResponse.from(b, itemByBookingId.get(b.getId()), customer, b.getShopUser(), pictureUrlOf(b.getShopUser())))
                .toList();
        List<PaymentLineItemResponse> groupPayments = payments.stream().map(PaymentLineItemResponse::from).toList();
        return new BookingGroupResponse(group.getId(), responses, groupPayments);
    }

    @Transactional(readOnly = true)
    public List<RefundLineItemResponse> listGroupRefunds(UUID shopId, UUID groupId) {
        BookingGroup group = bookingGroupRepository.findById(groupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!group.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        return bookingGroupRefundRepository.findByBookingGroupIdOrderByCreatedAtAsc(groupId).stream()
                .map(RefundLineItemResponse::from)
                .toList();
    }

    // 그룹(한 방문·여러 서비스)에 속한 예약들을 한 번에 결제 — 할인/회원권/구독 차감은 기존 로직
    // 그대로 예약 하나하나에 적용하고, 카드/현금/계좌이체/선결제처럼 "어느 서비스 돈인지 안 가리는"
    // 결제수단만 예약 순서대로 워터폴(waterfall) 방식으로 남은 청구액에 채워 넣음(2026-10-07)
    public BookingGroupResponse processGroupPayment(UUID shopId, UUID groupId, ProcessGroupPaymentRequest request, UUID actorShopUserId) {
        BookingGroup group = bookingGroupRepository.findById(groupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!group.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);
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
        // idempotent reverse-then-reapply 패턴. 그룹 레벨 초과분(group.creditDelta)도 같이 되돌림.
        // 부호는 적용할 때(-creditDelta)와 반대라야 진짜 되돌리기임(2026-10-14 버그 수정)
        int creditBefore = customer.getCreditAmount();
        customer.adjustCredit(group.getCreditDelta());
        for (Booking booking : bookings) {
            customer.adjustCredit(booking.getCreditDelta());
            reverseMembershipUsage(booking);
            reverseSubscriptionUsage(booking);
        }

        if (isFullReset) {
            // BookingResponse.from()이 booking.getBookingGroup().getReceiptNumber()를 그대로 읽어서
            // 응답에 싣기 때문에, 아래 루프가 돌기 전에 먼저 비워둬야 응답에도 null로 내려감
            group.clearReceiptNumber();
            List<BookingResponse> responses = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                Booking booking = bookings.get(i);
                Integer requestedDiscount = visitRequests.get(i).discountAmount();
                int discountAmount = requestedDiscount != null ? requestedDiscount : booking.getDiscountAmount();
                boolean wasConfirmed = booking.getPaymentConfirmedAt() != null;
                booking.resetPaymentConfirmation(booking.getTotalAmount(), discountAmount, 0, PaymentStatus.UNPAID, request.note(), actor);
                adjustVisitCounter(customer, wasConfirmed, false);
                responses.add(BookingResponse.from(booking, items.get(i), customer, booking.getShopUser(), List.of(), pictureUrlOf(booking.getShopUser())));
            }
            bookingGroupPaymentRepository.deleteByBookingGroupId(groupId);
            group.updateCreditDelta(0);
            logCreditChange(customer, null, creditBefore, "그룹 결제 삭제로 선결제 잔액 반영분 되돌림");
            recalculateUnpaidStats(customer);
            shopActivityService.record(shopId, actorShopUserId, customer.getName() + "님 예약 결제를 취소했어요",
                    ShopActivityTargetType.BOOKING, responses.get(0).bookingId(), responses.get(0).date());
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

        // 그룹 결제 확인을 처음 누른 순간에만 수납번호 발급(그룹 전체가 하나를 공유) — 재수정이면
        // 이미 번호가 있으니 유지
        if (group.getReceiptNumber() == null) {
            group.assignReceiptNumber(issueReceiptNumber(shopId));
        }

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

            responses.add(BookingResponse.from(booking, item, customer, booking.getShopUser(), List.of(), pictureUrlOf(booking.getShopUser())));
        }

        logCreditChange(customer, null, creditBefore, null);
        recalculateUnpaidStats(customer);

        List<PaymentLineItemResponse> groupPayments = bookingGroupPaymentRepository
                .findByBookingGroupIdOrderByCreatedAtAsc(groupId).stream()
                .map(PaymentLineItemResponse::from)
                .toList();
        shopActivityService.record(shopId, actorShopUserId, customer.getName() + "님 예약 결제를 완료했어요",
                ShopActivityTargetType.BOOKING, responses.get(0).bookingId(), responses.get(0).date());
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
    public List<RefundLineItemResponse> listRefunds(UUID shopId, UUID bookingId) {
        findOwnedBooking(shopId, bookingId);
        return bookingRefundRepository.findByBookingIdOrderByCreatedAtAsc(bookingId).stream()
                .map(RefundLineItemResponse::from)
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

    // 결제 확인을 처음 누른 순간에만 호출 — 매장·오늘 날짜 기준 순번을 원자적으로 하나 받아와서
    // "YYYYMMDD순번"(순번은 3자리 0패딩, 999건 넘어가면 자연히 자릿수 늘어남) 형태로 포맷
    private String issueReceiptNumber(UUID shopId) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int seq = receiptNumberCounterRepository.incrementAndGet(shopId, today);
        return today.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE) + String.format("%03d", seq);
    }

    // 예약 생성 직후에만 호출 — 수납번호와 완전히 별개 순번(booking_number_counters)을 씀
    private String issueBookingNumber(UUID shopId) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int seq = bookingNumberCounterRepository.incrementAndGet(shopId, today);
        return today.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE) + String.format("%03d", seq);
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
        // 결제 확인(수납 확인)을 한 번이라도 거친 예약(완납/미수금 둘 다 paymentConfirmedAt이 찍힘)은
        // 하드 삭제를 막음 — 결제·수납번호·회원권/구독 차감 기록이 통째로 사라지는 사고를 방지.
        // 지우려면 수납 정보에서 '삭제'(수납 확인 되돌리기)로 먼저 미확정 상태로 되돌려야 함
        if (booking.getPaymentConfirmedAt() != null) {
            throw new BusinessException(ErrorCode.BOOKING_PAYMENT_CONFIRMED);
        }
        BookingGroup group = booking.getBookingGroup();
        Customer customer = booking.getCustomer();
        // 삭제되는 예약이 고객 집계(방문/취소/노쇼/크레딧)에 반영돼 있었다면 같이 되돌려 놓음
        adjustCustomerStatusCounters(customer, booking.getStatus(), BookingStatus.CONFIRMED);
        adjustVisitCounter(customer, booking.getPaymentConfirmedAt() != null, false);
        int creditBefore = customer.getCreditAmount();
        // 결제 확인 전 예약만 삭제 가능해서(위 가드) creditDelta가 보통 0이라 실제로는 거의 안
        // 발동하지만, 혹시 모를 경우를 위해 다른 되돌리기 지점들과 같은 부호 수정(2026-10-14)
        customer.adjustCredit(booking.getCreditDelta());
        logCreditChange(customer, booking, creditBefore, "예약 삭제로 선결제 잔액 반영분 되돌림");
        bookingItemRepository.deleteByBookingId(bookingId);
        bookingRepository.delete(booking);
        // 그룹에 속한 예약이었고 이게 그 그룹의 마지막 예약이었다면 그룹 자체도 같이 정리(의미 없는
        // 고아 방지) — booking_group_payments/booking_photos 행은 FK가 ON DELETE CASCADE라
        // 자동으로 같이 지워지지만, 사진의 실제 S3 파일은 그걸로 안 지워져서 고아로 남으므로
        // 그룹을 지우기 전에 먼저 비움(2026-11-08). 그룹에 다른 예약이 남아있는 동안은 사진이
        // 삭제되지 않고 그대로 남음 — 의도한 동작(사진은 예약이 아니라 방문 단위라서).
        // flush로 방금 지운 예약을 먼저 반영해야 count가 정확함(안 그러면 방금 지운 것까지 세어버림)
        if (group != null) {
            bookingRepository.flush();
            if (bookingRepository.countByBookingGroupId(group.getId()) == 0) {
                bookingPhotoService.deletePhotosForGroup(group.getId());
                bookingGroupRepository.delete(group);
            }
        }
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

    // 대시보드/캘린더 카드에서 담당자 이니셜 대신 실제 사진을 보여주기 위한 presign(2026-11-24)
    private String pictureUrlOf(ShopUser shopUser) {
        return shopUser != null && shopUser.getProfileImageKey() != null
                ? s3PhotoUrlService.presignGetUrl(shopUser.getProfileImageKey())
                : null;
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
                shopUser.getName(),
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

    // 예약 생성/수정 시 같은 상담자/고객이 같은 시간에 "상담"도 잡혀 있는지 교차 검사(2026-10-11,
    // 사용자가 명시적으로 선택한 범위 — 상담↔예약 둘 다 교차 검사). AndIdNot이 필요 없는 이유:
    // 지금 만들거나 고치는 건 Booking이라 Consultation 테이블엔 제외할 자기 자신이 존재할 수 없음
    private void checkConsultationOverlap(ShopUser shopUser, Customer customer, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        if (shopUser != null) {
            Optional<Consultation> conflict = consultationRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    shopUser.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt
            );
            if (conflict.isPresent()) {
                throw conflictException(shopUser, conflict.get().getStartsAt(), conflict.get().getEndsAt(), "상담");
            }
        }
        Optional<Consultation> customerConflict = consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                customer.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt
        );
        if (customerConflict.isPresent()) {
            throw customerConflictException(customer, customerConflict.get().getStartsAt(), customerConflict.get().getEndsAt(), "상담");
        }
    }

    private BusinessException conflictException(ShopUser shopUser, OffsetDateTime conflictStartsAt, OffsetDateTime conflictEndsAt, String conflictTypeLabel) {
        OffsetDateTime conflictStart = conflictStartsAt.atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
        OffsetDateTime conflictEnd = conflictEndsAt.atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
        String message = String.format(
                "%s 담당자는 %02d:%02d~%02d:%02d에 이미 다른 %s이 있어요.",
                shopUser.getName(),
                conflictStart.getHour(), conflictStart.getMinute(),
                conflictEnd.getHour(), conflictEnd.getMinute(), conflictTypeLabel
        );
        return new BusinessException(ErrorCode.BOOKING_TIME_CONFLICT, message);
    }

    private BusinessException customerConflictException(Customer customer, OffsetDateTime conflictStartsAt, OffsetDateTime conflictEndsAt, String conflictTypeLabel) {
        OffsetDateTime conflictStart = conflictStartsAt.atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
        OffsetDateTime conflictEnd = conflictEndsAt.atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
        String message = String.format(
                "%s 고객님은 %02d:%02d~%02d:%02d에 이미 다른 %s이 있어요.",
                customer.getName(),
                conflictStart.getHour(), conflictStart.getMinute(),
                conflictEnd.getHour(), conflictEnd.getMinute(), conflictTypeLabel
        );
        return new BusinessException(ErrorCode.BOOKING_TIME_CONFLICT, message);
    }
}
