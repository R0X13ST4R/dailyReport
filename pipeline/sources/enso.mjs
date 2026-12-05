// El Nino / La Nina tracking from NOAA Climate Prediction Center index files.

import { fetchText } from '../lib/http.mjs';

const WEEKLY_URL = 'https://www.cpc.ncep.noaa.gov/data/indices/wksst9120.for';
const ONI_URL = 'https://www.cpc.ncep.noaa.gov/data/indices/oni.ascii.txt';
const SOI_URL = 'https://www.cpc.ncep.noaa.gov/data/indices/soi';

const MONTHS = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];
const HISTORY_YEARS = 5;

// Lines look like " 25NOV2026     28.0 5.9     29.8 4.7     30.1 3.4     30.1 1.6"
// and negative anomalies are glued on: "20.6-0.1". Columns: Nino1+2, Nino3, Nino3.4, Nino4.
export function parseWeekly(text) {
  const rows = [];
  for (const line of text.split(/\r?\n/)) {
    const m = line.match(/^\s*(\d{2})([A-Z]{3})(\d{4})\s+(.*)$/);
    if (!m) continue;
    const month = MONTHS.indexOf(m[2]);
    const nums = m[4].match(/-?\d+\.\d+/g);
    if (month < 0 || !nums || nums.length < 8) continue;
    rows.push({
      date: `${m[3]}-${String(month + 1).padStart(2, '0')}-${m[1]}`,
      sst: Number(nums[4]),
      anom: Number(nums[5]),
      regions: [
        { name: 'Nino 1+2', where: 'off Peru', anom: Number(nums[1]) },
        { name: 'Nino 3', where: 'east Pacific', anom: Number(nums[3]) },
        { name: 'Nino 3.4', where: 'central Pacific', anom: Number(nums[5]) },
        { name: 'Nino 4', where: 'west Pacific', anom: Number(nums[7]) },
      ],
    });
  }
  return rows;
}

// Lines look like "  SON 2026  29.44   2.73"
export function parseOni(text) {
  const rows = [];
  for (const line of text.split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Z]{3})\s+(\d{4})\s+(-?\d+\.\d+)\s+(-?\d+\.\d+)\s*$/);
    if (m) rows.push({ season: m[1], year: Number(m[2]), value: Number(m[4]) });
  }
  return rows;
}

// The file holds two tables (anomaly, then standardized). The standardized one is the usual SOI.
// Missing months are -999.9 and can be glued to the previous value: "-1.9-999.9".
export function parseSoi(text) {
  const start = text.search(/STANDARDIZED\s+DATA/i);
  if (start < 0) throw new Error('SOI file: standardized table not found');
  const rows = [];
  for (const line of text.slice(start).split(/\r?\n/)) {
    const m = line.match(/^(\d{4})(.*)$/);
    if (!m) continue;
    const values = m[2].match(/-?\d+\.\d/g) ?? [];
    values.slice(0, 12).forEach((v, i) => {
      const value = Number(v);
      if (value > -99) rows.push({ month: `${m[1]}-${String(i + 1).padStart(2, '0')}`, value });
    });
  }
  return rows;
}

function classify(anom) {
  const size = Math.abs(anom);
  const status = anom >= 0.5 ? 'El Nino' : anom <= -0.5 ? 'La Nina' : 'Neutral';
  let strength = null;
  if (status !== 'Neutral') {
    strength = size >= 2 ? 'Very strong' : size >= 1.5 ? 'Strong' : size >= 1 ? 'Moderate' : 'Weak';
  }
  return { status, strength };
}

function summarise(status, strength, trend) {
  const moving = { rising: 'warming', falling: 'cooling', steady: 'holding steady' }[trend];
  if (status === 'El Nino') {
    return `${strength} El Nino conditions, ${moving}. For north Queensland this usually means a later, drier wet season and fewer cyclones than average.`;
  }
  if (status === 'La Nina') {
    return `${strength} La Nina conditions, ${moving}. For north Queensland this usually means a wetter wet season and a higher cyclone and flood risk.`;
  }
  return `Neutral conditions, ${moving}. Neither El Nino nor La Nina is steering the season.`;
}

const round1 = (n) => Math.round(n * 10) / 10;

