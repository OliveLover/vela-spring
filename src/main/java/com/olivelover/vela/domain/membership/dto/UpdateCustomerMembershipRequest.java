package com.olivelover.vela.domain.membership.dto;

import java.time.OffsetDateTime;

// 회원권 현황 페이지에서 유효기간만 조정 — null로 보내면 무기한으로 바뀜
public record UpdateCustomerMembershipRequest(
        OffsetDateTime expiresAt
) {
}
