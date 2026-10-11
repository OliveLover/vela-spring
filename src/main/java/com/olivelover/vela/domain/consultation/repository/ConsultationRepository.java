package com.olivelover.vela.domain.consultation.repository;

import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConsultationRepository extends JpaRepository<Consultation, UUID> {

    List<Consultation> findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(UUID shopId, OffsetDateTime from, OffsetDateTime to);

    // 상담자 시간대 겹침 체크(취소/노쇼 제외) — BookingRepository의 대응 메서드와 동일한 패턴
    Optional<Consultation> findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
            UUID shopUserId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound
    );

    Optional<Consultation> findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
            UUID shopUserId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound, UUID excludedConsultationId
    );

    // 같은 고객의 시간대 겹침 체크
    Optional<Consultation> findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
            UUID customerId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound
    );

    Optional<Consultation> findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
            UUID customerId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound, UUID excludedConsultationId
    );
}
