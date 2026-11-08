import { DateKey } from './date-utils';

export type CalendarView = 'day' | 'week' | 'month';
export const CALENDAR_VIEWS: readonly CalendarView[] = ['day', 'week', 'month'];

export type RepeatRule = 'none' | 'daily' | 'weekdays';
export type AlertLead = '0' | '10m' | '1h' | '1d' | '1w';

/** A time-of-day nudge for a to-do, optionally repeating. */
export interface Reminder {
  time: string;
  repeat: RepeatRule;
}

/** An alert that is placed on a calendar date, shown in every calendar view. */
export interface CalendarAlert {
  date: DateKey;
  time: string;
  before: AlertLead;
}

export interface Todo {
  id: string;
  text: string;
  done: boolean;
  reminder: Reminder | null;
  alert: CalendarAlert | null;
}

/** A to-do together with the diary date it was written on. */
export interface TodoRef extends Todo {
  entryDate: DateKey;
}

export interface Activity {
  id: string;
  time: string;
  text: string;
  category: string;
}

export interface Memory {
  id: string;
  text: string;
  mood: string;
  pinned: boolean;
}

export interface DiaryEntry {
  todos: Todo[];
  activities: Activity[];
  memories: Memory[];
}

export interface Contact {
  id: string;
  /** The diary date the contact is linked to (the day it was added from). */
  linkedDate: DateKey;
  name: string;
  company: string;
  role: string;
  tags: string;
  purpose: string;
  howMet: string;
  reference: string;
  followUp: DateKey | '';
  phone: string;
  email: string;
  address: string;
  notes: string;
  createdAt: string;
}

export type ContactDraft = Omit<Contact, 'id' | 'createdAt'>;

export const REPEAT_LABELS: Record<RepeatRule, string> = {
  none: 'Once',
  daily: 'Every day',
  weekdays: 'Weekdays',
};

export const ALERT_LEAD_LABELS: Record<AlertLead, string> = {
  '0': 'At time of event',
  '10m': '10 minutes before',
  '1h': '1 hour before',
  '1d': '1 day before',
  '1w': '1 week before',
};

export const ALERT_LEAD_MS: Record<AlertLead, number> = {
  '0': 0,
  '10m': 10 * 60_000,
  '1h': 60 * 60_000,
  '1d': 24 * 60 * 60_000,
  '1w': 7 * 24 * 60 * 60_000,
};

export const MOODS = ['Grateful', 'Calm', 'Joyful', 'Proud', 'Tired', 'Reflective'] as const;
export const ACTIVITY_CATEGORIES = ['Work', 'Health', 'Family', 'Errands', 'Leisure', 'Learning'] as const;
export const HOW_MET_OPTIONS = ['Meeting', 'Lunch', 'Call', 'Event', 'Site visit', 'Appointment', 'Introduced', 'Online'] as const;

export type DocumentFormat = 'pdf' | 'jpeg' | 'png';

/** A scanned document stored on the server. */
export interface ScannedDocument {
  id: string;
  title: string;
  format: DocumentFormat;
  contentType: string;
  sizeBytes: number;
  pageCount: number;
  /** The diary date it's linked to, or '' when it isn't linked. */
  linkedDate: DateKey | '';
  notes: string;
  hasThumbnail: boolean;
  createdAt: string;
  updatedAt: string;
}

export type ShareDuration = '1h' | '1d' | '7d';

export interface DocumentShare {
  id: string;
  expiresAt: string;
  createdAt: string;
  /** Only present right after the link is created; the server can't show it again. */
  url: string | null;
}

export const DOCUMENT_FORMAT_LABELS: Record<DocumentFormat, string> = {
  pdf: 'PDF',
  jpeg: 'JPEG image',
  png: 'PNG image',
};

export const SHARE_DURATION_LABELS: Record<ShareDuration, string> = {
  '1h': '1 hour',
  '1d': '1 day',
  '7d': '7 days',
};

/** Largest file the server accepts for one document. */
export const MAX_DOCUMENT_BYTES = 20 * 1024 * 1024;

/** A safe file name from a title, matching the server's: "Electricity bill.pdf". */
export function documentFileName(title: string, format: DocumentFormat): string {
  const base = title.replace(/[^\p{L}\p{N} ._()-]/gu, '_').trim().slice(0, 100).trim() || 'document';
  return base + (format === 'pdf' ? '.pdf' : format === 'jpeg' ? '.jpg' : '.png');
}

export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}
