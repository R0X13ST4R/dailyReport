// Queensland weather warnings (including tropical cyclones) from the BOM RSS feed.

import { fetchText } from '../lib/http.mjs';
import { parseRssItems } from '../lib/rss.mjs';

const FEED_URL = 'http://www.bom.gov.au/fwo/IDZ00056.warnings_qld.xml';
export const WARNINGS_PAGE = 'http://www.bom.gov.au/qld/warnings/';

// Only warnings whose title names Bowen or the BOM district and council area it sits in
// (Central Coast and Whitsundays forecast district, Whitsunday council, the Don River).
// The feed gives titles only, so a statewide product that does not name its areas cannot be
// matched to Bowen and is left out.
const LOCAL = [/\bbowen\b/i, /whitsunday/i, /central coast/i, /\bdon river\b/i];

// A cyclone anywhere off Queensland is always shown: its title rarely names every town at risk.
const STATEWIDE = [/cyclone/i];

export async function getWarnings() {
  const xml = await fetchText(FEED_URL);
  if (!/<rss\b/i.test(xml)) throw new Error('BOM warnings feed did not return RSS');

  const items = parseRssItems(xml).map((item) => {
    // Titles start with an issue stamp such as "04/10:07 EST "; strip it for display.
    const title = item.title.replace(/^\d{2}\/\d{2}:\d{2}\s+[A-Z]{3,4}\s+/, '');
    return {
      title,
      link: item.link.replace(/^http:\/\/reg\.bom\.gov\.au/, 'http://www.bom.gov.au'),
      issued: item.published,
      local: LOCAL.some((re) => re.test(title)),
      statewide: STATEWIDE.some((re) => re.test(title)),
      cyclone: /cyclone/i.test(title),
      cancelled: /\b(final|cancel)/i.test(title),
    };
  });

  const relevant = items.filter((i) => (i.local || i.statewide) && !i.cancelled);
  return {
    page: WARNINGS_PAGE,
    total: items.length,
    relevantCount: relevant.length,
    cycloneCount: items.filter((i) => i.cyclone && !i.cancelled).length,
    relevant,
    other: items.filter((i) => !relevant.includes(i)),
  };
}
