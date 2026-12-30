// Space: tonight's sky from Bowen, space station passes, launches, space weather, asteroids.
// Each part is fetched or calculated on its own; one failing leaves the others in place.

import { createRequire } from 'node:module';
import { fetchJson, fetchText } from '../lib/http.mjs';
import { decodeEntities } from '../lib/rss.mjs';
import { getMoon } from './moon.mjs';

const require = createRequire(import.meta.url);
const Astronomy = require('astronomy-engine');
const satellite = require('satellite.js');

const BOWEN = { latitude: -20.01, longitude: 148.25 };
const OBSERVER = new Astronomy.Observer(BOWEN.latitude, BOWEN.longitude, 5);
const TZ = 'Australia/Brisbane';
const EARTH_RADIUS_KM = 6378;
const AU_IN_LUNAR_DISTANCES = 389.17;
const AU_IN_KM = 149597870.7;

const COMPASS = ['N', 'NNE', 'NE', 'ENE', 'E', 'ESE', 'SE', 'SSE', 'S', 'SSW', 'SW', 'WSW', 'W', 'WNW', 'NW', 'NNW'];
const compass = (deg) => COMPASS[Math.round((((deg % 360) + 360) % 360) / 22.5) % 16];
const round = (n, places = 1) => Math.round(n * 10 ** places) / 10 ** places;

const timeFormat = new Intl.DateTimeFormat('en-AU', { timeZone: TZ, hour: 'numeric', minute: '2-digit', hour12: true });
const dayFormat = new Intl.DateTimeFormat('en-AU', { timeZone: TZ, weekday: 'short', day: 'numeric', month: 'short' });
const localTime = (date) => timeFormat.format(date).replace(/\s/g, ' ').toLowerCase();
const localDay = (date) => dayFormat.format(date).replace(',', '');
const localBoth = (date) => `${localDay(date)}, ${localTime(date)}`;
const yearFormat = new Intl.DateTimeFormat('en-AU', { timeZone: TZ, year: 'numeric' });
// Eclipses can be years away, so their dates carry the year.
const localWithYear = (date) => `${localDay(date)} ${yearFormat.format(date)}, ${localTime(date)}`;

// ---------- Tonight's sky ----------

function sunAltitude(date) {
  const eq = Astronomy.Equator('Sun', date, OBSERVER, true, true);
  return Astronomy.Horizon(date, OBSERVER, eq.ra, eq.dec, 'normal').altitude;
}

function position(body, date) {
  const eq = Astronomy.Equator(body, date, OBSERVER, true, true);
  return Astronomy.Horizon(date, OBSERVER, eq.ra, eq.dec, 'normal');
}

/** The coming night: from civil dusk after the next sunset to civil dawn. */
function nightWindow(now) {
  const sunset = Astronomy.SearchRiseSet('Sun', OBSERVER, -1, now, 2).date;
  const sunrise = Astronomy.SearchRiseSet('Sun', OBSERVER, +1, sunset, 2).date;
  const dusk = Astronomy.SearchAltitude('Sun', OBSERVER, -1, sunset, 1, -6)?.date ?? new Date(sunset.getTime() + 25 * 60000);
  const dawn = Astronomy.SearchAltitude('Sun', OBSERVER, +1, dusk, 1, -6)?.date ?? new Date(sunrise.getTime() - 25 * 60000);
  return { sunset, sunrise, dusk, dawn };
}

function planetsTonight(night) {
  const step = 10 * 60000;
  const samples = [];
  for (let t = night.dusk.getTime(); t <= night.dawn.getTime(); t += step) samples.push(new Date(t));

  return ['Mercury', 'Venus', 'Mars', 'Jupiter', 'Saturn'].map((name) => {
    // The inner planets never get far from the Sun, so they count from lower in the sky.
    const minimum = name === 'Mercury' || name === 'Venus' ? 6 : 10;
    const track = samples.map((date) => ({ date, ...position(name, date) }));
    const up = track.filter((p) => p.altitude >= minimum);
    const magnitude = round(Astronomy.Illumination(name, night.dusk).mag, 1);
    if (up.length === 0) {
      return { name, visible: false, when: 'Not visible tonight', detail: 'Too close to the Sun or below the horizon after dark.', magnitude };
    }
    const first = up[0];
    const last = up.at(-1);
    const best = up.reduce((a, b) => (b.altitude > a.altitude ? b : a));
    const fromDusk = first.date.getTime() - night.dusk.getTime() < 2 * step;
    const untilDawn = night.dawn.getTime() - last.date.getTime() < 2 * step;
    const when = fromDusk && untilDawn ? 'All night' : fromDusk ? 'Evening' : untilDawn ? 'Before dawn' : 'Late night';
    return {
      name,
      visible: true,
      when,
      from: localTime(first.date),
      until: localTime(last.date),
      bestTime: localTime(best.date),
      direction: compass(best.azimuth),
      altitude: Math.round(best.altitude),
      magnitude,
      detail: `Look ${compass(first.azimuth)} from ${localTime(first.date)}; highest at ${localTime(best.date)}, ${Math.round(best.altitude)}° up in the ${compass(best.azimuth)}.`,
    };
  });
}

