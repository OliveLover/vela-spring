package com.olivelover.vela.domain.booking.service;

import com.olivelover.vela.domain.booking.dto.BookingPhotoResponse;
import com.olivelover.vela.domain.booking.dto.PhotoGalleryEntryResponse;
import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingGroup;
import com.olivelover.vela.domain.booking.entity.BookingItem;
import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import com.olivelover.vela.domain.booking.entity.PhotoType;
import com.olivelover.vela.domain.booking.repository.BookingGroupRepository;
import com.olivelover.vela.domain.booking.repository.BookingItemRepository;
import com.olivelover.vela.domain.booking.repository.BookingPhotoRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

// 시술 전/후 사진 업로드/삭제(2026-10-13, 2026-10-14 그룹 단위로 변경) — BookingService와 분리된
// 별도 컴포넌트로 둠(ConsultationService를 BookingService와 분리했던 것과 같은 이유). 소유권 체크는
// BookingGroupController 쪽 다른 메서드들(updateGroupNote 등)과 같은 패턴을 그대로 복붙(공용 헬퍼 없음)
@Component
@RequiredArgsConstructor
@Transactional
public class BookingPhotoService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final BookingPhotoRepository bookingPhotoRepository;
    private final BookingGroupRepository bookingGroupRepository;
    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final ShopUserRepository shopUserRepository;
    private final S3Client s3Client;
    private final S3Properties s3Properties;
    private final S3PhotoUrlService s3PhotoUrlService;

    public BookingPhotoResponse uploadPhoto(UUID shopId, UUID groupId, String type, MultipartFile file, UUID actorShopUserId) {
        BookingGroup group = findOwnedGroup(shopId, groupId);
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        PhotoType photoType = toPhotoType(type);
        assertPhotoLimitNotExceeded(group, photoType);

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "jpg, png, webp 형식의 이미지만 업로드할 수 있어요.");
        }

        String s3Key = "treatment-photos/%s/%s/%s.%s".formatted(shopId, groupId, UUID.randomUUID(), extensionFor(contentType));

        try {
            s3Client.putObject(
                    PutObjectRequest.builder().bucket(s3Properties.bucket()).key(s3Key).contentType(contentType).build(),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize())
            );
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "사진 업로드에 실패했어요.");
        }

        BookingPhoto photo = BookingPhoto.builder()
                .bookingGroup(group)
                .type(photoType)
                .s3Key(s3Key)
                .uploadedBy(actor)
                .build();
        bookingPhotoRepository.save(photo);

        return BookingPhotoResponse.from(photo, s3PhotoUrlService.presignGetUrl(s3Key));
    }

    public void deletePhoto(UUID shopId, UUID groupId, UUID photoId) {
        findOwnedGroup(shopId, groupId);
        BookingPhoto photo = bookingPhotoRepository.findByIdAndBookingGroupId(photoId, groupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PHOTO_NOT_FOUND));
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(s3Properties.bucket()).key(photo.getS3Key()).build());
        bookingPhotoRepository.delete(photo);
    }

    // 예약상세 팝업(BookingActionModal)의 "사진 추가" 버튼에서 씀 — 그 예약이 속한 방문(그룹)의
    // 사진 전체를 전/후로 나눠서 반환(2026-11-08)
    public List<BookingPhotoResponse> listPhotos(UUID shopId, UUID groupId) {
        findOwnedGroup(shopId, groupId);
        return bookingPhotoRepository.findByBookingGroupIdIn(List.of(groupId)).stream()
                .map(p -> BookingPhotoResponse.from(p, s3PhotoUrlService.presignGetUrl(p.getS3Key())))
                .toList();
    }

    // 예약 삭제로 그 방문(그룹)의 마지막 예약까지 사라질 때 BookingService가 호출 — DB 행은
    // booking_groups가 지워지면 FK CASCADE로 자동 정리되지만, S3에 올라간 실제 파일은 그걸로
    // 안 지워져서 고아로 남으므로(2026-11-08 전까지의 알려진 갭) 그룹을 지우기 전에 먼저 비움.
    // shopId 검증은 호출부(BookingService.deleteBooking)가 이미 그 예약의 소유권을 확인한
    // 뒤라 중복 체크하지 않음
    public void deletePhotosForGroup(UUID groupId) {
        List<BookingPhoto> photos = bookingPhotoRepository.findByBookingGroupIdIn(List.of(groupId));
        for (BookingPhoto photo : photos) {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(s3Properties.bucket()).key(photo.getS3Key()).build());
        }
        bookingPhotoRepository.deleteAll(photos);
    }

    // 매장 전체 시술 사진 갤러리 — 사진이 하나라도 있는 방문(그룹)만 모아 최신순으로 반환.
    // 검색/필터(고객명·서비스명·날짜)는 프론트에서 이 목록을 그대로 처리(다른 전체 목록 조회
    // API들과 같은 방식 — customers/services처럼 매장 규모에서 한 번에 내려줘도 부담 없는 크기)
    public List<PhotoGalleryEntryResponse> listShopPhotoGallery(UUID shopId) {
        List<BookingPhoto> photos = bookingPhotoRepository.findByBookingGroup_Shop_IdOrderByCreatedAtDesc(shopId);
        if (photos.isEmpty()) {
            return List.of();
        }

        Map<UUID, List<BookingPhoto>> photosByGroupId = photos.stream()
                .collect(Collectors.groupingBy(p -> p.getBookingGroup().getId()));
        List<UUID> groupIds = List.copyOf(photosByGroupId.keySet());

        List<Booking> bookings = bookingRepository.findByBookingGroupIdInOrderByStartsAtAsc(groupIds);
        Map<UUID, List<Booking>> bookingsByGroupId = bookings.stream()
                .collect(Collectors.groupingBy(b -> b.getBookingGroup().getId()));

        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        Map<UUID, BookingItem> itemByBookingId = bookingIds.isEmpty()
                ? Map.of()
                : bookingItemRepository.findByBookingIdIn(bookingIds).stream()
                        .collect(Collectors.toMap(bi -> bi.getBooking().getId(), bi -> bi));

        return groupIds.stream()
                .map(groupId -> {
                    List<BookingPhoto> groupPhotos = photosByGroupId.get(groupId);
                    BookingGroup group = groupPhotos.get(0).getBookingGroup();
                    List<Booking> groupBookings = bookingsByGroupId.getOrDefault(groupId, List.of());

                    List<String> serviceNames = groupBookings.stream()
                            .map(b -> itemByBookingId.get(b.getId()))
                            .filter(Objects::nonNull)
                            .map(BookingItem::getName)
                            .distinct()
                            .toList();
                    String date = (groupBookings.isEmpty()
                            ? group.getCreatedAt()
                            : groupBookings.get(0).getStartsAt())
                            .toLocalDate().toString();

                    List<BookingPhotoResponse> beforePhotos = groupPhotos.stream()
                            .filter(p -> p.getType() == PhotoType.BEFORE)
                            .map(p -> BookingPhotoResponse.from(p, s3PhotoUrlService.presignGetUrl(p.getS3Key())))
                            .toList();
                    List<BookingPhotoResponse> afterPhotos = groupPhotos.stream()
                            .filter(p -> p.getType() == PhotoType.AFTER)
                            .map(p -> BookingPhotoResponse.from(p, s3PhotoUrlService.presignGetUrl(p.getS3Key())))
                            .toList();

                    return new PhotoGalleryEntryResponse(
                            groupId, group.getCustomer().getId(), group.getCustomer().getName(),
                            serviceNames, date, beforePhotos, afterPhotos
                    );
                })
                .sorted(Comparator.comparing(PhotoGalleryEntryResponse::date).reversed())
                .toList();
    }

    // 플랜이 아예 없는 매장(아직 전부)은 제한 없음(기존 동작 그대로 유지) — 플랜이 배정돼
    // 있는데 max_photo_per_session이 비어있으면 "업로드 불가"를 의미함(max_staff의 "비우면
    // 무제한"과는 반대 — 프론트 폼 힌트에 이미 이렇게 설명돼 있던 걸 실제로 구현, 2026-11-23)
    private void assertPhotoLimitNotExceeded(BookingGroup group, PhotoType photoType) {
        Plan plan = group.getShop().getPlan();
        if (plan == null) return;

        Integer maxPhoto = plan.getMaxPhotoPerSession();
        if (maxPhoto == null) {
            throw new BusinessException(ErrorCode.PLAN_PHOTO_LIMIT_EXCEEDED, "현재 플랜에서는 시술 사진을 업로드할 수 없어요.");
        }
        long existingCount = bookingPhotoRepository.countByBookingGroupIdAndType(group.getId(), photoType);
        if (existingCount >= maxPhoto) {
            throw new BusinessException(ErrorCode.PLAN_PHOTO_LIMIT_EXCEEDED, "플랜 최대 업로드 장수(%d장)를 초과했어요.".formatted(maxPhoto));
        }
    }

    private BookingGroup findOwnedGroup(UUID shopId, UUID groupId) {
        BookingGroup group = bookingGroupRepository.findById(groupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!group.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        return group;
    }

    private PhotoType toPhotoType(String type) {
        try {
            return PhotoType.valueOf(type.toUpperCase());
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "type은 before 또는 after여야 해요.");
        }
    }

    private String extensionFor(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            default -> "webp";
        };
    }
}
