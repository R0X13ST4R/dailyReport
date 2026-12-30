// Minimal RSS 2.0 item parser. Enough for news and BOM warning feeds; avoids a dependency.

const ENTITIES = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: ' ' };

export function decodeEntities(text) {
  return text.replace(/&(#x[0-9a-f]+|#\d+|[a-z]+);/gi, (match, code) => {
    if (code[0] === '#') {
      const n = code[1].toLowerCase() === 'x' ? parseInt(code.slice(2), 16) : parseInt(code.slice(1), 10);
      return Number.isFinite(n) ? String.fromCodePoint(n) : match;
    }
    return ENTITIES[code.toLowerCase()] ?? match;
  });
}

function tagText(block, tag) {
  const m = block.match(new RegExp(`<${tag}(?:\\s[^>]*)?>([\\s\\S]*?)</${tag}>`, 'i'));
  if (!m) return '';
  let value = m[1].trim();
  const cdata = value.match(/^<!\[CDATA\[([\s\S]*?)\]\]>$/);
  if (cdata) value = cdata[1];
  value = value.replace(/<[^>]+>/g, ' ');
  return decodeEntities(value).replace(/\s+/g, ' ').trim();
}

// Picture supplied by the feed itself (media:content, media:thumbnail or an image enclosure).
// Inline <img> tags in article bodies are ignored: they are often promo banners.
function imageUrl(block) {
  const patterns = [
    /<media:content\b[^>]*?\burl\s*=\s*["']([^"']+)["']/i,
    /<media:thumbnail\b[^>]*?\burl\s*=\s*["']([^"']+)["']/i,
    /<enclosure\b(?=[^>]*\btype\s*=\s*["']image\/)[^>]*?\burl\s*=\s*["']([^"']+)["']/i,
  ];
  // Some feeds list one picture at several widths, smallest first: take the widest sensible one.
  const sized = [...block.matchAll(/<media:content\b[^>]*>/gi)]
    .map(([tag]) => ({ tag, width: Number(tag.match(/\bwidth\s*=\s*["'](\d+)["']/i)?.[1] ?? 0) }))
    .filter((c) => c.width > 0 && c.width <= 1400 && !/\bmedium\s*=\s*["'](?!image)/i.test(c.tag))
    .sort((a, b) => b.width - a.width);
  const candidates = sized.length > 1 ? [sized[0].tag, block] : [block];
  for (const [text, pattern] of candidates.flatMap((text) => patterns.map((pattern) => [text, pattern]))) {
    const m = text.match(pattern);
    if (!m) continue;
    let url = decodeEntities(m[1].trim());
    if (!/^https:\/\//i.test(url)) continue;
    // BBC thumbnails come at 240px wide; the same path serves a sharper 480px version.
    url = url.replace(/(ichef\.bbci\.co\.uk\/ace\/standard\/)240\//, '$1480/');
    // Wired gives the full-size original; its picture server also makes a phone-sized one.
    url = url.replace(/^(https:\/\/media\.wired\.com\/photos\/[^/]+\/master)\/pass\//, '$1/w_960,c_limit/');
    return url;
  }
  return null;
}

export function parseRssItems(xml) {
  const items = [];
  for (const m of xml.matchAll(/<item\b[^>]*>([\s\S]*?)<\/item>/gi)) {
    const block = m[1];
    const title = tagText(block, 'title');
    const link = tagText(block, 'link');
    if (!title || !link) continue;
    const pubDate = tagText(block, 'pubDate');
    const time = pubDate ? Date.parse(pubDate) : NaN;
    items.push({
      title,
      link,
      published: Number.isFinite(time) ? new Date(time).toISOString() : null,
      image: imageUrl(block),
    });
  }
  return items;
}
