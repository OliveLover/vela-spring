package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingGroupPaymentRepository extends JpaRepository<BookingGroupPayment, UUID> {

    List<BookingGroupPayment> findByBookingGroupIdOrderByCreatedAtAsc(UUID bookingGroupId);

    // 연별 대시보드 결제수단별 집계용(2026-11-18)
    List<BookingGroupPayment> findByBookingGroupIdIn(List<UUID> bookingGroupIds);

    Optional<BookingGroupPayment> findByIdAndBookingGroupId(UUID id, UUID bookingGroupId);

    void deleteByBookingGroupId(UUID bookingGroupId);
}