// Groups the ONI record into events: at least five overlapping seasons in a row at or beyond
// +/-0.5 (the usual NOAA definition), then keeps the strongest few by peak value.
export function findEvents(oni, sign, keep) {
  const events = [];
  let run = [];
  const close = (ongoing) => {
    if (run.length >= 5) {
      const peak = run.reduce((best, r) => (sign * r.value > sign * best.value ? r : best));
      const start = run[0].year;
      const end = run.at(-1).year;
      events.push({
        label: start === end ? String(start) : `${start}–${String(end).slice(2)}`,
        peak: peak.value,
        peakSeason: `${peak.season} ${peak.year}`,
        seasons: run.length,
        ongoing,
      });
    }
    run = [];
  };
  for (const row of oni) {
    if (sign * row.value >= 0.5) run.push(row);
    else close(false);
  }
  close(true);
  return events.sort((a, b) => sign * b.peak - sign * a.peak).slice(0, keep);
}

function compare(oniRows, latestOni) {
  if (!latestOni) return null;
  const earlier = oniRows.slice(0, -1).map((r) => r.value);
  if (latestOni.value >= 0.5) {
    const higher = earlier.filter((v) => v > latestOni.value).length;
    return higher === 0
      ? `The 3-month average of ${latestOni.value.toFixed(1)} °C is the highest in records back to 1950.`
      : `The 3-month average of ${latestOni.value.toFixed(1)} °C has been exceeded in only ${higher} earlier seasons since 1950.`;
  }
  if (latestOni.value <= -0.5) {
    const lower = earlier.filter((v) => v < latestOni.value).length;
    return lower === 0
      ? `The 3-month average of ${latestOni.value.toFixed(1)} °C is the lowest in records back to 1950.`
      : `The 3-month average of ${latestOni.value.toFixed(1)} °C has been undercut in only ${lower} earlier seasons since 1950.`;
  }
  return null;
}

export async function getEnso() {
  const [weeklyText, oniText, soiText] = await Promise.all([
    fetchText(WEEKLY_URL),
    fetchText(ONI_URL),
    fetchText(SOI_URL),
  ]);

  const weekly = parseWeekly(weeklyText);
  if (weekly.length < 10) throw new Error('Weekly Nino 3.4 file parsed too few rows');
  const latest = weekly.at(-1);

  // Status uses a 4-week average so one odd week does not flip the badge.
  const last4 = weekly.slice(-4);
  const average = round1(last4.reduce((sum, r) => sum + r.anom, 0) / last4.length);
  const { status, strength } = classify(average);

  const monthAgo = weekly.at(-5) ?? weekly[0];
  const change = round1(latest.anom - monthAgo.anom);
  const trend = change >= 0.2 ? 'rising' : change <= -0.2 ? 'falling' : 'steady';

  const cutoff = `${Number(latest.date.slice(0, 4)) - HISTORY_YEARS}${latest.date.slice(4)}`;
  const history = weekly.filter((r) => r.date >= cutoff).map((r) => ({ date: r.date, anom: r.anom }));

  const oniRows = parseOni(oniText);
  const oni = oniRows.at(-1) ?? null;
  const soiRows = parseSoi(soiText);

  // How long the current status has held, counted in weekly readings.
  let weeksInStatus = 0;
  for (let i = weekly.length - 1; i >= 0; i--) {
    if (classify(weekly[i].anom).status !== status) break;
    weeksInStatus++;
  }

  return {
    status,
    strength,
    trend,
    summary: summarise(status, strength, trend),
    nino34: {
      date: latest.date,
      anom: latest.anom,
      sst: latest.sst,
      fourWeekAverage: average,
      changeOverMonth: change,
      history,
    },
    oni,
    weeksInStatus,
    comparison: compare(oniRows, oni),
    regions: latest.regions,
    // Whole ONI record since 1950, one value per overlapping 3-month season, for the long chart.
    oniSeries: { startYear: oniRows[0]?.year ?? 1950, values: oniRows.map((r) => r.value) },
    strongestElNinos: findEvents(oniRows, 1, 5),
    strongestLaNinas: findEvents(oniRows, -1, 3),
    soi: {
      latest: soiRows.at(-1) ?? null,
      history: soiRows.slice(-HISTORY_YEARS * 12),
    },
  };
}
