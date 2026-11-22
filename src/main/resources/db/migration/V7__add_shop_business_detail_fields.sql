-- SUPER_ADMIN의 "매장 관리" 화면에서 사업자 정보를 전체 다 보여주고 수정할 수 있게
-- 기존 사업자등록번호/대표자명/사업장주소 외에 상호명/업태/종목 3개를 추가(전부 선택 입력)
ALTER TABLE shops
    ADD COLUMN business_name VARCHAR(100),
    ADD COLUMN business_type VARCHAR(100),
    ADD COLUMN business_item VARCHAR(100);
