package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ProcessPaymentRequest(

        // 항상 할인 전 원가. 실제 청구액은 totalAmount - discountAmount
        @NotNull(message = "총 금액을 입력해주세요.")
        Integer totalAmount,

        Integer discountAmount,

        // 이번에 새로 추가할 결제 내역 (카드/현금 등으로 나눠 결제한 각 줄). 새 결제 없이 금액/메모만 고칠 때는 빈 배열.
        @Valid
        List<PaymentLineItemRequest> payments,

        // 이미 저장된 결제 내역 중 이번에 고친 줄 / 지운 줄 — 새 결제와 한 번에 같이 반영(전부 한 트랜잭션)
        @Valid
        List<PaymentLineItemUpdateRequest> updatedPayments,

        List<UUID> deletedPaymentIds,

        // 직원이 '선결제 잔액 사용'을 명시적으로 선택했을 때만 보냄(자동 적용 안 함). 고객 크레딧
        // 잔액/남은 미수금을 넘지 않게 서버에서 clamp함
        Integer applyCreditAmount,

        // 직원이 '회원권 차감'으로 특정 회원권을 선택했을 때만 보냄. 금액형은 남은 청구액만큼(남은
        // 잔액 한도 내) 차감, 횟수형은 이 예약의 시술과 연결된 회원권만 허용하고 1회 차감으로
        // 남은 청구액 전부를 커버함
        UUID useMembershipId,

        // 직원이 '구독 차감'으로 특정 구독 항목을 선택했을 때만 보냄. 회원권 횟수형과 같은 고정
        // 1회 차감으로 남은 청구액 전부를 커버함(항목에 묶인 서비스와 이 예약의 시술이 일치해야 함)
        UUID useSubscriptionItemId,

        String note,

        // 결제 정보 모달의 '결제 삭제'(전체 삭제) 버튼에서만 true로 보냄 — 결제 내역 줄 하나만
        // 지우고 '결제 확인'을 누르는 일반적인 경우와 구분하기 위함. true면 예약을 '결제 확인 전'
        // 상태로 완전히 되돌림(시술중이었어도 예약 상태로)
        Boolean resetConfirmation,

        // 수납 처리(CheckoutPage)에서 회원권/구독/크레딧과 한 번에 묶어 결제했을 때만 프론트가 보냄 —
        // 일반 결제는 null
        UUID checkoutId
) {
}