// Major showers and how they fare from 20° south. Peak dates shift by a day between years.
const SHOWERS = [
  { name: 'Quadrantids', month: 1, day: 4, rate: 110, note: 'Poor from Bowen: the radiant stays below the northern horizon.' },
  { name: 'Lyrids', month: 4, day: 22, rate: 18, note: 'Modest; look north after midnight.' },
  { name: 'Eta Aquariids', month: 5, day: 6, rate: 50, note: 'One of the best for the southern hemisphere; look east before dawn.' },
  { name: 'Southern Delta Aquariids', month: 7, day: 30, rate: 25, note: 'Good from Bowen; radiant is high after midnight.' },
  { name: 'Perseids', month: 8, day: 13, rate: 100, note: 'Mostly a northern shower; a few low in the north before dawn.' },
  { name: 'Orionids', month: 10, day: 21, rate: 20, note: 'Debris from Halley’s Comet; look north-east after midnight.' },
  { name: 'Leonids', month: 11, day: 17, rate: 15, note: 'Fast meteors; look north-east before dawn.' },
  { name: 'Geminids', month: 12, day: 14, rate: 120, note: 'The year’s richest shower and well placed from Bowen after 10 pm.' },
];

function meteorShowers(now) {
  const year = now.getUTCFullYear();
  return [year, year + 1]
    .flatMap((y) => SHOWERS.map((s) => ({ ...s, peak: new Date(Date.UTC(y, s.month - 1, s.day, 16)) })))
    .filter((s) => s.peak.getTime() > now.getTime() - 86400000)
    .sort((a, b) => a.peak - b.peak)
    .slice(0, 3)
    .map((s) => {
      const moon = getMoon(s.peak);
      return {
        name: s.name,
        peak: localDay(s.peak),
        inDays: Math.max(0, Math.round((s.peak - now) / 86400000)),
        ratePerHour: s.rate,
        moonLit: moon.illumination,
        moonNote: moon.illumination > 60 ? 'Bright moon will wash out the faint ones.' : moon.illumination < 25 ? 'Dark skies: little moonlight.' : 'Some moonlight.',
        note: s.note,
      };
    });
}

function eclipses(now) {
  const list = [];
  let lunar = Astronomy.SearchLunarEclipse(now);
  // Skip the faint penumbral ones, which are hard to notice.
  for (let i = 0; i < 6 && lunar.kind === 'penumbral'; i++) lunar = Astronomy.NextLunarEclipse(lunar.peak);
  const lunarPeak = lunar.peak.date;
  const moonAtPeak = position('Moon', lunarPeak).altitude;
  list.push({
    type: `${lunar.kind[0].toUpperCase()}${lunar.kind.slice(1)} lunar eclipse`,
    when: localWithYear(lunarPeak),
    inDays: Math.round((lunarPeak - now) / 86400000),
    note: moonAtPeak > 0 ? `Visible from Bowen: the Moon will be ${Math.round(moonAtPeak)}° up at the peak.` : 'Not visible from Bowen: the Moon is below the horizon at the peak.',
  });

  const solar = Astronomy.SearchLocalSolarEclipse(now, OBSERVER);
  const solarPeak = solar.peak.time.date;
  list.push({
    type: `${solar.kind[0].toUpperCase()}${solar.kind.slice(1)} solar eclipse (next seen from Bowen)`,
    when: localWithYear(solarPeak),
    inDays: Math.round((solarPeak - now) / 86400000),
    note: `About ${Math.round((solar.obscuration ?? 0) * 100)}% of the Sun covered at most. Never look at the Sun without eclipse glasses.`,
  });
  return list.sort((a, b) => a.inDays - b.inDays);
}

// ---------- International Space Station ----------

