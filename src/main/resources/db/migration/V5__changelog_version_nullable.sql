-- 버전은 UPDATE 타입만 필요 — NOTICE/URGENT는 버전이 없으므로 NULL 허용 (2026-11-22)
ALTER TABLE changelog_entries ALTER COLUMN version DROP NOT NULL;
