/** Diary dates are stored as local calendar keys in the form YYYY-MM-DD. */
export type DateKey = string;

export type DateStyle = 'short' | 'long' | 'weekday' | 'month' | 'shortMonth' | 'monthYear' | 'dayMonth' | 'dayShortMonth';

const LOCALE = 'en-GB';
const FORMATS: Record<DateStyle, Intl.DateTimeFormatOptions> = {
  short: { weekday: 'short', day: 'numeric', month: 'short' },
  long: { day: 'numeric', month: 'long', year: 'numeric' },
  weekday: { weekday: 'long' },
  month: { month: 'long' },
  shortMonth: { month: 'short' },
  monthYear: { month: 'long', year: 'numeric' },
  dayMonth: { day: 'numeric', month: 'long' },
  dayShortMonth: { day: 'numeric', month: 'short' },
};

const pad = (n: number) => String(n).padStart(2, '0');

export const toKey = (d: Date): DateKey => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;

export function fromKey(key: DateKey): Date {
  const [y, m, d] = key.split('-').map(Number);
  return new Date(y, m - 1, d);
}

export function isDateKey(value: unknown): value is DateKey {
  return typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value) && !isNaN(fromKey(value).getTime());
}

export const todayKey = (): DateKey => toKey(new Date());

export function addDays(d: Date, days: number): Date {
  const next = new Date(d);
  next.setDate(next.getDate() + days);
  return next;
}

export const shiftKey = (key: DateKey, days: number): DateKey => toKey(addDays(fromKey(key), days));

/** Weeks start on Monday, matching ISO week numbering. */
export const startOfWeek = (d: Date): Date => addDays(d, -((d.getDay() + 6) % 7));

export function isoWeek(d: Date): number {
  const t = new Date(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()));
  const weekday = t.getUTCDay() || 7;
  t.setUTCDate(t.getUTCDate() + 4 - weekday);
  const yearStart = new Date(Date.UTC(t.getUTCFullYear(), 0, 1));
  return Math.ceil(((t.getTime() - yearStart.getTime()) / 86_400_000 + 1) / 7);
}

export function dayOfYear(d: Date): number {
  const start = new Date(d.getFullYear(), 0, 1);
  const day = new Date(d.getFullYear(), d.getMonth(), d.getDate());
  return Math.round((day.getTime() - start.getTime()) / 86_400_000) + 1;
}

export const daysInYear = (year: number): number => (new Date(year, 1, 29).getMonth() === 1 ? 366 : 365);

export const timeOfDay = (d: Date): string => `${pad(d.getHours())}:${pad(d.getMinutes())}`;

export const formatKey = (key: DateKey, style: DateStyle): string => formatDate(fromKey(key), style);

export const formatDate = (d: Date, style: DateStyle): string => d.toLocaleDateString(LOCALE, FORMATS[style]);
