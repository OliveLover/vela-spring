package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BookingGroupRepository extends JpaRepository<BookingGroup, UUID> {
}
