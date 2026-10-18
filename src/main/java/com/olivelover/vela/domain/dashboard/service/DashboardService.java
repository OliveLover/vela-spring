package com.olivelover.vela.domain.dashboard.service;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.booking.entity.PaymentStatus;
import com.olivelover.vela.domain.booking.repository.BookingItemRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.consultation.repository.ConsultationRepository;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.dashboard.dto.DashboardResponse;
import com.olivelover.vela.domain.dashboard.dto.MonthlySalesPointResponse;
import com.olivelover.vela.domain.dashboard.dto.ServicePopularityResponse;
import com.olivelover.vela.domain.dashboard.dto.StaffTodayStatResponse;
import com.olivelover.vela.domain.dashboard.dto.UnpaidCustomerResponse;
import com.olivelover.vela.domain.shop.entity.ShopUser;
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

    public DashboardResponse getDashboard(UUID shopId) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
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

        List<BookingItem> thisMonthItems = bookingItemRepository.findByBookingShopIdAndBookingStartsAtBetween(
                shopId, monthStart(thisMonth, zone), monthStart(thisMonth.plusMonths(1), zone));
        List<ServicePopularityResponse> servicePopularity = thisMonthItems.stream()
                .collect(Collectors.groupingBy(BookingItem::getName, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(TOP_SERVICE_COUNT)
                .map(e -> new ServicePopularityResponse(e.getKey(), e.getValue().intValue()))
                .toList();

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
                    return new StaffTodayStatResponse(staff.getId(), staff.getUser().getName(), (int) completed, list.size());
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
                    return new StaffTodayStatResponse(staff.getId(), staff.getUser().getName(), (int) completed, list.size());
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

        return new DashboardResponse(
                todayBookings.size(), yesterdayBookingCount,
                monthRevenue, lastMonthRevenue,
                totalUnpaidAmount, unpaidCustomerEntities.size(),
                newCustomerCountThisMonth, newCustomerCountLastMonth,
                monthlySales, servicePopularity, staffToday, consultationToday, unpaidCustomers
        );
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
}
