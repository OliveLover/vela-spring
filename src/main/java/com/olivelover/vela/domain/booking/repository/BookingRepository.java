package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    // starts_at만으로 정렬하면 시간이 같은 예약끼리는 순서가 DB가 반환하는 대로(정렬 기준 없음) 나와서
    // 상태 변경 등으로 행이 갱신될 때마다 순서가 흔들릴 수 있음(프론트 타임라인 레인 배치가 그 순서에
    // 기대므로, 순서가 흔들리면 같은 시간대 블록들이 화면에서 위치를 바꿔가며 깜빡이는 것처럼 보임).
    // id를 2차 정렬 기준으로 둬서 항상 같은 순서가 나오게 함.
    // "예약 관리" 캘린더(달 넘길 때마다 호출)와 대시보드 위젯들이 공유하는 메서드라, 예약 이력과
    // 같은 이유로 customer/shopUser/bookingGroup/createdBy/updatedBy/paidBy를 미리 JOIN FETCH해서
    // 행마다 지연 로딩이 나지 않게 함(N+1, 2026-11-08) — 전부 to-one 연관이라 행이 불어나는 부작용 없음
    @Query("""
            SELECT b FROM Booking b
            LEFT JOIN FETCH b.customer
            LEFT JOIN FETCH b.shopUser
            LEFT JOIN FETCH b.bookingGroup
            LEFT JOIN FETCH b.createdBy
            LEFT JOIN FETCH b.updatedBy
            LEFT JOIN FETCH b.paidBy
            WHERE b.shop.id = :shopId AND b.startsAt BETWEEN :from AND :to
            ORDER BY b.startsAt ASC, b.id ASC
            """)
    List<Booking> findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(
            @Param("shopId") UUID shopId, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to
    );

    // 담당자 시간대 겹침 체크 (취소/노쇼 상태는 제외) — starts_at < :endsAt AND ends_at > :startsAt
    // 겹치는 예약을 직접 찾아 반환 — 에러 메시지에 어떤 예약과 겹치는지 구체적으로 안내하기 위함
    Optional<Booking> findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
            UUID shopUserId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound
    );

    // 수정 시 자기 자신은 겹침 체크에서 제외
    Optional<Booking> findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
            UUID shopUserId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound, UUID excludedBookingId
    );

    // 같은 고객의 시간대 겹침 체크 (담당자가 다르거나 미배정이어도, 한 고객이 동시에 두 자리에 있을 수는 없음)
    Optional<Booking> findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(
            UUID customerId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound
    );

    // 수정 시 자기 자신은 겹침 체크에서 제외
    Optional<Booking> findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
            UUID customerId, List<BookingStatus> excludedStatuses, OffsetDateTime startsAtUpperBound, OffsetDateTime endsAtLowerBound, UUID excludedBookingId
    );

    // 고객의 미수금 합계/건수를 다시 계산할 때 씀 — 취소/노쇼된 예약은 빚으로 안 침
    List<Booking> findByCustomerIdAndStatusNotIn(UUID customerId, List<BookingStatus> excludedStatuses);

    // 고객 상세/수납 화면에서 이 고객의 예약 이력(취소/노쇼 포함 전부, 최근순)을 보여줄 때 씀 —
    // 필터링(미수금만 등)은 프론트에서 처리
    List<Booking> findByCustomerIdOrderByStartsAtDesc(UUID customerId);

    // "서비스 이력" 페이지용 — 매장 전체 예약(취소/노쇼 포함 전부, 최근순). 날짜 범위 제한 없이
    // 전체를 내려주고 검색/필터/페이지네이션은 회원권/구독 현황 페이지와 같은 방식으로 프론트에서 처리.
    // BookingResponse.from이 customer/shopUser/bookingGroup/createdBy/updatedBy/paidBy를 전부 읽어서,
    // 평범한 파생 쿼리로 지연 로딩에 맡기면 행마다 최대 6번씩 추가 쿼리가 나감(N+1, 2026-11-08) —
    // 전부 to-one 연관이라 행이 불어나는 부작용 없이 한 번에 JOIN FETCH 가능
    @Query("""
            SELECT b FROM Booking b
            LEFT JOIN FETCH b.customer
            LEFT JOIN FETCH b.shopUser
            LEFT JOIN FETCH b.bookingGroup
            LEFT JOIN FETCH b.createdBy
            LEFT JOIN FETCH b.updatedBy
            LEFT JOIN FETCH b.paidBy
            WHERE b.shop.id = :shopId
            ORDER BY b.startsAt DESC
            """)
    List<Booking> findByShopIdOrderByStartsAtDesc(@Param("shopId") UUID shopId);

    // "수납 이력" 페이지용 — 결제 확인을 한 번이라도 누른(0원이어도) 예약만, 결제 처리 시점 최근순
    List<Booking> findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(UUID shopId);

    // 고객 상세 "수납 이력" 탭용 — 위와 같지만 한 고객으로 좁힘(2026-10-13)
    List<Booking> findByCustomerIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(UUID customerId);

    // 예약 삭제 후 그 그룹에 남은 예약이 있는지 확인용 — 0이면 그룹도 같이 정리(의미 없는 고아 방지)
    long countByBookingGroupId(UUID bookingGroupId);

    // 그룹 전체 환불 대상 예약들을 모을 때 씀
    List<Booking> findByBookingGroupIdOrderByStartsAtAsc(UUID bookingGroupId);

    // 사진 갤러리에서 여러 그룹의 서비스명/방문일을 한 번에 배치 조회할 때 씀
    List<Booking> findByBookingGroupIdInOrderByStartsAtAsc(List<UUID> bookingGroupIds);

    // 상담 삭제 전에 "이 상담에서 나온 예약이 있는지" 확인용(2026-10-11)
    boolean existsByConsultationId(UUID consultationId);
}
