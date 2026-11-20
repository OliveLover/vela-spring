package com.olivelover.vela.domain.dashboard.service;

import com.olivelover.vela.domain.booking.dto.BookingResponse;
import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPayment;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.booking.entity.PaymentStatus;
import com.olivelover.vela.domain.booking.repository.BookingGroupPaymentRepository;
import com.olivelover.vela.domain.booking.repository.BookingItemRepository;
import com.olivelover.vela.domain.booking.repository.BookingPaymentRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.consultation.dto.ConsultationResponse;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.consultation.repository.ConsultationRepository;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.dashboard.dto.DailyStatusCountsResponse;
import com.olivelover.vela.domain.dashboard.dto.DashboardResponse;
import com.olivelover.vela.domain.dashboard.dto.DayCountPointResponse;
import com.olivelover.vela.domain.dashboard.dto.DayRevenuePointResponse;
import com.olivelover.vela.domain.dashboard.dto.MonthCountPointResponse;
import com.olivelover.vela.domain.dashboard.dto.MonthRevenuePointResponse;
import com.olivelover.vela.domain.dashboard.dto.MonthlySalesPointResponse;
import com.olivelover.vela.domain.dashboard.dto.PaymentMethodTotalResponse;
import com.olivelover.vela.domain.dashboard.dto.RangeStatsResponse;
import com.olivelover.vela.domain.dashboard.dto.ServicePopularityResponse;
import com.olivelover.vela.domain.dashboard.dto.StaffDashboardResponse;
import com.olivelover.vela.domain.dashboard.dto.StaffTodayBookingResponse;
import com.olivelover.vela.domain.dashboard.dto.StaffTodayConsultationResponse;
import com.olivelover.vela.domain.dashboard.dto.StaffTodayStatResponse;
import com.olivelover.vela.domain.dashboard.dto.UnpaidCustomerResponse;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

