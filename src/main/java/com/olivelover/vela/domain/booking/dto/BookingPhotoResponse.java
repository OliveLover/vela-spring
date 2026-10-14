package com.olivelover.vela.domain.booking.dto;

import com.olivelover.vela.domain.booking.entity.BookingPhoto;

import java.util.UUID;

public record BookingPhotoResponse(UUID photoId, String type, String url) {
    public static BookingPhotoResponse from(BookingPhoto photo, String presignedUrl) {
        return new BookingPhotoResponse(photo.getId(), photo.getType().name(), presignedUrl);
    }
}
