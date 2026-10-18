package com.olivelover.vela.domain.dashboard.dto;

import java.util.UUID;

public record UnpaidCustomerResponse(UUID customerId, String name, int unpaidAmount, int unpaidCount) {
}
