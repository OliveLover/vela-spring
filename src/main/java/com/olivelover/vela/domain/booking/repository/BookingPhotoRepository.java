package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingPhotoRepository extends JpaRepository<BookingPhoto, UUID> {

    List<BookingPhoto> findByBookingGroupIdIn(List<UUID> bookingGroupIds);

    Optional<BookingPhoto> findByIdAndBookingGroupId(UUID id, UUID bookingGroupId);
}
