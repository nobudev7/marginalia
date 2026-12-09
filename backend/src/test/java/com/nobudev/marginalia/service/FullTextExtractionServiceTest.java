package com.nobudev.marginalia.service;

import com.nobudev.marginalia.entity.Article;
import com.nobudev.marginalia.repository.ArticleRepository;
import com.nobudev.marginalia.repository.FeedRepository;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class FullTextExtractionServiceTest {

    private static String paras(String marker, int count, int charsEach) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append("<p>").append(marker).append(i).append(" ").append("あ".repeat(charsEach)).append("</p>");
        }
        return sb.toString();
    }

    private static String page(String bodyInner) {
        return "<html><head><title>t</title></head><body>"
                + "<header><nav><p>Navigation text that is long enough to matter here ok</p></nav></header>"
                + bodyInner
                + "<footer><p>Copyright 2026 Example. All rights reserved.</p></footer>"
                + "</body></html>";
    }

    private FullTextExtractionService serviceWithPages(Map<String, String> pages) {
        return serviceWithPages(pages, StandardCharsets.UTF_8);
    }

    private FullTextExtractionService serviceWithPages(Map<String, String> pages, Charset charset) {
        return new FullTextExtractionService(
                mock(ArticleRepository.class), mock(FeedRepository.class), null) {
            @Override
            FetchOutcome fetchHtml(String url) {
                String html = pages.get(url);
                if (html == null) {
                    return null;
                }
                return new FetchOutcome(html.getBytes(charset), url, charset);
            }
        };
    }

    private Article article(String url, String rssBody) {
        Article a = new Article();
        a.setArticleUrl(url);
        a.setContent(rssBody);
        a.setSummary(rssBody);
        return a;
    }

    @Test
    void extractsMainContainerAndSkipsRankingNoise() {
        String html = page("<main><div class=\"l-block__main\">"
                + paras("本文", 7, 110)
                + "</div><div class=\"c-ranking-link-text__content\">"
                + paras("ランキング", 5, 60)
                + "</div></main>");
        Document doc = Jsoup.parse(html, "https://example.com/a");
        var service = serviceWithPages(Map.of());
        List<FullTextExtractionService.Block> blocks = service.extractBlocks(doc);
        assertEquals(7, blocks.size());
        assertTrue(blocks.get(0).text().startsWith("本文0"));
        assertTrue(blocks.stream().noneMatch(b -> b.text().contains("ランキング")));
    }

    @Test
    void mergesMultiPageArticle() {
        String base = "https://example.com/business/articles/news039";
        Map<String, String> pages = new HashMap<>();
        pages.put(base + ".html", page("<div id=\"cmsBody\">" + paras("一頁", 5, 200)
                + "<div class=\"pager\"><a href=\"" + base + "_2.html\">次のページへ</a></div></div>"));
        pages.put(base + "_2.html", page("<div id=\"cmsBody\">" + paras("二頁", 5, 200)
                + "<div class=\"pager\"><a href=\"" + base + "_3.html\">次のページへ</a></div></div>"));
        pages.put(base + "_3.html", page("<div id=\"cmsBody\">" + paras("三頁", 5, 200) + "</div>"));

        var service = serviceWithPages(pages);
        var result = service.extractArticle(article(base + ".html", "短い要約テキストです。"));
        assertTrue(result.ok(), () -> "expected OK, got: " + result.reason());
        assertEquals(3, result.pages());
        assertTrue(result.html().contains("一頁0"));
        assertTrue(result.html().contains("二頁0"));
        assertTrue(result.html().contains("三頁0"));
    }

    @Test
    void nextPageBySuffixPatternWithoutNextText() {
        String base = "https://example.com/a/news001";
        Map<String, String> pages = new HashMap<>();
        pages.put(base + ".html", page("<article>" + paras("前半", 4, 200)
                + "<div><a href=\"" + base + "_2.html\">2</a></div></article>"));
        pages.put(base + "_2.html", page("<article>" + paras("後半", 4, 200) + "</article>"));

        var service = serviceWithPages(pages);
        var result = service.extractArticle(article(base + ".html", "要約。"));
        assertTrue(result.ok(), () -> "expected OK, got: " + result.reason());
        assertEquals(2, result.pages());
    }

    @Test
    void jsRenderedPageFailsGate() {
        String html = page("<div id=\"app\"><p>番組や記事を見るには「ご利用にあたって」をご確認ください。</p></div>");
        var service = serviceWithPages(Map.of("https://example.com/js", html));
        var result = service.extractArticle(article("https://example.com/js", "要約テキストです。"));
        assertFalse(result.ok());
    }

    @Test
    void paywallTeaserWithoutGainFailsGate() {
        String teaser = "あ".repeat(650);
        String html = page("<article><p>" + teaser + "</p>"
                + "<p>続きを読むには会員登録が必要です。Subscribe to continue reading this article.</p></article>");
        var service = serviceWithPages(Map.of("https://example.com/pay", html));
        var result = service.extractArticle(article("https://example.com/pay", "あ".repeat(600)));
        assertFalse(result.ok());
    }

    @Test
    void paywallTeaserWithGainIsPartialAndClean() {
        // Skift-style page: teaser paragraphs inside a paywall-marked
        // content wrapper, then the paywall widget (pricing, subscribe),
        // a promo paragraph, and a link-dense tags paragraph.
        String html = page("<article class=\"c-article\">"
                + "<div class=\"poool-content is-paywall\">" + paras("本文", 4, 200) + "</div>"
                + "<div class=\"poool-paywall\">"
                + "<h3>BILLED ANNUALLY</h3><h3>BILLED MONTHLY</h3>"
                + "<p>Subscribe now for complete access to trusted coverage of the travel industry.</p>"
                + "<p>Already a subscriber? Login</p>"
                + "</div>"
                + "<div class=\"wp-block-group\"><p>See more essential travel news in your search results.</p></div>"
                + "<p>Tags: <a href=\"/tag/a\">alpha</a>, <a href=\"/tag/b\">beta</a>, "
                + "<a href=\"/tag/c\">gamma</a>, <a href=\"/tag/d\">delta</a></p>"
                + "</article>");
        var service = serviceWithPages(Map.of("https://example.com/skift", html));
        var result = service.extractArticle(article("https://example.com/skift", "あ".repeat(120)));
        assertTrue(result.ok(), () -> "expected OK, got: " + result.reason());
        assertTrue(result.partial());
        assertTrue(result.html().contains("本文0"));
        assertTrue(result.html().contains("本文3"));
        assertFalse(result.html().contains("BILLED"));
        assertFalse(result.html().contains("Subscribe now"));
        assertFalse(result.html().contains("See more essential"));
        assertFalse(result.html().contains("Tags:"));
    }

    @Test
    void linkDenseParagraphIsDropped() {
        String html = page("<article>" + paras("本文", 3, 150)
                + "<p>Tags: <a href=\"/tag/a\">alpha</a>, <a href=\"/tag/b\">beta</a>, "
                + "<a href=\"/tag/c\">gamma</a>, <a href=\"/tag/d\">delta</a>, "
                + "<a href=\"/tag/e\">epsilon</a></p></article>");
        Document doc = Jsoup.parse(html, "https://example.com/a");
        var service = serviceWithPages(Map.of());
        List<FullTextExtractionService.Block> blocks = service.extractBlocks(doc);
        assertEquals(3, blocks.size());
        assertTrue(blocks.stream().noneMatch(b -> b.text().contains("Tags:")));
    }

    @Test
    void completeShortPostIsNotNeeded() {
        // RSS already carries the whole post (3 paragraphs, ~900 chars);
        // the page has nothing more, so extraction must not replace it
        // and must not report a failure.
        String rss = paras("本文", 3, 300);
        String html = page("<article>" + paras("本文", 3, 300) + "</article>");
        var service = serviceWithPages(Map.of("https://example.com/post", html));
        var result = service.extractArticle(article("https://example.com/post", rss));
        assertFalse(result.ok());
        assertTrue(result.notNeeded());
    }

    @Test
    void longExcerptBeatsFeedVersion() {
        // Feed gives the first ~900 chars without an excerpt signal; the
        // page carries the full 2,400-char article.
        String rss = paras("本文", 3, 300);
        String html = page("<article>" + paras("本文", 8, 300) + "</article>");
        var service = serviceWithPages(Map.of("https://example.com/long", html));
        var result = service.extractArticle(article("https://example.com/long", rss));
        assertTrue(result.ok(), () -> "expected OK, got: " + result.reason());
        assertTrue(result.html().contains("本文7"));
    }

    @Test
    void excerptGateFailureIsNotNotNeeded() {
        var service = serviceWithPages(Map.of());
        var result = service.extractArticle(article("https://example.com/missing", "要約だけです。"));
        assertFalse(result.ok());
        assertFalse(result.notNeeded());
    }

    @Test
    void shiftJisPageExtractsJapanese() {
        Charset sjis = Charset.forName("Shift_JIS");
        String html = page("<div id=\"cmsBody\">" + paras("日本語本文", 5, 200) + "</div>");
        var service = serviceWithPages(Map.of("https://example.com/sjis", html), sjis);
        var result = service.extractArticle(article("https://example.com/sjis", "要約。"));
        assertTrue(result.ok(), () -> "expected OK, got: " + result.reason());
        assertTrue(result.html().contains("日本語本文0"));
    }

    @Test
    void renderHtmlSanitizesAndAbsolutizes() {
        String html = page("<article>"
                + "<p>" + "あ".repeat(120) + " <script>alert(1)</script><a href=\"/rel\" onclick=\"x()\">link</a></p>"
                + "<p>" + "い".repeat(120) + "</p>"
                + "<p><img src=\"/img/photo.jpg\" alt=\"photo\"></p>"
                + "<p>" + "う".repeat(120) + "</p>"
                + "</article>");
        Document doc = Jsoup.parse(html, "https://example.com/news/a");
        var service = serviceWithPages(Map.of());
        List<FullTextExtractionService.Block> blocks = service.extractBlocks(doc);
        String out = service.renderHtml(blocks);
        assertFalse(out.contains("<script"));
        assertFalse(out.contains("onclick"));
        assertTrue(out.contains("https://example.com/rel"));
        assertTrue(out.contains("https://example.com/img/photo.jpg"));
    }

    @Test
    void fetchFailureIsReported() {
        var service = serviceWithPages(Map.of());
        var result = service.extractArticle(article("https://example.com/missing", "要約。"));
        assertFalse(result.ok());
        assertEquals(0, result.pages());
    }
}
