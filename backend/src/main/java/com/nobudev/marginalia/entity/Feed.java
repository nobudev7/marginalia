package com.nobudev.marginalia.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Entity
@Table(
    name = "feeds",
    indexes = {
        @Index(name = "idx_feeds_user", columnList = "user_id"),
        @Index(name = "idx_feeds_category", columnList = "category_id")
    }
)
public class Feed {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(name = "feed_url", nullable = false, length = 1024)
    private String feedUrl;

    @Column(name = "site_url", length = 1024)
    private String siteUrl;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "icon_url", length = 1024)
    private String iconUrl;

    @Column(name = "etag")
    private String etag;

    @Column(name = "last_modified_header")
    private String lastModifiedHeader;

    @Column(name = "last_fetched_at")
    private LocalDateTime lastFetchedAt;

    @Column(name = "fetch_error_count", nullable = false)
    private int fetchErrorCount = 0;

    @Column(name = "last_error_message", columnDefinition = "TEXT")
    private String lastErrorMessage;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    @Column(name = "filter_keywords", columnDefinition = "TEXT")
    private String filterKeywords;

    @Enumerated(EnumType.STRING)
    @Column(name = "article_open_mode", nullable = false, length = 16)
    private ArticleOpenMode articleOpenMode = ArticleOpenMode.AUTO;

    /** Null until detection has run with a large enough sample. */
    @Column(name = "excerpt_detected")
    private Boolean excerptDetected;

    @Column(name = "excerpt_sample_size", nullable = false)
    private int excerptSampleSize = 0;

    @Column(name = "excerpt_count", nullable = false)
    private int excerptCount = 0;

    @Column(name = "excerpt_median_length", nullable = false)
    private int excerptMedianLength = 0;

    /** Null until a full-text probe has run. */
    @Column(name = "full_text_capable")
    private Boolean fullTextCapable;

    @Column(name = "full_text_checked_at")
    private LocalDateTime fullTextCheckedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Feed() {
    }

    public Feed(User user, Category category, String feedUrl, String siteUrl, String title, String description) {
        this.user = user;
        this.category = category;
        this.feedUrl = feedUrl;
        this.siteUrl = siteUrl;
        this.title = title;
        this.description = description;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public String getFeedUrl() {
        return feedUrl;
    }

    public void setFeedUrl(String feedUrl) {
        this.feedUrl = feedUrl;
    }

    public String getSiteUrl() {
        return siteUrl;
    }

    public void setSiteUrl(String siteUrl) {
        this.siteUrl = siteUrl;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getIconUrl() {
        return iconUrl;
    }

    public void setIconUrl(String iconUrl) {
        this.iconUrl = iconUrl;
    }

    public String getEtag() {
        return etag;
    }

    public void setEtag(String etag) {
        this.etag = etag;
    }

    public String getLastModifiedHeader() {
        return lastModifiedHeader;
    }

    public void setLastModifiedHeader(String lastModifiedHeader) {
        this.lastModifiedHeader = lastModifiedHeader;
    }

    public LocalDateTime getLastFetchedAt() {
        return lastFetchedAt;
    }

    public void setLastFetchedAt(LocalDateTime lastFetchedAt) {
        this.lastFetchedAt = lastFetchedAt;
    }

    public int getFetchErrorCount() {
        return fetchErrorCount;
    }

    public void setFetchErrorCount(int fetchErrorCount) {
        this.fetchErrorCount = fetchErrorCount;
    }

    public String getLastErrorMessage() {
        return lastErrorMessage;
    }

    public void setLastErrorMessage(String lastErrorMessage) {
        this.lastErrorMessage = lastErrorMessage;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getFilterKeywords() {
        return filterKeywords;
    }

    public void setFilterKeywords(String filterKeywords) {
        this.filterKeywords = filterKeywords;
    }

    public ArticleOpenMode getArticleOpenMode() {
        return articleOpenMode != null ? articleOpenMode : ArticleOpenMode.AUTO;
    }

    public void setArticleOpenMode(ArticleOpenMode articleOpenMode) {
        this.articleOpenMode = articleOpenMode != null ? articleOpenMode : ArticleOpenMode.AUTO;
    }

    public Boolean getExcerptDetected() {
        return excerptDetected;
    }

    public void setExcerptDetected(Boolean excerptDetected) {
        this.excerptDetected = excerptDetected;
    }

    public int getExcerptSampleSize() {
        return excerptSampleSize;
    }

    public void setExcerptSampleSize(int excerptSampleSize) {
        this.excerptSampleSize = excerptSampleSize;
    }

    public int getExcerptCount() {
        return excerptCount;
    }

    public void setExcerptCount(int excerptCount) {
        this.excerptCount = excerptCount;
    }

    public int getExcerptMedianLength() {
        return excerptMedianLength;
    }

    public void setExcerptMedianLength(int excerptMedianLength) {
        this.excerptMedianLength = excerptMedianLength;
    }

    public Boolean getFullTextCapable() {
        return fullTextCapable;
    }

    public void setFullTextCapable(Boolean fullTextCapable) {
        this.fullTextCapable = fullTextCapable;
    }

    public LocalDateTime getFullTextCheckedAt() {
        return fullTextCheckedAt;
    }

    public void setFullTextCheckedAt(LocalDateTime fullTextCheckedAt) {
        this.fullTextCheckedAt = fullTextCheckedAt;
    }

    public List<String> getFilterKeywordList() {
        if (filterKeywords == null || filterKeywords.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String line : filterKeywords.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return List.copyOf(result);
    }

    public void setFilterKeywordList(List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            this.filterKeywords = null;
            return;
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        for (String kw : keywords) {
            if (kw != null) {
                for (String part : kw.split("\\r?\\n")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) {
                        normalized.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
                    }
                }
            }
        }
        this.filterKeywords = normalized.isEmpty() ? null : String.join("\n", normalized.values());
    }

    public boolean matchesTitleFilter(String articleTitle) {
        if (articleTitle == null || articleTitle.isBlank()) {
            return false;
        }
        List<String> keywords = getFilterKeywordList();
        if (keywords.isEmpty()) {
            return false;
        }
        String lowerTitle = articleTitle.toLowerCase(Locale.ROOT);
        for (String kw : keywords) {
            if (lowerTitle.contains(kw.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
