package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

// 한 고객이 한 번 방문해서 시간/서비스/담당자가 각각 다른 여러 건을 한 번에 예약할 때 씀
public record CreateBookingGroupRequest(

        @NotNull(message = "고객을 선택해주세요.")
        UUID customerId,

        @NotEmpty(message = "최소 한 건의 서비스를 추가해주세요.")
        @Valid
        List<CreateBookingGroupVisitRequest> visits
) {
}
