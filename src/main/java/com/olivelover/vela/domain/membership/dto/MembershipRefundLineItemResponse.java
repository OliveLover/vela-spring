package com.olivelover.vela.domain.membership.dto;

import com.olivelover.vela.domain.membership.entity.MembershipRefund;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record MembershipRefundLineItemResponse(
        UUID refundId,
        String method,
        int amount,
        String refundedByName,
        String note,
        OffsetDateTime refundedAt
) {
    public static MembershipRefundLineItemResponse from(MembershipRefund refund) {
        return new MembershipRefundLineItemResponse(
                refund.getId(),
                refund.getMethod().name(),
                refund.getAmount(),
                refund.getRefundedBy() != null ? refund.getRefundedBy().getUser().getName() : null,
                refund.getNote(),
                refund.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }
}
