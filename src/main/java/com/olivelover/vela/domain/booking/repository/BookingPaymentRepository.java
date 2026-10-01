package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingPaymentRepository extends JpaRepository<BookingPayment, UUID> {

    List<BookingPayment> findByBookingIdOrderByCreatedAtAsc(UUID bookingId);

    Optional<BookingPayment> findByIdAndBookingId(UUID id, UUID bookingId);

    void deleteByBookingId(UUID bookingId);
}
