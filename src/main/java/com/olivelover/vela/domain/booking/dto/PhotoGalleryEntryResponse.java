package com.olivelover.vela.domain.booking.dto;

import java.util.List;
import java.util.UUID;

// 매장 전체 시술 사진 갤러리의 카드 하나 — 방문(BookingGroup) 단위로 묶어서, 그 방문의
// 서비스명/날짜/고객 정보와 함께 사진을 내려줌(프론트는 검색/필터를 이 목록에서 직접 처리)
public record PhotoGalleryEntryResponse(
        UUID groupId,
        UUID customerId,
        String customerName,
        List<String> serviceNames,
        String date,
        List<BookingPhotoResponse> beforePhotos,
        List<BookingPhotoResponse> afterPhotos
) {
}
