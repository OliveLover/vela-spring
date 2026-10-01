package com.olivelover.vela.domain.booking.service;

import com.olivelover.vela.domain.booking.dto.BookingResponse;
import com.olivelover.vela.domain.booking.dto.CreateBookingRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemResponse;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemUpdateRequest;
import com.olivelover.vela.domain.booking.dto.ProcessPaymentRequest;
import com.olivelover.vela.domain.booking.dto.UpdateBookingRequest;
import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPayment;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.booking.entity.PaymentStatus;
import com.olivelover.vela.domain.booking.repository.BookingItemRepository;
import com.olivelover.vela.domain.booking.repository.BookingPaymentRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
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
import java.time.OffsetDateTime;
import java.time.ZoneId;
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
    private final BookingItemRepository bookingItemRepository;
    private final BookingPaymentRepository bookingPaymentRepository;
    private final ShopRepository shopRepository;
    private final CustomerRepository customerRepository;
    private final ServiceRepository serviceRepository;
    private final ShopUserRepository shopUserRepository;

    public BookingResponse createBooking(UUID shopId, CreateBookingRequest request) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));

        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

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
            Optional<Booking> conflict = bookingRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    shopUser.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt
            );
            if (conflict.isPresent()) {
                throw conflictException(shopUser, conflict.get());
            }
        }

        Booking booking = Booking.builder()
                .shop(shop)
                .customer(customer)
                .shopUser(shopUser)
                .startsAt(startsAt)
                .endsAt(endsAt)
                .totalAmount(service.getPrice())
                .note(request.note())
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
        recalculateUnpaidStats(customer);

        String staffName = shopUser != null ? shopUser.getUser().getName() : null;
        return BookingResponse.from(booking, item, customer.getName(), staffName);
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
                    String staffName = b.getShopUser() != null ? b.getShopUser().getUser().getName() : null;
                    return BookingResponse.from(b, item, b.getCustomer().getName(), staffName);
                })
                .toList();
    }

    public BookingResponse updateBooking(UUID shopId, UUID bookingId, UpdateBookingRequest request) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        BookingItem item = bookingItemRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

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

        int totalAmount = request.totalAmount();
        int paidAmount = request.paidAmount();
        int billedAmount = Math.max(totalAmount - booking.getDiscountAmount(), 0);
        BookingStatus previousStatus = booking.getStatus();
        BookingStatus status = toBookingStatus(request.status());
        PaymentStatus paymentStatus = toPaymentStatus(status, billedAmount, paidAmount);

        booking.update(shopUser, startsAt, endsAt, status, paymentStatus, totalAmount, paidAmount, request.note());
        item.update(service, service.getName(), service.getPrice(), service.getDurationMinutes());
        adjustCustomerStatusCounters(booking.getCustomer(), previousStatus, status);
        recalculateUnpaidStats(booking.getCustomer());

        String staffName = shopUser != null ? shopUser.getUser().getName() : null;
        return BookingResponse.from(booking, item, booking.getCustomer().getName(), staffName);
    }

    // 카드/현금 등으로 나눠 결제한 내역을 추가하고 총 결제액을 다시 계산 (일정/담당자/예약상태는 건드리지 않음)
    public BookingResponse processPayment(UUID shopId, UUID bookingId, ProcessPaymentRequest request) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        BookingItem item = bookingItemRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));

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
        int paidAmount = payments.stream().mapToInt(BookingPayment::getAmount).sum();
        PaymentStatus paymentStatus = toPaymentStatus(booking.getStatus(), billedAmount, paidAmount);
        boolean wasConfirmed = booking.getPaymentConfirmedAt() != null;

        // 프론트가 '결제 삭제' 버튼을 눌렀을 때만 true로 보냄 — 결제 내역 한 줄만 지우고
        // '결제 확인'을 누르는 일반적인 경우(그래도 결제 확인은 확인이니 미수금으로 남아야 함)와
        // 구분하기 위해, "남은 결제가 없으면 리셋"처럼 추측하지 않고 이 플래그만 믿음
        boolean isFullReset = Boolean.TRUE.equals(request.resetConfirmation());
        if (isFullReset) {
            booking.resetPaymentConfirmation(totalAmount, discountAmount, paidAmount, paymentStatus, request.note());
        } else {
            booking.processPayment(totalAmount, discountAmount, paidAmount, paymentStatus, request.note());
        }
        adjustVisitCounter(booking.getCustomer(), wasConfirmed, booking.getPaymentConfirmedAt() != null);
        recalculateUnpaidStats(booking.getCustomer());

        String staffName = booking.getShopUser() != null ? booking.getShopUser().getUser().getName() : null;
        return BookingResponse.from(booking, item, booking.getCustomer().getName(), staffName, payments);
    }

    @Transactional(readOnly = true)
    public List<PaymentLineItemResponse> listPayments(UUID shopId, UUID bookingId) {
        findOwnedBooking(shopId, bookingId);
        return bookingPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId).stream()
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
        // 삭제되는 예약이 고객 집계(방문/취소/노쇼)에 반영돼 있었다면 같이 되돌려 놓음
        adjustCustomerStatusCounters(customer, booking.getStatus(), BookingStatus.CONFIRMED);
        adjustVisitCounter(customer, booking.getPaymentConfirmedAt() != null, false);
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
        // Booking.unpaidAmount는 예약 하나당 0 밑으로 안 내려가게 미리 클램프돼 저장되는데, 그걸
        // 그대로 더하면 한 예약에서 더 낸 돈(초과분)이 다른 예약의 미수금을 깎아주지 못하고
        // 그냥 사라져 버림. 그래서 여기선 클램프 전 원값(총액-할인-결제액, 음수 가능)을 다 더한
        // 다음 합계만 0으로 클램프해서, 초과 결제가 그 고객의 다른 미수금을 상쇄하게 함
        int rawTotal = confirmedBookings.stream()
                .mapToInt(b -> b.getTotalAmount() - b.getDiscountAmount() - b.getPaidAmount())
                .sum();
        int totalUnpaid = Math.max(rawTotal, 0);
        int unpaidCount = (int) confirmedBookings.stream().filter(b -> b.getUnpaidAmount() > 0).count();
        customer.updateUnpaidStats(totalUnpaid, unpaidCount);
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
}
