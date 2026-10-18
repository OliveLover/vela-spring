package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingItemRepository extends JpaRepository<BookingItem, UUID> {

    List<BookingItem> findByBookingIdIn(List<UUID> bookingIds);

    Optional<BookingItem> findByBookingId(UUID bookingId);

    void deleteByBookingId(UUID bookingId);

    // 대시보드 "서비스 인기도" 카드용
    List<BookingItem> findByBookingShopIdAndBookingStartsAtBetween(UUID shopId, OffsetDateTime from, OffsetDateTime to);
}
