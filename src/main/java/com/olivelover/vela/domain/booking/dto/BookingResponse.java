package com.olivelover.vela.domain.booking.dto;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPayment;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.booking.entity.PaymentStatus;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.entity.Gender;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.user.entity.Role;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public record BookingResponse(
        UUID bookingId,
        UUID customerId,
        String customerName,
        // "예약 이력" 화면에서 동명이인을 구별하는 용도로 추가(2026-10-06) — phone은 고객 필수값이라
        // 항상 있고, birthDate/gender는 고객 선택 입력이라 null일 수 있음
        String customerPhone,
        LocalDate customerBirthDate,
        Gender customerGender,
        UUID shopUserId,
        String staffName,
        // 담당자 이름 앞에 직급(OWNER/MANAGER/STAFF) 배지를 붙이는 용도로 추가(2026-10-06) —
        // shopUser가 없으면(담당자 미지정) null
        Role staffRole,
        UUID serviceId,
        String serviceName,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        String status,
        String note,
        int totalAmount,
        int discountAmount,
        int paidAmount,
        int unpaidAmount,
        List<PaymentLineItemResponse> payments,
        // 이 예약이 현재 사용 중인 회원권(있으면) — booking_payments엔 안 남는 회원권 차감을
        // 결제 모달 재조회 시 다시 보여주고(기존 카드/현금 내역처럼) 삭제도 가능하게 하기 위함.
        // 이름/타입 등은 프론트가 이미 불러온 고객 회원권 목록에서 이 id로 찾아서 조합
        UUID membershipId,
        int membershipAmount,
        // 구독도 같은 이유로 노출 — 결제 모달 재조회 시 '구독 차감'도 회원권처럼 한 줄로 복원
        UUID subscriptionItemId,
        int subscriptionAmount,
        // 이 예약이 고객 선결제 크레딧에 끼친 순영향(양수=소비) — 같은 이유로 노출. 결제 모달을
        // 다시 열었을 때 '선결제 차감'도 회원권처럼 한 줄로 복원해서 보여주고 삭제 가능하게 함
        int creditDelta,
        // "예약 이력" 화면 맨 끝 컬럼용(2026-10-06) — 담당자(shopUser, 시술 맡는 직원)와 달리
        // 이 예약을 실제로 시스템에 등록/수정한 사람. 기존 예약은 소급 기록이 없어 둘 다 null일 수 있음
        String createdByName,
        String updatedByName,
        // "수납 이력" 화면용(2026-10-07) — 결제가 처리된 시각과 처리한 사람. updatedByName은 메모
        // 수정 등으로도 바뀌어서 결제 처리자를 못 가리키므로 별도 필드로 분리
        OffsetDateTime paidAt,
        String paidByName,
        // 한 방문·여러 서비스 그룹 예약용(2026-10-07) — 이 값이 있으면 그룹 결제 화면으로 안내 가능.
        // 단건 예약은 계속 null
        UUID bookingGroupId,
        // 그룹 전체에 대한 메모(2026-10-08) — 서비스별 note와 별개, 그룹에 속한 모든 예약 응답에
        // 같은 값이 실려 내려감(별도 조회 없이 프론트가 바로 씀). 단건 예약은 계속 null
        String groupNote,
        // "수납 이력" 화면에서 같은 그룹의 예약들을 서비스별로 안 쪼개고 한 줄로 합친 행인지
        // (2026-10-09) — true면 금액/서비스명 등은 그룹 전체 합산값이고, 상세보기는
        // groupBookingIds에 담긴 예약들을 전부 대상으로 해야 함. 일반 예약 응답은 항상 false
        boolean isGroupRow,
        List<UUID> groupBookingIds
) {
    public static BookingResponse from(Booking booking, BookingItem item, Customer customer, ShopUser shopUser) {
        return from(booking, item, customer, shopUser, List.of());
    }

    public static BookingResponse from(
            Booking booking, BookingItem item, Customer customer, ShopUser shopUser, List<BookingPayment> payments
    ) {
        OffsetDateTime localStartsAt = toLocalZone(booking.getStartsAt());
        OffsetDateTime localEndsAt = toLocalZone(booking.getEndsAt());
        return new BookingResponse(
                booking.getId(),
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getBirthDate(),
                customer.getGender(),
                shopUser != null ? shopUser.getId() : null,
                shopUser != null ? shopUser.getUser().getName() : null,
                shopUser != null ? shopUser.getRole() : null,
                item.getService() != null ? item.getService().getId() : null,
                item.getName(),
                localStartsAt.toLocalDate(),
                localStartsAt.toLocalTime(),
                localEndsAt.toLocalTime(),
                toFrontendStatus(booking.getStatus(), booking.getPaymentStatus(), booking.getUnpaidAmount(), booking.getPaymentConfirmedAt() != null),
                booking.getNote(),
                booking.getTotalAmount(),
                booking.getDiscountAmount(),
                booking.getPaidAmount(),
                booking.getUnpaidAmount(),
                payments.stream().map(PaymentLineItemResponse::from).toList(),
                booking.getMembershipId(),
                booking.getMembershipDelta(),
                booking.getSubscriptionItemId(),
                booking.getSubscriptionDelta(),
                booking.getCreditDelta(),
                booking.getCreatedBy() != null ? booking.getCreatedBy().getUser().getName() : null,
                booking.getUpdatedBy() != null ? booking.getUpdatedBy().getUser().getName() : null,
                booking.getPaymentConfirmedAt() != null ? toLocalZone(booking.getPaymentConfirmedAt()) : null,
                booking.getPaidBy() != null ? booking.getPaidBy().getUser().getName() : null,
                booking.getBookingGroup() != null ? booking.getBookingGroup().getId() : null,
                booking.getBookingGroup() != null ? booking.getBookingGroup().getNote() : null,
                false,
                List.of()
        );
    }

    // "수납 이력" 화면용 — 같은 그룹(같은 방문)에 속한 예약들을 서비스별로 쪼개지 않고 한 줄로
    // 합쳐서 보여주기 위한 합산 행(2026-10-09). bookings는 시작 시간 순으로 미리 정렬돼 있어야 함
    public static BookingResponse fromGroup(
            List<Booking> bookings, Map<UUID, BookingItem> itemByBookingId, List<BookingGroupPayment> groupPayments
    ) {
        Booking first = bookings.get(0);
        Customer customer = first.getCustomer();
        OffsetDateTime localStartsAt = toLocalZone(first.getStartsAt());
        OffsetDateTime localEndsAt = toLocalZone(
                bookings.stream().map(Booking::getEndsAt).max(Comparator.naturalOrder()).orElse(first.getEndsAt())
        );

        String serviceName = bookings.stream()
                .map(b -> itemByBookingId.get(b.getId()).getName())
                .collect(Collectors.joining(", "));
        List<String> staffNames = bookings.stream()
                .map(b -> b.getShopUser() != null ? b.getShopUser().getUser().getName() : null)
                .filter(name -> name != null)
                .collect(Collectors.toCollection(LinkedHashSet::new))
                .stream().toList();
        String staffName = staffNames.isEmpty() ? null : String.join(", ", staffNames);

        // 노쇼/취소는 이미 금액이 0으로 처리돼 있어서 합산에 영향 없음(수납 화면과 동일한 전제)
        boolean anyUnpaid = bookings.stream().anyMatch(b ->
                "unpaid".equals(toFrontendStatus(b.getStatus(), b.getPaymentStatus(), b.getUnpaidAmount(), b.getPaymentConfirmedAt() != null)));
        String status = anyUnpaid ? "unpaid" : "paid";

        OffsetDateTime latestPaidAt = bookings.stream()
                .map(Booking::getPaymentConfirmedAt)
                .filter(paidAt -> paidAt != null)
                .max(Comparator.naturalOrder())
                .map(BookingResponse::toLocalZone)
                .orElse(null);
        String paidByName = bookings.stream()
                .map(b -> b.getPaidBy() != null ? b.getPaidBy().getUser().getName() : null)
                .filter(name -> name != null)
                .findFirst()
                .orElse(null);

        return new BookingResponse(
                first.getId(),
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getBirthDate(),
                customer.getGender(),
                null,
                staffName,
                null,
                null,
                serviceName,
                localStartsAt.toLocalDate(),
                localStartsAt.toLocalTime(),
                localEndsAt.toLocalTime(),
                status,
                null,
                bookings.stream().mapToInt(Booking::getTotalAmount).sum(),
                bookings.stream().mapToInt(Booking::getDiscountAmount).sum(),
                bookings.stream().mapToInt(Booking::getPaidAmount).sum(),
                bookings.stream().mapToInt(Booking::getUnpaidAmount).sum(),
                groupPayments.stream().map(PaymentLineItemResponse::from).toList(),
                null,
                bookings.stream().mapToInt(Booking::getMembershipDelta).sum(),
                null,
                bookings.stream().mapToInt(Booking::getSubscriptionDelta).sum(),
                bookings.stream().mapToInt(Booking::getCreditDelta).sum(),
                null,
                null,
                latestPaidAt,
                paidByName,
                first.getBookingGroup().getId(),
                first.getBookingGroup().getNote(),
                true,
                bookings.stream().map(Booking::getId).toList()
        );
    }

    // DB에서 읽은 OffsetDateTime은 UTC 오프셋으로 내려올 수 있어 날짜/시간 추출 전 로컬 타임존으로 변환
    private static OffsetDateTime toLocalZone(OffsetDateTime dateTime) {
        return dateTime.atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
    }

    // 프론트가 아직 예약상태/결제상태를 하나로 합친 옛 모델을 쓰고 있어 임시로 매핑
    // (상태전이/결제 기능 붙일 때 프론트 모델도 같이 정리 예정)
    private static String toFrontendStatus(
            BookingStatus status, PaymentStatus paymentStatus, int unpaidAmount, boolean paymentConfirmed
    ) {
        if (status == BookingStatus.CANCELLED) return "cancelled";
        if (status == BookingStatus.NO_SHOW) return "noshow";
        if (paymentStatus == PaymentStatus.PAID) return "paid";
        if (paymentStatus == PaymentStatus.PARTIAL) return "unpaid";
        // '결제 확인'은 눌렀는데 한 푼도 못 받은 경우(0원) — 아직 결제 확인을 안 누른(아직 체크아웃
        // 전인) 예약과 구분해서 미수금으로 보여줌. unpaidAmount===0(할인으로 다 깎인 경우 등)이면 제외
        if (paymentConfirmed && unpaidAmount > 0) return "unpaid";
        if (status == BookingStatus.IN_PROGRESS) return "in_progress";
        return "confirmed";
    }
}
