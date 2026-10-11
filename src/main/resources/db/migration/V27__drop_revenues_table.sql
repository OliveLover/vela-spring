-- revenues 테이블은 V1에서 만들어진 뒤로 어떤 Java 코드도 읽거나 쓴 적이 없는 고아 테이블
-- (결제/환불 기록은 실제로는 booking_payments/booking_refunds 등 Booking 도메인 쪽으로 구현됨).
-- 프론트의 "매출" 메뉴·화면도 실제로는 이 테이블 대신 목업 데이터만 쓰고 있었음(2026-10-11,
-- 수납 이력 화면으로 대체되면서 메뉴 자체를 삭제) — 데이터가 없어 안전하게 드롭
DROP TABLE revenues;
