package com.olivelover.vela.domain.customer.dto;

import com.olivelover.vela.domain.customer.entity.Gender;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;

public record CreateCustomerRequest(

        @NotBlank(message = "이름을 입력해주세요.")
        String name,

        @NotBlank(message = "전화번호를 입력해주세요.")
        String phone,

        String memo,

        LocalDate birthDate,

        Gender gender
) {
}
