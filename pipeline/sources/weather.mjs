// Bowen weather from Open-Meteo (free, no key).

import { fetchJson } from '../lib/http.mjs';

export const LOCATION = { name: 'Bowen, QLD', latitude: -20.01, longitude: 148.25, timezone: 'Australia/Brisbane' };

// WMO weather codes -> short text and an icon key the app maps to a drawing.
const WMO = {
  0: ['Clear', 'clear'],
  1: ['Mostly clear', 'clear'],
  2: ['Partly cloudy', 'partly'],
  3: ['Overcast', 'cloud'],
  45: ['Fog', 'fog'],
  48: ['Fog', 'fog'],
  51: ['Light drizzle', 'drizzle'],
  53: ['Drizzle', 'drizzle'],
  55: ['Heavy drizzle', 'drizzle'],
  56: ['Freezing drizzle', 'drizzle'],
  57: ['Freezing drizzle', 'drizzle'],
  61: ['Light rain', 'rain'],
  63: ['Rain', 'rain'],
  65: ['Heavy rain', 'rain'],
  66: ['Freezing rain', 'rain'],
  67: ['Freezing rain', 'rain'],
  71: ['Light snow', 'snow'],
  73: ['Snow', 'snow'],
  75: ['Heavy snow', 'snow'],
  77: ['Snow grains', 'snow'],
  80: ['Light showers', 'showers'],
  81: ['Showers', 'showers'],
  82: ['Heavy showers', 'showers'],
  85: ['Snow showers', 'snow'],
  86: ['Snow showers', 'snow'],
  95: ['Thunderstorm', 'storm'],
  96: ['Thunderstorm with hail', 'storm'],
  99: ['Thunderstorm with hail', 'storm'],
};

function describe(code) {
  const [text, icon] = WMO[code] ?? ['Unknown', 'cloud'];
  return { text, icon };
}

const COMPASS = ['N', 'NNE', 'NE', 'ENE', 'E', 'ESE', 'SE', 'SSE', 'S', 'SSW', 'SW', 'WSW', 'W', 'WNW', 'NW', 'NNW'];

function compass(degrees) {
  return COMPASS[Math.round((((degrees % 360) + 360) % 360) / 22.5) % 16];
}

function uvLabel(uv) {
  if (uv == null) return null;
  if (uv < 3) return 'Low';
  if (uv < 6) return 'Moderate';
  if (uv < 8) return 'High';
  if (uv < 11) return 'Very high';
  return 'Extreme';
}

const PAST_DAYS = 31;
const round1 = (n) => Math.round(n * 10) / 10;
const sum = (list) => round1(list.reduce((total, n) => total + (n ?? 0), 0));

// Sea state just off Bowen. Optional: the weather section still builds if this fails.
async function getSea() {
  try {
    const params = new URLSearchParams({
      latitude: String(LOCATION.latitude),
      longitude: String(LOCATION.longitude),
      timezone: LOCATION.timezone,
      current: 'wave_height,wave_direction,wave_period,sea_surface_temperature',
    });
    const data = await fetchJson(`https://marine-api.open-meteo.com/v1/marine?${params}`, { retries: 1 });
    const c = data.current;
    if (!c) return null;
    return {
      temp: c.sea_surface_temperature ?? null,
      waveHeightM: c.wave_height ?? null,
      wavePeriodS: c.wave_period ?? null,
      waveDir: c.wave_direction == null ? null : compass(c.wave_direction),
    };
  } catch {
    return null;
  }
}

// Air quality for Bowen. Optional: the weather section still builds if this fails.
async function getAir() {
  try {
    const params = new URLSearchParams({
      latitude: String(LOCATION.latitude),
      longitude: String(LOCATION.longitude),
      timezone: LOCATION.timezone,
      current: 'pm2_5,pm10,us_aqi,dust',
    });
    const data = await fetchJson(`https://air-quality-api.open-meteo.com/v1/air-quality?${params}`, { retries: 1 });
    const c = data.current;
    if (!c || c.us_aqi == null) return null;
    const aqi = Math.round(c.us_aqi);
    const label =
      aqi <= 50 ? 'Good' : aqi <= 100 ? 'Moderate' : aqi <= 150 ? 'Unhealthy for sensitive people' : aqi <= 200 ? 'Unhealthy' : 'Very unhealthy';
    return { aqi, label, pm25: c.pm2_5 ?? null, pm10: c.pm10 ?? null, dust: c.dust ?? null };
  } catch {
    return null;
  }
}

