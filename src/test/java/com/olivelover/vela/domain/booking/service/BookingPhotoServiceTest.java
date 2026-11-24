package com.olivelover.vela.domain.booking.service;

import com.olivelover.vela.domain.booking.dto.BookingPhotoResponse;
import com.olivelover.vela.domain.booking.entity.BookingGroup;
import com.olivelover.vela.domain.booking.entity.BookingPhoto;
import com.olivelover.vela.domain.booking.entity.PhotoType;
import com.olivelover.vela.domain.booking.repository.BookingGroupRepository;
import com.olivelover.vela.domain.booking.repository.BookingItemRepository;
import com.olivelover.vela.domain.booking.repository.BookingPhotoRepository;
import com.olivelover.vela.domain.booking.repository.BookingRepository;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 18호 — 시술 전/후 사진 업로드/삭제 2개. 사진은 예약이 아니라 그룹(방문) 단위로
// 저장되므로(2026-10-14) 소유권 체크 대상이 BookingGroup. S3Client.putObject/deleteObject의
// 반환값은 서비스가 안 쓰므로 스텁 없이 기본 null 리턴으로 충분.
class BookingPhotoServiceTest {

    @Mock private BookingPhotoRepository bookingPhotoRepository;
    @Mock private BookingGroupRepository bookingGroupRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private BookingItemRepository bookingItemRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private S3Client s3Client;
    @Mock private S3PhotoUrlService s3PhotoUrlService;

    private BookingPhotoService service;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        service = new BookingPhotoService(bookingPhotoRepository, bookingGroupRepository, bookingRepository,
                bookingItemRepository, shopUserRepository, s3Client, new S3Properties("test-bucket"), s3PhotoUrlService);

        shopId = UUID.randomUUID();
        otherShopId = UUID.randomUUID();
        actorUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private BookingGroup groupOf(UUID id, Shop owningShop) {
        Customer customer = Customer.builder().shop(owningShop).name("고객").phone("010-0000-0000").build();
        BookingGroup group = BookingGroup.builder().shop(owningShop).customer(customer).createdBy(null).build();
        ReflectionTestUtils.setField(group, "id", id);
        return group;
    }

    @Nested
    class UploadPhoto {

        // BKGRP-07-S01
        @Test
        void 사진을_업로드한다() throws Exception {
            UUID groupId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            MockMultipartFile file = new MockMultipartFile("file", "before.jpg", "image/jpeg", "fake-bytes".getBytes());
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(s3PhotoUrlService.presignGetUrl(any())).thenReturn("https://example.com/presigned");

            BookingPhotoResponse response = service.uploadPhoto(shopId, groupId, "before", file, actorUserId);

            assertThat(response.type()).isEqualTo("BEFORE");
            assertThat(response.url()).isEqualTo("https://example.com/presigned");
        }

        // BKGRP-07-S02
        @Test
        void 잘못된_파일_형식이면_INVALID_INPUT() {
            UUID groupId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            MockMultipartFile file = new MockMultipartFile("file", "a.gif", "image/gif", "fake-bytes".getBytes());
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

            assertThatThrownBy(() -> service.uploadPhoto(shopId, groupId, "before", file, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // BKGRP-07-S03
        @Test
        void 잘못된_type_값이면_INVALID_INPUT() {
            UUID groupId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", "fake-bytes".getBytes());
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

            assertThatThrownBy(() -> service.uploadPhoto(shopId, groupId, "middle", file, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // BKGRP-07-S04
        @Test
        void 그룹이_없으면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", "fake-bytes".getBytes());
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.uploadPhoto(shopId, groupId, "before", file, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKGRP-07-S05
        @Test
        void 다른_매장_소속이면_BOOKING_NOT_FOUND로_가린다() {
            UUID groupId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", "fake-bytes".getBytes());
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

            assertThatThrownBy(() -> service.uploadPhoto(otherShopId, groupId, "before", file, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }

        // BKGRP-07-S06
        @Test
        void 플랜이_배정돼있는데_최대업로드장수가_비어있으면_PLAN_PHOTO_LIMIT_EXCEEDED() {
            // max_photo_per_session이 null인 건 max_staff와 반대로 "업로드 불가"를 의미함
            // (프론트 폼 힌트에 이미 그렇게 설명돼 있던 것을 실제로 구현, 2026-11-23)
            Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            UUID groupId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            MockMultipartFile file = new MockMultipartFile("file", "before.jpg", "image/jpeg", "fake-bytes".getBytes());
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

            assertThatThrownBy(() -> service.uploadPhoto(shopId, groupId, "before", file, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PLAN_PHOTO_LIMIT_EXCEEDED);
        }

        // BKGRP-07-S07
        @Test
        void 전후_타입별_최대장수를_넘으면_PLAN_PHOTO_LIMIT_EXCEEDED() {
            Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).maxPhotoPerSession(3).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            UUID groupId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            MockMultipartFile file = new MockMultipartFile("file", "before.jpg", "image/jpeg", "fake-bytes".getBytes());
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingPhotoRepository.countByBookingGroupIdAndType(groupId, PhotoType.BEFORE)).thenReturn(3L);

            assertThatThrownBy(() -> service.uploadPhoto(shopId, groupId, "before", file, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PLAN_PHOTO_LIMIT_EXCEEDED);
        }

        // BKGRP-07-S08
        @Test
        void 최대장수_이내면_업로드된다() throws Exception {
            // 다운그레이드 전에 이미 한도를 넘겨 올려둔 사진은 그대로 유지되고(삭제 안 함),
            // 이 체크는 "새로 올리는 시점"에만 걸림 — 기존 개수가 그대로 반환돼도 한도 미만이면 통과
            Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).maxPhotoPerSession(3).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            UUID groupId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            MockMultipartFile file = new MockMultipartFile("file", "before.jpg", "image/jpeg", "fake-bytes".getBytes());
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingPhotoRepository.countByBookingGroupIdAndType(groupId, PhotoType.BEFORE)).thenReturn(2L);
            when(s3PhotoUrlService.presignGetUrl(any())).thenReturn("https://example.com/presigned");

            BookingPhotoResponse response = service.uploadPhoto(shopId, groupId, "before", file, actorUserId);

            assertThat(response.type()).isEqualTo("BEFORE");
        }
    }

    @Nested
    class DeletePhoto {

        // BKGRP-08-S01
        @Test
        void 사진을_삭제한다() {
            UUID groupId = UUID.randomUUID();
            UUID photoId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            BookingPhoto photo = BookingPhoto.builder().bookingGroup(group).type(PhotoType.BEFORE).s3Key("key/x.jpg").uploadedBy(null).build();
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingPhotoRepository.findByIdAndBookingGroupId(photoId, groupId)).thenReturn(Optional.of(photo));

            service.deletePhoto(shopId, groupId, photoId);

            org.mockito.Mockito.verify(bookingPhotoRepository).delete(photo);
        }

        // BKGRP-08-S02
        @Test
        void 사진이_없으면_PHOTO_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            UUID photoId = UUID.randomUUID();
            BookingGroup group = groupOf(groupId, shop);
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.of(group));
            when(bookingPhotoRepository.findByIdAndBookingGroupId(photoId, groupId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.deletePhoto(shopId, groupId, photoId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PHOTO_NOT_FOUND);
        }

        // BKGRP-08-S03
        @Test
        void 그룹이_없으면_BOOKING_NOT_FOUND() {
            UUID groupId = UUID.randomUUID();
            when(bookingGroupRepository.findById(groupId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.deletePhoto(shopId, groupId, UUID.randomUUID()))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.BOOKING_NOT_FOUND);
        }
    }
}
