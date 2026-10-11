package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingGroupRefund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingGroupRefundRepository extends JpaRepository<BookingGroupRefund, UUID> {

    List<BookingGroupRefund> findByBookingGroupIdOrderByCreatedAtAsc(UUID bookingGroupId);
}
