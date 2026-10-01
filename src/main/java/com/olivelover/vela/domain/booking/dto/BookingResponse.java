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
        List<PaymentLineItemResponse> payments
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
                payments.stream().map(PaymentLineItemResponse::from).toList()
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
