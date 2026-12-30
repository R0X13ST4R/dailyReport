// News headlines from public RSS feeds, grouped by topic.

import { fetchText } from '../lib/http.mjs';
import { parseRssItems } from '../lib/rss.mjs';

// The app shows a few headlines at first and reveals more as the reader scrolls, so each group
// carries everything the feeds offer tonight plus older stories kept from previous nights.
const MAX_PER_GROUP = 150;
const KEEP_DAYS = 14;

const GROUPS = [
  {
    id: 'australia',
    title: 'Australia',
    feeds: [
      { source: 'ABC News', url: 'https://www.abc.net.au/news/feed/51120/rss.xml' },
      { source: 'BBC News', url: 'https://feeds.bbci.co.uk/news/world/australia/rss.xml' },
    ],
  },
  {
    id: 'world',
    title: 'World',
    feeds: [
      { source: 'BBC News', url: 'https://feeds.bbci.co.uk/news/world/rss.xml' },
      { source: 'Al Jazeera', url: 'https://www.aljazeera.com/xml/rss/all.xml' },
    ],
  },
  {
    id: 'climate',
    title: 'Weather & climate',
    feeds: [
      { source: 'BBC News', url: 'https://feeds.bbci.co.uk/news/science_and_environment/rss.xml' },
      { source: 'Carbon Brief', url: 'https://www.carbonbrief.org/feed/' },
    ],
  },
  {
    // Before tech: a story goes to the first group that has it, so AI ones land here.
    id: 'ai',
    title: 'AI',
    feeds: [
      { source: 'The Guardian', url: 'https://www.theguardian.com/technology/artificialintelligenceai/rss' },
      { source: 'Ars Technica', url: 'https://arstechnica.com/ai/feed/' },
      { source: 'TechCrunch', url: 'https://techcrunch.com/category/artificial-intelligence/feed/' },
      { source: 'Wired', url: 'https://www.wired.com/feed/tag/ai/latest/rss' },
      { source: 'The Decoder', url: 'https://the-decoder.com/feed/' },
    ],
  },
  {
    id: 'tech',
    title: 'Tech, games & 3D printing',
    feeds: [
      { source: 'Ars Technica', url: 'https://feeds.arstechnica.com/arstechnica/index' },
      { source: 'PC Gamer', url: 'https://www.pcgamer.com/rss/' },
      { source: '3D Printing Industry', url: 'https://3dprintingindustry.com/feed/' },
      { source: 'Hackaday', url: 'https://hackaday.com/blog/feed/' },
    ],
  },
];

const normalise = (title) => title.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();

async function loadFeed(feed) {
  const items = parseRssItems(await fetchText(feed.url));
  return items
    .map((item) => ({ ...item, source: feed.source }))
    .sort((a, b) => (b.published ?? '').localeCompare(a.published ?? ''));
}

// Take turns between feeds so one busy source does not crowd out the other.
function interleave(lists, seen) {
  const picked = [];
  const queues = lists.map((list) => [...list]);
  while (queues.some((q) => q.length)) {
    for (const queue of queues) {
      while (queue.length) {
        const item = queue.shift();
        const key = normalise(item.title);
        if (seen.has(key) || seen.has(item.link)) continue;
        seen.add(key);
        seen.add(item.link);
        picked.push(item);
        break;
      }
    }
  }
  return picked;
}

/** Stories from earlier nights that tonight's feeds no longer list, newest first. */
function carriedOver(previousGroup, seen, now) {
  const cutoff = new Date(now.getTime() - KEEP_DAYS * 86400000).toISOString();
  const kept = [];
  for (const item of previousGroup?.items ?? []) {
    if (!item?.title || !item?.link || !item.published || item.published < cutoff) continue;
    const key = normalise(item.title);
    if (seen.has(key) || seen.has(item.link)) continue;
    seen.add(key);
    seen.add(item.link);
    kept.push(item);
  }
  return kept.sort((a, b) => b.published.localeCompare(a.published));
}

export async function getNews(previous = null, now = new Date()) {
  const seen = new Set();
  const groups = [];
  const errors = [];

  for (const group of GROUPS) {
    const results = await Promise.allSettled(group.feeds.map(loadFeed));
    const lists = [];
    results.forEach((result, i) => {
      if (result.status === 'fulfilled') lists.push(result.value);
      else errors.push(`${group.feeds[i].url}: ${result.reason?.message ?? result.reason}`);
    });
    groups.push({ id: group.id, title: group.title, items: interleave(lists, seen) });
  }

  if (groups.every((g) => g.items.length === 0)) {
    throw new Error(`No news feeds returned headlines. ${errors.join('; ')}`);
  }

  // Tonight's stories lead; older ones follow, so scrolling down goes back in time.
  for (const group of groups) {
    const old = carriedOver(previous?.groups?.find((g) => g.id === group.id), seen, now);
    group.items = [...group.items, ...old].slice(0, MAX_PER_GROUP);
  }
  return { groups, feedErrors: errors };
}
