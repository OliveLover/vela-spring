package com.olivelover.vela.domain.customer.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateCustomerRequest(

        @NotBlank(message = "이름을 입력해주세요.")
        String name,

        @NotBlank(message = "전화번호를 입력해주세요.")
        String phone,

        String memo
) {
}
