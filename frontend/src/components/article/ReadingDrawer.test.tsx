import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, waitFor, cleanup } from '@testing-library/react';
import { ReadingDrawer } from './ReadingDrawer';
import type { ArticleDto } from '../../types';

vi.mock('../../api/client', () => ({
  apiFetch: vi.fn(),
}));

import { apiFetch } from '../../api/client';
const mockApiFetch = vi.mocked(apiFetch);

function makeArticle(overrides: Partial<ArticleDto> = {}): ArticleDto {
  return {
    id: 7,
    feedId: 1,
    feedTitle: 'ITmedia NEWS',
    feedIconUrl: null,
    guid: 'guid-7',
    title: '国内クラウド市場、生成AI需要で前年比18％増',
    author: null,
    content: '<p>国内のクラウドサービス市場は2026年に前年比18％増となる見通しだ…</p>',
    summary: '<p>国内のクラウドサービス市場は2026年に前年比18％増となる見通しだ…</p>',
    articleUrl: 'https://www.itmedia.co.jp/news/article/2612/09/2000003852/',
    imageUrl: null,
    publishedAt: '2026-12-08T10:00:00Z',
    isRead: true,
    isSaved: false,
    excerptLikely: true,
    resolvedOpenMode: 'FULL_TEXT',
    fullTextStatus: null,
    ...overrides,
  };
}

function renderDrawer(article: ArticleDto) {
  return render(
    <ReadingDrawer
      article={article}
      articles={[article]}
      onClose={vi.fn()}
      onToggleRead={vi.fn()}
      onToggleSave={vi.fn()}
      onSelectArticle={vi.fn()}
    />
  );
}

describe('ReadingDrawer full-text cascade', () => {
  beforeEach(() => {
    mockApiFetch.mockReset();
  });

  afterEach(() => cleanup());

  it('shows fetched full text with the source banner', async () => {
    mockApiFetch.mockResolvedValue({
      articleId: 7,
      status: 'OK',
      html: '<p>本文の第一段落です。調査会社は企業のAI導入が本格運用へ移行しつつあると分析する。</p><p>第二段落です。</p>',
      sourceUrl: 'https://www.itmedia.co.jp/news/article/2612/09/2000003852/',
      pages: 1,
      partial: false,
      fetchedAt: '2026-12-08T10:01:00Z',
    });
    renderDrawer(makeArticle());
    expect(screen.getByText(/Fetching the full text/)).toBeTruthy();
    await waitFor(() => expect(screen.getByText(/本文の第一段落です/)).toBeTruthy());
    expect(screen.getByText(/Full text fetched from/)).toBeTruthy();
    expect(mockApiFetch).toHaveBeenCalledWith('/api/articles/7/full-text');
  });

  it('falls back to the feed version with a Continue button when fetching fails', async () => {
    mockApiFetch.mockResolvedValue({
      articleId: 7,
      status: 'FAILED',
      html: null,
      sourceUrl: 'https://www.itmedia.co.jp/news/article/2612/09/2000003852/',
      pages: 1,
      partial: false,
      fetchedAt: '2026-12-08T10:01:00Z',
    });
    renderDrawer(makeArticle());
    await waitFor(() =>
      expect(screen.getByText(/Continue on itmedia\.co\.jp/)).toBeTruthy()
    );
    expect(screen.getByText(/前年比18％増となる見通しだ/)).toBeTruthy();
  });

  it('does not fetch for RSS-mode articles', () => {
    renderDrawer(makeArticle({ resolvedOpenMode: 'RSS', excerptLikely: false }));
    expect(mockApiFetch).not.toHaveBeenCalled();
    expect(screen.getByText(/前年比18％増となる見通しだ/)).toBeTruthy();
  });

  it('keeps the hero image above fetched full text', async () => {
    mockApiFetch.mockResolvedValue({
      articleId: 7,
      status: 'OK',
      html: '<p>本文の段落です。十分な長さの本文がここに入ります。</p>',
      sourceUrl: 'https://www.itmedia.co.jp/news/article/2612/09/2000003852/',
      pages: 1,
      partial: false,
      fetchedAt: '2026-12-08T10:01:00Z',
    });
    const { container } = renderDrawer(
      makeArticle({ imageUrl: 'https://image.itmedia.co.jp/news/hero.jpg' })
    );
    await waitFor(() => expect(screen.getByText(/本文の段落です/)).toBeTruthy());
    const hero = container.querySelector('img[src="https://image.itmedia.co.jp/news/hero.jpg"]');
    expect(hero).toBeTruthy();
  });

  it('does not duplicate the hero when the extracted text carries the same image', async () => {
    mockApiFetch.mockResolvedValue({
      articleId: 7,
      status: 'OK',
      html: '<figure><img src="https://image.itmedia.co.jp/news/hero.jpg" alt=""></figure><p>本文の段落です。</p>',
      sourceUrl: 'https://www.itmedia.co.jp/news/article/2612/09/2000003852/',
      pages: 1,
      partial: false,
      fetchedAt: '2026-12-08T10:01:00Z',
    });
    const { container } = renderDrawer(
      makeArticle({ imageUrl: 'https://image.itmedia.co.jp/news/hero.jpg' })
    );
    await waitFor(() => expect(screen.getByText(/本文の段落です/)).toBeTruthy());
    const images = container.querySelectorAll('img[src="https://image.itmedia.co.jp/news/hero.jpg"]');
    expect(images.length).toBe(1);
  });

  it('labels paywall teaser extractions as partial', async () => {
    mockApiFetch.mockResolvedValue({
      articleId: 7,
      status: 'OK',
      html: '<p>Teaser paragraph one with enough text to read here.</p><p>Teaser paragraph two follows.</p>',
      sourceUrl: 'https://skift.com/2026/12/08/example/',
      pages: 1,
      partial: true,
      fetchedAt: '2026-12-08T10:01:00Z',
    });
    renderDrawer(makeArticle({ articleUrl: 'https://skift.com/2026/12/08/example/' }));
    await waitFor(() => expect(screen.getByText(/Partial text fetched from/)).toBeTruthy());
    expect(screen.getByText(/behind the site's paywall/)).toBeTruthy();
  });

  it('keeps the feed version silently when extraction is not needed', async () => {
    mockApiFetch.mockResolvedValue({
      articleId: 7,
      status: 'NOT_NEEDED',
      html: null,
      sourceUrl: 'https://example.com/post',
      pages: 1,
      partial: false,
      fetchedAt: '2026-12-08T10:01:00Z',
    });
    renderDrawer(makeArticle({
      excerptLikely: false,
      articleUrl: 'https://example.com/post',
      content: '<p>Complete short post body from the feed.</p>',
      summary: '<p>Complete short post body from the feed.</p>',
    }));
    await waitFor(() => expect(mockApiFetch).toHaveBeenCalled());
    expect(screen.getByText(/Complete short post body/)).toBeTruthy();
    expect(screen.queryByText(/could not be fetched/)).toBeNull();
    expect(screen.queryByText(/Full text fetched/)).toBeNull();
  });

  it('does not show the fetching banner for non-excerpt articles', () => {
    mockApiFetch.mockReturnValue(new Promise(() => {}));
    renderDrawer(makeArticle({
      excerptLikely: false,
      content: '<p>Complete short post body from the feed.</p>',
      summary: '<p>Complete short post body from the feed.</p>',
    }));
    expect(screen.queryByText(/Fetching the full text/)).toBeNull();
    expect(screen.getByText(/Complete short post body/)).toBeTruthy();
  });
});
