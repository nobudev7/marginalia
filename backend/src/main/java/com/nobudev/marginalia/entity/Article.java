package com.nobudev.marginalia.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "articles",
    indexes = {
        @Index(name = "idx_articles_feed_pub", columnList = "feed_id, published_at DESC"),
        @Index(name = "idx_articles_feed_filtered_pub", columnList = "feed_id, is_filtered, published_at DESC"),
        @Index(name = "idx_articles_published", columnList = "published_at DESC"),
        @Index(name = "idx_articles_filtered_pub", columnList = "is_filtered, published_at DESC")
    }
)
public class Article {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "feed_id", nullable = false)
    private Feed feed;

    @Column(nullable = false, length = 255)
    private String guid;

    @Column(nullable = false, length = 512)
    private String title;

    @Column(length = 255)
    private String author;

    @Column(columnDefinition = "LONGTEXT")
    private String content;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Column(name = "article_url", nullable = false, length = 2048)
    private String articleUrl;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(name = "published_at", nullable = false)
    private LocalDateTime publishedAt;

    @Column(name = "is_filtered", nullable = false)
    private boolean filtered = false;

    /** Sanitized HTML extracted from the article page (full-text cascade). */
    @Column(name = "full_text", columnDefinition = "LONGTEXT")
    private String fullText;

    /** OK or FAILED; null when extraction was never attempted. */
    @Column(name = "full_text_status", length = 16)
    private String fullTextStatus;

    @Column(name = "full_text_fetched_at")
    private LocalDateTime fullTextFetchedAt;

    @Column(name = "full_text_pages")
    private Integer fullTextPages;

    /** True when extraction stopped at a paywall/membership wall (teaser). */
    @Column(name = "full_text_partial", nullable = false)
    private boolean fullTextPartial = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Article() {
    }

    public Article(Feed feed, String guid, String title, String author, String content, String summary, String articleUrl, String imageUrl, LocalDateTime publishedAt) {
        this.feed = feed;
        this.guid = guid;
        this.title = title;
        this.author = author;
        this.content = content;
        this.summary = summary;
        this.articleUrl = articleUrl;
        this.imageUrl = imageUrl;
        this.publishedAt = publishedAt;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Feed getFeed() {
        return feed;
    }

    public void setFeed(Feed feed) {
        this.feed = feed;
    }

    public String getGuid() {
        return guid;
    }

    public void setGuid(String guid) {
        this.guid = guid;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getArticleUrl() {
        return articleUrl;
    }

    public void setArticleUrl(String articleUrl) {
        this.articleUrl = articleUrl;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    public boolean isFiltered() {
        return filtered;
    }

    public void setFiltered(boolean filtered) {
        this.filtered = filtered;
    }

    public String getFullText() {
        return fullText;
    }

    public void setFullText(String fullText) {
        this.fullText = fullText;
    }

    public String getFullTextStatus() {
        return fullTextStatus;
    }

    public void setFullTextStatus(String fullTextStatus) {
        this.fullTextStatus = fullTextStatus;
    }

    public LocalDateTime getFullTextFetchedAt() {
        return fullTextFetchedAt;
    }

    public void setFullTextFetchedAt(LocalDateTime fullTextFetchedAt) {
        this.fullTextFetchedAt = fullTextFetchedAt;
    }

    public Integer getFullTextPages() {
        return fullTextPages;
    }

    public void setFullTextPages(Integer fullTextPages) {
        this.fullTextPages = fullTextPages;
    }

    public boolean isFullTextPartial() {
        return fullTextPartial;
    }

    public void setFullTextPartial(boolean fullTextPartial) {
        this.fullTextPartial = fullTextPartial;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
