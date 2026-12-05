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

export async function getWeather() {
  const params = new URLSearchParams({
    latitude: String(LOCATION.latitude),
    longitude: String(LOCATION.longitude),
    timezone: LOCATION.timezone,
    current:
      'temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m,precipitation',
    daily:
      'weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,uv_index_max,sunrise,sunset,wind_speed_10m_max',
    forecast_days: '7',
  });
  const data = await fetchJson(`https://api.open-meteo.com/v1/forecast?${params}`);
  const c = data.current;
  const d = data.daily;
  if (!c || !d?.time?.length) throw new Error('Open-Meteo response missing current or daily data');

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
    sunrise: d.sunrise[i].slice(11),
    sunset: d.sunset[i].slice(11),
  }));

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
      precipMm: c.precipitation,
    },
    daily,
  };
}