async function issPasses(now) {
  const tle = (await fetchText('https://celestrak.org/NORAD/elements/gp.php?CATNR=25544&FORMAT=TLE'))
    .split(/\r?\n/).map((l) => l.trimEnd()).filter(Boolean);
  if (tle.length < 3) throw new Error('ISS orbit data was incomplete');
  const record = satellite.twoline2satrec(tle[1], tle[2]);
  const site = {
    latitude: satellite.degreesToRadians(BOWEN.latitude),
    longitude: satellite.degreesToRadians(BOWEN.longitude),
    height: 0.005,
  };

  const look = (date) => {
    const state = satellite.propagate(record, date);
    if (!state || !state.position) return null;
    const angles = satellite.ecfToLookAngles(site, satellite.eciToEcf(state.position, satellite.gstime(date)));
    return { eci: state.position, elevation: satellite.radiansToDegrees(angles.elevation), azimuth: satellite.radiansToDegrees(angles.azimuth) };
  };
  // The station only shows when it is in sunlight while the ground below is dark.
  const sunlit = (eci, date) => {
    const sun = Astronomy.GeoVector('Sun', date, true);
    const length = Math.hypot(sun.x, sun.y, sun.z);
    const s = { x: sun.x / length, y: sun.y / length, z: sun.z / length };
    const along = eci.x * s.x + eci.y * s.y + eci.z * s.z;
    if (along > 0) return true;
    const off = Math.hypot(eci.x - along * s.x, eci.y - along * s.y, eci.z - along * s.z);
    return off > EARTH_RADIUS_KM;
  };

  const passes = [];
  const step = 20000;
  const end = now.getTime() + 5 * 86400000;
  let current = null;
  for (let t = now.getTime(); t < end; t += step) {
    const date = new Date(t);
    const at = look(date);
    if (at && at.elevation >= 10) {
      const point = { date, ...at };
      if (!current) current = { start: point, peak: point, end: point };
      if (point.elevation > current.peak.elevation) current.peak = point;
      current.end = point;
    } else if (current) {
      passes.push(current);
      current = null;
    }
  }

  return passes
    .filter((p) => sunAltitude(p.peak.date) < -6 && sunlit(p.peak.eci, p.peak.date))
    .slice(0, 5)
    .map((p) => ({
      day: localDay(p.start.date),
      start: localTime(p.start.date),
      peak: localTime(p.peak.date),
      minutes: Math.max(1, Math.round((p.end.date - p.start.date) / 60000)),
      maxElevation: Math.round(p.peak.elevation),
      from: compass(p.start.azimuth),
      to: compass(p.end.azimuth),
      brightness: p.peak.elevation >= 50 ? 'Very bright, high overhead' : p.peak.elevation >= 25 ? 'Bright' : 'Low in the sky',
      iso: p.start.date.toISOString(),
    }));
}

// ---------- Launches and crew ----------

async function launches(now) {
  const data = await fetchJson('https://ll.thespacedevs.com/2.2.0/launch/upcoming/?limit=12&mode=list', { retries: 1 });
  return (data.results ?? [])
    .filter((l) => l.net && Date.parse(l.net) > now.getTime() - 3600000)
    .slice(0, 6)
    .map((l) => {
      const [rocket, payload] = String(l.name ?? '').split('|').map((s) => s.trim());
      return {
        name: payload || l.mission || rocket,
        rocket,
        provider: l.lsp_name ?? '',
        missionType: l.mission_type ?? '',
        site: l.location ?? '',
        net: new Date(l.net).toISOString(),
        when: localBoth(new Date(l.net)),
        status: l.status?.name ?? '',
        // "TBD" style dates are placeholders, not a firm time.
        firm: ['Go', 'TBC'].includes(l.status?.abbrev ?? ''),
        image: typeof l.image === 'string' && l.image.startsWith('https://') ? l.image : null,
        link: l.slug ? `https://spacelaunchnow.app/launch/${l.slug}` : null,
      };
    });
}

async function peopleInSpace() {
  const data = await fetchJson('https://ll.thespacedevs.com/2.2.0/astronaut/?in_space=true&limit=40&mode=list', { retries: 1 });
  const people = (data.results ?? [])
    .filter((p) => p.type?.name !== 'Non-Human')
    .map((p) => ({ name: p.name, agency: p.agency ?? '', nationality: p.nationality ?? '' }));
  return { count: people.length, people };
}

// ---------- Space weather ----------

function stormLabel(kp) {
  if (kp >= 9) return 'Extreme storm (G5)';
  if (kp >= 8) return 'Severe storm (G4)';
  if (kp >= 7) return 'Strong storm (G3)';
  if (kp >= 6) return 'Moderate storm (G2)';
  if (kp >= 5) return 'Minor storm (G1)';
  if (kp >= 4) return 'Unsettled';
  return 'Quiet';
}

