package com.olivelover.vela.domain.consultation.service;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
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
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// 상담(2026-10-11) — Booking과 구조가 비슷하지만 서비스/결제 개념이 없어 BookingService보다
// 훨씬 작다. 시간 겹침 검사는 상담↔예약 교차 검사까지 포함(같은 상담자/담당자가 같은 시간에
// 상담과 예약 둘 다 잡혀 있으면 막음, 사용자가 명시적으로 선택한 범위)
@Component
@RequiredArgsConstructor
@Transactional
public class ConsultationService {

    private static final List<BookingStatus> OVERLAP_EXCLUDED_STATUSES =
            List.of(BookingStatus.CANCELLED, BookingStatus.NO_SHOW);

    private final ConsultationRepository consultationRepository;
    private final BookingRepository bookingRepository;
    private final ShopRepository shopRepository;
    private final CustomerRepository customerRepository;
    private final ShopUserRepository shopUserRepository;
    private final S3PhotoUrlService s3PhotoUrlService;

    // 캘린더/대시보드 카드에서 담당자 이니셜 대신 실제 사진을 보여주기 위한 presign(2026-11-24,
    // BookingService.pictureUrlOf()와 동일한 패턴)
    private String pictureUrlOf(ShopUser shopUser) {
        return shopUser != null && shopUser.getProfileImageKey() != null
                ? s3PhotoUrlService.presignGetUrl(shopUser.getProfileImageKey())
                : null;
    }

    public ConsultationResponse createConsultation(UUID shopId, CreateConsultationRequest request, UUID actorShopUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        ShopUser shopUser = resolveShopUser(shopId, request.shopUserId());

        OffsetDateTime startsAt = toOffsetDateTime(request.date().atTime(request.startTime()));
        OffsetDateTime endsAt = toOffsetDateTime(request.date().atTime(request.endTime()));
        if (!startsAt.isBefore(endsAt)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "종료 시간은 시작 시간보다 늦어야 해요.");
        }

        // BookingService.createSingleBooking()과 동일한 이유로, 겹침 체크 전에 담당자/고객 행을
        // 잠가서 동시 요청 레이스 컨디션을 막음(2026-12-13) — 같은 행을 잠그므로 예약↔상담
        // 교차 겹침 체크도 같이 직렬화됨
        if (shopUser != null) {
            shopUserRepository.findByIdForUpdate(shopUser.getId());
        }
        customerRepository.findByIdForUpdate(customer.getId());

        checkOverlap(shopUser, customer, startsAt, endsAt, null);

        Consultation consultation = Consultation.builder()
                .shop(shop)
                .customer(customer)
                .shopUser(shopUser)
                .startsAt(startsAt)
                .endsAt(endsAt)
                .note(request.note())
                .createdBy(actor)
                .build();
        consultationRepository.save(consultation);

