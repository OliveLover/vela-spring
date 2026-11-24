package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import com.olivelover.vela.domain.booking.entity.PhotoType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingPhotoRepository extends JpaRepository<BookingPhoto, UUID> {

    List<BookingPhoto> findByBookingGroupIdIn(List<UUID> bookingGroupIds);

    Optional<BookingPhoto> findByIdAndBookingGroupId(UUID id, UUID bookingGroupId);

    // 플랜 최대 업로드 장수(max_photo_per_session) 체크용 — 전/후 타입별로 각각 셈
    long countByBookingGroupIdAndType(UUID bookingGroupId, PhotoType type);

    // 매장 전체 사진 갤러리용 — 그 매장에서 찍은 모든 시술 사진을 최신순으로
    List<BookingPhoto> findByBookingGroup_Shop_IdOrderByCreatedAtDesc(UUID shopId);
}
