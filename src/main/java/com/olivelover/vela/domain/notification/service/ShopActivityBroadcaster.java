package com.olivelover.vela.domain.notification.service;

import com.olivelover.vela.domain.notification.dto.ShopActivityResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

// 매장별로 열려있는 SSE 커넥션을 메모리에 들고 브로드캐스트만 해주는 레지스트리. 단일 인스턴스
// 배포라 인스턴스 간 공유가 필요 없음(여러 인스턴스로 확장하면 Redis pub/sub 등이 필요해짐 —
// project_vela_deployment_strategy 메모 참고, 지금은 그 단계가 아님)
@Slf4j
@Component
public class ShopActivityBroadcaster {

    private static final long EMITTER_TIMEOUT_MS = 30L * 60 * 1000;

    private final Map<UUID, List<SseEmitter>> emittersByShop = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID shopId) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        List<SseEmitter> emitters = emittersByShop.computeIfAbsent(shopId, id -> new CopyOnWriteArrayList<>());
        emitters.add(emitter);

        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));

        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException e) {
            emitters.remove(emitter);
        }

        return emitter;
    }

    public void broadcast(UUID shopId, ShopActivityResponse activity) {
        List<SseEmitter> emitters = emittersByShop.get(shopId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }

        List<SseEmitter> dead = new ArrayList<>();
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("activity").data(activity));
            } catch (IOException e) {
                dead.add(emitter);
            }
        }
        emitters.removeAll(dead);
    }
}
