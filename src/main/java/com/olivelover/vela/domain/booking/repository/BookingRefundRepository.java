package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingRefund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingRefundRepository extends JpaRepository<BookingRefund, UUID> {

    List<BookingRefund> findByBookingIdOrderByCreatedAtAsc(UUID bookingId);
}
