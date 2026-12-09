package com.nobudev.marginalia.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public record FeedRequest(
    @NotBlank(message = "Feed URL is required")
    String feedUrl,
    String title,
    Long categoryId,
    List<String> filterKeywords,
    String articleOpenMode
) {
    public FeedRequest(String feedUrl, String title, Long categoryId) {
        this(feedUrl, title, categoryId, null, null);
    }

    public FeedRequest(String feedUrl, String title, Long categoryId, List<String> filterKeywords) {
        this(feedUrl, title, categoryId, filterKeywords, null);
    }
}
