-- 공지사항(변경 로그) 카테고리 구분 — 공지/업데이트/긴급 (2026-11-22)
ALTER TABLE changelog_entries
    ADD COLUMN type VARCHAR(10) NOT NULL DEFAULT 'NOTICE'
        CHECK (type IN ('NOTICE', 'UPDATE', 'URGENT'));

ALTER TABLE changelog_entries ALTER COLUMN type DROP DEFAULT;
