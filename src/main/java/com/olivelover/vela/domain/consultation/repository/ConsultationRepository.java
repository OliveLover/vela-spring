package com.olivelover.vela.domain.consultation.repository;

import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConsultationRepository extends JpaRepository<Consultation, UUID> {

    // "예약 관리" 캘린더에서 예약과 같이 호출됨 — ConsultationResponse.from이 customer/shopUser/
    // createdBy/updatedBy를 전부 읽어서, 평범한 파생 쿼리로 지연 로딩에 맡기면 행마다 최대 4번씩
    // 추가 쿼리가 나감(N+1, 2026-11-08) — 전부 to-one 연관이라 JOIN FETCH로 한 번에 당겨옴
    @Query("""
            SELECT c FROM Consultation c
            LEFT JOIN FETCH c.customer
            LEFT JOIN FETCH c.shopUser
            LEFT JOIN FETCH c.createdBy
            LEFT JOIN FETCH c.updatedBy
            WHERE c.shop.id = :shopId AND c.startsAt BETWEEN :from AND :to
            ORDER BY c.startsAt ASC, c.id ASC
            """)
    List<Consultation> findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(
            @Param("shopId") UUID shopId, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to
    );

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
