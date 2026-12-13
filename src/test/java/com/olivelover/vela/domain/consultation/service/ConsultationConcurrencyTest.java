package com.olivelover.vela.domain.consultation.service;

import com.olivelover.vela.domain.consultation.dto.CreateConsultationRequest;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.consultation.repository.ConsultationRepository;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// SCHEDULING-CONCURRENCY-01 — "겹침 조회 후 저장" 사이 레이스 컨디션 재현/회귀 테스트(2026-12-13).
// 같은 뮤텍스(ShopUserRepository.findByIdForUpdate)를 BookingService와 ConsultationService가
// 공유하므로 여기서 검증하면 양쪽 다 보장됨 — 상담 쪽으로 테스트한 이유는 실험 중 발견한 것인데,
// Booking.createBooking()은 "매장+날짜별 예약번호 발급"(booking_number_counters UPSERT)이 같은
// 트랜잭션 안에서 겹침 체크보다 먼저 일어나서 그 UPSERT 자체가 우연히 같은 매장·같은 날짜의 모든
// 예약 생성을 이미 직렬화해버림 — 그래서 Booking 경로로는 지금 추가한 락을 꺼도 레이스가 거의
// 재현이 안 됨(직접 확인함, 10개 동시 요청 기준). Consultation은 그런 번호 발급 절차가 없어서
// 이 락 하나에만 의존하므로, 락의 효과를 깨끗하게 분리해서 보여줄 수 있음.
//
// 서로 다른 고객 10명이 같은 상담자·같은 시간대에 동시에 상담을 생성 시도했을 때, 정확히 하나만
// 성공하고 나머지 전부 CONSULTATION_TIME_CONFLICT로 실패하는지 확인한다(락을 걷어내면 이 테스트는
// 거의 항상 실패함 — 직접 확인함: 10개 중 보통 3~6개가 동시에 성공해버림).
@SpringBootTest
class ConsultationConcurrencyTest {

    private static final int CONCURRENT_REQUESTS = 10;
    private static final LocalDate TEST_DATE = LocalDate.now().plusDays(60);

    @Autowired private ConsultationService consultationService;
    @Autowired private UserRepository userRepository;
    @Autowired private ShopRepository shopRepository;
    @Autowired private ShopUserRepository shopUserRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ServiceRepository serviceRepository;
    @Autowired private ConsultationRepository consultationRepository;

    private Shop shop;
    private ShopUser staff;
    private final List<Customer> customers = new ArrayList<>();

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User owner = userRepository.save(User.builder()
                .email("concurrency-" + suffix + "@vela.test")
                .password("x")
                .name("동시성테스트오너")
                .phone("010-0000-0000")
                .role(Role.OWNER)
                .build());
        shop = shopRepository.save(Shop.builder()
                .owner(owner)
                .name("동시성테스트샵")
                .slug("concurrency-" + suffix)
                .build());
        staff = shopUserRepository.save(ShopUser.builder()
                .shop(shop)
                .name("상담자")
                .email("staff-" + suffix + "@vela.test")
                .password("x")
                .role(Role.STAFF)
                .build());
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            customers.add(customerRepository.save(Customer.builder()
                    .shop(shop).name("고객" + i).phone("010-" + String.format("%04d", i) + "-" + suffix.substring(0, 4)).build()));
        }
    }

    @AfterEach
    void tearDown() {
        List<Consultation> consultations = consultationRepository.findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc(
                shop.getId(), shop.getCreatedAt(), shop.getCreatedAt().plusYears(1));
        consultationRepository.deleteAll(consultations);
        customerRepository.deleteAll(customers);
        shopUserRepository.delete(staff);
        shopRepository.delete(shop);
        userRepository.delete(shop.getOwner());
    }

    @Test
    void 같은_상담자_같은_시간대에_동시_상담_생성_요청이_오면_하나만_성공한다() throws Exception {
        LocalTime startTime = LocalTime.of(14, 0);
        LocalTime endTime = LocalTime.of(14, 30);

        CountDownLatch ready = new CountDownLatch(CONCURRENT_REQUESTS);
        CountDownLatch go = new CountDownLatch(1);

        List<Callable<Object>> tasks = new ArrayList<>();
        for (Customer customer : customers) {
            CreateConsultationRequest request = new CreateConsultationRequest(customer.getId(), staff.getId(), TEST_DATE, startTime, endTime, null);
            tasks.add(() -> attempt(request, ready, go));
        }

        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_REQUESTS);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> task : tasks) {
                futures.add(pool.submit(task));
            }

            ready.await(5, TimeUnit.SECONDS);
            go.countDown();

            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get(15, TimeUnit.SECONDS));
            }

            long successCount = results.stream().filter(r -> !(r instanceof Exception)).count();
            long conflictCount = results.stream()
                    .filter(r -> r instanceof BusinessException be && be.getErrorCode() == ErrorCode.CONSULTATION_TIME_CONFLICT)
                    .count();

            assertThat(successCount).isEqualTo(1);
            assertThat(conflictCount).isEqualTo(CONCURRENT_REQUESTS - 1);
        } finally {
            pool.shutdown();
        }
    }

    private Object attempt(CreateConsultationRequest request, CountDownLatch ready, CountDownLatch go) {
        try {
            ready.countDown();
            go.await();
            return consultationService.createConsultation(shop.getId(), request, staff.getId());
        } catch (BusinessException e) {
            return e;
        } catch (Exception e) {
            return e;
        }
    }
}
