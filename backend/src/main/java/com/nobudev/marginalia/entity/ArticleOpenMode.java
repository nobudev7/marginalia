package com.nobudev.marginalia.entity;

/**
 * How articles of a feed open when tapped in the stream.
 *
 * <ul>
 *   <li>{@code AUTO} — cascade: full text fetched into the reader when the
 *       feed is excerpt-only and fetching works, direct open of the original
 *       site when fetching does not work, and the RSS reader view otherwise.</li>
 *   <li>{@code FULL_TEXT} — always try to fetch the article's full text into
 *       the reader; fall back to the RSS view when fetching fails.</li>
 *   <li>{@code ORIGINAL} — always open the original site directly.</li>
 *   <li>{@code RSS_READER} — always show what the feed provides (legacy
 *       behavior), with the option to click out to the full story.</li>
 * </ul>
 */
public enum ArticleOpenMode {
    AUTO,
    FULL_TEXT,
    ORIGINAL,
    RSS_READER;

    public static ArticleOpenMode fromString(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ArticleOpenMode.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown articleOpenMode: " + value);
        }
    }
}
