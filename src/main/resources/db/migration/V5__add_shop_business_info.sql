-- 예약 슬롯 간격 설정 화면 자체를 프론트에서 뺐고(안 쓰는 기능), 이 컬럼을 쓰는 로직도 없어서 같이 정리
ALTER TABLE shops DROP COLUMN slot_interval;

ALTER TABLE shops
    ADD COLUMN business_registration_number VARCHAR(20),
    ADD COLUMN business_owner_name          VARCHAR(100),
    ADD COLUMN business_address             VARCHAR(255),
    ADD COLUMN business_document_key        TEXT;
