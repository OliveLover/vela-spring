package com.olivelover.vela.domain.dashboard.service;

import com.olivelover.vela.domain.booking.dto.BookingResponse;
import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.booking.entity.PaymentStatus;
import com.olivelover.vela.domain.booking.repository.BookingItemRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.consultation.dto.ConsultationResponse;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.consultation.repository.ConsultationRepository;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.dashboard.dto.DailyStatusCountsResponse;
import com.olivelover.vela.domain.dashboard.dto.DashboardResponse;
import com.olivelover.vela.domain.dashboard.dto.DayRevenuePointResponse;
import com.olivelover.vela.domain.dashboard.dto.MonthRevenuePointResponse;
import com.olivelover.vela.domain.dashboard.dto.MonthlySalesPointResponse;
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
    private static final int TOP_SERVICE_COUNT = 5;

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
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
        // 그래프)은 그 달(사용자가 넘긴 과거 달일 수도 있음), 연별 탭은 안 씀(그냥 이번 달로 둠)
        OffsetDateTime servicePopularityStart;
        OffsetDateTime servicePopularityEnd;
        if ("month".equals(granularity)) {
            YearMonth refMonth = YearMonth.from(refDate);
            servicePopularityStart = monthStart(refMonth, zone);
            servicePopularityEnd = monthStart(refMonth.plusMonths(1), zone);
        } else if ("day".equals(granularity)) {
            servicePopularityStart = refDate.atStartOfDay(zone).toOffsetDateTime();
            servicePopularityEnd = servicePopularityStart.plusDays(1);
        } else {
            servicePopularityStart = monthStart(thisMonth, zone);
            servicePopularityEnd = monthStart(thisMonth.plusMonths(1), zone);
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
        List<MonthRevenuePointResponse> monthlyRevenueTrend = null;
        Integer yearRevenue = null;

        if ("month".equals(granularity)) {
            dailyRevenueTrend = computeDailyRevenueTrend(shopId, refDate, zone);
        } else if ("year".equals(granularity)) {
            monthlyRevenueTrend = computeMonthlyRevenueTrend(shopId, refDate, zone);
            yearRevenue = monthlyRevenueTrend.stream().mapToInt(MonthRevenuePointResponse::thisAmount).sum();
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
                dailyRevenueTrend, monthlyRevenueTrend, yearRevenue
        );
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

    private List<ServicePopularityResponse> computeServicePopularity(UUID shopId, OffsetDateTime start, OffsetDateTime end) {
        List<BookingItem> items = bookingItemRepository.findByBookingShopIdAndBookingStartsAtBetween(shopId, start, end);
        return items.stream()
                .collect(Collectors.groupingBy(BookingItem::getName, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(TOP_SERVICE_COUNT)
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

    // 연별 탭 — 올해/작년 월별 매출 비교(그룹 막대그래프용), 항상 1~12월 고정
    private List<MonthRevenuePointResponse> computeMonthlyRevenueTrend(UUID shopId, LocalDate refDate, ZoneId zone) {
        int thisYear = refDate.getYear();
        int lastYear = thisYear - 1;
        OffsetDateTime windowStart = monthStart(YearMonth.of(lastYear, 1), zone);

        List<Booking> windowPaidBookings = bookingRepository
                .findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc(shopId).stream()
                .filter(b -> !b.getPaymentConfirmedAt().isBefore(windowStart))
                .toList();

        List<MonthRevenuePointResponse> trend = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            int thisAmount = sumPaidAmountInMonth(windowPaidBookings, YearMonth.of(thisYear, month), zone);
            int lastAmount = sumPaidAmountInMonth(windowPaidBookings, YearMonth.of(lastYear, month), zone);
            trend.add(new MonthRevenuePointResponse(month, thisAmount, lastAmount));
        }
        return trend;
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
