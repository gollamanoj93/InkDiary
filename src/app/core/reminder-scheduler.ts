import { DestroyRef, inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { DueDto } from './api/api-types';
import { DataSource } from './data-source';
import { formatKey, fromKey, timeOfDay, toKey } from './date-utils';
import { DiaryStore } from './diary-store';
import { NativeNotifications } from './native/native-notifications';
import { isNativeApp } from './platform';
import { ALERT_LEAD_MS } from './models';
import { ToastService } from './toast-service';

const CHECK_EVERY_MS = 20_000;
const REFRESH_EVERY_MS = 5 * 60_000;

/**
 * Shows reminders and calendar alerts as in-app toasts while the diary is open. Today's due list
 * comes from the API (or this device) and is refreshed every few minutes, at midnight and after any change.
 */
@Injectable({ providedIn: 'root' })
export class ReminderScheduler {
  private readonly source = inject(DataSource);
  private readonly diary = inject(DiaryStore);
  private readonly toasts = inject(ToastService);
  private readonly native = inject(NativeNotifications);
  private readonly fired = new Set<string>();
  private timer: ReturnType<typeof setInterval> | undefined;
  private due: DueDto | null = null;
  private fetchedAt = 0;
  private fetchedRevision = -1;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stop());
  }

  start(): void {
    // The phone apps use real system notifications, which appear even when Inkfold is closed.
    if (isNativeApp()) {
      void this.native.start().catch(() => undefined);
      return;
    }
    if (this.timer) return;
    void this.check();
    this.timer = setInterval(() => void this.check(), CHECK_EVERY_MS);
  }

  stop(): void {
    if (isNativeApp()) {
      void this.native.stop().catch(() => undefined);
      return;
    }
    clearInterval(this.timer);
    this.timer = undefined;
    this.due = null;
    this.fired.clear();
  }

  private async check(): Promise<void> {
    const now = new Date();
    const today = toKey(now);
    const stale =
      !this.due ||
      this.due.date !== today ||
      Date.now() - this.fetchedAt > REFRESH_EVERY_MS ||
      this.fetchedRevision !== this.diary.revision();
    if (stale) {
      try {
        this.fetchedRevision = this.diary.revision();
        this.due = await firstValueFrom(this.source.diary().due(today));
        this.fetchedAt = Date.now();
      } catch {
        return;
      }
    }
    if (!this.due || !this.timer) return;
    const minute = timeOfDay(now);

    for (const todo of this.due.reminders) {
      if (todo.reminder?.time !== minute) continue;
      this.fireOnce(`reminder:${todo.id}:${today}:${minute}`, () =>
        this.toasts.show(todo.text, { title: 'Reminder', tone: 'alert', icon: 'bell' }),
      );
    }

    for (const todo of this.due.alerts) {
      const alert = todo.alert;
      if (!alert) continue;
      const [h, m] = alert.time.split(':').map(Number);
      const at = fromKey(alert.date);
      at.setHours(h, m);
      const notifyAt = new Date(at.getTime() - ALERT_LEAD_MS[alert.before]);
      if (toKey(notifyAt) !== today || timeOfDay(notifyAt) !== minute) continue;
      this.fireOnce(`alert:${todo.id}:${today}:${minute}`, () =>
        this.toasts.show(todo.text, {
          title: `Calendar alert · ${formatKey(alert.date, 'short')} ${alert.time}`,
          tone: 'alert',
          icon: 'calendarClock',
        }),
      );
    }
  }

  private fireOnce(key: string, fire: () => void): void {
    if (this.fired.has(key)) return;
    this.fired.add(key);
    fire();
  }
}
