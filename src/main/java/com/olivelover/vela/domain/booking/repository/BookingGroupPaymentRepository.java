package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingGroupPaymentRepository extends JpaRepository<BookingGroupPayment, UUID> {

    List<BookingGroupPayment> findByBookingGroupIdOrderByCreatedAtAsc(UUID bookingGroupId);

    Optional<BookingGroupPayment> findByIdAndBookingGroupId(UUID id, UUID bookingGroupId);

    void deleteByBookingGroupId(UUID bookingGroupId);
}
