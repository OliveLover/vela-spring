package com.olivelover.vela.domain.booking.dto;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPayment;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.booking.entity.PaymentStatus;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

public record BookingResponse(
        UUID bookingId,
        UUID customerId,
        String customerName,
        UUID shopUserId,
        String staffName,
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
        int creditDelta
) {
    public static BookingResponse from(Booking booking, BookingItem item, String customerName, String staffName) {
        return from(booking, item, customerName, staffName, List.of());
    }

    public static BookingResponse from(
            Booking booking, BookingItem item, String customerName, String staffName, List<BookingPayment> payments
    ) {
        OffsetDateTime localStartsAt = toLocalZone(booking.getStartsAt());
        OffsetDateTime localEndsAt = toLocalZone(booking.getEndsAt());
        return new BookingResponse(
                booking.getId(),
                booking.getCustomer().getId(),
                customerName,
                booking.getShopUser() != null ? booking.getShopUser().getId() : null,
                staffName,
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
                booking.getCreditDelta()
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
