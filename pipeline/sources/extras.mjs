// Smaller daily extras: local wildlife, free games and deals, a comic, spaceflight news,
// on-this-day history, a fact, a trivia question and the next public holiday.
// Each is fetched on its own; one failing leaves the others in place.

import { fetchJson } from '../lib/http.mjs';
import { decodeEntities } from '../lib/rss.mjs';

const BOWEN = { latitude: -20.01, longitude: 148.25 };
const TZ = 'Australia/Brisbane';

/** Today's date in Bowen as { year, month, day } numbers and an ISO string. */
function bowenToday(now) {
  const iso = new Intl.DateTimeFormat('en-CA', { timeZone: TZ, year: 'numeric', month: '2-digit', day: '2-digit' }).format(now);
  const [year, month, day] = iso.split('-').map(Number);
  return { iso, year, month, day };
}

const https = (url) => (typeof url === 'string' && url.startsWith('https://') ? url : null);

// ---------- Wildlife near Bowen (iNaturalist) ----------

async function wildlife() {
  const params = new URLSearchParams({
    lat: String(BOWEN.latitude),
    lng: String(BOWEN.longitude),
    radius: '30',
    per_page: '30',
    photos: 'true',
    // Only photos their owners have openly licensed, so they can be shown with credit.
    photo_licensed: 'true',
    quality_grade: 'research',
    order_by: 'observed_on',
  });
  const data = await fetchJson(`https://api.inaturalist.org/v1/observations?${params}`);
  const seen = new Set();
  const sightings = [];
  for (const o of data.results ?? []) {
    const photo = o.photos?.[0];
    const name = o.taxon?.preferred_common_name ?? o.taxon?.name;
    if (!photo?.url || !name || seen.has(name)) continue;
    seen.add(name);
    sightings.push({
      name: name[0].toUpperCase() + name.slice(1),
      scientific: o.taxon?.name ?? '',
      group: o.taxon?.iconic_taxon_name ?? '',
      date: o.observed_on ?? '',
      place: o.place_guess ?? '',
      image: https(photo.url.replace('/square.', '/medium.')),
      credit: photo.attribution ?? '',
      link: https(o.uri) ?? '',
    });
    if (sightings.length >= 10) break;
  }
  return { total: data.total_results ?? sightings.length, sightings };
}

// ---------- Games ----------

async function freeGames() {
  const data = await fetchJson('https://www.gamerpower.com/api/giveaways?platform=pc&type=game&sort-by=date');
  return (Array.isArray(data) ? data : [])
    .filter((g) => g.status === 'Active')
    .slice(0, 8)
    .map((g) => ({
      title: String(g.title).replace(/\s*\((.*?)\)\s*Giveaway$/i, '').replace(/\s*Giveaway$/i, ''),
      store: (String(g.title).match(/\((.*?)\)\s*Giveaway$/i)?.[1] ?? g.platforms ?? '').trim(),
      worth: g.worth && g.worth !== 'N/A' ? g.worth : null,
      ends: g.end_date && g.end_date !== 'N/A' ? `${g.end_date.replace(' ', 'T')}Z` : null,
      image: https(g.thumbnail),
      link: https(g.open_giveaway_url) ?? https(g.gamerpower_url) ?? '',
    }));
}

async function gameDeals() {
  const [deals, stores] = await Promise.all([
    fetchJson('https://www.cheapshark.com/api/1.0/deals?pageSize=30&sortBy=DealRating&onSale=1'),
    fetchJson('https://www.cheapshark.com/api/1.0/stores').catch(() => []),
  ]);
  const storeName = Object.fromEntries(stores.map((s) => [s.storeID, s.storeName]));
  const seen = new Set();
  return deals
    // Free games are already covered by the giveaways list.
    .filter((d) => Number(d.salePrice) > 0 && !seen.has(d.title) && seen.add(d.title))
    .slice(0, 8)
    .map((d) => ({
      title: d.title,
      store: storeName[d.storeID] ?? '',
      sale: Number(d.salePrice),
      normal: Number(d.normalPrice),
      percentOff: Math.round(Number(d.savings)),
      score: Number(d.metacriticScore) > 0 ? Number(d.metacriticScore) : null,
      steamRating: d.steamRatingText ?? null,
      image: https(d.thumb),
      link: `https://www.cheapshark.com/redirect?dealID=${d.dealID}`,
    }));
}

