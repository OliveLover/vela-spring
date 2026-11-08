package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingItemRepository extends JpaRepository<BookingItem, UUID> {

    // service도 같이 당겨둠 — BookingResponse.from이 item.getService()를 읽어서, 이걸 빼면
    // 여러 예약을 배치 조회해도 서비스는 다시 행마다 지연 로딩됨(N+1, 2026-11-08)
    @Query("SELECT bi FROM BookingItem bi LEFT JOIN FETCH bi.service WHERE bi.booking.id IN :bookingIds")
    List<BookingItem> findByBookingIdIn(@Param("bookingIds") List<UUID> bookingIds);

    Optional<BookingItem> findByBookingId(UUID bookingId);

    void deleteByBookingId(UUID bookingId);

    // 대시보드 "서비스 인기도" 카드용
    List<BookingItem> findByBookingShopIdAndBookingStartsAtBetween(UUID shopId, OffsetDateTime from, OffsetDateTime to);
}
