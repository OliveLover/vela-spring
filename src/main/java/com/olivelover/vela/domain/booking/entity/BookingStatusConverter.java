package com.olivelover.vela.domain.booking.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// DB의 status 컬럼은 소문자('pending', 'no_show' 등)라서 Enum 이름과 맞춰주는 변환기
@Converter(autoApply = true)
public class BookingStatusConverter implements AttributeConverter<BookingStatus, String> {

    @Override
    public String convertToDatabaseColumn(BookingStatus attribute) {
        return attribute == null ? null : attribute.name().toLowerCase();
    }

    @Override
    public BookingStatus convertToEntityAttribute(String dbData) {
        return dbData == null ? null : BookingStatus.valueOf(dbData.toUpperCase());
    }
}
