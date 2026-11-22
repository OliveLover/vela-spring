package com.olivelover.vela.domain.admin.dto;

import java.util.List;

public record PaginatedUsersResponse(
        List<AdminUserResponse> items,
        long total,
        int page,
        int size
) {
}
