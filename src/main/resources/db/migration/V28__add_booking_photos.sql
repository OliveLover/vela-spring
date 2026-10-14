-- 시술 전/후 사진(2026-10-13) — 예약(Booking)의 서비스 완료 시점 전/후 사진. booking_services와
-- 같은 패턴으로 Booking에 직접 컬렉션을 두지 않고 별도 자식 테이블로 분리
CREATE TABLE booking_photos (
    id                        UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id                UUID        NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    type                      VARCHAR(10) NOT NULL CHECK (type IN ('BEFORE', 'AFTER')),
    -- 공개 버킷이 아니라 S3 객체 키만 저장하고, 조회 시 매번 presigned GET URL을 새로 생성함
    -- (고객 얼굴이 담길 수 있는 민감한 사진이라 공개 URL을 DB/응답에 영구 저장하지 않음)
    s3_key                    TEXT        NOT NULL,
    uploaded_by_shop_user_id  UUID        REFERENCES shop_users (id),
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_photos_booking_id ON booking_photos (booking_id);
