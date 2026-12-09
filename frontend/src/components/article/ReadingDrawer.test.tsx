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
});