        return ConsultationResponse.from(consultation, customer, shopUser, pictureUrlOf(shopUser));
    }

    @Transactional(readOnly = true)
    public List<ConsultationResponse> listConsultations(UUID shopId, LocalDate from, LocalDate to) {
        OffsetDateTime rangeStart = toOffsetDateTime(from.atStartOfDay());
        OffsetDateTime rangeEnd = toOffsetDateTime(to.plusDays(1).atStartOfDay());

        List<Consultation> consultations = consultationRepository.findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, rangeStart, rangeEnd);
        return consultations.stream()
                .map(c -> ConsultationResponse.from(c, c.getCustomer(), c.getShopUser(), pictureUrlOf(c.getShopUser())))
                .toList();
    }

    public ConsultationResponse updateConsultation(UUID shopId, UUID consultationId, UpdateConsultationRequest request, UUID actorShopUserId) {
        Consultation consultation = findOwnedConsultation(shopId, consultationId);
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        ShopUser shopUser = resolveShopUser(shopId, request.shopUserId());

        OffsetDateTime startsAt = toOffsetDateTime(request.date().atTime(request.startTime()));
        OffsetDateTime endsAt = toOffsetDateTime(request.date().atTime(request.endTime()));
        if (!startsAt.isBefore(endsAt)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "종료 시간은 시작 시간보다 늦어야 해요.");
        }

        // createConsultation()과 동일한 이유(2026-12-13)
        if (shopUser != null) {
            shopUserRepository.findByIdForUpdate(shopUser.getId());
        }
        customerRepository.findByIdForUpdate(consultation.getCustomer().getId());

        checkOverlap(shopUser, consultation.getCustomer(), startsAt, endsAt, consultationId);

        BookingStatus status = toConsultationStatus(request.status());
        consultation.update(shopUser, startsAt, endsAt, status, request.note(), actor);

        return ConsultationResponse.from(consultation, consultation.getCustomer(), shopUser, pictureUrlOf(shopUser));
    }

    public void deleteConsultation(UUID shopId, UUID consultationId) {
        Consultation consultation = findOwnedConsultation(shopId, consultationId);
        if (bookingRepository.existsByConsultationId(consultationId)) {
            throw new BusinessException(ErrorCode.CONSULTATION_HAS_BOOKINGS);
        }
        consultationRepository.delete(consultation);
    }

    private ShopUser resolveShopUser(UUID shopId, UUID shopUserId) {
        if (shopUserId == null) return null;
        ShopUser shopUser = shopUserRepository.findById(shopUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));
        if (!shopUser.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.STAFF_NOT_FOUND);
        }
        return shopUser;
    }

    // 자기 테이블(상담자/고객) 겹침 검사 2개 + Booking 테이블(상담자/고객) 교차 겹침 검사 2개,
    // 총 4번. excludeConsultationId는 수정 시 자기 자신을 제외하기 위함(생성 시엔 null)
    private void checkOverlap(ShopUser shopUser, Customer customer, OffsetDateTime startsAt, OffsetDateTime endsAt, UUID excludeConsultationId) {
        if (shopUser != null) {
            Optional<Consultation> conflict = excludeConsultationId == null
                    ? consultationRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                            shopUser.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt)
                    : consultationRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                            shopUser.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt, excludeConsultationId);
            if (conflict.isPresent()) {
                throw conflictException(shopUser, conflict.get().getStartsAt(), conflict.get().getEndsAt(), "상담");
            }

            Optional<Booking> bookingConflict = bookingRepository.findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                    shopUser.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt
            );
            if (bookingConflict.isPresent()) {
                throw conflictException(shopUser, bookingConflict.get().getStartsAt(), bookingConflict.get().getEndsAt(), "예약");
            }
        }

        Optional<Consultation> customerConflict = excludeConsultationId == null
                ? consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                        customer.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt)
                : consultationRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                        customer.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt, excludeConsultationId);
        if (customerConflict.isPresent()) {
            throw customerConflictException(customer, customerConflict.get().getStartsAt(), customerConflict.get().getEndsAt(), "상담");
        }

        Optional<Booking> customerBookingConflict = bookingRepository.findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
                customer.getId(), OVERLAP_EXCLUDED_STATUSES, endsAt, startsAt
        );
        if (customerBookingConflict.isPresent()) {
            throw customerConflictException(customer, customerBookingConflict.get().getStartsAt(), customerBookingConflict.get().getEndsAt(), "예약");
        }
    }

    private Consultation findOwnedConsultation(UUID shopId, UUID consultationId) {
        Consultation consultation = consultationRepository.findById(consultationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CONSULTATION_NOT_FOUND));
        if (!consultation.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CONSULTATION_NOT_FOUND);
        }
        return consultation;
    }

    private BookingStatus toConsultationStatus(String frontendStatus) {
        return switch (frontendStatus) {
            case "cancelled" -> BookingStatus.CANCELLED;
            case "noshow" -> BookingStatus.NO_SHOW;
            case "in_progress" -> BookingStatus.IN_PROGRESS;
            default -> BookingStatus.CONFIRMED;
        };
    }

    private OffsetDateTime toOffsetDateTime(LocalDateTime localDateTime) {
        return OffsetDateTime.of(localDateTime, ZoneId.systemDefault().getRules().getOffset(Instant.now()));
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
        return new BusinessException(ErrorCode.CONSULTATION_TIME_CONFLICT, message);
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
        return new BusinessException(ErrorCode.CONSULTATION_TIME_CONFLICT, message);
    }
}
