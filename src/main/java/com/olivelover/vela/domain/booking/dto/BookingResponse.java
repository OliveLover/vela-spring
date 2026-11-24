package com.olivelover.vela.domain.booking.dto;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPayment;
import com.olivelover.vela.domain.booking.entity.BookingRefund;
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
        // 예약을 처음 등록한 시점에 발급되는 "YYYYMMDD-순번" 예약번호(2026-10-10) — 수납번호와는
        // 별개 순번이고, 결제 여부/재수정과 무관하게 계속 유지됨. 그룹 예약이면 그룹
        // (BookingGroup.bookingNumber)이 발급한 번호를 그대로 씀
        String bookingNumber,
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
        // 환불 내역(2026-10-10) — 결제 내역과 마찬가지로 N+1 피하려고 목록 조회에서는 항상 빈
        // 배열이고, 환불 처리 응답/단건 환불 내역 조회(GET /bookings/{id}/refunds)에서만 채워짐
        List<RefundLineItemResponse> refunds,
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
        // 결제 확인을 처음 누른 시점에 발급되는 "YYYYMMDD-순번" 수납번호(2026-10-10) — 그룹 예약이면
        // 그룹(BookingGroup.receiptNumber)이 발급한 번호를 그대로 씀. 아직 결제 전이면 null
        String receiptNumber,
        // 한 방문·여러 서비스 그룹 예약용(2026-10-07) — 이 값이 있으면 그룹 결제 화면으로 안내 가능.
        // 단건 예약은 계속 null
        UUID bookingGroupId,
        // 그룹 전체에 대한 메모(2026-10-08) — 서비스별 note와 별개, 그룹에 속한 모든 예약 응답에
        // 같은 값이 실려 내려감(별도 조회 없이 프론트가 바로 씀). 단건 예약은 계속 null
        String groupNote,
        // 수납 처리(CheckoutPage)에서 회원권/구독/크레딧과 한 번에 묶어 결제했을 때만 값이 있는
        // 꼬리표(2026-10-14) — bookingGroupId(방문 단위 묶음)와는 완전히 별개 축. 그룹 합산 행
        // (fromGroup)은 서비스별로 서로 다른 checkoutId를 가질 수 있어 항상 null
        UUID checkoutId,
        // "수납 이력" 화면에서 같은 그룹의 예약들을 서비스별로 안 쪼개고 한 줄로 합친 행인지
        // (2026-10-09) — true면 금액/서비스명 등은 그룹 전체 합산값이고, 상세보기는
        // groupBookingIds에 담긴 예약들을 전부 대상으로 해야 함. 일반 예약 응답은 항상 false
        boolean isGroupRow,
        List<UUID> groupBookingIds,
        // 이 예약이 어느 상담에서 나왔는지(2026-10-11) — 상담에서 "예약 잡기"로 만든 예약만 값이
        // 있고, 그 외엔 null. 그룹 합산 행(fromGroup)도 null로 내려감
        UUID consultationId,
        // 시술 전/후 사진(2026-10-13) — payments/refunds와 같은 이유로 목록 조회에서는 보통
        // 빈 배열이고, 고객별 예약 이력 조회(GET /customers/{id}/bookings)에서만 채워짐.
        // 그룹 합산 행(fromGroup)은 서비스별 사진 개념이 없어 항상 빈 배열
        List<BookingPhotoResponse> beforePhotos,
        List<BookingPhotoResponse> afterPhotos,
        // 담당자 프로필 사진(2026-11-24) — 대시보드/캘린더 카드에서 이니셜 대신 실제 사진을 보여주기
        // 위함. presign은 BookingService에서 미리 계산해서 넘겨줌(이 DTO는 정적 팩토리라 S3 빈을
        // 직접 못 씀, BookingPhotoResponse와 동일한 패턴). 담당자 미지정/그룹 합산 행이면 null
        String staffPictureUrl
) {
    public static BookingResponse from(Booking booking, BookingItem item, Customer customer, ShopUser shopUser, String staffPictureUrl) {
        return from(booking, item, customer, shopUser, List.of(), staffPictureUrl);
    }

    public static BookingResponse from(
            Booking booking, BookingItem item, Customer customer, ShopUser shopUser, List<BookingPayment> payments,
            String staffPictureUrl
    ) {
        return from(booking, item, customer, shopUser, payments, List.of(), staffPictureUrl);
    }

    public static BookingResponse from(
            Booking booking, BookingItem item, Customer customer, ShopUser shopUser,
            List<BookingPayment> payments, List<BookingRefund> refunds, String staffPictureUrl
    ) {
        return from(booking, item, customer, shopUser, payments, refunds, List.of(), List.of(), staffPictureUrl);
    }

    public static BookingResponse from(
            Booking booking, BookingItem item, Customer customer, ShopUser shopUser,
            List<BookingPayment> payments, List<BookingRefund> refunds,
            List<BookingPhotoResponse> beforePhotos, List<BookingPhotoResponse> afterPhotos,
            String staffPictureUrl
    ) {
        OffsetDateTime localStartsAt = toLocalZone(booking.getStartsAt());
        OffsetDateTime localEndsAt = toLocalZone(booking.getEndsAt());
        return new BookingResponse(
                booking.getId(),
                booking.getBookingGroup() != null ? booking.getBookingGroup().getBookingNumber() : booking.getBookingNumber(),
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getBirthDate(),
                customer.getGender(),
                shopUser != null ? shopUser.getId() : null,
                shopUser != null ? shopUser.getName() : null,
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
                refunds.stream().map(RefundLineItemResponse::from).toList(),
                booking.getMembershipId(),
                booking.getMembershipDelta(),
                booking.getSubscriptionItemId(),
                booking.getSubscriptionDelta(),
                booking.getCreditDelta(),
                booking.getCreatedBy() != null ? booking.getCreatedBy().getName() : null,
                booking.getUpdatedBy() != null ? booking.getUpdatedBy().getName() : null,
                booking.getPaymentConfirmedAt() != null ? toLocalZone(booking.getPaymentConfirmedAt()) : null,
                booking.getPaidBy() != null ? booking.getPaidBy().getName() : null,
                // 영수증 번호는 결제 당시 실제로 쓰인 경로(단건 processPayment는 예약 자신에,
                // 그룹결제 processGroupPayment는 그룹에 찍음)를 따라가야 함 — 그룹이 있어도 1개짜리
                // 그룹(단건 결제 경로를 탄)은 그룹 쪽 영수증번호가 비어 있으니 예약 자신 걸로 폴백
                booking.getBookingGroup() != null && booking.getBookingGroup().getReceiptNumber() != null
                        ? booking.getBookingGroup().getReceiptNumber() : booking.getReceiptNumber(),
                booking.getBookingGroup() != null ? booking.getBookingGroup().getId() : null,
                booking.getBookingGroup() != null ? booking.getBookingGroup().getNote() : null,
                booking.getCheckoutId(),
                false,
                List.of(),
                booking.getConsultation() != null ? booking.getConsultation().getId() : null,
                beforePhotos,
                afterPhotos,
                staffPictureUrl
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
                .map(b -> b.getShopUser() != null ? b.getShopUser().getName() : null)
                .filter(name -> name != null)
                .collect(Collectors.toCollection(LinkedHashSet::new))
                .stream().toList();
        String staffName = staffNames.isEmpty() ? null : String.join(", ", staffNames);

        // 노쇼/취소는 이미 금액이 0으로 처리돼 있어서 합산에 영향 없음(수납 화면과 동일한 전제).
        // 그룹 환불은 항상 소속 예약 전체를 한 번에 REFUNDED로 바꾸는 원자적 동작이라, 하나라도
        // REFUNDED면 전부 REFUNDED인 게 정상이지만 혹시 몰라 anyMatch로 안전하게 판단
        boolean anyRefunded = bookings.stream().anyMatch(b -> b.getPaymentStatus() == PaymentStatus.REFUNDED);
        boolean anyUnpaid = bookings.stream().anyMatch(b ->
                "unpaid".equals(toFrontendStatus(b.getStatus(), b.getPaymentStatus(), b.getUnpaidAmount(), b.getPaymentConfirmedAt() != null)));
        String status = anyRefunded ? "refunded" : (anyUnpaid ? "unpaid" : "paid");

        OffsetDateTime latestPaidAt = bookings.stream()
                .map(Booking::getPaymentConfirmedAt)
                .filter(paidAt -> paidAt != null)
                .max(Comparator.naturalOrder())
                .map(BookingResponse::toLocalZone)
                .orElse(null);
        String paidByName = bookings.stream()
                .map(b -> b.getPaidBy() != null ? b.getPaidBy().getName() : null)
                .filter(name -> name != null)
                .findFirst()
                .orElse(null);

        return new BookingResponse(
                first.getId(),
                first.getBookingGroup().getBookingNumber(),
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
                List.of(),
                null,
                bookings.stream().mapToInt(Booking::getMembershipDelta).sum(),
                null,
                bookings.stream().mapToInt(Booking::getSubscriptionDelta).sum(),
                bookings.stream().mapToInt(Booking::getCreditDelta).sum(),
                null,
                null,
                latestPaidAt,
                paidByName,
                first.getBookingGroup().getReceiptNumber(),
                first.getBookingGroup().getId(),
                first.getBookingGroup().getNote(),
                null,
                true,
                bookings.stream().map(Booking::getId).toList(),
                null,
                List.of(),
                List.of(),
                null
        );
    }

    // DB에서 읽은 OffsetDateTime은 UTC 오프셋으로 내려올 수 있어 날짜/시간 추출 전 로컬 타임존으로 변환
    private static OffsetDateTime toLocalZone(OffsetDateTime dateTime) {
        return dateTime.atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
    }

    // 프론트가 아직 예약상태/결제상태를 하나로 합친 옛 모델을 쓰고 있어 임시로 매핑
    // (상태전이/결제 기능 붙일 때 프론트 모델도 같이 정리 예정) — DashboardService의 직원용
    // 요약(본인 오늘 예약 목록)에서도 그대로 재사용하기 위해 public으로 둠
    public static String toFrontendStatus(
            BookingStatus status, PaymentStatus paymentStatus, int unpaidAmount, boolean paymentConfirmed
    ) {
        if (paymentStatus == PaymentStatus.REFUNDED) return "refunded";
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