// 대시보드(2026-10-18 신규 구현, 그동안 프론트가 전부 하드코딩 목업 데이터만 쓰던 화면) — 여러
// 도메인(Booking/Customer)에 걸친 읽기 전용 집계라 그 중 어느 한쪽 서비스에 끼워 넣지 않고
// 별도 도메인으로 둠. 직원 "오늘 휴무" 카드는 코드베이스에 직원 휴무/연차 개념 자체가 없어서
// 이번 범위에서 뺌(나중에 그 기능이 생기면 그때 추가)
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    private static final int MONTHLY_SALES_MONTHS = 6;

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final BookingPaymentRepository bookingPaymentRepository;
    private final BookingGroupPaymentRepository bookingGroupPaymentRepository;
    private final CustomerRepository customerRepository;
    private final ConsultationRepository consultationRepository;
    private final ShopUserRepository shopUserRepository;

    // granularity: "day"(기본값) | "month" | "year", referenceDate: 그 구간 안의 아무 날짜(null이면
    // 오늘) — 2026-11-18 일별/월별/연별 탭 추가로 파라미터화됨. 아래 todayBookingCount/monthRevenue
    // 등 기존 필드들은 전부 "지금 이 순간" 기준으로 고정이라 referenceDate와 무관하게 그대로 둠(상단
    // 요약카드는 어느 탭을 보고 있든 항상 실제 오늘/이번달을 보여주는 게 맞다고 판단)
    public DashboardResponse getDashboard(UUID shopId, String granularity, LocalDate referenceDate) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        LocalDate refDate = referenceDate != null ? referenceDate : today;
        OffsetDateTime todayStart = today.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime todayEnd = todayStart.plusDays(1);
        OffsetDateTime yesterdayStart = todayStart.minusDays(1);

        List<Booking> todayBookings = bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, todayStart, todayEnd).stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .toList();
        int yesterdayBookingCount = (int) bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, yesterdayStart, todayStart).stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .count();

        YearMonth thisMonth = YearMonth.from(today);
        YearMonth lastMonth = thisMonth.minusMonths(1);
        OffsetDateTime windowStart = monthStart(thisMonth.minusMonths(MONTHLY_SALES_MONTHS - 1), zone);

        // 결제 확인된 예약 전체 중 최근 6개월치만 추려서 월별 매출 계산에 재사용
        List<Booking> recentPaidBookings = bookingRepository
                .findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId).stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(windowStart))
                .toList();

        int monthRevenue = sumPaidAmountInMonth(recentPaidBookings, thisMonth, zone);
        int lastMonthRevenue = sumPaidAmountInMonth(recentPaidBookings, lastMonth, zone);

        List<MonthlySalesPointResponse> monthlySales = new ArrayList<>();
        for (int i = MONTHLY_SALES_MONTHS - 1; i >= 0; i--) {
            YearMonth ym = thisMonth.minusMonths(i);
            monthlySales.add(new MonthlySalesPointResponse(ym.toString(), sumPaidAmountInMonth(recentPaidBookings, ym, zone)));
        }

        // 서비스 인기도는 granularity에 따라 범위가 달라짐 — 일별 탭은 그 날, 월별 탭(도넛
        // 그래프)은 그 달, 연별 탭(파이 그래프)은 그 해(전부 사용자가 넘긴 과거 구간일 수 있음)
        OffsetDateTime servicePopularityStart;
        OffsetDateTime servicePopularityEnd;
        if ("month".equals(granularity)) {
            YearMonth refMonth = YearMonth.from(refDate);
            servicePopularityStart = monthStart(refMonth, zone);
            servicePopularityEnd = monthStart(refMonth.plusMonths(1), zone);
        } else if ("year".equals(granularity)) {
            servicePopularityStart = monthStart(YearMonth.of(refDate.getYear(), 1), zone);
            servicePopularityEnd = monthStart(YearMonth.of(refDate.getYear() + 1, 1), zone);
        } else {
            servicePopularityStart = refDate.atStartOfDay(zone).toOffsetDateTime();
            servicePopularityEnd = servicePopularityStart.plusDays(1);
        }
        List<ServicePopularityResponse> servicePopularity = computeServicePopularity(
                shopId, servicePopularityStart, servicePopularityEnd);

        Map<UUID, List<Booking>> byStaff = todayBookings.stream()
                .filter(b -> b.getShopUser() != null)
                .collect(Collectors.groupingBy(b -> b.getShopUser().getId()));
        // "완료"는 BookingStatus.COMPLETED가 아니라 결제 완료(PAID) 기준 — 프론트가 아직
        // status/payment_status를 하나로 합친 모델을 쓰고 있어서(BookingResponse.toFrontendStatus()
        // 참고) COMPLETED는 UI 어디서도 실제로 설정할 수 없는 값. 사용자가 실제로 도달 가능한
        // "끝남" 상태는 결제 완료뿐
        List<StaffTodayStatResponse> staffToday = byStaff.values().stream()
                .map(list -> {
                    ShopUser staff = list.get(0).getShopUser();
                    long completed = list.stream().filter(b -> b.getPaymentStatus() == PaymentStatus.PAID).count();
                    return new StaffTodayStatResponse(staff.getId(), staff.getName(), (int) completed, list.size());
                })
                .sorted(Comparator.comparing(StaffTodayStatResponse::staffName))
                .toList();

        List<Consultation> todayConsultations = consultationRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, todayStart, todayEnd).stream()
                .filter(c -> c.getStatus() != BookingStatus.CANCELLED)
                .toList();
        Map<UUID, List<Consultation>> consultationsByStaff = todayConsultations.stream()
                .filter(c -> c.getShopUser() != null)
                .collect(Collectors.groupingBy(c -> c.getShopUser().getId()));
        // 상담은 결제 개념이 아예 없고, UI에도 "완료" 상태 자체가 없음(확정/시술중/취소/노쇼뿐) —
        // 실제로 끝났는지 판단할 수 있는 유일한 신호는 예정 종료 시각이 이미 지났는지뿐이라 그걸로 판단
        OffsetDateTime now = OffsetDateTime.now();
        List<StaffTodayStatResponse> consultationToday = consultationsByStaff.values().stream()
                .map(list -> {
                    ShopUser staff = list.get(0).getShopUser();
                    long completed = list.stream().filter(c -> !c.getEndsAt().isAfter(now)).count();
                    return new StaffTodayStatResponse(staff.getId(), staff.getName(), (int) completed, list.size());
                })
                .sorted(Comparator.comparing(StaffTodayStatResponse::staffName))
                .toList();

        List<Customer> unpaidCustomerEntities = customerRepository
                .findByShopIdAndUnpaidAmountGreaterThanOrderByUnpaidAmountDesc(shopId, 0);
        int totalUnpaidAmount = unpaidCustomerEntities.stream().mapToInt(Customer::getUnpaidAmount).sum();
        // 미수금 있는 고객은 개수 제한 없이 전부 내려줌(카드가 자체 스크롤을 가짐 — 프론트 참고)
        List<UnpaidCustomerResponse> unpaidCustomers = unpaidCustomerEntities.stream()
                .map(c -> new UnpaidCustomerResponse(c.getId(), c.getName(), c.getUnpaidAmount(), c.getUnpaidCount()))
                .toList();

        int newCustomerCountThisMonth = (int) customerRepository.countByShopIdAndCreatedAtBetween(
                shopId, monthStart(thisMonth, zone), monthStart(thisMonth.plusMonths(1), zone));
        int newCustomerCountLastMonth = (int) customerRepository.countByShopIdAndCreatedAtBetween(
                shopId, monthStart(lastMonth, zone), monthStart(thisMonth, zone));

        DailyStatusCountsResponse dailyStatusCounts = null;
        Integer dailyProgressPercent = null;
        Integer dayRevenue = null;
        List<DayRevenuePointResponse> dailyRevenueTrend = null;
        List<DayCountPointResponse> dailyVisitedCustomerTrend = null;
        List<MonthRevenuePointResponse> monthlyRevenueTrend = null;
        Integer yearRevenue = null;
        Integer yearBookingCount = null;
        Integer yearNewCustomerCount = null;
        List<PaymentMethodTotalResponse> yearPaymentMethodTotals = null;
        Integer yearConsultationCount = null;
        Integer yearCancelledCount = null;
        Integer yearNoshowCount = null;
        Integer yearVisitedCustomerCount = null;
        List<MonthCountPointResponse> monthlyVisitedCustomerTrend = null;
        Integer monthStatBookingCount = null;
        Integer monthStatNewCustomerCount = null;
        List<PaymentMethodTotalResponse> monthStatPaymentMethodTotals = null;
        Integer monthStatConsultationCount = null;
        Integer monthStatCancelledCount = null;
        Integer monthStatNoshowCount = null;
        Integer monthStatVisitedCustomerCount = null;
        Integer monthStatRevenue = null;

        if ("month".equals(granularity)) {
            dailyRevenueTrend = computeDailyRevenueTrend(shopId, refDate, zone);
            dailyVisitedCustomerTrend = computeDailyVisitedCustomerTrend(shopId, refDate, zone);
            MonthStats monthStats = computeMonthStats(shopId, YearMonth.from(refDate), zone);
            monthStatBookingCount = monthStats.bookingCount();
            monthStatNewCustomerCount = monthStats.newCustomerCount();
            monthStatPaymentMethodTotals = monthStats.paymentMethodTotals();
            monthStatConsultationCount = monthStats.consultationCount();
            monthStatCancelledCount = monthStats.cancelledCount();
            monthStatNoshowCount = monthStats.noshowCount();
            monthStatVisitedCustomerCount = monthStats.visitedCustomerCount();
            monthStatRevenue = monthStats.revenue();
        } else if ("year".equals(granularity)) {
            monthlyRevenueTrend = computeMonthlyRevenueTrend(shopId, refDate, zone);
            yearRevenue = monthlyRevenueTrend.stream().mapToInt(MonthRevenuePointResponse::amount).sum();
            YearStats yearStats = computeYearStats(shopId, refDate.getYear(), zone);
            yearBookingCount = yearStats.bookingCount();
            yearNewCustomerCount = yearStats.newCustomerCount();
            yearPaymentMethodTotals = yearStats.paymentMethodTotals();
            yearConsultationCount = yearStats.consultationCount();
            yearCancelledCount = yearStats.cancelledCount();
            yearNoshowCount = yearStats.noshowCount();
            yearVisitedCustomerCount = yearStats.visitedCustomerCount();
            monthlyVisitedCustomerTrend = computeMonthlyVisitedCustomerTrend(shopId, refDate, zone);
        } else {
            DayStats dayStats = computeDayStats(shopId, refDate, zone);
            dailyStatusCounts = dayStats.statusCounts();
            dailyProgressPercent = dayStats.progressPercent();
            dayRevenue = dayStats.revenue();
        }

        return new DashboardResponse(
                todayBookings.size(), yesterdayBookingCount,
                monthRevenue, lastMonthRevenue,
                totalUnpaidAmount, unpaidCustomerEntities.size(),
                newCustomerCountThisMonth, newCustomerCountLastMonth,
                monthlySales, servicePopularity, staffToday, consultationToday, unpaidCustomers,
                granularity, refDate.toString(),
                dailyStatusCounts, dailyProgressPercent, dayRevenue,
                dailyRevenueTrend, dailyVisitedCustomerTrend, monthlyRevenueTrend, yearRevenue,
                yearBookingCount, yearNewCustomerCount, yearPaymentMethodTotals,
                yearConsultationCount, yearCancelledCount, yearNoshowCount, yearVisitedCustomerCount,
                monthlyVisitedCustomerTrend,
                monthStatBookingCount, monthStatNewCustomerCount, monthStatPaymentMethodTotals,
                monthStatConsultationCount, monthStatCancelledCount, monthStatNoshowCount,
                monthStatVisitedCustomerCount, monthStatRevenue
        );
    }

    // 대시보드 "기간 조회"(달력에서 범위 지정, 2026-11-20) — day/month/year 탭과 완전히 별개로
    // 동작하는 애드혹 조회. 범위 안 예약은 startsAt 기준으로 긁어와 방문 고객수/미수금을 구하고,
    // 매출은 다른 탭들과 같은 방식대로 paymentConfirmedAt 기준 결제내역을 따로 조회해서 합산
    public RangeStatsResponse getRangeStats(UUID shopId, LocalDate from, LocalDate to) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate start = from.isAfter(to) ? to : from;
        LocalDate end = from.isAfter(to) ? from : to;
        OffsetDateTime rangeStart = start.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime rangeEnd = end.plusDays(1).atStartOfDay(zone).toOffsetDateTime();

        // computeMonthStats/computeYearStats와 같은 패턴 — 이번엔 달/연 단위가 아니라 임의의
        // 범위라서 별도 메서드로 안 빼고 이 메서드 안에서 그대로 계산함(달력에서 고른 범위가
        // 대시보드 상단 요약카드 전체를 대체하게 된 2026-11-20 변경)
        List<Booking> rangeBookings = bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, rangeStart, rangeEnd);
        int bookingCount = (int) rangeBookings.stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).count();
        int cancelledCount = (int) rangeBookings.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count();
        int noshowCount = (int) rangeBookings.stream().filter(b -> b.getStatus() == BookingStatus.NO_SHOW).count();
        int visitedCustomerCount = (int) rangeBookings.stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .map(b -> b.getCustomer().getId())
                .distinct()
                .count();
        // recalculateUnpaidStats()와 같은 정의 — 아직 결제 확인(체크아웃) 전인 예약은 미수금이
        // 아니라 "예정된 매출"이라 뺌(안 그러면 아직 시술도 안 한 확정 예약까지 미수금으로 잡혀서
        // Customer.unpaidAmount 합계와 안 맞게 됨)
        int unpaidAmount = rangeBookings.stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED && b.getPaymentConfirmedAt() != null)
                .mapToInt(Booking::getUnpaidAmount)
                .sum();

        int consultationCount = (int) consultationRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, rangeStart, rangeEnd).stream()
                .filter(c -> c.getStatus() != BookingStatus.CANCELLED)
                .count();

        int newCustomerCount = (int) customerRepository.countByShopIdAndCreatedAtBetween(shopId, rangeStart, rangeEnd);

        List<Booking> rangePaidBookings = bookingRepository
                .findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId).stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(rangeStart) && b.getPaymentConfirmedAt().isBefore(rangeEnd))
                .toList();
        int revenue = rangePaidBookings.stream().mapToInt(Booking::getPaidAmount).sum();
        List<PaymentMethodTotalResponse> paymentMethodTotals = computePaymentMethodTotals(rangePaidBookings);

        List<ServicePopularityResponse> servicePopularity = computeServicePopularity(shopId, rangeStart, rangeEnd);

        return new RangeStatsResponse(start.toString(), end.toString(),
                bookingCount, newCustomerCount, consultationCount, cancelledCount, noshowCount,
                visitedCustomerCount, revenue, unpaidAmount, paymentMethodTotals, servicePopularity);
    }

    // STAFF용 축소 대시보드(2026-10-19) — 매장 전체 매출/미수금처럼 민감한 집계는 아예 응답에
    // 안 담고, 본인이 담당자로 배정된 오늘 예약/상담만 돌려줌. OWNER/MANAGER용 getDashboard()와
    // 완전히 분리된 메서드로 둬서, 기존 로직은 한 줄도 안 건드림
    public StaffDashboardResponse getStaffDashboard(UUID shopId, UUID actorShopUserId) {
        ShopUser self = shopUserRepository.findById(actorShopUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));

        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        OffsetDateTime todayStart = today.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime todayEnd = todayStart.plusDays(1);

        List<Booking> myBookings = bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, todayStart, todayEnd).stream()
                .filter(b -> b.getShopUser() != null && b.getShopUser().getId().equals(self.getId()))
                .toList();
        List<UUID> bookingIds = myBookings.stream().map(Booking::getId).toList();
        Map<UUID, BookingItem> itemByBookingId = bookingIds.isEmpty()
                ? Map.of()
                : bookingItemRepository.findByBookingIdIn(bookingIds).stream()
                        .collect(Collectors.toMap(bi -> bi.getBooking().getId(), bi -> bi));

        List<StaffTodayBookingResponse> todayBookings = myBookings.stream()
                .map(b -> {
                    BookingItem item = itemByBookingId.get(b.getId());
                    OffsetDateTime localStartsAt = b.getStartsAt().atZoneSameInstant(zone).toOffsetDateTime();
                    OffsetDateTime localEndsAt = b.getEndsAt().atZoneSameInstant(zone).toOffsetDateTime();
                    return new StaffTodayBookingResponse(
                            b.getId(),
                            b.getCustomer().getName(),
                            item != null ? item.getName() : null,
                            localStartsAt.toLocalTime(),
                            localEndsAt.toLocalTime(),
                            BookingResponse.toFrontendStatus(b.getStatus(), b.getPaymentStatus(), b.getUnpaidAmount(), b.getPaymentConfirmedAt() != null)
                    );
                })
                .toList();

        List<Consultation> myConsultations = consultationRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, todayStart, todayEnd).stream()
                .filter(c -> c.getShopUser() != null && c.getShopUser().getId().equals(self.getId()))
                .toList();
        List<StaffTodayConsultationResponse> todayConsultations = myConsultations.stream()
                .map(c -> {
                    OffsetDateTime localStartsAt = c.getStartsAt().atZoneSameInstant(zone).toOffsetDateTime();
                    OffsetDateTime localEndsAt = c.getEndsAt().atZoneSameInstant(zone).toOffsetDateTime();
                    return new StaffTodayConsultationResponse(
                            c.getId(),
                            c.getCustomer().getName(),
                            localStartsAt.toLocalTime(),
                            localEndsAt.toLocalTime(),
                            ConsultationResponse.toFrontendStatus(c.getStatus())
                    );
                })
                .toList();

        return new StaffDashboardResponse(todayBookings, todayConsultations);
    }

    private int sumPaidAmountInMonth(List<Booking> bookings, YearMonth month, ZoneId zone) {
        OffsetDateTime start = monthStart(month, zone);
        OffsetDateTime end = monthStart(month.plusMonths(1), zone);
        return bookings.stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(start) && b.getPaymentConfirmedAt().isBefore(end))
                .mapToInt(Booking::getPaidAmount)
                .sum();
    }

    private OffsetDateTime monthStart(YearMonth month, ZoneId zone) {
        return month.atDay(1).atStartOfDay(zone).toOffsetDateTime();
    }

    // 전부 내려주고(개수 제한 없음), 몇 개까지 보여주고 나머지를 "기타"로 묶을지는 화면마다
    // 다를 수 있어서(일별/월별 리스트는 상위 5개, 연별 파이는 상위 6개+기타 등) 프론트에서 자름
    private List<ServicePopularityResponse> computeServicePopularity(UUID shopId, OffsetDateTime start, OffsetDateTime end) {
        List<BookingItem> items = bookingItemRepository.findByBookingShopIdAndBookingStartsAtBetween(shopId, start, end);
        return items.stream()
                .collect(Collectors.groupingBy(BookingItem::getName, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new ServicePopularityResponse(e.getKey(), e.getValue().intValue()))
                .toList();
    }

    private record DayStats(DailyStatusCountsResponse statusCounts, int progressPercent, int revenue) {
    }

    // 일별 탭 — 그 날 예약/상담 상태별 건수, 진행률(BookingsPage.tsx 모바일 "오늘" 탭 진행률과 같은
    // 공식을 상담까지 포함해서 재사용: confirmed가 아닌 건수 / 전체 건수 * 100), 그 날 실제로 받은 금액
    private DayStats computeDayStats(UUID shopId, LocalDate day, ZoneId zone) {
        OffsetDateTime dayStart = day.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime dayEnd = dayStart.plusDays(1);

        List<Booking> dayBookings = bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, dayStart, dayEnd);
        Map<String, Long> countsByStatus = dayBookings.stream()
                .collect(Collectors.groupingBy(
                        b -> BookingResponse.toFrontendStatus(b.getStatus(), b.getPaymentStatus(), b.getUnpaidAmount(), b.getPaymentConfirmedAt() != null),
                        Collectors.counting()));
        DailyStatusCountsResponse statusCounts = new DailyStatusCountsResponse(
                countsByStatus.getOrDefault("confirmed", 0L).intValue(),
                countsByStatus.getOrDefault("cancelled", 0L).intValue(),
                countsByStatus.getOrDefault("in_progress", 0L).intValue(),
                countsByStatus.getOrDefault("paid", 0L).intValue(),
                countsByStatus.getOrDefault("unpaid", 0L).intValue()
        );

        List<Consultation> dayConsultations = consultationRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, dayStart, dayEnd);
        long notConfirmedBookings = countsByStatus.entrySet().stream()
                .filter(e -> !"confirmed".equals(e.getKey()))
                .mapToLong(Map.Entry::getValue)
                .sum();
        long notConfirmedConsultations = dayConsultations.stream()
                .filter(c -> !"confirmed".equals(ConsultationResponse.toFrontendStatus(c.getStatus())))
                .count();
        int totalItems = dayBookings.size() + dayConsultations.size();
        int progressPercent = totalItems == 0
                ? 0
                : (int) Math.round((notConfirmedBookings + notConfirmedConsultations) * 100.0 / totalItems);

        List<Booking> dayPaidBookings = bookingRepository
                .findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId).stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(dayStart) && b.getPaymentConfirmedAt().isBefore(dayEnd))
                .toList();
        int revenue = dayPaidBookings.stream().mapToInt(Booking::getPaidAmount).sum();

        return new DayStats(statusCounts, progressPercent, revenue);
    }

    // 월별 탭 — 이번 달/지난달 일별 매출 추이(꺾은선 그래프용). 월마다 일수가 달라서 짧은 달 쪽은
    // 없는 날짜부터 null로 남김
    private List<DayRevenuePointResponse> computeDailyRevenueTrend(UUID shopId, LocalDate refDate, ZoneId zone) {
        YearMonth thisMonth = YearMonth.from(refDate);
        YearMonth lastMonth = thisMonth.minusMonths(1);
        OffsetDateTime windowStart = monthStart(lastMonth, zone);

        List<Booking> windowPaidBookings = bookingRepository
                .findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId).stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(windowStart))
                .toList();

        int thisMonthDays = thisMonth.lengthOfMonth();
        int lastMonthDays = lastMonth.lengthOfMonth();
        int maxDays = Math.max(thisMonthDays, lastMonthDays);

        List<DayRevenuePointResponse> trend = new ArrayList<>();
        for (int day = 1; day <= maxDays; day++) {
            Integer thisAmount = day <= thisMonthDays
                    ? sumPaidAmountOnDay(windowPaidBookings, thisMonth.atDay(day), zone) : null;
            Integer lastAmount = day <= lastMonthDays
                    ? sumPaidAmountOnDay(windowPaidBookings, lastMonth.atDay(day), zone) : null;
            trend.add(new DayRevenuePointResponse(day, thisAmount, lastAmount));
        }
        return trend;
    }

    // 월별 탭 — 이번 달/지난달 일별 방문 고객수 추이(꺾은선 그래프용, 중복 제거·취소 제외).
    // computeDailyRevenueTrend와 같은 패턴(윈도우 한 번만 조회 후 일자별로 자름)
    private List<DayCountPointResponse> computeDailyVisitedCustomerTrend(UUID shopId, LocalDate refDate, ZoneId zone) {
        YearMonth thisMonth = YearMonth.from(refDate);
        YearMonth lastMonth = thisMonth.minusMonths(1);
        OffsetDateTime windowStart = monthStart(lastMonth, zone);
        OffsetDateTime windowEnd = monthStart(thisMonth.plusMonths(1), zone);

        List<Booking> windowBookings = bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, windowStart, windowEnd).stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .toList();

        int thisMonthDays = thisMonth.lengthOfMonth();
        int lastMonthDays = lastMonth.lengthOfMonth();
        int maxDays = Math.max(thisMonthDays, lastMonthDays);

        List<DayCountPointResponse> trend = new ArrayList<>();
        for (int day = 1; day <= maxDays; day++) {
            Integer thisCount = day <= thisMonthDays
                    ? countVisitedCustomersOnDay(windowBookings, thisMonth.atDay(day), zone) : null;
            Integer lastCount = day <= lastMonthDays
                    ? countVisitedCustomersOnDay(windowBookings, lastMonth.atDay(day), zone) : null;
            trend.add(new DayCountPointResponse(day, thisCount, lastCount));
        }
        return trend;
    }

    private int countVisitedCustomersOnDay(List<Booking> bookings, LocalDate day, ZoneId zone) {
        OffsetDateTime start = day.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime end = start.plusDays(1);
        return (int) bookings.stream()
                .filter(b -> !b.getStartsAt().isBefore(start) && b.getStartsAt().isBefore(end))
                .map(b -> b.getCustomer().getId())
                .distinct()
                .count();
    }

    // 연별 탭 — referenceDate가 속한 연도의 월별 매출(1~12월 고정). 여러 연도를 겹쳐 보는 건
    // 프론트가 연도마다 이 메서드를 각각 호출(=요청을 각각 보냄)해서 합치는 방식으로 처리함
    private List<MonthRevenuePointResponse> computeMonthlyRevenueTrend(UUID shopId, LocalDate refDate, ZoneId zone) {
        int year = refDate.getYear();
        OffsetDateTime windowStart = monthStart(YearMonth.of(year, 1), zone);

        List<Booking> windowPaidBookings = bookingRepository
                .findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId).stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(windowStart))
                .toList();

        List<MonthRevenuePointResponse> trend = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            int amount = sumPaidAmountInMonth(windowPaidBookings, YearMonth.of(year, month), zone);
            trend.add(new MonthRevenuePointResponse(month, amount));
        }
        return trend;
    }

    // 연별 탭 — referenceDate가 속한 연도의 월별 방문 고객수(중복 제거, 취소 제외, 1~12월 고정).
    // computeMonthlyRevenueTrend와 같은 패턴 — 여러 연도를 겹쳐 보는 건 프론트가 연도마다 각각 호출
    private List<MonthCountPointResponse> computeMonthlyVisitedCustomerTrend(UUID shopId, LocalDate refDate, ZoneId zone) {
        int year = refDate.getYear();
        OffsetDateTime yearStart = monthStart(YearMonth.of(year, 1), zone);
        OffsetDateTime yearEnd = monthStart(YearMonth.of(year + 1, 1), zone);

        List<Booking> yearBookings = bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, yearStart, yearEnd).stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .toList();

        List<MonthCountPointResponse> trend = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            int finalMonth = month;
            long count = yearBookings.stream()
                    .filter(b -> b.getStartsAt().atZoneSameInstant(zone).getMonthValue() == finalMonth)
                    .map(b -> b.getCustomer().getId())
                    .distinct()
                    .count();
            trend.add(new MonthCountPointResponse(month, (int) count));
        }
        return trend;
    }

    private record YearStats(
            int bookingCount, int newCustomerCount, List<PaymentMethodTotalResponse> paymentMethodTotals,
            int consultationCount, int cancelledCount, int noshowCount, int visitedCustomerCount
    ) {
    }

    // 연별 탭 요약카드용 — 그 해 총 예약/상담 건수(취소 제외), 취소/노쇼 건수, 신규 고객 수,
    // 방문 고객 수(중복 제거 — 신규 고객 수와는 다름, 예전에 가입한 고객이 이 해에 재방문한 것도
    // 포함됨), 결제수단별 매출 집계. 상단 요약카드(오늘 예약/이번 달 매출 등)는 탭과 무관하게
    // 항상 "지금" 기준이라 연별 탭에는 안 맞아서, 연별 탭만 이 값들로 따로 요약카드를 보여줌(2026-11-18)
    private YearStats computeYearStats(UUID shopId, int year, ZoneId zone) {
        OffsetDateTime yearStart = monthStart(YearMonth.of(year, 1), zone);
        OffsetDateTime yearEnd = monthStart(YearMonth.of(year + 1, 1), zone);

        List<Booking> yearBookings = bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, yearStart, yearEnd);
        int bookingCount = (int) yearBookings.stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).count();
        int cancelledCount = (int) yearBookings.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count();
        int noshowCount = (int) yearBookings.stream().filter(b -> b.getStatus() == BookingStatus.NO_SHOW).count();
        int visitedCustomerCount = (int) yearBookings.stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .map(b -> b.getCustomer().getId())
                .distinct()
                .count();

        int consultationCount = (int) consultationRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, yearStart, yearEnd).stream()
                .filter(c -> c.getStatus() != BookingStatus.CANCELLED)
                .count();

        int newCustomerCount = (int) customerRepository.countByShopIdAndCreatedAtBetween(shopId, yearStart, yearEnd);

        List<Booking> yearPaidBookings = bookingRepository
                .findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId).stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(yearStart) && b.getPaymentConfirmedAt().isBefore(yearEnd))
                .toList();
        List<PaymentMethodTotalResponse> paymentMethodTotals = computePaymentMethodTotals(yearPaidBookings);

        return new YearStats(bookingCount, newCustomerCount, paymentMethodTotals,
                consultationCount, cancelledCount, noshowCount, visitedCustomerCount);
    }

    private record MonthStats(
            int bookingCount, int newCustomerCount, List<PaymentMethodTotalResponse> paymentMethodTotals,
            int consultationCount, int cancelledCount, int noshowCount, int visitedCustomerCount, int revenue
    ) {
    }

    // 월별 탭 요약카드용 — computeYearStats와 완전히 같은 패턴을 그 달 범위로 좁혀서 계산(연별 탭
    // 로직은 안 건드리고 별도 메서드로 둠 — 이미 검증된 연별 집계 코드 재사용 없이 복붙한 건
    // 리스크 최소화를 위한 의도적 선택). revenue는 그 달에 실제 결제 확인된 금액 합(연별 탭의
    // yearRevenue와 같은 계산 방식, 여기선 그냥 이 메서드 안에서 같이 구함)
    private MonthStats computeMonthStats(UUID shopId, YearMonth refMonth, ZoneId zone) {
        OffsetDateTime start = monthStart(refMonth, zone);
        OffsetDateTime end = monthStart(refMonth.plusMonths(1), zone);

        List<Booking> monthBookings = bookingRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, start, end);
        int bookingCount = (int) monthBookings.stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).count();
        int cancelledCount = (int) monthBookings.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count();
        int noshowCount = (int) monthBookings.stream().filter(b -> b.getStatus() == BookingStatus.NO_SHOW).count();
        int visitedCustomerCount = (int) monthBookings.stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .map(b -> b.getCustomer().getId())
                .distinct()
                .count();

        int consultationCount = (int) consultationRepository
                .findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(shopId, start, end).stream()
                .filter(c -> c.getStatus() != BookingStatus.CANCELLED)
                .count();

        int newCustomerCount = (int) customerRepository.countByShopIdAndCreatedAtBetween(shopId, start, end);

        List<Booking> monthPaidBookings = bookingRepository
                .findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId).stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(start) && b.getPaymentConfirmedAt().isBefore(end))
                .toList();
        List<PaymentMethodTotalResponse> paymentMethodTotals = computePaymentMethodTotals(monthPaidBookings);
        int revenue = monthPaidBookings.stream().mapToInt(Booking::getPaidAmount).sum();

        return new MonthStats(bookingCount, newCustomerCount, paymentMethodTotals,
                consultationCount, cancelledCount, noshowCount, visitedCustomerCount, revenue);
    }

    // 결제수단별(카드/현금/계좌이체) 매출 집계 — 단건(묶음 크기 1)은 BookingPayment, 그룹(2+)은
    // BookingGroupPayment에 저장되는 설계라(4단계 계획) 둘 다 조회해서 더함. 한 예약의 결제 내역은
    // 설계상 둘 중 한쪽에만 있으므로(겹치지 않음) 이중 계산 걱정 없이 그냥 둘 다 더하면 됨
    private List<PaymentMethodTotalResponse> computePaymentMethodTotals(List<Booking> paidBookings) {
        List<UUID> bookingIds = paidBookings.stream().map(Booking::getId).toList();
        List<UUID> groupIds = paidBookings.stream()
                .filter(b -> b.getBookingGroup() != null)
                .map(b -> b.getBookingGroup().getId())
                .distinct()
                .toList();

        List<BookingPayment> bookingPayments = bookingIds.isEmpty()
                ? List.of() : bookingPaymentRepository.findByBookingIdInOrderByCreatedAtAsc(bookingIds);
        List<BookingGroupPayment> groupPayments = groupIds.isEmpty()
                ? List.of() : bookingGroupPaymentRepository.findByBookingGroupIdIn(groupIds);

        Map<String, Integer> totals = new HashMap<>();
        for (BookingPayment p : bookingPayments) {
            totals.merge(p.getMethod().name(), p.getAmount(), Integer::sum);
        }
        for (BookingGroupPayment p : groupPayments) {
            totals.merge(p.getMethod().name(), p.getAmount(), Integer::sum);
        }
        return totals.entrySet().stream()
                .map(e -> new PaymentMethodTotalResponse(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(PaymentMethodTotalResponse::method))
                .toList();
    }

    private int sumPaidAmountOnDay(List<Booking> bookings, LocalDate day, ZoneId zone) {
        OffsetDateTime start = day.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime end = start.plusDays(1);
        return bookings.stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(start) && b.getPaymentConfirmedAt().isBefore(end))
                .mapToInt(Booking::getPaidAmount)
                .sum();
    }
}
