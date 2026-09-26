package com.olivelover.vela.domain.customer.dto;

public record BlacklistCustomerRequest(
        boolean isBlacklisted,
        String reason
) {
}
