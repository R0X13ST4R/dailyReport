// Smaller daily extras: local wildlife, new and free games, deals, spaceflight news,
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

// ---------- Popular new games (Steam) ----------

const NEW_GAME_DAYS = 60;
const NEW_GAME_LIKED = 70;
// Steam's own labels for adult-only games: content notes 3 and 4, and the tags for sexual content.
const ADULT_NOTES = [3, 4];
const ADULT_TAGS = [12095, 9130, 24904];

/** Steam's "popular new releases", cut to the ones most played and liked. Prices are Australian. */
async function newGames(now) {
  const params = new URLSearchParams({
    query: '', start: '0', count: '100', filter: 'popularnew', sort_by: 'Released_DESC',
    category1: '998', os: 'win', infinite: '1', cc: 'au', l: 'english',
  });
  const html = (await fetchJson(`https://store.steampowered.com/search/results/?${params}`)).results_html ?? '';
  const cutoff = now.getTime() - NEW_GAME_DAYS * 86400000;
  const numbers = (row, name) => (row.match(new RegExp(`data-ds-${name}="\\[([\\d,]*)\\]"`))?.[1] ?? '').split(',').filter(Boolean).map(Number);

  const games = [];
  for (const [row] of html.matchAll(/<a href[\s\S]*?<\/a>/g)) {
    const title = row.match(/class="title">([^<]*)</)?.[1];
    const link = row.match(/href="(https:\/\/store\.steampowered\.com\/app\/[^"?]*)/)?.[1];
    // Just a year or a month means the date is not settled, so only full dates count.
    const day = row.match(/search_released[^>]*>\s*(\d{1,2} [A-Z][a-z]{2}, \d{4})\s*</)?.[1];
    const reviews = row.match(/(\d+)% of the ([\d,]+) user reviews/);
    const cents = row.match(/data-price-final="(\d+)"/)?.[1];
    if (!title || !link || !day || !reviews) continue;
    const released = Date.parse(`${day.replace(',', '')} UTC`);
    if (!(released >= cutoff && released <= now.getTime() + 86400000)) continue;
    if (Number(reviews[1]) < NEW_GAME_LIKED) continue;
    if (numbers(row, 'descids').some((id) => ADULT_NOTES.includes(id))) continue;
    if (numbers(row, 'tagids').some((id) => ADULT_TAGS.includes(id))) continue;
    games.push({
      title: decodeEntities(title).replace(/[™®©]/g, '').trim(),
      released: new Date(released).toISOString().slice(0, 10),
      liked: Number(reviews[1]),
      reviews: Number(reviews[2].replace(/,/g, '')),
      price: cents == null ? null : Number(cents) / 100,
      image: https(row.match(/<img src="([^"]+)"/)?.[1]),
      link,
    });
  }
  if (!games.length) throw new Error('No new games could be read from Steam');
  const picked = games
    .sort((a, b) => b.reviews - a.reviews).slice(0, 10)
    .sort((a, b) => b.released.localeCompare(a.released));
  const players = await playersOf(picked).catch(() => new Map());
  return picked.map((game) => ({ ...game, players: players.get(steamId(game)) ?? null }));
}

const steamId = (game) => Number(game.link.match(/\/app\/(\d+)/)?.[1]);

// Steam's category numbers: 2 is single-player; the rest are kinds of multiplayer and co-op.
const MULTIPLAYER = [1, 9, 20, 27, 36, 37, 38, 39, 47, 48, 49];

/** Whether each game is for one player, several, or both, by its Steam number. One request for all of them. */
async function playersOf(games) {
  const query = {
    ids: games.map((game) => ({ appid: steamId(game) })),
    context: { language: 'english', country_code: 'AU' },
    data_request: { include_basic_info: true },
  };
  const data = await fetchJson(
    `https://api.steampowered.com/IStoreBrowseService/GetItems/v1/?input_json=${encodeURIComponent(JSON.stringify(query))}`,
  );
  const found = new Map();
  for (const item of data.response?.store_items ?? []) {
    const kinds = item.categories?.supported_player_categoryids ?? [];
    const single = kinds.includes(2);
    const multi = kinds.some((id) => MULTIPLAYER.includes(id));
    if (single || multi) found.set(item.appid, single && multi ? 'both' : single ? 'single' : 'multi');
  }
  return found;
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

  const [animals, releases, giveaways, deals, news, history, dailyFact, question, holiday] = await Promise.all([
    attempt('wildlife', wildlife),
    attempt('newGames', () => newGames(now)),
    attempt('freeGames', freeGames),
    attempt('gameDeals', gameDeals),
    attempt('spaceNews', spaceNews),
    attempt('onThisDay', () => onThisDay(today)),
    attempt('fact', fact),
    // The trivia question was removed from the app at the user's request.
    Promise.resolve(null),
    attempt('holiday', () => nextHoliday(today)),
  ]);

  const parts = [animals, releases, giveaways, deals, news, history, dailyFact, question, holiday];
  if (parts.every((p) => p == null)) throw new Error(`No extras available. ${errors.join('; ')}`);

  return {
    date: today.iso,
    wildlife: animals,
    newGames: releases,
    freeGames: giveaways,
    gameDeals: deals,
    spaceNews: news,
    onThisDay: history,
    fact: dailyFact,
    trivia: question,
    holiday,
    errors,
  };
}
