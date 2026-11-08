import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ContactStore } from '../../../core/contact-store';
import { DateKey, dayOfYear, daysInYear, fromKey, isoWeek } from '../../../core/date-utils';
import { DiaryStore } from '../../../core/diary-store';
import { REPEAT_LABELS } from '../../../core/models';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';

type TimelineKind = 'activity' | 'reminder' | 'alert';

interface TimelineRow {
  id: string;
  time: string;
  kind: TimelineKind;
  text: string;
  tag: string;
}

@Component({
  selector: 'app-day-view',
  imports: [RouterLink, Icon, DiaryDatePipe],
  templateUrl: './day-view.html',
  styleUrl: './day-view.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DayView {
  readonly date = input.required<DateKey>();

  private readonly diary = inject(DiaryStore);
  private readonly contacts = inject(ContactStore);

  protected readonly entry = computed(() => this.diary.entry(this.date()));

  /** Activities, reminders and calendar alerts for the day, in time order. */
  protected readonly timeline = computed<TimelineRow[]>(() => {
    const date = this.date();
    const rows: TimelineRow[] = [
      ...this.entry().activities.map((a) => ({ id: a.id, time: a.time, kind: 'activity' as const, text: a.text, tag: a.category })),
      ...this.diary.remindersOn(date).map((t) => ({
        id: `r-${t.id}`, time: t.reminder!.time, kind: 'reminder' as const, text: t.text, tag: REPEAT_LABELS[t.reminder!.repeat],
      })),
      ...this.diary.alertsOn(date).map((t) => ({
        id: `a-${t.id}`, time: t.alert!.time, kind: 'alert' as const, text: t.text, tag: 'Calendar alert',
      })),
    ];
    return rows.sort((a, b) => a.time.localeCompare(b.time));
  });

  protected readonly stats = computed(() => {
    const d = fromKey(this.date());
    const e = this.entry();
    return {
      dayOfYear: dayOfYear(d),
      daysInYear: daysInYear(d.getFullYear()),
      week: isoWeek(d),
      openTodos: e.todos.filter((t) => !t.done).length,
      totalTodos: e.todos.length,
      activities: e.activities.length,
      memories: e.memories.length,
      contacts: this.contacts.linkedTo(this.date()).length,
    };
  });
}
