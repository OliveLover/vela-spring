package com.olivelover.vela.domain.booking.service;

import com.olivelover.vela.domain.booking.dto.BookingPhotoResponse;
import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import com.olivelover.vela.domain.booking.entity.PhotoType;
import com.olivelover.vela.domain.booking.repository.BookingPhotoRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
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

// 시술 전/후 사진 업로드/삭제(2026-10-13) — BookingService와 분리된 별도 컴포넌트로 둠
// (ConsultationService를 BookingService와 분리했던 것과 같은 이유, BookingService가 계속
// 커지는 걸 막기 위함). findOwnedBooking은 BookingService의 private 메서드라 재사용 불가 —
// 이 코드베이스는 서비스마다 소유권 체크를 복붙하는 게 기존 컨벤션(공용 헬퍼 없음)
@Component
@RequiredArgsConstructor
@Transactional
public class BookingPhotoService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final BookingPhotoRepository bookingPhotoRepository;
    private final BookingRepository bookingRepository;
    private final ShopUserRepository shopUserRepository;
    private final S3Client s3Client;
    private final S3Properties s3Properties;
    private final S3PhotoUrlService s3PhotoUrlService;

    public BookingPhotoResponse uploadPhoto(UUID shopId, UUID bookingId, String type, MultipartFile file, UUID actorUserId) {
        Booking booking = findOwnedBooking(shopId, bookingId);
        ShopUser actor = shopUserRepository.findByUserId(actorUserId).orElse(null);

        PhotoType photoType = toPhotoType(type);

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "jpg, png, webp 형식의 이미지만 업로드할 수 있어요.");
        }

        String s3Key = "treatment-photos/%s/%s/%s.%s".formatted(shopId, bookingId, UUID.randomUUID(), extensionFor(contentType));

        try {
            s3Client.putObject(
                    PutObjectRequest.builder().bucket(s3Properties.bucket()).key(s3Key).contentType(contentType).build(),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize())
            );
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "사진 업로드에 실패했어요.");
        }

        BookingPhoto photo = BookingPhoto.builder()
                .booking(booking)
                .type(photoType)
                .s3Key(s3Key)
                .uploadedBy(actor)
                .build();
        bookingPhotoRepository.save(photo);

        return BookingPhotoResponse.from(photo, s3PhotoUrlService.presignGetUrl(s3Key));
    }

    public void deletePhoto(UUID shopId, UUID bookingId, UUID photoId) {
        findOwnedBooking(shopId, bookingId);
        BookingPhoto photo = bookingPhotoRepository.findByIdAndBookingId(photoId, bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PHOTO_NOT_FOUND));
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(s3Properties.bucket()).key(photo.getS3Key()).build());
        bookingPhotoRepository.delete(photo);
    }

    private Booking findOwnedBooking(UUID shopId, UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!booking.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_FOUND);
        }
        return booking;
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
