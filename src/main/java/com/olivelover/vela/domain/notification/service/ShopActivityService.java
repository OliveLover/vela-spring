package com.olivelover.vela.domain.notification.service;

import com.olivelover.vela.domain.notification.dto.ShopActivityResponse;
import com.olivelover.vela.domain.notification.entity.ShopActivity;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.repository.ShopActivityRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// 헤더 종모양 알림 피드 — 같은 매장 내 오너/직원의 행동을 기록하고 SSE로 실시간 전달.
// record()는 기존 비즈니스 로직(예약 생성, 직원 생성 등)의 트랜잭션 안에서 "덧붙여" 호출되는
// 부가 동작이라, EmailService처럼 실패해도 본 작업을 막지 않아야 함 — 다만 지금은 단순 저장이라
// 실패할 일이 거의 없어서 EmailService 같은 try-catch 방어는 아직 안 둠(필요해지면 추가)
@Service
@RequiredArgsConstructor
@Transactional
public class ShopActivityService {

    private static final int RECENT_LIMIT = 30;

    private final ShopActivityRepository shopActivityRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopRepository shopRepository;
    private final ShopActivityBroadcaster broadcaster;

    // messageSuffix 예: "예약을 생성했어요" — 여기에 "{actorName}님이 "를 앞에 붙여 완성 문장을 만듦.
    // targetType/targetId는 알림 클릭 시 프론트가 어느 화면으로 이동할지 판단하는 용도(2026-11-10)
    public void record(UUID shopId, UUID actorShopUserId, String messageSuffix,
                        ShopActivityTargetType targetType, UUID targetId) {
        record(shopId, actorShopUserId, messageSuffix, targetType, targetId, null);
    }

    // 예약/그룹 타입만 targetDate를 같이 줘서, 프론트가 캘린더를 그 날짜로 바로 넘긴 뒤 상세를 열게 함
    public void record(UUID shopId, UUID actorShopUserId, String messageSuffix,
                        ShopActivityTargetType targetType, UUID targetId, LocalDate targetDate) {
        ShopUser actor = actorShopUserId != null
                ? shopUserRepository.findById(actorShopUserId).orElse(null)
                : null;
        String actorName = actor != null ? actor.getName() : "알 수 없음";

        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));

        ShopActivity activity = ShopActivity.builder()
                .shop(shop)
                .actor(actor)
                .actorName(actorName)
                .message(actorName + "님이 " + messageSuffix)
                .targetType(targetType)
                .targetId(targetId)
                .targetDate(targetDate)
                .build();
        shopActivityRepository.save(activity);

        broadcaster.broadcast(shopId, ShopActivityResponse.from(activity));
    }

    @Transactional(readOnly = true)
    public List<ShopActivityResponse> listRecent(UUID shopId) {
        return shopActivityRepository.findByShopIdOrderByCreatedAtDesc(shopId, PageRequest.of(0, RECENT_LIMIT))
                .stream()
                .map(ShopActivityResponse::from)
                .toList();
    }

    public SseEmitter subscribe(UUID shopId) {
        return broadcaster.subscribe(shopId);
    }
}
