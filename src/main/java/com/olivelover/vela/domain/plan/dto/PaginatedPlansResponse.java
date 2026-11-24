package com.olivelover.vela.domain.plan.dto;

import java.util.List;

public record PaginatedPlansResponse(
        List<PlanResponse> items,
        long total,
        int page,
        int size
) {
}
