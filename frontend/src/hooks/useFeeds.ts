import { useCallback, useEffect, useState } from 'react';
import { apiFetch } from '../api/client';
import type { FeedDto, FeedRequest, UnreadCountResponse, UnreadCountsResponse } from '../types';

export function useFeeds() {
  const [feeds, setFeeds] = useState<FeedDto[]>([]);
  const [totalUnread, setTotalUnread] = useState(0);
  const [unreadByFeed, setUnreadByFeed] = useState<Record<number, number>>({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchFeedsAndCounts = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);

      // Fetch feeds and unread counts in parallel
      const [rawFeeds, countsRes] = await Promise.all([
        apiFetch<FeedDto[]>('/api/feeds'),
        apiFetch<UnreadCountsResponse | UnreadCountResponse>('/api/articles/unread-counts').catch(async () => {
          // Fallback to legacy single unread-count endpoint if unread-counts is not yet active
          return apiFetch<UnreadCountResponse>('/api/articles/unread-count');
        }),
      ]);

      let total = 0;
      const byFeedMap: Record<number, number> = {};

      if ('byFeed' in countsRes && countsRes.byFeed) {
        total = countsRes.total || 0;
        for (const [fId, cnt] of Object.entries(countsRes.byFeed)) {
          byFeedMap[Number(fId)] = cnt;
        }
      } else if ('unreadCount' in countsRes) {
        total = countsRes.unreadCount || 0;
      }

      setTotalUnread(total);
      setUnreadByFeed(byFeedMap);

      // Attach unread count to each feed object
      const enrichedFeeds = rawFeeds.map((f) => ({
        ...f,
        unreadCount: byFeedMap[f.id] || 0,
      }));

      setFeeds(enrichedFeeds);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load feeds');
    } finally {
      setLoading(false);
    }
  }, []);

  const addFeed = useCallback(async (request: FeedRequest): Promise<FeedDto> => {
    const created = await apiFetch<FeedDto>('/api/feeds', {
      method: 'POST',
      body: JSON.stringify(request),
    });

    // Proactively trigger initial crawler fetch in background so articles are parsed
    try {
      await apiFetch(`/api/feeds/${created.id}/refresh`, { method: 'POST' });
    } catch (crawlErr) {
      console.warn('Initial feed crawl background notice:', crawlErr);
    }

    // Refresh feeds and counts to reflect new articles
    await fetchFeedsAndCounts();

    // Re-read the feed so callers see post-crawl detection results
    // (excerpt classification and full-text capability probe).
    const refreshed = await apiFetch<FeedDto>(`/api/feeds/${created.id}`).catch(() => null);
    return refreshed ?? created;
  }, [fetchFeedsAndCounts]);

  const deleteFeed = useCallback(async (id: number) => {
    await apiFetch(`/api/feeds/${id}`, { method: 'DELETE' });
    setFeeds((prev) => prev.filter((f) => f.id !== id));
    setUnreadByFeed((prev) => {
      const next = { ...prev };
      delete next[id];
      return next;
    });
  }, []);

  const crawlFeed = useCallback(async (id: number) => {
    await apiFetch(`/api/feeds/${id}/refresh`, { method: 'POST' });
    await fetchFeedsAndCounts();
  }, [fetchFeedsAndCounts]);

  /**
   * Re-runs excerpt detection and probes full-text fetch capability for a
   * feed. Returns the updated feed.
   */
  const probeFeed = useCallback(async (id: number): Promise<FeedDto> => {
    const updated = await apiFetch<FeedDto>(`/api/feeds/${id}/probe-full-text`, {
      method: 'POST',
    });
    setFeeds((prev) =>
      prev.map((f) => (f.id === id ? { ...updated, unreadCount: f.unreadCount } : f))
    );
    return updated;
  }, []);

  const updateFeed = useCallback(async (id: number, request: FeedRequest): Promise<FeedDto> => {
    const updated = await apiFetch<FeedDto>(`/api/feeds/${id}`, {
      method: 'PUT',
      body: JSON.stringify(request),
    });
    await fetchFeedsAndCounts();
    return updated;
  }, [fetchFeedsAndCounts]);

  const reorderFeeds = useCallback(async (
    categoryId: number | null,
    orderedFeedIds: number[],
    categoryName: string | null = null
  ) => {
    setFeeds((prev) => {
      const orderMap = new Map(orderedFeedIds.map((id, idx) => [id, idx]));
      const updated = prev.map((f) => {
        const newOrder = orderMap.get(f.id);
        if (newOrder !== undefined) {
          return {
            ...f,
            categoryId,
            categoryName: categoryId === null ? null : (categoryName ?? f.categoryName),
            sortOrder: newOrder,
          };
        }
        return f;
      });
      return [...updated].sort(
        (a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.title.localeCompare(b.title)
      );
    });

    try {
      await apiFetch<FeedDto[]>('/api/feeds/reorder', {
        method: 'PUT',
        body: JSON.stringify({ categoryId, feedIds: orderedFeedIds }),
      });
    } catch (err) {
      console.error('Failed to reorder feeds:', err);
      await fetchFeedsAndCounts();
    }
  }, [fetchFeedsAndCounts]);

  useEffect(() => {
    fetchFeedsAndCounts();
  }, [fetchFeedsAndCounts]);

  return {
    feeds,
    totalUnread,
    unreadByFeed,
    loading,
    error,
    refreshFeeds: fetchFeedsAndCounts,
    addFeed,
    updateFeed,
    deleteFeed,
    crawlFeed,
    probeFeed,
    reorderFeeds,
  };
}
