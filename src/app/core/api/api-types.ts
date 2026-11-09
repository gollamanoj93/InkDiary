import { DateKey } from '../date-utils';
import { Activity, Contact, Memory, TodoRef } from '../models';

/** Response and request shapes of the Inkfold API (see backend/…/*Dtos.java). */

export interface UserDto {
  id: string;
  email: string;
  displayName: string;
  /** True while the example entries created at sign-up are still in place. */
  sampleData: boolean;
  /** True once the person opened the confirmation (or a password reset) link sent to their email. */
  emailVerified: boolean;
}

export interface ActivityDto extends Activity {
  entryDate: DateKey;
}

export interface MemoryDto extends Memory {
  entryDate: DateKey;
}

export interface DiaryEntryDto {
  todos: TodoRef[];
  activities: ActivityDto[];
  memories: MemoryDto[];
}

export interface DiaryRangeDto {
  from: DateKey;
  to: DateKey;
  /** Only dates that have something are present. */
  entries: Record<DateKey, DiaryEntryDto>;
  /** To-dos whose calendar alert lands in the range. */
  alerts: TodoRef[];
  /** Daily or weekday reminders that started on or before `to`. */
  repeatingReminders: TodoRef[];
}

export interface DueDto {
  date: DateKey;
  reminders: TodoRef[];
  alerts: TodoRef[];
}

export interface ContactDto extends Omit<Contact, 'followUp'> {
  followUp: DateKey | null;
}

export type ContactRequest = Omit<ContactDto, 'id' | 'createdAt'>;
