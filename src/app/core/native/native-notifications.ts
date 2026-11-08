import { inject, Injectable } from '@angular/core';
import { Router } from '@angular/router';
import { App } from '@capacitor/app';
import { LocalNotifications, LocalNotificationSchema } from '@capacitor/local-notifications';
import { firstValueFrom } from 'rxjs';
import { DataSource } from '../data-source';
import { addDays, DateKey, formatKey, fromKey, toKey } from '../date-utils';
import { DiaryStore } from '../diary-store';
import { ALERT_LEAD_MS, TodoRef } from '../models';
import { appPlatform } from '../platform';

/** How far ahead reminders are handed to the phone. Rescheduled whenever the app opens or something changes. */
const DAYS_AHEAD = 7;
/** iOS keeps at most 64 pending notifications per app. */
const MAX_PENDING = 60;
const CHECK_EVERY_MS = 30_000;

/** A stable positive 31-bit id per reminder occurrence, so rescheduling replaces rather than duplicates. */
function notificationId(key: string): number {
  let hash = 0;
  for (let i = 0; i < key.length; i++) hash = (Math.imul(31, hash) + key.charCodeAt(i)) | 0;
  return Math.abs(hash) % 2_147_483_647 || 1;
}

function at(date: DateKey, time: string): Date {
  const [h, m] = time.split(':').map(Number);
  const d = fromKey(date);
  d.setHours(h, m, 0, 0);
  return d;
}

/**
 * Phone-app reminders: schedules the coming week's reminders and calendar alerts as system
 * notifications, so they appear even when Inkfold is closed. Tapping one opens that day's page.
 */
@Injectable({ providedIn: 'root' })
export class NativeNotifications {
  private readonly source = inject(DataSource);
  private readonly diary = inject(DiaryStore);
  private readonly router = inject(Router);
  private timer: ReturnType<typeof setInterval> | undefined;
  private scheduledRevision = -1;
  private scheduledDay = '';
  private listening = false;

  async start(): Promise<void> {
    if (!this.listening) {
      this.listening = true;
      await LocalNotifications.addListener('localNotificationActionPerformed', ({ notification }) => {
        const date = (notification.extra as { date?: string } | undefined)?.date;
        if (date) void this.router.navigate(['/day', date]);
      });
      await App.addListener('resume', () => void this.reschedule());
    }
    this.scheduledRevision = -1;
    await this.reschedule();
    clearInterval(this.timer);
    // Pick up changes (a new reminder, a to-do ticked off) and the day rolling over.
    this.timer = setInterval(() => {
      if (this.diary.revision() !== this.scheduledRevision || toKey(new Date()) !== this.scheduledDay) void this.reschedule();
    }, CHECK_EVERY_MS);
  }

  async stop(): Promise<void> {
    clearInterval(this.timer);
    this.timer = undefined;
    await this.cancelAll();
  }

  private async reschedule(): Promise<void> {
    this.scheduledRevision = this.diary.revision();
    this.scheduledDay = toKey(new Date());
    const upcoming = await this.collect();
    if (upcoming.length && !(await this.ensurePermission())) return;
    await this.cancelAll();
    if (!upcoming.length) return;
    // Android only schedules to the minute if the person has allowed "Alarms & reminders". Asking
    // for exact timing without it makes the plugin open that settings page on every schedule, so
    // fall back to normal notifications (which can arrive a few minutes late) when it's off.
    const exact = await this.exactAlarmsAllowed();
    await LocalNotifications.schedule({
      notifications: upcoming.slice(0, MAX_PENDING).map((n) => ({ ...n, isExactNotification: exact })),
    });
  }

  private async exactAlarmsAllowed(): Promise<boolean> {
    if (appPlatform() !== 'android') return true;
    try {
      return (await LocalNotifications.checkExactNotificationSetting()).exact_alarm === 'granted';
    } catch {
      return false;
    }
  }

  /** Reminders and alerts from now until DAYS_AHEAD days out, soonest first. */
  private async collect(): Promise<LocalNotificationSchema[]> {
    const now = Date.now();
    const notifications: LocalNotificationSchema[] = [];
    const add = (key: string, when: Date, title: string, todo: TodoRef) => {
      if (when.getTime() <= now) return;
      notifications.push({
        id: notificationId(key),
        title,
        body: todo.text,
        schedule: { at: when, allowWhileIdle: true },
        extra: { date: todo.entryDate },
      });
    };
    for (let i = 0; i <= DAYS_AHEAD; i++) {
      const day = toKey(addDays(new Date(), i));
      try {
        const due = await firstValueFrom(this.source.diary().due(day));
        for (const todo of due.reminders) {
          if (todo.reminder) add(`r:${todo.id}:${day}`, at(day, todo.reminder.time), 'Reminder', todo);
        }
        for (const todo of due.alerts) {
          const alert = todo.alert;
          if (!alert) continue;
          const when = new Date(at(alert.date, alert.time).getTime() - ALERT_LEAD_MS[alert.before]);
          add(`a:${todo.id}:${alert.date}:${alert.time}`, when, `Calendar alert · ${formatKey(alert.date, 'short')} ${alert.time}`, todo);
        }
      } catch {
        return notifications; // Offline: keep what's already scheduled for the days we couldn't read.
      }
    }
    return notifications.sort((a, b) => (a.schedule!.at!.getTime() - b.schedule!.at!.getTime()));
  }

  private async ensurePermission(): Promise<boolean> {
    let status = await LocalNotifications.checkPermissions();
    if (status.display === 'prompt' || status.display === 'prompt-with-rationale') {
      status = await LocalNotifications.requestPermissions();
    }
    return status.display === 'granted';
  }

  private async cancelAll(): Promise<void> {
    const pending = await LocalNotifications.getPending();
    if (pending.notifications.length) {
      await LocalNotifications.cancel({ notifications: pending.notifications.map(({ id }) => ({ id })) });
    }
  }
}
