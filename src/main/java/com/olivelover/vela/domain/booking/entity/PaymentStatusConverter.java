package com.olivelover.vela.domain.booking.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// DB의 payment_status 컬럼은 소문자라서 Enum 이름과 맞춰주는 변환기
@Converter(autoApply = true)
public class PaymentStatusConverter implements AttributeConverter<PaymentStatus, String> {

    @Override
    public String convertToDatabaseColumn(PaymentStatus attribute) {
        return attribute == null ? null : attribute.name().toLowerCase();
    }

    @Override
    public PaymentStatus convertToEntityAttribute(String dbData) {
        return dbData == null ? null : PaymentStatus.valueOf(dbData.toUpperCase());
    }
}
