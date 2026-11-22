package com.olivelover.vela.domain.admin.dto;

import java.util.List;

public record PaginatedShopsResponse(
        List<AdminShopResponse> items,
        long total,
        int page,
        int size
) {
}
