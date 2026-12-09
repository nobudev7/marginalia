package com.nobudev.marginalia.util;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Detects whether an article body provided by a feed is an excerpt/digest
 * rather than the full text.
 *
 * <p>No single signal is reliable on its own: summary-only feeds can carry
 * full text in the summary element, short posts can be complete, and some
 * excerpts hide in the full-content element behind a "read full article"
 * link. The detector therefore combines positive excerpt signals with
 * full-text protections, and stays conservative (not an excerpt) when no
 * positive signal fires.
 */
public final class ExcerptDetector {

    private ExcerptDetector() {
    }

    public record ExcerptAnalysis(
            boolean excerptLikely,
            int textLength,
            int paragraphCount,
            boolean readMoreAnchor,
            boolean endsWithEllipsis,
            boolean summaryOnly
    ) {
    }

    public record FeedDetection(
            Boolean excerptDetected,
            int sampleSize,
            int excerptCount,
            int medianTextLength
    ) {
    }

    private static final Pattern READ_MORE_TEXT = Pattern.compile(
            "(read\\s+(full|more|the\\s+full)|continue\\s+reading|full\\s+(story|article)"
                    + "|続きを読む|全文を読む|記事の続き|もっと読む|続きはこちら)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern TRAILING_ELLIPSIS = Pattern.compile(
            "(…|\\.\\.\\.|\\[\\.\\.\\.]|\\[…])\\s*$");

    /** Minimum sample before a feed-level classification is reported. */
    public static final int MIN_FEED_SAMPLE = 3;
    public static final int FEED_SAMPLE_SIZE = 20;
    /** Share of excerpt articles at or above which a feed counts as excerpt-only. */
    static final double EXCERPT_FEED_RATIO = 0.7;

    /**
     * Bodies shorter than this may be long excerpts (opening paragraphs
     * only) even when no excerpt signal fires. Auto mode attempts
     * extraction for them; the extraction quality gate keeps the feed
     * version unless the fetched text is substantially longer.
     */
    public static final int SHORT_BODY_LIMIT = 2000;

    public static ExcerptAnalysis analyze(String content, String summary, String articleUrl) {
        String bodyHtml = firstNonBlank(content, summary);
        String bodyText = toText(bodyHtml);
        String summaryText = toText(summary);
        String contentText = toText(content);

        int textLength = bodyText.length();
        int paragraphCount = countParagraphs(bodyHtml);
        boolean readMoreAnchor = hasReadMoreAnchor(bodyHtml, articleUrl);
        boolean endsWithEllipsis = TRAILING_ELLIPSIS.matcher(bodyText).find();
        boolean summaryOnly = contentText.isEmpty()
                || (!summaryText.isEmpty() && contentText.equals(summaryText));

        boolean excerptLikely = isExcerptLikely(
                textLength, paragraphCount, readMoreAnchor, endsWithEllipsis, summaryOnly);
        return new ExcerptAnalysis(
                excerptLikely, textLength, paragraphCount, readMoreAnchor, endsWithEllipsis, summaryOnly);
    }

    static boolean isExcerptLikely(int textLength, int paragraphCount,
                                   boolean readMoreAnchor, boolean endsWithEllipsis,
                                   boolean summaryOnly) {
        // A trailing "read full article" link to the article itself is
        // near-conclusive, whatever the excerpt length.
        if (readMoreAnchor) {
            return true;
        }
        // Link-only or stub bodies carry no readable article.
        if (textLength < 120) {
            return true;
        }
        // Full-text protections: structured or long bodies count as complete
        // even when the feed put them in the summary element.
        if (paragraphCount >= 3 && textLength >= 600 && !endsWithEllipsis) {
            return false;
        }
        if (textLength >= 1500) {
            return false;
        }
        if (endsWithEllipsis && textLength < 900) {
            return true;
        }
        if (summaryOnly && textLength < 600) {
            return true;
        }
        return false;
    }

    public static FeedDetection classifyFeed(List<ExcerptAnalysis> sample) {
        if (sample == null || sample.isEmpty()) {
            return new FeedDetection(null, 0, 0, 0);
        }
        int excerptCount = (int) sample.stream().filter(ExcerptAnalysis::excerptLikely).count();
        List<Integer> lengths = new ArrayList<>();
        for (ExcerptAnalysis a : sample) {
            lengths.add(a.textLength());
        }
        lengths.sort(Integer::compareTo);
        int median = lengths.get(lengths.size() / 2);
        Boolean detected = null;
        if (sample.size() >= MIN_FEED_SAMPLE) {
            detected = (double) excerptCount / sample.size() >= EXCERPT_FEED_RATIO;
        }
        return new FeedDetection(detected, sample.size(), excerptCount, median);
    }

    /** Plain text of an HTML fragment, whitespace-normalized. */
    public static String toText(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return Jsoup.parseBodyFragment(html).body().text().trim();
    }

    static int countParagraphs(String html) {
        if (html == null || html.isBlank()) {
            return 0;
        }
        Document doc = Jsoup.parseBodyFragment(html);
        int count = 0;
        for (Element p : doc.select("p")) {
            if (p.text().trim().length() >= 25) {
                count++;
            }
        }
        if (count == 0) {
            // Plain-text bodies separated by blank lines still count.
            String text = doc.body().text();
            if (text.length() >= 25) {
                count = 1;
            }
        }
        return count;
    }

    static boolean hasReadMoreAnchor(String html, String articleUrl) {
        if (html == null || html.isBlank() || articleUrl == null || articleUrl.isBlank()) {
            return false;
        }
        Document doc = Jsoup.parseBodyFragment(html);
        String target = normalizeUrl(articleUrl);
        for (Element a : doc.select("a[href]")) {
            String href = a.attr("href").trim();
            if (href.isEmpty()) {
                continue;
            }
            String resolved = resolve(articleUrl, href);
            if (resolved == null) {
                continue;
            }
            String normalized = normalizeUrl(resolved);
            boolean sameArticle = normalized.equals(target)
                    || normalized.startsWith(target + "#")
                    || normalized.startsWith(target + "?");
            if (!sameArticle) {
                continue;
            }
            String anchorText = a.text().trim();
            if (READ_MORE_TEXT.matcher(anchorText).find()) {
                return true;
            }
            // WordPress "more" links: href ends with #more-<id>.
            if (href.contains("#more-")) {
                return true;
            }
        }
        return false;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a;
        }
        return b != null ? b : "";
    }

    private static String resolve(String base, String href) {
        try {
            return URI.create(base.trim()).resolve(href).toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static String normalizeUrl(String url) {
        String u = url.trim().toLowerCase(Locale.ROOT);
        int hash = u.indexOf('#');
        if (hash >= 0) {
            u = u.substring(0, hash);
        }
        int query = u.indexOf('?');
        if (query >= 0) {
            u = u.substring(0, query);
        }
        while (u.endsWith("/") && u.length() > 8) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }
}
