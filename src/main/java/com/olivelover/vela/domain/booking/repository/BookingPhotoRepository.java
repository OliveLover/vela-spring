package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingPhotoRepository extends JpaRepository<BookingPhoto, UUID> {

    List<BookingPhoto> findByBookingGroupIdIn(List<UUID> bookingGroupIds);

    Optional<BookingPhoto> findByIdAndBookingGroupId(UUID id, UUID bookingGroupId);

    // 매장 전체 사진 갤러리용 — 그 매장에서 찍은 모든 시술 사진을 최신순으로
    List<BookingPhoto> findByBookingGroup_Shop_IdOrderByCreatedAtDesc(UUID shopId);
}
