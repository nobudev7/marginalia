-- Full-text cascade refinement: mark extractions that stopped at a
-- membership/paywall wall (teaser text that still beats the feed version).

ALTER TABLE articles ADD COLUMN full_text_partial BOOLEAN NOT NULL DEFAULT FALSE;
