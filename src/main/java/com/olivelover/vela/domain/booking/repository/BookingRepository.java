package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    List<Booking> findByShopIdAndStartsAtBetween(UUID shopId, OffsetDateTime from, OffsetDateTime to);

    // 담당자 시간대 겹침 체크 (취소/노쇼 상태는 제외) — starts_at < :endsAt AND ends_at > :startsAt
    // 겹치는 예약을 직접 찾아 반환 — 에러 메시지에 어떤 예약과 겹치는지 구체적으로 안내하기 위함
    Optional<Booking> findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
            UUID shopUserId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound
    );

    // 수정 시 자기 자신은 겹침 체크에서 제외
    Optional<Booking> findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
            UUID shopUserId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound, UUID excludedBookingId
    );
}
