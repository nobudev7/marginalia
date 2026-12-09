package com.nobudev.marginalia.dto;

import com.nobudev.marginalia.entity.ArticleOpenMode;
import com.nobudev.marginalia.entity.Feed;
import com.nobudev.marginalia.util.ExcerptDetector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArticleResponseResolveTest {

    private Feed feed(ArticleOpenMode mode, Boolean capable) {
        Feed f = new Feed();
        f.setArticleOpenMode(mode);
        f.setFullTextCapable(capable);
        return f;
    }

    private ExcerptDetector.ExcerptAnalysis analysis(boolean excerptLikely, int textLength) {
        return new ExcerptDetector.ExcerptAnalysis(excerptLikely, textLength, 3, false, false, false);
    }

    @Test
    void autoLongFullTextArticleUsesRss() {
        assertEquals("RSS", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.AUTO, true), analysis(false, 4200)));
    }

    @Test
    void autoExcerptCapableFetchesFullText() {
        assertEquals("FULL_TEXT", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.AUTO, true), analysis(true, 140)));
    }

    @Test
    void autoExcerptIncapableOpensSite() {
        assertEquals("ORIGINAL", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.AUTO, false), analysis(true, 140)));
    }

    @Test
    void autoExcerptUnknownCapabilityAttemptsFullText() {
        assertEquals("FULL_TEXT", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.AUTO, null), analysis(true, 140)));
    }

    @Test
    void autoShortBodyAttemptsFullText() {
        // Long excerpts (opening paragraphs, no excerpt signal) get an
        // extraction attempt; the quality gate protects the feed version.
        assertEquals("FULL_TEXT", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.AUTO, null), analysis(false, 900)));
        assertEquals("FULL_TEXT", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.AUTO, true), analysis(false, 1900)));
    }

    @Test
    void autoShortBodyIncapableStaysRss() {
        // The site blocks fetching, but the feed body is substantial
        // enough to read in place instead of jumping to the site.
        assertEquals("RSS", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.AUTO, false), analysis(false, 900)));
    }

    @Test
    void explicitModesWin() {
        assertEquals("ORIGINAL", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.ORIGINAL, true), analysis(false, 4200)));
        assertEquals("RSS", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.RSS_READER, true), analysis(true, 140)));
        assertEquals("FULL_TEXT", ArticleResponse.resolveOpenMode(
                feed(ArticleOpenMode.FULL_TEXT, false), analysis(false, 4200)));
    }
}
