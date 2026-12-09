-- Full-text cascade: per-feed article open mode, excerpt detection stats,
-- full-text fetch capability, and cached extracted article text.

ALTER TABLE feeds ADD COLUMN article_open_mode VARCHAR(16) NOT NULL DEFAULT 'AUTO';
ALTER TABLE feeds ADD COLUMN excerpt_detected BOOLEAN NULL;
ALTER TABLE feeds ADD COLUMN excerpt_sample_size INT NOT NULL DEFAULT 0;
ALTER TABLE feeds ADD COLUMN excerpt_count INT NOT NULL DEFAULT 0;
ALTER TABLE feeds ADD COLUMN excerpt_median_length INT NOT NULL DEFAULT 0;
ALTER TABLE feeds ADD COLUMN full_text_capable BOOLEAN NULL;
ALTER TABLE feeds ADD COLUMN full_text_checked_at TIMESTAMP NULL;

ALTER TABLE articles ADD COLUMN full_text LONGTEXT NULL;
ALTER TABLE articles ADD COLUMN full_text_status VARCHAR(16) NULL;
ALTER TABLE articles ADD COLUMN full_text_fetched_at TIMESTAMP NULL;
ALTER TABLE articles ADD COLUMN full_text_pages INT NULL;
