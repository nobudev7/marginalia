import type { ArticleOpenMode, FeedDto } from '../types';

export const OPEN_MODE_OPTIONS: { value: ArticleOpenMode; label: string; hint: string }[] = [
  { value: 'AUTO', label: 'Auto', hint: 'Full text when fetching works, site when it does not, reader otherwise' },
  { value: 'FULL_TEXT', label: 'Full text', hint: 'Fetch the article into the Marginalia reader' },
  { value: 'ORIGINAL', label: 'Original site', hint: 'Card tap opens the publisher site' },
  { value: 'RSS_READER', label: 'RSS reader', hint: 'Show what the feed provides' },
];

/** Human-readable detection summary for a feed, shown in feed settings. */
export function describeFeedDetection(feed: FeedDto): string {
  if (feed.excerptDetected === null || feed.excerptDetected === undefined) {
    return 'Not enough articles yet to classify this feed. Auto will decide as articles arrive.';
  }
  if (!feed.excerptDetected) {
    const base = `Detected: full-text feed (${feed.excerptCount} of ${feed.excerptSampleSize} recent articles look like excerpts).`;
    if (feed.fullTextCapable === true) {
      return `${base} Auto keeps articles in the reader, and fetches the full text for short articles when the site provides more.`;
    }
    if (feed.fullTextCapable === false) {
      return `${base} Full-text fetch does not work on this site, so Auto keeps the feed version in the reader.`;
    }
    return `${base} Auto keeps articles in the reader.`;
  }
  const base = `Detected: excerpt feed — ${feed.excerptCount} of ${feed.excerptSampleSize} recent articles are summaries (median ${feed.excerptMedianLength} characters).`;
  if (feed.fullTextCapable === true) {
    return `${base} Full-text fetch works on this site, so Auto shows the full article in Marginalia.`;
  }
  if (feed.fullTextCapable === false) {
    return `${base} Full-text fetch does not work on this site, so Auto opens the original site.`;
  }
  return `${base} Full-text fetch has not been checked yet.`;
}