function auroraNote(kp) {
  if (kp >= 9) return 'Extreme storm: aurora has been seen as far north as Mackay in storms this strong. Worth a look south from a dark spot.';
  if (kp >= 8) return 'Aurora likely across southern Australia and possibly into southern Queensland. Not expected at Bowen.';
  if (kp >= 7) return 'Aurora likely from Tasmania and Victoria, possible from southern NSW. Not at Bowen.';
  if (kp >= 5) return 'Aurora possible from Tasmania and the far south coast. Not at Bowen.';
  return 'No aurora expected anywhere in Australia.';
}

const FLARE_NOTES = { A: 'background level', B: 'background level', C: 'small flare', M: 'medium flare, can cause brief radio blackouts', X: 'major flare' };

async function spaceWeather() {
  const [kpRows, flares, cycle] = await Promise.all([
    fetchJson('https://services.swpc.noaa.gov/products/noaa-planetary-k-index-forecast.json'),
    fetchJson('https://services.swpc.noaa.gov/json/goes/primary/xray-flares-latest.json').catch(() => []),
    fetchJson('https://services.swpc.noaa.gov/json/solar-cycle/observed-solar-cycle-indices.json').catch(() => []),
  ]);
  const rows = kpRows.filter((r) => r && typeof r.kp === 'number').map((r) => ({ time: new Date(`${r.time_tag}Z`), kp: r.kp, observed: r.observed === 'observed' }));
  const observed = rows.filter((r) => r.observed);
  const predicted = rows.filter((r) => !r.observed);
  if (observed.length === 0) throw new Error('No Kp readings returned');
  const now = observed.at(-1);
  const peak = predicted.reduce((a, b) => (a == null || b.kp > a.kp ? b : a), null);
  const outlook = peak ?? now;

  const flare = flares[0];
  const flareClass = flare?.max_class ?? null;
  const recentCycle = cycle.slice(-132).filter((r) => r.ssn >= 0);
  const latestCycle = recentCycle.at(-1);
  const cyclePeak = recentCycle.reduce((a, b) => (a == null || b.ssn > a.ssn ? b : a), null);

  return {
    kp: round(now.kp, 1),
    level: stormLabel(now.kp),
    kpHistory: observed.slice(-56).map((r) => round(r.kp, 1)),
    forecastPeakKp: peak ? round(peak.kp, 1) : null,
    forecastPeakWhen: peak ? localBoth(peak.time) : null,
    forecastLevel: stormLabel(outlook.kp),
    aurora: auroraNote(Math.max(now.kp, outlook.kp)),
    flare: flareClass
      ? { class: flareClass, when: localBoth(new Date(flare.max_time)), note: FLARE_NOTES[flareClass[0]] ?? '' }
      : null,
    sunspots: latestCycle
      ? {
          latest: Math.round(latestCycle.ssn),
          month: latestCycle['time-tag'],
          peak: cyclePeak ? { value: Math.round(cyclePeak.ssn), month: cyclePeak['time-tag'] } : null,
          startMonth: recentCycle[0]['time-tag'],
          history: recentCycle.map((r) => Math.round(r.ssn)),
        }
      : null,
  };
}

// ---------- Asteroids and fireballs ----------

// Size is not measured directly; it is estimated from brightness for dark to bright surfaces.
function sizeRange(h) {
  const diameter = (albedo) => (1329 / Math.sqrt(albedo)) * 10 ** (-0.2 * h) * 1000;
  return { minM: Math.round(diameter(0.25)), maxM: Math.round(diameter(0.05)) };
}

const MONTHS = { Jan: 0, Feb: 1, Mar: 2, Apr: 3, May: 4, Jun: 5, Jul: 6, Aug: 7, Sep: 8, Oct: 9, Nov: 10, Dec: 11 };

async function asteroids() {
  const data = await fetchJson('https://ssd-api.jpl.nasa.gov/cad.api?date-min=now&date-max=%2B30&dist-max=0.02&sort=date');
  const col = Object.fromEntries(data.fields.map((f, i) => [f, i]));
  const list = (data.data ?? []).map((row) => {
    // "2026-Dec-07 03:36" in UTC
    const m = String(row[col.cd]).match(/^(\d{4})-(\w{3})-(\d{2}) (\d{2}):(\d{2})/);
    const date = m ? new Date(Date.UTC(+m[1], MONTHS[m[2]], +m[3], +m[4], +m[5])) : null;
    const au = Number(row[col.dist]);
    return {
      name: row[col.des],
      when: date ? localBoth(date) : row[col.cd],
      iso: date ? date.toISOString() : null,
      lunarDistances: round(au * AU_IN_LUNAR_DISTANCES, 1),
      km: Math.round(au * AU_IN_KM),
      speedKmS: round(Number(row[col.v_rel]), 1),
      ...sizeRange(Number(row[col.h])),
    };
  });
  const closest = list.reduce((a, b) => (a == null || b.lunarDistances < a.lunarDistances ? b : a), null);
  return { count: list.length, closest, list: list.slice(0, 8) };
}

