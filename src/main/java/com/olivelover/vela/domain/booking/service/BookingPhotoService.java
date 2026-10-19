package com.olivelover.vela.domain.booking.service;

import com.olivelover.vela.domain.booking.dto.BookingPhotoResponse;
import com.olivelover.vela.domain.booking.entity.BookingGroup;
import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import com.olivelover.vela.domain.booking.entity.PhotoType;
import com.olivelover.vela.domain.booking.repository.BookingGroupRepository;
import com.olivelover.vela.domain.booking.repository.BookingPhotoRepository;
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
import java.util.Set;
import java.util.UUID;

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
    private final ShopUserRepository shopUserRepository;
    private final S3Client s3Client;
    private final S3Properties s3Properties;
    private final S3PhotoUrlService s3PhotoUrlService;

    public BookingPhotoResponse uploadPhoto(UUID shopId, UUID groupId, String type, MultipartFile file, UUID actorUserId) {
        BookingGroup group = findOwnedGroup(shopId, groupId);
        ShopUser actor = shopUserRepository.findByUserIdAndShopId(actorUserId, shopId).orElse(null);

        PhotoType photoType = toPhotoType(type);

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
