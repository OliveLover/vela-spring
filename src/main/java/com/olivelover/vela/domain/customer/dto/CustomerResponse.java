package com.olivelover.vela.domain.customer.dto;

import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.entity.Gender;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CustomerResponse(
        UUID customerId,
        String name,
        String phone,
        String memo,
        LocalDate birthDate,
        Gender gender,
        int visitCount,
        int noShowCount,
        int cancelCount,
        int refundCount,
        int unpaidAmount,
        int unpaidCount,
        int creditAmount,
        OffsetDateTime lastVisitedAt,
        boolean isBlacklisted,
        String blacklistReason,
        OffsetDateTime createdAt,
        String createdByName,
        String updatedByName
) {
    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getMemo(),
                customer.getBirthDate(),
                customer.getGender(),
                customer.getVisitCount(),
                customer.getNoShowCount(),
                customer.getCancelCount(),
                customer.getRefundCount(),
                customer.getUnpaidAmount(),
                customer.getUnpaidCount(),
                customer.getCreditAmount(),
                customer.getLastVisitedAt(),
                customer.isBlacklisted(),
                customer.getBlacklistReason(),
                customer.getCreatedAt(),
                customer.getCreatedBy() != null ? customer.getCreatedBy().getUser().getName() : null,
                customer.getUpdatedBy() != null ? customer.getUpdatedBy().getUser().getName() : null
        );
    }
}
