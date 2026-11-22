-- 공지사항 활성화/비활성화 — 꺼두면 헤더 알림 목록에서만 숨김(관리자 목록에는 계속 보임, 2026-11-22)
ALTER TABLE changelog_entries
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE changelog_entries ALTER COLUMN is_active DROP DEFAULT;
