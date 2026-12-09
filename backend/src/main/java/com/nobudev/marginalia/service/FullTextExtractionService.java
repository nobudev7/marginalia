package com.nobudev.marginalia.service;

import com.nobudev.marginalia.dto.FullTextResponse;
import com.nobudev.marginalia.entity.Article;
import com.nobudev.marginalia.entity.ArticleOpenMode;
import com.nobudev.marginalia.entity.Feed;
import com.nobudev.marginalia.repository.ArticleRepository;
import com.nobudev.marginalia.repository.FeedRepository;
import com.nobudev.marginalia.util.ExcerptDetector;
import com.nobudev.marginalia.util.UrlSafetyValidator;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.Charset;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fetches article pages and extracts their main text so excerpt-only feeds
 * can be read inside Marginalia (the "C" step of the opening cascade).
 *
 * <p>Extraction is heuristic (paragraph-density container scoring in the
 * spirit of Readability), follows article pagination (rel=next, "next page"
 * links, {@code _N.html} and {@code ?page=N} patterns), and only accepts a
 * result when it is substantially longer than what the feed provided.
 * Results are cached on the article; feed-level capability is probed from
 * recent excerpt articles so the cascade can fall back to opening the
 * original site for feeds whose pages cannot be extracted (JavaScript-only
 * rendering, hard paywalls, bot blocks).
 */
@Service
public class FullTextExtractionService {

    private static final Logger log = LoggerFactory.getLogger(FullTextExtractionService.class);

    static final int MAX_PAGES = 10;
    static final int MAX_REDIRECTS = 5;
    static final int MAX_HTML_BYTES = 2 * 1024 * 1024;
    static final int MIN_EXTRACTED_CHARS = 600;
    static final int MIN_PARAGRAPH_BLOCKS = 3;
    static final long FAILED_RETRY_HOURS = 24;
    static final long PROBE_STALE_DAYS = 7;
    static final int PROBE_ARTICLES = 2;

