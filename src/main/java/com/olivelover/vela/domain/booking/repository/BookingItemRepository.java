package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingItemRepository extends JpaRepository<BookingItem, UUID> {

    List<BookingItem> findByBookingIdIn(List<UUID> bookingIds);

    Optional<BookingItem> findByBookingId(UUID bookingId);

    void deleteByBookingId(UUID bookingId);
}
