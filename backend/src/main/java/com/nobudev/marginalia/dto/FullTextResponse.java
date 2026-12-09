package com.nobudev.marginalia.dto;

import com.nobudev.marginalia.entity.Article;

import java.time.LocalDateTime;

public record FullTextResponse(
        Long articleId,
        String status,
        String html,
        String sourceUrl,
        Integer pages,
        boolean partial,
        LocalDateTime fetchedAt
) {
    public static FullTextResponse from(Article article) {
        String stored = article.getFullTextStatus();
        String status = "OK".equals(stored) ? "OK"
                : "NOT_NEEDED".equals(stored) ? "NOT_NEEDED" : "FAILED";
        boolean ok = "OK".equals(status);
        return new FullTextResponse(
                article.getId(),
                status,
                ok ? article.getFullText() : null,
                article.getArticleUrl(),
                article.getFullTextPages(),
                ok && article.isFullTextPartial(),
                article.getFullTextFetchedAt()
        );
    }
}
