package com.nobudev.marginalia.dto;

import com.nobudev.marginalia.entity.ArticleOpenMode;
import com.nobudev.marginalia.entity.Feed;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArticleResponseResolveTest {

    private Feed feed(ArticleOpenMode mode, Boolean capable) {
        Feed f = new Feed();
        f.setArticleOpenMode(mode);
        f.setFullTextCapable(capable);
        return f;
    }

    @Test
    void autoFullTextArticleUsesRss() {
        assertEquals("RSS", ArticleResponse.resolveOpenMode(feed(ArticleOpenMode.AUTO, true), false));
    }

    @Test
    void autoExcerptCapableFetchesFullText() {
        assertEquals("FULL_TEXT", ArticleResponse.resolveOpenMode(feed(ArticleOpenMode.AUTO, true), true));
    }

    @Test
    void autoExcerptIncapableOpensSite() {
        assertEquals("ORIGINAL", ArticleResponse.resolveOpenMode(feed(ArticleOpenMode.AUTO, false), true));
    }

    @Test
    void autoExcerptUnknownCapabilityAttemptsFullText() {
        assertEquals("FULL_TEXT", ArticleResponse.resolveOpenMode(feed(ArticleOpenMode.AUTO, null), true));
    }

    @Test
    void explicitModesWin() {
        assertEquals("ORIGINAL", ArticleResponse.resolveOpenMode(feed(ArticleOpenMode.ORIGINAL, true), false));
        assertEquals("RSS", ArticleResponse.resolveOpenMode(feed(ArticleOpenMode.RSS_READER, true), true));
        assertEquals("FULL_TEXT", ArticleResponse.resolveOpenMode(feed(ArticleOpenMode.FULL_TEXT, false), false));
    }
}
