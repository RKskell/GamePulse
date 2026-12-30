ALTER TABLE news_items ADD COLUMN source_check VARCHAR(24);
ALTER TABLE news_items ADD COLUMN source_checked_at DATETIME(6);
ALTER TABLE news_items ADD CONSTRAINT ck_news_source_check CHECK (
    (source_check IS NULL AND source_checked_at IS NULL)
    OR (source_check IS NOT NULL AND source_checked_at IS NOT NULL
        AND source IN ('STEAM', 'ENDFIELD_KR')
        AND source_check IN ('VISIBLE', 'REMOVAL_NOTICE', 'NOT_FOUND', 'RESTRICTED', 'UNREACHABLE'))
);
