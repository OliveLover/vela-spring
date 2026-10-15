package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Entity
@Table(name = "bookings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Booking extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    // 담당자 미지정 허용
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_user_id")
    private ShopUser shopUser;

    @Column(name = "starts_at", nullable = false)
    private OffsetDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private OffsetDateTime endsAt;

    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "total_amount", nullable = false)
    private int totalAmount;

    @Column(name = "discount_amount", nullable = false)
    private int discountAmount;

    @Column(name = "paid_amount", nullable = false)
    private int paidAmount;

    @Column(name = "unpaid_amount", nullable = false)
    private int unpaidAmount;

    @Column(name = "payment_status", nullable = false, length = 20)
    private PaymentStatus paymentStatus;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    // '결제 확인'을 한 번이라도 눌렀는지(0원이어도) — 아직 체크아웃 전인 예약과 "결제 처리는
    // 했는데 한 푼도 못 받은" 예약을 구분하는 용도. 전자는 파란색(confirmed), 후자는 주황색(미수금)으로 보여줌
    @Column(name = "payment_confirmed_at")
    private OffsetDateTime paymentConfirmedAt;

    // 이 예약이 고객 크레딧 잔액에 끼친 순영향(양수=잔액에서 끌어다 씀, 음수=이 예약의 초과결제가
    // 잔액으로 적립됨). 결제 재수정/삭제 시 이 값만큼 고객 잔액을 되돌린 뒤 다시 계산함
    @Column(name = "credit_delta", nullable = false)
    private int creditDelta;

    // 이 예약이 사용한 회원권(있으면) — 재수정/삭제 시 이 회원권의 남은 금액/횟수를 되돌리기 위해 필요
    @Column(name = "membership_id")
    private UUID membershipId;

    // 그 회원권 사용이 이 예약의 미수금 계산에서 커버한 금액(원 단위, credit_delta와 같은 역할)
    @Column(name = "membership_delta", nullable = false)
    private int membershipDelta;

    // 이 예약이 사용한 구독 항목(있으면) — 재수정/삭제 시 이 항목의 남은 횟수를 되돌리기 위해 필요
    @Column(name = "subscription_item_id")
    private UUID subscriptionItemId;

    // 그 구독 사용이 이 예약의 미수금 계산에서 커버한 금액(원 단위) — 구독은 1회 사용 = 전액 커버
    @Column(name = "subscription_delta", nullable = false)
    private int subscriptionDelta;

    // "예약 이력" 화면의 접수자/변경자 컬럼용(2026-10-06). shopUser(담당자, 시술을 맡는 직원)와는
    // 다른 개념 — 이건 그 시점에 로그인해서 API를 호출한 사람. 기존 예약엔 소급 적용 안 해서 둘 다
    // null일 수 있음
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_shop_user_id")
    private ShopUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    // "수납 이력" 화면용(2026-10-07) — updatedBy는 메모 수정 등으로도 덮어써져서 결제 처리자를
    // 못 가리키므로 분리. processPayment()에서만 채워지고, 결제 확인을 되돌리면(resetPaymentConfirmation) null로 비움
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "paid_by_shop_user_id")
    private ShopUser paidBy;

    // 한 방문에 서로 다른 시간/서비스/담당자로 여러 건 예약했을 때 묶어서 한 번에 결제하기 위한
    // 꼬리표(2026-10-07) — 단건 예약은 계속 null. 그룹 자체엔 금액 필드가 없고, 결제는 그룹에 속한
    // 각 Booking에 기존 로직 그대로 적용된 뒤 결제수단만 그룹 합계 기준으로 한 번에 나눠 들어감
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_group_id")
    private BookingGroup bookingGroup;

    // 결제 확인을 처음 누른 시점에 한 번만 발급되는 "YYYYMMDD-순번" 수납번호(2026-10-10) — 그룹에
    // 속한 예약은 그룹(BookingGroup.receiptNumber) 쪽에만 발급되고 이 필드는 계속 null로 남음
    @Column(name = "receipt_number", length = 20)
    private String receiptNumber;

    // 예약을 처음 등록한 시점에 한 번만 발급되는 "YYYYMMDD-순번" 예약번호(2026-10-10) — 수납번호와는
    // 완전히 별개 순번. 그룹에 속한 예약은 그룹(BookingGroup.bookingNumber) 쪽에만 발급되고 이
    // 필드는 계속 null로 남음. 결제 재수정/삭제와 무관하게 예약이 존재하는 한 계속 유지됨
    @Column(name = "booking_number", length = 20)
    private String bookingNumber;

    // 이 예약이 어느 상담에서 나왔는지(2026-10-11) — 상담 상세에서 "예약 잡기"로 만든 예약만 값이
    // 있고, 그 외엔 계속 null. 한 상담에서 여러 예약이 나올 수 있어 FK는 Booking 쪽에 둠. 생성
    // 시점에 한 번만 세팅되고 다시 바뀌지 않아 별도 뮤테이터 없음
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consultation_id")
    private Consultation consultation;

    // 수납 처리(CheckoutPage)에서 회원권/구독/크레딧과 한 번에 묶어 결제했을 때만 값이 있는
    // 꼬리표(2026-10-14) — booking_group_id(방문 단위 묶음, 생성 시점 발급)와는 완전히 별개.
    // processPayment()에서만 세팅됨(예약 생성 시점엔 아직 결제 전이라 builder엔 없음)
    @Column(name = "checkout_id")
    private UUID checkoutId;

    @Builder
    private Booking(Shop shop, Customer customer, ShopUser shopUser, OffsetDateTime startsAt,
                     OffsetDateTime endsAt, int totalAmount, String note, ShopUser createdBy,
                     BookingGroup bookingGroup, Consultation consultation) {
        this.shop = shop;
        this.customer = customer;
        this.shopUser = shopUser;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.totalAmount = totalAmount;
        this.note = note;
        this.bookingGroup = bookingGroup;
        this.consultation = consultation;
        // 관리자가 직접 등록하는 예약이라 바로 확정 상태로 시작 (대기 승인 절차 없음)
        this.status = BookingStatus.CONFIRMED;
        this.paidAmount = 0;
        this.unpaidAmount = totalAmount;
        this.paymentStatus = PaymentStatus.UNPAID;
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
    }

    public void update(ShopUser shopUser, OffsetDateTime startsAt, OffsetDateTime endsAt, BookingStatus status,
                        PaymentStatus paymentStatus, int totalAmount, int paidAmount, String note, ShopUser updatedBy) {
        this.shopUser = shopUser;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.status = status;
        this.paymentStatus = paymentStatus;
        this.totalAmount = totalAmount;
        this.paidAmount = paidAmount;
        this.unpaidAmount = Math.max(totalAmount - this.discountAmount - paidAmount - Math.max(this.creditDelta, 0)
                - Math.max(this.membershipDelta, 0) - Math.max(this.subscriptionDelta, 0), 0);
        this.note = note;
        this.updatedBy = updatedBy;
    }

    // 결제 처리 전용 — 일정/담당자/예약상태(취소·노쇼 등)는 건드리지 않고 금액·결제상태·메모만 갱신
    // totalAmount는 항상 할인 전 원가, 실제 청구액은 totalAmount - discountAmount
    // creditDelta는 이번 결제로 크레딧 잔액에 끼친 순영향(양수=소비, 음수=적립), membershipDelta/
    // subscriptionDelta는 회원권/구독 사용이 커버한 금액 — unpaidAmount는 이 세 소비분까지 합쳐서 계산
    public void processPayment(int totalAmount, int discountAmount, int paidAmount, int creditDelta,
                                UUID membershipId, int membershipDelta, UUID subscriptionItemId, int subscriptionDelta,
                                PaymentStatus paymentStatus, String note, ShopUser updatedBy) {
        this.totalAmount = totalAmount;
        this.discountAmount = discountAmount;
        this.paidAmount = paidAmount;
        this.creditDelta = creditDelta;
        this.membershipId = membershipId;
        this.membershipDelta = membershipDelta;
        this.subscriptionItemId = subscriptionItemId;
        this.subscriptionDelta = subscriptionDelta;
        this.unpaidAmount = Math.max(totalAmount - discountAmount - paidAmount - Math.max(creditDelta, 0)
                - Math.max(membershipDelta, 0) - Math.max(subscriptionDelta, 0), 0);
        this.paymentStatus = paymentStatus;
        this.note = note;
        this.paymentConfirmedAt = OffsetDateTime.now();
        this.updatedBy = updatedBy;
        this.paidBy = updatedBy;
    }

    // 결제 확인을 처음 누른 순간(재수정 때는 이미 번호가 있으니 다시 안 부름)에만 BookingService가 호출
    public void assignReceiptNumber(String receiptNumber) {
        this.receiptNumber = receiptNumber;
    }

    // 예약 생성 직후 한 번만 BookingService가 호출 — 그룹에 속한 예약이면 안 부르고 그룹 쪽에만 발급함
    public void assignBookingNumber(String bookingNumber) {
        this.bookingNumber = bookingNumber;
    }

    // 수납 처리에서 checkout_id가 왔을 때만 processPayment()가 호출
    public void markCheckoutId(UUID checkoutId) {
        this.checkoutId = checkoutId;
    }

    // 결제 정보 모달의 '결제 삭제'로 결제 내역을 전부 지울 때 씀 — "예약 상태로 돌아갑니다"라고
    // 안내하는 동작이라, '결제 확인을 한 번이라도 눌렀다'는 표시(paymentConfirmedAt)뿐 아니라
    // 시술중 상태였다면 그것도 예약(CONFIRMED)으로 같이 되돌림(취소·노쇼는 안 건드림). 크레딧/회원권/
    // 구독 잔액에 끼쳤던 영향은 호출 전에 BookingService가 이미 되돌려놨으므로 여기선 0으로 리셋만 함
    public void resetPaymentConfirmation(int totalAmount, int discountAmount, int paidAmount, PaymentStatus paymentStatus, String note, ShopUser updatedBy) {
        this.totalAmount = totalAmount;
        this.discountAmount = discountAmount;
        this.paidAmount = paidAmount;
        this.creditDelta = 0;
        this.membershipId = null;
        this.membershipDelta = 0;
        this.subscriptionItemId = null;
        this.subscriptionDelta = 0;
        this.unpaidAmount = Math.max(totalAmount - discountAmount - paidAmount, 0);
        this.paymentStatus = paymentStatus;
        this.note = note;
        this.paymentConfirmedAt = null;
        this.paidBy = null;
        this.receiptNumber = null;
        if (this.status == BookingStatus.IN_PROGRESS) {
            this.status = BookingStatus.CONFIRMED;
        }
        this.updatedBy = updatedBy;
    }

    // 환불 처리 — 서비스는 이미 제공된 거라 totalAmount/discountAmount/paidAmount/membershipId 등
    // "그 시점에 실제로 결제됐던 내역"은 전부 그대로 둠(이력 보존). creditRefundAmount만큼 이
    // 예약이 썼던 선결제 크레딧 소비분을 줄이고(0 밑으로는 안 내려감), unpaidAmount는 더 받을 게
    // 없으므로 0으로, paymentStatus를 REFUNDED(터미널 상태, 재결제/재수정 불가)로 바꿈
    public void markRefunded(int creditRefundAmount, ShopUser updatedBy) {
        this.creditDelta = Math.max(this.creditDelta - creditRefundAmount, 0);
        this.unpaidAmount = 0;
        this.paymentStatus = PaymentStatus.REFUNDED;
        this.updatedBy = updatedBy;
    }
}
