package com.nobudev.marginalia.dto;

import com.nobudev.marginalia.entity.Article;
import com.nobudev.marginalia.entity.ArticleOpenMode;
import com.nobudev.marginalia.entity.Feed;
import com.nobudev.marginalia.util.ExcerptDetector;

import java.time.LocalDateTime;

public record ArticleResponse(
    Long id,
    Long feedId,
    String feedTitle,
    String feedIconUrl,
    String guid,
    String title,
    String author,
    String content,
    String summary,
    String articleUrl,
    String imageUrl,
    LocalDateTime publishedAt,
    boolean isRead,
    boolean isSaved,
    boolean excerptLikely,
    String resolvedOpenMode,
    String fullTextStatus
) {
    public static ArticleResponse from(Article article, boolean isRead, boolean isSaved) {
        ExcerptDetector.ExcerptAnalysis analysis = ExcerptDetector.analyze(
                article.getContent(), article.getSummary(), article.getArticleUrl());
        return new ArticleResponse(
            article.getId(),
            article.getFeed().getId(),
            article.getFeed().getTitle(),
            article.getFeed().getIconUrl(),
            article.getGuid(),
            article.getTitle(),
            article.getAuthor(),
            article.getContent(),
            article.getSummary(),
            article.getArticleUrl(),
            article.getImageUrl(),
            article.getPublishedAt(),
            isRead,
            isSaved,
            analysis.excerptLikely(),
            resolveOpenMode(article.getFeed(), analysis),
            article.getFullTextStatus()
        );
    }

    public static ArticleResponse from(Article article) {
        return from(article, false, false);
    }

    /**
     * Resolves the feed's configured mode plus detection into the behavior
     * for one article: FULL_TEXT (fetch into the reader), ORIGINAL (open
     * the site), or RSS (show what the feed provided).
     */
    static String resolveOpenMode(Feed feed, ExcerptDetector.ExcerptAnalysis analysis) {
        ArticleOpenMode mode = feed.getArticleOpenMode();
        return switch (mode) {
            case RSS_READER -> "RSS";
            case ORIGINAL -> "ORIGINAL";
            case FULL_TEXT -> "FULL_TEXT";
            case AUTO -> {
                if (analysis.excerptLikely()) {
                    // Excerpt article: fetch full text when the site allows
                    // it, otherwise open the site directly. Unknown
                    // capability attempts the fetch; the reader falls
                    // back if it fails.
                    yield Boolean.FALSE.equals(feed.getFullTextCapable()) ? "ORIGINAL" : "FULL_TEXT";
                }
                // Short bodies without an excerpt signal may still be
                // long excerpts (opening paragraphs only). Attempt the
                // fetch unless the site is known to block it; when the
                // fetched text does not beat the feed version, the
                // extraction reports NOT_NEEDED and the reader keeps
                // the feed version without a failure notice.
                if (analysis.textLength() < ExcerptDetector.SHORT_BODY_LIMIT
                        && !Boolean.FALSE.equals(feed.getFullTextCapable())) {
                    yield "FULL_TEXT";
                }
                yield "RSS";
            }
        };
    }
}
