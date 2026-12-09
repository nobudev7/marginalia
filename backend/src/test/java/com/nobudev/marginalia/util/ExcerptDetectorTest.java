package com.nobudev.marginalia.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcerptDetectorTest {

    private static final String URL = "https://example.com/articles/1";

    private static String paras(int count, int charsEach) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append("<p>").append("あ".repeat(charsEach)).append("</p>");
        }
        return sb.toString();
    }

    @Test
    void readFullArticleAnchorIsExcerpt() {
        String content = paras(3, 300)
                + "<p><a href=\"" + URL + "\">Read full article</a></p>"
                + "<p><a href=\"" + URL + "#comments\">Comments</a></p>";
        var a = ExcerptDetector.analyze(content, "Short deck.", URL);
        assertTrue(a.readMoreAnchor());
        assertTrue(a.excerptLikely());
    }

    @Test
    void japaneseReadMoreAnchorIsExcerpt() {
        String content = paras(2, 200) + "<p><a href=\"" + URL + "\">続きを読む</a></p>";
        assertTrue(ExcerptDetector.analyze(content, null, URL).excerptLikely());
    }

    @Test
    void wordpressMoreLinkIsExcerpt() {
        String content = paras(2, 250) + "<p><a href=\"" + URL + "#more-42\" class=\"more-link\">Continue reading</a></p>";
        assertTrue(ExcerptDetector.analyze(content, null, URL).excerptLikely());
    }

    @Test
    void shortSummaryOnlyIsExcerpt() {
        String summary = "モンベルは12月8日、顧客情報のべ約439万件が漏えいしたと発表した。対象は2015年以降の会員など。";
        // Crawler fallback copies summary into content.
        var a = ExcerptDetector.analyze(summary, summary, URL);
        assertTrue(a.summaryOnly());
        assertTrue(a.excerptLikely());
    }

    @Test
    void trailingEllipsisShortBodyIsExcerpt() {
        String summary = "ロシアの治安機関に拘束されている記者の弁護側が申し立てを行いましたが、裁判所はこれを却下しました…";
        assertTrue(ExcerptDetector.analyze(summary, summary, URL).excerptLikely());
    }

    @Test
    void linkOnlyBodyIsExcerpt() {
        assertTrue(ExcerptDetector.analyze("Comments", "Comments", URL).excerptLikely());
    }

    @Test
    void summaryOnlyButStructuredFullTextIsNotExcerpt() {
        // Simon Willison style: full post carried in the summary element.
        String body = paras(4, 200);
        var a = ExcerptDetector.analyze(body, body, URL);
        assertTrue(a.summaryOnly());
        assertFalse(a.excerptLikely());
    }

    @Test
    void shortCompletePostWithContentElementIsNotExcerpt() {
        // kottke style: short but complete, content differs from summary.
        String content = paras(2, 120);
        String summary = "A short note about a thing worth linking to today.";
        assertFalse(ExcerptDetector.analyze(content, summary, URL).excerptLikely());
    }

    @Test
    void linkPostWithExternalLinkIsNotExcerpt() {
        // Daring Fireball style: short post linking elsewhere, no read-more to itself.
        String content = "<p>Interesting piece on <a href=\"https://other.example/post\">another site</a>. "
                + "あ".repeat(300) + "</p><p>" + "い".repeat(250) + "</p>";
        assertFalse(ExcerptDetector.analyze(content, "Deck text.", URL).excerptLikely());
    }

    @Test
    void longBodyIsNotExcerpt() {
        String content = paras(6, 300);
        assertFalse(ExcerptDetector.analyze(content, "Deck.", URL).excerptLikely());
    }

    @Test
    void feedClassificationUsesSeventyPercent() {
        List<ExcerptDetector.ExcerptAnalysis> sample = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            sample.add(ExcerptDetector.analyze("短い要約です。", "短い要約です。", URL));
        }
        for (int i = 0; i < 6; i++) {
            sample.add(ExcerptDetector.analyze(paras(5, 300), "Deck.", URL));
        }
        var detection = ExcerptDetector.classifyFeed(sample);
        assertEquals(Boolean.TRUE, detection.excerptDetected());
        assertEquals(20, detection.sampleSize());
        assertEquals(14, detection.excerptCount());
    }

    @Test
    void feedClassificationBelowThresholdIsFullText() {
        List<ExcerptDetector.ExcerptAnalysis> sample = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            sample.add(ExcerptDetector.analyze("短い要約です。", "短い要約です。", URL));
        }
        for (int i = 0; i < 15; i++) {
            sample.add(ExcerptDetector.analyze(paras(5, 300), "Deck.", URL));
        }
        assertEquals(Boolean.FALSE, ExcerptDetector.classifyFeed(sample).excerptDetected());
    }

    @Test
    void feedClassificationNeedsMinimumSample() {
        List<ExcerptDetector.ExcerptAnalysis> sample = List.of(
                ExcerptDetector.analyze("短い要約です。", "短い要約です。", URL),
                ExcerptDetector.analyze("短い要約です。", "短い要約です。", URL));
        assertNull(ExcerptDetector.classifyFeed(sample).excerptDetected());
    }
}
