-- 직원 관리 화면에서도 User(OWNER)와 같은 프로필 사진 기능을 쓰기 위해 ShopUser에도
-- 같은 패턴(S3 객체 키만 저장, 조회 시마다 presigned URL 재발급)으로 컬럼 추가
ALTER TABLE shop_users ADD COLUMN profile_image_key TEXT;
