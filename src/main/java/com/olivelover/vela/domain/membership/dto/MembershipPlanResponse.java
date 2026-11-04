package com.olivelover.vela.domain.membership.dto;

import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.service.entity.Service;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MembershipPlanResponse(
        UUID planId,
        String name,
        MembershipType type,
        UUID serviceId,
        String serviceName,
        int price,
        Integer grantedAmount,
        Integer grantedCount,
        Integer validDays,
        boolean isActive,
        // 연결된 서비스가 비활성화됐거나 삭제됐는지(프론트가 "서비스가 종료되어 못 씁니다" 안내를
        // 보여줄 때 씀). AMOUNT 타입(서비스 없음)은 항상 false
        boolean serviceInactive,
        OffsetDateTime createdAt,
        String createdByName,
        String updatedByName
) {
    public static MembershipPlanResponse from(MembershipPlan plan) {
        Service service = plan.getService();
        return new MembershipPlanResponse(
                plan.getId(),
                plan.getName(),
                plan.getType(),
                service != null ? service.getId() : null,
                service != null ? service.getName() : null,
                plan.getPrice(),
                plan.getGrantedAmount(),
                plan.getGrantedCount(),
                plan.getValidDays(),
                plan.isActive(),
                service != null && (!service.isActive() || service.isDeleted()),
                plan.getCreatedAt(),
                plan.getCreatedBy() != null ? plan.getCreatedBy().getName() : null,
                plan.getUpdatedBy() != null ? plan.getUpdatedBy().getName() : null
        );
    }
}
