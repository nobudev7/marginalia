import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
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
    ...overrides,
  };
}

function renderCard(article: ArticleDto) {
  return render(
    <ArticleCard
      article={article}
      onToggleRead={vi.fn()}
      onToggleSave={vi.fn()}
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
