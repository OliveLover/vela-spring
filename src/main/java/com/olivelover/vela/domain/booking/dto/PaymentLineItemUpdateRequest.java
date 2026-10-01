package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record PaymentLineItemUpdateRequest(

        @NotNull(message = "수정할 결제 내역을 지정해주세요.")
        UUID paymentId,

        @NotNull(message = "결제 방법을 선택해주세요.")
        String method,

        @NotNull(message = "결제 금액을 입력해주세요.")
        @Positive(message = "결제 금액은 0원보다 커야 해요.")
        Integer amount
) {
}
