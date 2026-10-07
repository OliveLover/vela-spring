package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingPaymentRepository extends JpaRepository<BookingPayment, UUID> {

    List<BookingPayment> findByBookingIdOrderByCreatedAtAsc(UUID bookingId);

    // "수납 이력" 페이지에서 여러 예약의 결제 내역을 한 번에 불러올 때 씀
    List<BookingPayment> findByBookingIdInOrderByCreatedAtAsc(List<UUID> bookingIds);

    Optional<BookingPayment> findByIdAndBookingId(UUID id, UUID bookingId);

    void deleteByBookingId(UUID bookingId);
}
