package com.olivelover.vela.domain.membership.dto;

import java.time.OffsetDateTime;

// "회원권·구독 조정" 화면에서 유효기간/남은 금액·횟수를 직접 조정 — expiresAt을 null로 보내면
// 무기한으로 바뀜. remainingValue는 타입(AMOUNT/COUNT)에 안 맞는 필드를 따로 안 받고, 서비스
// 레이어가 회원권 자신의 type을 보고 remaining_amount/remaining_count 중 맞는 쪽에 반영함
public record UpdateCustomerMembershipRequest(
        OffsetDateTime expiresAt,
        Integer remainingValue
) {
}
