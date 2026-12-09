package com.nobudev.marginalia.dto;

import com.nobudev.marginalia.entity.Article;

import java.time.LocalDateTime;

public record FullTextResponse(
        Long articleId,
        String status,
        String html,
        String sourceUrl,
        Integer pages,
        LocalDateTime fetchedAt
) {
    public static FullTextResponse from(Article article) {
        boolean ok = "OK".equals(article.getFullTextStatus());
        return new FullTextResponse(
                article.getId(),
                ok ? "OK" : "FAILED",
                ok ? article.getFullText() : null,
                article.getArticleUrl(),
                article.getFullTextPages(),
                article.getFullTextFetchedAt()
        );
    }
}
