package com.olivelover.vela.domain.service.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateServiceRequest(

        @NotBlank(message = "서비스명을 입력해주세요.")
        String name,

        @NotNull(message = "가격을 입력해주세요.")
        @Min(value = 0, message = "가격은 0 이상이어야 합니다.")
        Integer price,

        @NotNull(message = "소요 시간을 입력해주세요.")
        @Min(value = 1, message = "소요 시간은 1분 이상이어야 합니다.")
        Integer durationMinutes,

        boolean isActive
) {
}
