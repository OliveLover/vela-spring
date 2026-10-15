-- 시술 사진을 예약(booking) 단위가 아니라 방문(booking_group) 단위로 저장하도록 변경(2026-10-14)
-- — 전/후 사진은 보통 서비스 하나하나가 아니라 방문 전체 기준으로 한 장씩 찍는 거라, 그룹 안
-- 서비스 하나만 지워도 방문 전체 사진은 남아있어야 함(기존엔 그 서비스의 booking_id에 묶여서
-- 같이 삭제됐음). 단건도 이제 항상 1개짜리 그룹을 가지므로(V1 squash, api-spec.md 6-1장) 예외
-- 없이 전부 적용 가능. 지금 테이블은 비어있어서(기능 자체가 아직 막 나온 참이라) 데이터 이관
-- 없이 컬럼만 바로 교체
-- booking_id 컬럼을 지우면 그 컬럼에 걸려있던 idx_booking_photos_booking_id 인덱스도
-- Postgres가 같이 자동으로 지워줌(따로 DROP INDEX 안 해도 됨)
ALTER TABLE booking_photos DROP COLUMN booking_id;
ALTER TABLE booking_photos ADD COLUMN booking_group_id UUID NOT NULL REFERENCES booking_groups (id) ON DELETE CASCADE;

CREATE INDEX idx_booking_photos_booking_group_id ON booking_photos (booking_group_id);
