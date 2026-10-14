package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingPhotoRepository extends JpaRepository<BookingPhoto, UUID> {

    List<BookingPhoto> findByBookingIdIn(List<UUID> bookingIds);

    Optional<BookingPhoto> findByIdAndBookingId(UUID id, UUID bookingId);

    void deleteByBookingId(UUID bookingId);
}