    private static final Pattern NEGATIVE_IDENT = Pattern.compile(
            "(nav|sidebar|footer|header|related|ranking|recommend|share|social|comment|advert|promo|banner|menu|breadcrumb|pager|pagination|newsletter|signup|login|author|profile|byline)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern POSITIVE_IDENT = Pattern.compile(
            "(article|body|content|main|text|entry|post|story)", Pattern.CASE_INSENSITIVE);
    private static final Pattern NEXT_TEXT = Pattern.compile(
            "^(次のページへ|次へ|次ページ|next|»|›|→)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern COPYRIGHT_TEXT = Pattern.compile(
            "(all rights reserved|copyright|無断転載)", Pattern.CASE_INSENSITIVE);
    private static final Pattern WALL_TEXT = Pattern.compile(
            "(会員登録|ログインして続き|subscribe to continue|sign in to continue"
                    + "|this content is for subscribers|already a subscriber"
                    + "|subscribe now for (complete|full) access)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PAGE_SUFFIX = Pattern.compile("^(.*)_(\\d+)\\.html$");
    private static final Pattern PAGE_QUERY = Pattern.compile("[?&]page=(\\d+)");

    private final ArticleRepository articleRepository;
    private final FeedRepository feedRepository;
    private final RestClient fullTextRestClient;

    public FullTextExtractionService(ArticleRepository articleRepository,
                                     FeedRepository feedRepository,
                                     @Qualifier("fullTextRestClient") RestClient fullTextRestClient) {
        this.articleRepository = articleRepository;
        this.feedRepository = feedRepository;
        this.fullTextRestClient = fullTextRestClient;
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /**
     * Returns the article's extracted full text, fetching and caching it on
     * first use. A cached failure is retried after {@link #FAILED_RETRY_HOURS}.
     */
    @Transactional
    public FullTextResponse getFullText(Long articleId, Long userId) {
        Article article = articleRepository.findByIdAndFeedUserId(articleId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Article not found: " + articleId));
        return FullTextResponse.from(ensureExtracted(article));
    }

    /**
     * Extracts (or returns the cached extraction of) one article and
     * persists the outcome on the article row.
     */
    @Transactional
    public Article ensureExtracted(Article article) {
        if ("OK".equals(article.getFullTextStatus()) && article.getFullText() != null) {
            return article;
        }
        if ("NOT_NEEDED".equals(article.getFullTextStatus())) {
            return article;
        }
        if ("FAILED".equals(article.getFullTextStatus())
                && article.getFullTextFetchedAt() != null
                && article.getFullTextFetchedAt().isAfter(LocalDateTime.now().minusHours(FAILED_RETRY_HOURS))) {
            return article;
        }

        ExtractionResult result = extractArticle(article);
        article.setFullTextFetchedAt(LocalDateTime.now());
        if (result.ok()) {
            article.setFullText(result.html());
            article.setFullTextStatus("OK");
            article.setFullTextPages(result.pages());
            article.setFullTextPartial(result.partial());
        } else if (result.notNeeded()) {
            // The feed version is already substantial; extraction could
            // not beat it. Not a failure — the reader keeps the feed
            // version silently.
            article.setFullText(null);
            article.setFullTextStatus("NOT_NEEDED");
            article.setFullTextPages(result.pages());
            article.setFullTextPartial(false);
        } else {
            article.setFullText(null);
            article.setFullTextStatus("FAILED");
            article.setFullTextPages(result.pages());
            article.setFullTextPartial(false);
            log.debug("Full-text extraction failed for article {} ({}): {}",
                    article.getId(), article.getArticleUrl(), result.reason());
        }
        return articleRepository.save(article);
    }

    /**
     * Recomputes the feed's excerpt-detection stats from its most recent
     * articles and probes full-text capability when the feed looks
     * excerpt-only and the previous probe is missing or stale.
     * Called after each crawl.
     */
    @Transactional
    public void refreshFeedDetection(Feed feed) {
        List<Article> recent = articleRepository
                .findByFeedIdAndFilteredFalseOrderByPublishedAtDesc(
                        feed.getId(), PageRequest.of(0, ExcerptDetector.FEED_SAMPLE_SIZE));
        List<ExcerptDetector.ExcerptAnalysis> sample = new ArrayList<>();
        for (Article a : recent) {
            sample.add(ExcerptDetector.analyze(a.getContent(), a.getSummary(), a.getArticleUrl()));
        }
        ExcerptDetector.FeedDetection detection = ExcerptDetector.classifyFeed(sample);
        feed.setExcerptDetected(detection.excerptDetected());
        feed.setExcerptSampleSize(detection.sampleSize());
        feed.setExcerptCount(detection.excerptCount());
        feed.setExcerptMedianLength(detection.medianTextLength());
        feedRepository.save(feed);

        boolean wantsFullText = feed.getArticleOpenMode() == ArticleOpenMode.AUTO
                || feed.getArticleOpenMode() == ArticleOpenMode.FULL_TEXT;
        boolean probeStale = feed.getFullTextCheckedAt() == null
                || feed.getFullTextCheckedAt().isBefore(LocalDateTime.now().minusDays(PROBE_STALE_DAYS));
        // Probe excerpt feeds, and also feeds whose typical body is short
        // enough that articles may be long excerpts: Auto attempts
        // extraction for those, and the capability flag keeps it from
        // retrying sites that block fetching.
        boolean probeWorthwhile = Boolean.TRUE.equals(detection.excerptDetected())
                || (detection.sampleSize() >= ExcerptDetector.MIN_FEED_SAMPLE
                        && detection.medianTextLength() < ExcerptDetector.SHORT_BODY_LIMIT);
        if (wantsFullText && probeWorthwhile && probeStale) {
            probeFeed(feed, recent);
        }
    }

    /**
     * Manual probe entry point: refreshes detection stats, then forces a
     * capability probe regardless of staleness.
     */
    @Transactional
    public Feed probeFeedById(Long feedId) {
        Feed feed = feedRepository.findById(feedId)
                .orElseThrow(() -> new IllegalArgumentException("Feed not found: " + feedId));
        List<Article> recent = articleRepository
                .findByFeedIdAndFilteredFalseOrderByPublishedAtDesc(
                        feed.getId(), PageRequest.of(0, ExcerptDetector.FEED_SAMPLE_SIZE));
        List<ExcerptDetector.ExcerptAnalysis> sample = new ArrayList<>();
        for (Article a : recent) {
            sample.add(ExcerptDetector.analyze(a.getContent(), a.getSummary(), a.getArticleUrl()));
        }
        ExcerptDetector.FeedDetection detection = ExcerptDetector.classifyFeed(sample);
        feed.setExcerptDetected(detection.excerptDetected());
        feed.setExcerptSampleSize(detection.sampleSize());
        feed.setExcerptCount(detection.excerptCount());
        feed.setExcerptMedianLength(detection.medianTextLength());
        feedRepository.save(feed);
        return probeFeed(feed, recent);
    }

    /**
     * Probes whether full-text extraction works for this feed by attempting
     * it on recent excerpt articles. Persists the capability flag.
     */
    @Transactional
    public Feed probeFeed(Feed feed) {
        List<Article> recent = articleRepository
                .findByFeedIdAndFilteredFalseOrderByPublishedAtDesc(
                        feed.getId(), PageRequest.of(0, ExcerptDetector.FEED_SAMPLE_SIZE));
        return probeFeed(feed, recent);
    }

    private Feed probeFeed(Feed feed, List<Article> recent) {
        // Prefer excerpt-like candidates; fall back to the shortest bodies,
        // which may be long excerpts the detector did not flag.
        List<Article> candidates = new ArrayList<>();
        for (Article a : recent) {
            if (ExcerptDetector.analyze(a.getContent(), a.getSummary(), a.getArticleUrl()).excerptLikely()) {
                candidates.add(a);
            }
            if (candidates.size() >= PROBE_ARTICLES) {
                break;
            }
        }
        if (candidates.isEmpty()) {
            recent.stream()
                    .filter(a -> ExcerptDetector.analyze(
                            a.getContent(), a.getSummary(), a.getArticleUrl()).textLength()
                            < ExcerptDetector.SHORT_BODY_LIMIT)
                    .sorted(java.util.Comparator.comparingInt(a -> ExcerptDetector.analyze(
                            a.getContent(), a.getSummary(), a.getArticleUrl()).textLength()))
                    .limit(PROBE_ARTICLES)
                    .forEach(candidates::add);
        }
        feed.setFullTextCheckedAt(LocalDateTime.now());
        if (candidates.isEmpty()) {
            // Nothing excerpt-like or short to test against; capability
            // stays unknown.
            return feedRepository.save(feed);
        }
        boolean capable = false;
        boolean sawFailure = false;
        for (Article candidate : candidates) {
            // Force a fresh attempt during probing.
            candidate.setFullTextStatus(null);
            candidate.setFullTextFetchedAt(null);
            candidate.setFullTextPartial(false);
            Article result = ensureExtracted(candidate);
            if ("OK".equals(result.getFullTextStatus())) {
                capable = true;
                break;
            }
            if ("FAILED".equals(result.getFullTextStatus())) {
                sawFailure = true;
            }
            // NOT_NEEDED means fetching worked but the feed version was
            // already substantial; it proves neither capability nor its
            // absence, so it does not settle the flag.
        }
        if (capable || sawFailure) {
            feed.setFullTextCapable(capable);
        }
        log.info("Full-text probe for feed '{}': capable={}", feed.getTitle(), feed.getFullTextCapable());
        return feedRepository.save(feed);
    }

    // ------------------------------------------------------------------
    // Extraction
    // ------------------------------------------------------------------

    record ExtractionResult(boolean ok, String html, int textLength, int pages, boolean partial,
                            boolean notNeeded, String reason) {
        static ExtractionResult fail(String reason, int pages) {
            return new ExtractionResult(false, null, 0, pages, false, false, reason);
        }

        static ExtractionResult fail(String reason, int pages, boolean notNeeded) {
            return new ExtractionResult(false, null, 0, pages, false, notNeeded, reason);
        }
    }

    record Block(String tag, Element element, String text) {
    }

    ExtractionResult extractArticle(Article article) {
        ExcerptDetector.ExcerptAnalysis analysis = ExcerptDetector.analyze(
                article.getContent(), article.getSummary(), article.getArticleUrl());
        int rssLength = analysis.textLength();
        // When the feed body is already substantial and not excerpt-like,
        // a failed or non-improving extraction is not a failure for the
        // reader: the feed version stands on its own (NOT_NEEDED).
        boolean rssSufficient = !analysis.excerptLikely() && rssLength >= MIN_EXTRACTED_CHARS;
        List<Block> allBlocks = new ArrayList<>();
        Set<String> seenTexts = new HashSet<>();
        Set<String> visited = new LinkedHashSet<>();
        String currentUrl = article.getArticleUrl();
        int pages = 0;
        boolean wallSeen = false;

        while (currentUrl != null && pages < MAX_PAGES && visited.add(currentUrl)) {
            FetchOutcome outcome = fetchHtml(currentUrl);
            if (outcome == null) {
                if (pages == 0) {
                    return ExtractionResult.fail("fetch failed", 0, rssSufficient);
                }
                break;
            }
            Document doc = parseHtml(outcome);
            if (doc == null) {
                if (pages == 0) {
                    return ExtractionResult.fail("unparseable HTML", 0, rssSufficient);
                }
                break;
            }
            List<Block> pageBlocks = extractBlocks(doc);
            List<Block> newBlocks = new ArrayList<>();
            for (Block b : pageBlocks) {
                String key = b.text().isEmpty() ? b.element().outerHtml() : b.text();
                if (seenTexts.add(key)) {
                    newBlocks.add(b);
                }
            }
            if (pages > 0 && newBlocks.isEmpty()) {
                break;
            }
            allBlocks.addAll(newBlocks);
            pages++;
            if (WALL_TEXT.matcher(doc.body().text()).find() || hasPaywallElement(doc)) {
                wallSeen = true;
            }
            currentUrl = nextPageUrl(doc, outcome.finalUrl());
        }

        int textLength = allBlocks.stream().mapToInt(b -> b.text().length()).sum();
        long paragraphBlocks = allBlocks.stream().filter(b -> "p".equals(b.tag())).count();
        boolean substantialGain = textLength >= rssLength * 1.8 || textLength >= rssLength + 400;
        if (textLength < MIN_EXTRACTED_CHARS || paragraphBlocks < MIN_PARAGRAPH_BLOCKS || !substantialGain) {
            String reason = wallSeen ? "membership/paywall wall"
                    : "extracted " + textLength + " chars vs feed " + rssLength;
            return ExtractionResult.fail(reason, pages, rssSufficient);
        }
        // A wall does not fail the extraction when the teaser still beats
        // the feed version substantially; it marks the result partial so
        // the reader can say the article continues behind the wall.
        return new ExtractionResult(true, renderHtml(allBlocks), textLength, pages, wallSeen, false, null);
    }

    /** True when any element's id/class marks it as a paywall widget. */
    private static boolean hasPaywallElement(Document doc) {
        for (Element el : doc.getAllElements()) {
            if (identOf(el).toLowerCase().contains("paywall")) {
                return true;
            }
        }
        return false;
    }

    /** Extracts cleaned article blocks from one parsed page. */
    List<Block> extractBlocks(Document doc) {
        doc.select("script, style, noscript, iframe, form, button, svg").remove();

        Element best = null;
        double bestScore = 0;
        Set<Element> seen = new HashSet<>();
        for (Element p : doc.select("p")) {
            if (p.text().trim().length() < 25) {
                continue;
            }
            Element node = p.parent();
            for (int depth = 0; depth < 4 && node != null
                    && !"body".equals(node.tagName()) && !"html".equals(node.tagName()); depth++) {
                if (seen.add(node)) {
                    double score = scoreContainer(node);
                    if (score > bestScore) {
                        bestScore = score;
                        best = node;
                    }
                }
                node = node.parent();
            }
        }
        if (best == null) {
            return List.of();
        }

        List<Block> blocks = new ArrayList<>();
        for (Element el : best.select("p, h2, h3, h4, li, blockquote, pre, figure")) {
            String text = el.text().trim();
            boolean hasImage = el.selectFirst("img") != null;
            if (text.isEmpty() && !hasImage) {
                continue;
            }
            if ("p".equals(el.tagName()) && text.length() < 25 && !hasImage) {
                continue;
            }
            if (hasNegativeAncestor(el, best)) {
                continue;
            }
            if (COPYRIGHT_TEXT.matcher(text).find()) {
                continue;
            }
            // Link lists (tag clouds, ranking links) are not article text.
            if (("p".equals(el.tagName()) || "li".equals(el.tagName())) && !hasImage
                    && linkDensity(el, text) >= 0.6) {
                continue;
            }
            // Avoid duplicating a parent block's text through nested matches.
            if (!blocks.isEmpty() && blocks.get(blocks.size() - 1).text().equals(text)) {
                continue;
            }
            blocks.add(new Block(el.tagName(), el, text));
        }
        // Everything from a paywall/membership wall onward is pricing,
        // promos, and tag lists, not article text.
        truncateAtWall(best, blocks);
        // Trim to first/last substantial paragraph.
        while (!blocks.isEmpty() && !isSubstantial(blocks.get(0))) {
            blocks.remove(0);
        }
        while (!blocks.isEmpty() && !isSubstantial(blocks.get(blocks.size() - 1))) {
            blocks.remove(blocks.size() - 1);
        }
        return blocks;
    }

    private static double linkDensity(Element el, String text) {
        if (text.isEmpty()) {
            return 0;
        }
        int linkLength = 0;
        for (Element a : el.select("a")) {
            linkLength += a.text().trim().length();
        }
        return (double) linkLength / text.length();
    }

    /**
     * Drops blocks at and after the first paywall/membership wall inside
     * the container. A wall only counts when at least two substantial
     * paragraphs precede it and it does not wrap the article body itself
     * (some paywall systems mark the gated content wrapper, e.g. Poool's
     * {@code is-paywall} content div, which must not truncate its own
     * teaser paragraphs).
     */
    private static void truncateAtWall(Element best, List<Block> blocks) {
        List<Block> substantial = blocks.stream()
                .filter(FullTextExtractionService::isSubstantial)
                .toList();
        if (substantial.size() < 2) {
            return;
        }
        Map<Element, Integer> order = new IdentityHashMap<>();
        List<Element> all = best.getAllElements();
        for (int i = 0; i < all.size(); i++) {
            order.put(all.get(i), i);
        }
        Element firstSubstantial = substantial.get(0).element();
        int secondSubstantialIdx = order.getOrDefault(substantial.get(1).element(), -1);
        Element wall = null;
        for (Element el : all) {
            if (el == best || order.getOrDefault(el, -1) <= secondSubstantialIdx) {
                continue;
            }
            boolean paywallIdent = identOf(el).toLowerCase().contains("paywall");
            boolean wallText = WALL_TEXT.matcher(el.ownText()).find();
            if (!paywallIdent && !wallText) {
                continue;
            }
            if (firstSubstantial.parents().contains(el)) {
                continue;
            }
            wall = el;
            break;
        }
        if (wall == null) {
            return;
        }
        int wallIdx = order.get(wall);
        blocks.removeIf(b -> order.getOrDefault(b.element(), -1) >= wallIdx);
    }

    private static boolean isSubstantial(Block b) {
        return "p".equals(b.tag()) && b.text().length() >= 40;
    }

    private double scoreContainer(Element el) {
        int textLength = 0;
        int paragraphCount = 0;
        for (Element p : el.select("p")) {
            int len = p.text().trim().length();
            if (len >= 25) {
                textLength += len;
                paragraphCount++;
            }
        }
        if (paragraphCount == 0 || textLength == 0) {
            return 0;
        }
        int linkLength = 0;
        for (Element a : el.select("a")) {
            linkLength += a.text().trim().length();
        }
        double density = (double) linkLength / Math.max(1, textLength + linkLength);
        double score = textLength * (1 - density);
        String ident = identOf(el);
        if (POSITIVE_IDENT.matcher(ident).find()) {
            score *= 1.4;
        }
        if (NEGATIVE_IDENT.matcher(ident).find()) {
            score *= 0.3;
        }
        if ("article".equals(el.tagName()) || "main".equals(el.tagName())) {
            score *= 1.3;
        }
        return score;
    }

    private boolean hasNegativeAncestor(Element el, Element boundary) {
        Element node = el.parent();
        for (int depth = 0; depth < 5 && node != null && node != boundary; depth++) {
            if (NEGATIVE_IDENT.matcher(identOf(node)).find()) {
                return true;
            }
            node = node.parent();
        }
        return false;
    }

    private static String identOf(Element el) {
        return (el.id() + " " + el.className()).trim();
    }

    /** Renders extracted blocks as sanitized HTML with absolute URLs. */
    String renderHtml(List<Block> blocks) {
        Safelist safelist = Safelist.relaxed()
                .addTags("figure", "figcaption")
                .addAttributes("img", "src", "alt")
                .addAttributes("a", "href")
                .addProtocols("img", "src", "http", "https")
                .addProtocols("a", "href", "http", "https");
        Cleaner cleaner = new Cleaner(safelist);
        StringBuilder html = new StringBuilder();
        Set<Element> emitted = new HashSet<>();
        for (Block block : blocks) {
            Element el = block.element();
            // Skip nested duplicates (e.g. li inside a kept blockquote).
            boolean nested = false;
            for (Element parent : el.parents()) {
                if (emitted.contains(parent)) {
                    nested = true;
                    break;
                }
            }
            if (nested) {
                continue;
            }
            emitted.add(el);
            Element clone = el.clone();
            absolutizeUrls(clone);
            Document fragment = Jsoup.parseBodyFragment(clone.outerHtml());
            Document cleaned = cleaner.clean(fragment);
            String out = cleaned.body().html().trim();
            if (!out.isEmpty()) {
                html.append(out).append('\n');
            }
        }
        return html.toString().trim();
    }

    private void absolutizeUrls(Element root) {
        for (Element a : root.select("a[href]")) {
            String abs = a.absUrl("href");
            if (!abs.isEmpty()) {
                a.attr("href", abs);
            }
        }
        for (Element img : root.select("img")) {
            String src = img.attr("src");
            if (src.isBlank()) {
                src = img.attr("data-src");
            }
            if (src.isBlank()) {
                src = img.attr("data-lazy-src");
            }
            if (!src.isBlank()) {
                img.attr("src", img.absUrl("src").isEmpty() ? src : img.absUrl("src"));
                if (img.attr("src").startsWith("data:")) {
                    img.remove();
                }
            } else {
                img.remove();
            }
        }
    }

    // ------------------------------------------------------------------
    // Pagination
    // ------------------------------------------------------------------

    String nextPageUrl(Document doc, String currentUrl) {
        Element relNext = doc.selectFirst("link[rel=next][href]");
        if (relNext != null) {
            String resolved = resolve(currentUrl, relNext.attr("href"));
            if (resolved != null && sameHost(currentUrl, resolved)) {
                return resolved;
            }
        }
        String bestSuffixUrl = null;
        int bestSuffixPage = Integer.MAX_VALUE;
        int currentSuffixPage = suffixPageOf(currentUrl);
        String bestQueryUrl = null;
        int currentQueryPage = queryPageOf(currentUrl);

        for (Element a : doc.select("a[href]")) {
            String resolved = resolve(currentUrl, a.attr("href"));
            if (resolved == null || !sameHost(currentUrl, resolved) || resolved.equals(currentUrl)) {
                continue;
            }
            if (NEXT_TEXT.matcher(a.text().trim()).matches()) {
                return resolved;
            }
            int suffixPage = suffixPageOf(resolved);
            if (suffixPage > currentSuffixPage && suffixPage < bestSuffixPage
                    && sameArticleBase(currentUrl, resolved)) {
                bestSuffixPage = suffixPage;
                bestSuffixUrl = resolved;
            }
            int queryPage = queryPageOf(resolved);
            if (queryPage == currentQueryPage + 1 && samePath(currentUrl, resolved)) {
                bestQueryUrl = resolved;
            }
        }
        if (bestSuffixUrl != null) {
            return bestSuffixUrl;
        }
        return bestQueryUrl;
    }

    private int suffixPageOf(String url) {
        String path = URI.create(url).getPath();
        Matcher m = PAGE_SUFFIX.matcher(path);
        return m.matches() ? Integer.parseInt(m.group(2)) : 1;
    }

    private boolean sameArticleBase(String a, String b) {
        return articleBase(a).equals(articleBase(b));
    }

    private String articleBase(String url) {
        String path = URI.create(url).getPath();
        Matcher m = PAGE_SUFFIX.matcher(path);
        if (m.matches()) {
            return m.group(1);
        }
        return path.endsWith(".html") ? path.substring(0, path.length() - 5) : path;
    }

    private int queryPageOf(String url) {
        String query = URI.create(url).getRawQuery();
        if (query == null) {
            return 1;
        }
        Matcher m = PAGE_QUERY.matcher("?" + query);
        return m.find() ? Integer.parseInt(m.group(1)) : 1;
    }

    private boolean samePath(String a, String b) {
        return URI.create(a).getPath().equals(URI.create(b).getPath());
    }

    private boolean sameHost(String a, String b) {
        String ha = URI.create(a).getHost();
        String hb = URI.create(b).getHost();
        return ha != null && ha.equalsIgnoreCase(hb);
    }

    private String resolve(String base, String href) {
        try {
            return URI.create(base.trim()).resolve(href.trim()).toString();
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Fetching (SSRF-validated, manual redirects, bounded body)
    // ------------------------------------------------------------------

    record FetchOutcome(byte[] body, String finalUrl, Charset charset) {
    }

    FetchOutcome fetchHtml(String url) {
        String currentUrl = url;
        try {
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                UrlSafetyValidator.validate(currentUrl);
                final String requestUrl = currentUrl;
                record RawResponse(int status, String location, byte[] body, Charset charset) {
                }
                RawResponse raw = fullTextRestClient.get().uri(currentUrl).exchange((request, response) -> {
                    HttpStatusCode status = response.getStatusCode();
                    HttpHeaders headers = response.getHeaders();
                    if (isRedirect(status.value())) {
                        return new RawResponse(status.value(), headers.getFirst("Location"), null, null);
                    }
                    if (!status.is2xxSuccessful()) {
                        return new RawResponse(status.value(), null, null, null);
                    }
                    MediaType contentType = null;
                    try {
                        contentType = headers.getContentType();
                    } catch (Exception ignored) {
                        // Malformed Content-Type: fall through and try to parse.
                    }
                    if (contentType != null) {
                        String type = (contentType.getType() + "/" + contentType.getSubtype())
                                .toLowerCase(Locale.ROOT);
                        if (!type.contains("html") && !type.contains("xml")) {
                            return new RawResponse(415, null, null, null);
                        }
                    }
                    byte[] body = response.getBody().readNBytes(MAX_HTML_BYTES);
                    Charset charset = contentType != null ? contentType.getCharset() : null;
                    return new RawResponse(status.value(), null, body, charset);
                });

                if (isRedirect(raw.status())) {
                    if (raw.location() == null || raw.location().isBlank() || hop == MAX_REDIRECTS) {
                        return null;
                    }
                    currentUrl = URI.create(requestUrl).resolve(raw.location().trim()).toString();
                    continue;
                }
                if (raw.body() == null || raw.body().length == 0) {
                    return null;
                }
                return new FetchOutcome(raw.body(), requestUrl, raw.charset());
            }
        } catch (Exception e) {
            log.debug("Full-text fetch failed for {}: {}", url, e.getMessage());
        }
        return null;
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private Document parseHtml(FetchOutcome outcome) {
        try {
            String charsetName = outcome.charset() != null ? outcome.charset().name() : null;
            return Jsoup.parse(new ByteArrayInputStream(outcome.body()), charsetName, outcome.finalUrl());
        } catch (Exception e) {
            log.debug("Could not parse HTML from {}: {}", outcome.finalUrl(), e.getMessage());
            return null;
        }
    }
}