async function fireballs() {
  const data = await fetchJson('https://ssd-api.jpl.nasa.gov/fireball.api?limit=5');
  const col = Object.fromEntries(data.fields.map((f, i) => [f, i]));
  return (data.data ?? []).map((row) => {
    const date = new Date(`${String(row[col.date]).replace(' ', 'T')}Z`);
    const lat = row[col.lat];
    return {
      when: localBoth(date),
      energyKt: row[col['impact-e']] == null ? null : Number(row[col['impact-e']]),
      where: lat == null ? 'Location not reported' : `${lat}°${row[col['lat-dir']]}, ${row[col.lon]}°${row[col['lon-dir']]}`,
      speedKmS: row[col.vel] == null ? null : round(Number(row[col.vel]), 1),
    };
  });
}

// ---------- Astronomy Picture of the Day ----------

// NASA's own feed for it (the older api.nasa.gov one was failing when this was written, Dec 2026).
// Some days are a video or an animation; then the latest day with a picture is used.
async function pictureOfTheDay() {
  const xml = await fetchText('https://science.nasa.gov/feed/apod-basic/');
  const plain = (html) =>
    decodeEntities(html.replace(/<!\[CDATA\[|\]\]>/g, '').replace(/<br\s*\/?>/gi, ' ').replace(/<[^>]+>/g, ''))
      .replace(/\s+/g, ' ').trim();
  for (const [, item] of xml.matchAll(/<item>([\s\S]*?)<\/item>/g)) {
    const field = (name) => item.match(new RegExp(`<${name}>([\\s\\S]*?)</${name}>`))?.[1] ?? '';
    const full = plain(field('apod:hdurl'));
    if (!/^https:\/\/\S+\.(jpe?g|png|webp)$/i.test(full)) continue;
    const published = Date.parse(field('pubDate'));
    return {
      title: plain(field('title')),
      date: Number.isFinite(published) ? new Date(published).toISOString().slice(0, 10) : '',
      // The site's resized copy: the originals can be tens of megabytes.
      image: full.includes('/content/dam/') ? `${full.replace('/content/dam/', '/dynamicimage/assets/')}?w=1200&h=1200&fit=clip` : full,
      link: plain(field('link')),
      credit: plain(field('apod:credit')),
      explanation: plain(field('apod:explanation')).replace(/^Explanation:\s*/i, '').replace(/\s*Tomorrow's picture:.*$/i, ''),
    };
  }
  throw new Error('No picture in the feed');
}

// ---------- Everything together ----------

export async function getSpace(now = new Date()) {
  const errors = [];
  const attempt = async (name, work) => {
    try {
      return await work();
    } catch (err) {
      errors.push(`${name}: ${err?.message ?? err}`);
      return null;
    }
  };

  const night = nightWindow(now);
  const [planets, showers, upcomingEclipses, iss, upcomingLaunches, crew, weather, rocks, bolides, picture] = await Promise.all([
    attempt('planets', () => planetsTonight(night)),
    attempt('showers', () => meteorShowers(now)),
    attempt('eclipses', () => eclipses(now)),
    attempt('iss', () => issPasses(now)),
    attempt('launches', () => launches(now)),
    attempt('crew', () => peopleInSpace()),
    attempt('weather', () => spaceWeather()),
    attempt('asteroids', () => asteroids()),
    attempt('fireballs', () => fireballs()),
    attempt('picture', () => pictureOfTheDay()),
  ]);

  const parts = [planets, iss, upcomingLaunches, weather, rocks];
  if (parts.every((p) => p == null)) throw new Error(`No space data available. ${errors.join('; ')}`);

  return {
    night: { date: localDay(night.dusk), dark: localTime(night.dusk), light: localTime(night.dawn) },
    planets,
    iss,
    showers,
    eclipses: upcomingEclipses,
    launches: upcomingLaunches,
    crew,
    weather,
    asteroids: rocks,
    fireballs: bolides,
    picture,
    errors,
  };
}
