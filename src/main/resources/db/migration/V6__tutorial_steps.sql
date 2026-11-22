-- 화면별 튜토리얼을 단일 텍스트 설명에서 "가이드 투어"(요소별 스텝 목록)로 전환.
-- 기존 content는 새 형식(JSON 배열)과 호환되지 않으므로 빈 배열로 초기화(테스트 데이터만 존재).
ALTER TABLE tutorials RENAME COLUMN content TO steps;
UPDATE tutorials SET steps = '[]';
