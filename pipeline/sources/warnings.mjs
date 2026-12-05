// Queensland weather warnings (including tropical cyclones) from the BOM RSS feed.

import { fetchText } from '../lib/http.mjs';
import { parseRssItems } from '../lib/rss.mjs';

const FEED_URL = 'http://www.bom.gov.au/fwo/IDZ00056.warnings_qld.xml';
export const WARNINGS_PAGE = 'http://www.bom.gov.au/qld/warnings/';

// Places and BOM districts that cover Bowen. Coastal waters zones meet at Bowen, so both count.
const LOCAL = [
  /\bbowen\b/i,
  /whitsunday/i,
  /central coast/i,
  /mackay coast/i,
  /townsville coast/i,
  /\bdon river\b/i,
  /proserpine/i,
  /burdekin/i,
];

// Statewide products whose titles do not name a district but may still cover Bowen.
const STATEWIDE = [/cyclone/i, /severe weather/i, /severe thunderstorm/i, /tsunami/i, /heatwave/i];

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
