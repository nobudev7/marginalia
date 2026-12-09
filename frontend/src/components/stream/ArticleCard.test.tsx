import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, fireEvent, cleanup } from '@testing-library/react';

afterEach(() => cleanup());
import { ArticleCard } from './ArticleCard';
import type { ArticleDto } from '../../types';

function makeArticle(overrides: Partial<ArticleDto> = {}): ArticleDto {
  return {
    id: 1,
    feedId: 1,
    feedTitle: 'MacRumors',
    feedIconUrl: null,
    guid: 'guid-1',
    title: 'Article 1',
    author: 'Author',
    content: null,
    summary: 'Summary',
    articleUrl: 'https://example.com/1',
    imageUrl: null,
    publishedAt: '2026-12-01T10:00:00Z',
    isRead: false,
    isSaved: false,
    excerptLikely: false,
    resolvedOpenMode: 'RSS',
    fullTextStatus: null,
    ...overrides,
  };
}

function renderCard(
  article: ArticleDto,
  props: { onSelectArticle?: (a: ArticleDto) => void; onPreviewArticle?: (a: ArticleDto) => void } = {}
) {
  return render(
    <ArticleCard
      article={article}
      onToggleRead={vi.fn()}
      onToggleSave={vi.fn()}
      onSelectArticle={props.onSelectArticle}
      onPreviewArticle={props.onPreviewArticle}
    />
  );
}

describe('ArticleCard Save button', () => {
  it('shows the Save label text (not hidden on mobile)', () => {
    renderCard(makeArticle({ isSaved: false }));
    const label = screen.getByText('Save');
    // The label must not carry Tailwind's `hidden` class, which hid it
    // below the sm breakpoint and left an icon-only button on phones.
    expect(label.className).not.toMatch(/\bhidden\b/);
    expect(screen.getByTitle('Save for later')).toBeTruthy();
  });

  it('shows the Saved label text when the article is saved', () => {
    renderCard(makeArticle({ isSaved: true }));
    const label = screen.getByText('Saved');
    expect(label.className).not.toMatch(/\bhidden\b/);
    expect(screen.getByTitle('Remove bookmark')).toBeTruthy();
  });
});

describe('ArticleCard excerpt cascade', () => {
  it('shows the Excerpt badge and snippet instead of reading time', () => {
    renderCard(makeArticle({
      excerptLikely: true,
      resolvedOpenMode: 'FULL_TEXT',
      summary: '<p>国内のクラウド市場は前年比18％増となる見通しだ…</p>',
    }));
    expect(screen.getByText('Excerpt')).toBeTruthy();
    expect(screen.getByText(/国内のクラウド市場は/)).toBeTruthy();
    expect(screen.queryByText(/min read/)).toBeNull();
  });

  it('shows Open site and Preview for ORIGINAL-mode articles', () => {
    const onPreview = vi.fn();
    renderCard(
      makeArticle({
        excerptLikely: true,
        resolvedOpenMode: 'ORIGINAL',
        articleUrl: 'https://www.itmedia.co.jp/news/article/1/',
        summary: '要約テキストです。',
      }),
      { onPreviewArticle: onPreview }
    );
    expect(screen.getByText('Open site')).toBeTruthy();
    expect(screen.getByText('opens itmedia.co.jp')).toBeTruthy();
    fireEvent.click(screen.getByText('Preview'));
    expect(onPreview).toHaveBeenCalledTimes(1);
  });

  it('card click selects the article (stream routes ORIGINAL to the site)', () => {
    const onSelect = vi.fn();
    renderCard(makeArticle({ resolvedOpenMode: 'ORIGINAL', excerptLikely: true }), {
      onSelectArticle: onSelect,
    });
    fireEvent.click(screen.getByText('Article 1'));
    expect(onSelect).toHaveBeenCalledTimes(1);
  });
});
