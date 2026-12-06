// Builds data/report.json. Each section is fetched on its own: if one source fails,
// the previous night's copy of that section is kept and marked stale.

import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

import { getWeather } from './sources/weather.mjs';
import { getEnso } from './sources/enso.mjs';
import { getWarnings } from './sources/warnings.mjs';
import { getNews } from './sources/news.mjs';
import { getMoon } from './sources/moon.mjs';
import { getSpace } from './sources/space.mjs';
import { getExtras } from './sources/extras.mjs';

const SCHEMA_VERSION = 1;
const OUTPUT = resolve(dirname(fileURLToPath(import.meta.url)), '..', 'data', 'report.json');

const SECTIONS = {
  weather: getWeather,
  enso: getEnso,
  warnings: getWarnings,
  news: getNews,
  moon: async () => getMoon(),
  space: getSpace,
  extras: getExtras,
};

async function loadPrevious() {
  try {
    return JSON.parse(await readFile(OUTPUT, 'utf8'));
  } catch {
    return null;
  }
}

async function main() {
  const previous = await loadPrevious();
  const now = new Date().toISOString();
  const report = { schema: SCHEMA_VERSION, generatedAt: now };
  let fresh = 0;

  const names = Object.keys(SECTIONS);
  const results = await Promise.allSettled(names.map((name) => (name === 'news' ? getNews(previous?.news?.data) : SECTIONS[name]())));

  results.forEach((result, i) => {
    const name = names[i];
    if (result.status === 'fulfilled') {
      report[name] = { fetchedAt: now, stale: false, error: null, data: result.value };
      fresh++;
      console.log(`ok     ${name}`);
      return;
    }
    const message = String(result.reason?.message ?? result.reason);
    const old = previous?.[name];
    report[name] = {
      fetchedAt: old?.fetchedAt ?? null,
      stale: true,
      error: message,
      data: old?.data ?? null,
    };
    console.error(`FAILED ${name}: ${message}${old?.data ? ' (kept previous data)' : ''}`);
  });

  if (fresh === 0) {
    console.error('Every source failed; leaving the existing report untouched.');
    process.exit(1);
  }

  await mkdir(dirname(OUTPUT), { recursive: true });
  await writeFile(OUTPUT, JSON.stringify(report, null, 1) + '\n', 'utf8');
  console.log(`Wrote ${OUTPUT} (${fresh}/${names.length} sections fresh)`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
