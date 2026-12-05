// Moon phase, calculated from the mean synodic month. Accurate to within a few hours.

const SYNODIC_DAYS = 29.530588853;
const KNOWN_NEW_MOON = Date.UTC(2000, 0, 6, 18, 14);

const NAMES = [
  'New moon',
  'Waxing crescent',
  'First quarter',
  'Waxing gibbous',
  'Full moon',
  'Waning gibbous',
  'Last quarter',
  'Waning crescent',
];

export function getMoon(now = new Date()) {
  const days = (now.getTime() - KNOWN_NEW_MOON) / 86400000;
  const age = ((days % SYNODIC_DAYS) + SYNODIC_DAYS) % SYNODIC_DAYS;
  const fraction = age / SYNODIC_DAYS;
  const illumination = Math.round(((1 - Math.cos(2 * Math.PI * fraction)) / 2) * 100);
  const daysToFull = (((0.5 - fraction + 1) % 1) * SYNODIC_DAYS);
  const daysToNew = (1 - fraction) * SYNODIC_DAYS;
  return {
    name: NAMES[Math.round(fraction * 8) % 8],
    fraction: Math.round(fraction * 1000) / 1000,
    illumination,
    ageDays: Math.round(age * 10) / 10,
    daysToFull: Math.round(daysToFull),
    daysToNew: Math.round(daysToNew),
  };
}
