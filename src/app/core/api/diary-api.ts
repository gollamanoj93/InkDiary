import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';
import { DateKey } from '../date-utils';
import { CalendarAlert, Reminder, TodoRef } from '../models';
import { ActivityDto, DiaryRangeDto, DueDto, MemoryDto } from './api-types';

@Injectable({ providedIn: 'root' })
export class DiaryApi {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiBaseUrl;

  /** Entries, alerts and repeating reminders for a range of at most 62 days. */
  range(from: DateKey, to: DateKey) {
    return this.http.get<DiaryRangeDto>(`${this.base}/diary`, { params: { from, to } });
  }

  due(date: DateKey) {
    return this.http.get<DueDto>(`${this.base}/reminders/due`, { params: { date } });
  }

  addTodo(date: DateKey, text: string) {
    return this.http.post<TodoRef>(`${this.base}/diary/${date}/todos`, { text });
  }

  updateTodo(id: string, changes: { text?: string; done?: boolean }) {
    return this.http.patch<TodoRef>(this.todoUrl(id), changes);
  }

  setReminder(id: string, reminder: Reminder) {
    return this.http.put<TodoRef>(`${this.todoUrl(id)}/reminder`, reminder);
  }

  clearReminder(id: string) {
    return this.http.delete<TodoRef>(`${this.todoUrl(id)}/reminder`);
  }

  setAlert(id: string, alert: CalendarAlert) {
    return this.http.put<TodoRef>(`${this.todoUrl(id)}/alert`, alert);
  }

  clearAlert(id: string) {
    return this.http.delete<TodoRef>(`${this.todoUrl(id)}/alert`);
  }

  deleteTodo(id: string) {
    return this.http.delete<void>(this.todoUrl(id));
  }

  addActivity(date: DateKey, activity: { time: string; text: string; category: string }) {
    return this.http.post<ActivityDto>(`${this.base}/diary/${date}/activities`, activity);
  }

  deleteActivity(id: string) {
    return this.http.delete<void>(`${this.base}/activities/${encodeURIComponent(id)}`);
  }

  addMemory(date: DateKey, memory: { text: string; mood: string }) {
    return this.http.post<MemoryDto>(`${this.base}/diary/${date}/memories`, memory);
  }

  updateMemory(id: string, changes: { text?: string; mood?: string; pinned?: boolean }) {
    return this.http.patch<MemoryDto>(`${this.base}/memories/${encodeURIComponent(id)}`, changes);
  }

  deleteMemory(id: string) {
    return this.http.delete<void>(`${this.base}/memories/${encodeURIComponent(id)}`);
  }

  private todoUrl(id: string): string {
    return `${this.base}/todos/${encodeURIComponent(id)}`;
  }
}