export async function getWeather() {
  const params = new URLSearchParams({
    latitude: String(LOCATION.latitude),
    longitude: String(LOCATION.longitude),
    timezone: LOCATION.timezone,
    current:
      'is_day,temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,precipitation,pressure_msl,dew_point_2m,cloud_cover',
    hourly: 'temperature_2m,precipitation_probability,precipitation,weather_code,wind_speed_10m,is_day,uv_index',
    daily:
      'weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,uv_index_max,sunrise,sunset,wind_speed_10m_max,wind_gusts_10m_max',
    past_days: String(PAST_DAYS),
    forecast_days: '7',
    forecast_hours: '24',
  });
  const [data, sea, air] = await Promise.all([
    fetchJson(`https://api.open-meteo.com/v1/forecast?${params}`),
    getSea(),
    getAir(),
  ]);
  const c = data.current;
  const d = data.daily;
  if (!c || !d?.time?.length) throw new Error('Open-Meteo response missing current or daily data');

  const today = c.time.slice(0, 10);
  const first = Math.max(0, d.time.indexOf(today));

  // Rain that has already fallen (model estimate for the Bowen grid square, not a gauge).
  const pastRain = d.time.slice(0, first).map((date, i) => ({ date, mm: d.precipitation_sum[i] ?? 0 }));
  const monthStart = `${today.slice(0, 8)}01`;
  const rain = {
    last7Mm: sum(pastRain.slice(-7).map((r) => r.mm)),
    last30Mm: sum(pastRain.slice(-30).map((r) => r.mm)),
    monthToDateMm: sum(pastRain.filter((r) => r.date >= monthStart).map((r) => r.mm)),
    wettestDay: pastRain.slice(-30).reduce((best, r) => (best == null || r.mm > best.mm ? r : best), null),
    history: pastRain.slice(-30),
  };

  const h = data.hourly;
  const hourly = (h?.time ?? []).map((time, i) => ({
    time: time.slice(11),
    temp: h.temperature_2m[i],
    rainChance: h.precipitation_probability[i],
    rainMm: h.precipitation[i],
    windKmh: h.wind_speed_10m[i],
    isDay: h.is_day?.[i] !== 0,
    uv: h.uv_index?.[i] ?? null,
    ...describe(h.weather_code[i]),
  }));

  const daily = d.time.map((date, i) => ({
    date,
    ...describe(d.weather_code[i]),
    max: d.temperature_2m_max[i],
    min: d.temperature_2m_min[i],
    rainMm: d.precipitation_sum[i],
    rainChance: d.precipitation_probability_max[i],
    uvMax: d.uv_index_max[i],
    uvLabel: uvLabel(d.uv_index_max[i]),
    windMaxKmh: d.wind_speed_10m_max[i],
    gustMaxKmh: d.wind_gusts_10m_max[i],
    sunrise: d.sunrise[i].slice(11),
    sunset: d.sunset[i].slice(11),
  })).slice(first);

  return {
    location: LOCATION.name,
    current: {
      time: c.time,
      temp: c.temperature_2m,
      feelsLike: c.apparent_temperature,
      humidity: c.relative_humidity_2m,
      ...describe(c.weather_code),
      windKmh: c.wind_speed_10m,
      windDir: compass(c.wind_direction_10m),
      windDeg: c.wind_direction_10m,
      isDay: c.is_day !== 0,
      precipMm: c.precipitation,
      gustKmh: c.wind_gusts_10m,
      pressureHpa: c.pressure_msl,
      dewPoint: c.dew_point_2m,
      cloudCover: c.cloud_cover,
    },
    hourly,
    daily,
    rain,
    sea,
    air,
  };
}