async function comic() {
  const c = await fetchJson('https://xkcd.com/info.0.json');
  return {
    number: c.num,
    title: c.title,
    image: https(c.img),
    caption: c.alt ?? '',
    date: `${c.year}-${String(c.month).padStart(2, '0')}-${String(c.day).padStart(2, '0')}`,
    link: `https://xkcd.com/${c.num}/`,
  };
}

// ---------- Space news ----------

async function spaceNews() {
  const data = await fetchJson('https://api.spaceflightnewsapi.net/v4/articles/?limit=8');
  return (data.results ?? []).map((a) => ({
    title: a.title,
    source: a.news_site ?? '',
    published: a.published_at ?? null,
    image: https(a.image_url),
    link: https(a.url) ?? '',
  })).filter((a) => a.link);
}

// ---------- Daily fun ----------

async function onThisDay(today) {
  const mm = String(today.month).padStart(2, '0');
  const dd = String(today.day).padStart(2, '0');
  const data = await fetchJson(`https://api.wikimedia.org/feed/v1/wikipedia/en/onthisday/selected/${mm}/${dd}`);
  return (data.selected ?? [])
    .filter((e) => e.text && e.year)
    .slice(0, 4)
    .map((e) => {
      const page = e.pages?.find((p) => p.thumbnail?.source) ?? e.pages?.[0];
      return {
        year: e.year,
        text: e.text,
        image: https(page?.thumbnail?.source),
        link: https(page?.content_urls?.mobile?.page) ?? https(page?.content_urls?.desktop?.page) ?? '',
      };
    });
}

async function fact() {
  const data = await fetchJson('https://uselessfacts.jsph.pl/api/v2/facts/today');
  if (!data.text) throw new Error('No fact returned');
  return { text: data.text.trim(), source: data.source ?? '' };
}

async function trivia(today) {
  const data = await fetchJson('https://opentdb.com/api.php?amount=1&type=multiple');
  const q = data.results?.[0];
  if (!q) throw new Error('No trivia question returned');
  const answers = [q.correct_answer, ...q.incorrect_answers].map(decodeEntities);
  // Shuffle in a way that is fixed for the day, so the right answer is not always first.
  const offset = (today.day + today.month) % answers.length;
  const order = answers.map((_, i) => (i + offset) % answers.length);
  return {
    category: decodeEntities(q.category),
    difficulty: q.difficulty,
    question: decodeEntities(q.question),
    answers: order.map((i) => answers[i]),
    correct: order.indexOf(0),
  };
}

async function nextHoliday(today) {
  const years = await Promise.all(
    [today.year, today.year + 1].map((y) => fetchJson(`https://date.nager.at/api/v3/PublicHolidays/${y}/AU`)),
  );
  const next = years
    .flat()
    // National holidays, plus those listed for Queensland.
    .filter((h) => h.global || h.counties?.includes('AU-QLD'))
    .filter((h) => h.date >= today.iso)
    .sort((a, b) => a.date.localeCompare(b.date))[0];
  if (!next) throw new Error('No upcoming holiday found');
  const days = Math.round((Date.parse(next.date) - Date.parse(today.iso)) / 86400000);
  return { name: next.localName ?? next.name, date: next.date, inDays: days };
}

// ---------- Everything together ----------

export async function getExtras(now = new Date()) {
  const today = bowenToday(now);
  const errors = [];
  const attempt = async (name, work) => {
    try {
      return await work();
    } catch (err) {
      errors.push(`${name}: ${err?.message ?? err}`);
      return null;
    }
  };

  const [animals, giveaways, deals, strip, news, history, dailyFact, question, holiday] = await Promise.all([
    attempt('wildlife', wildlife),
    attempt('freeGames', freeGames),
    attempt('gameDeals', gameDeals),
    attempt('comic', comic),
    attempt('spaceNews', spaceNews),
    attempt('onThisDay', () => onThisDay(today)),
    attempt('fact', fact),
    // The trivia question was removed from the app at the user's request.
    Promise.resolve(null),
    attempt('holiday', () => nextHoliday(today)),
  ]);

  const parts = [animals, giveaways, deals, strip, news, history, dailyFact, question, holiday];
  if (parts.every((p) => p == null)) throw new Error(`No extras available. ${errors.join('; ')}`);

  return {
    date: today.iso,
    wildlife: animals,
    freeGames: giveaways,
    gameDeals: deals,
    comic: strip,
    spaceNews: news,
    onThisDay: history,
    fact: dailyFact,
    trivia: question,
    holiday,
    errors,
  };
}
