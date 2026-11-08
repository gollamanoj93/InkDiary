import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { addDays, DateKey, fromKey, isoWeek, startOfWeek, toKey, todayKey } from '../../../core/date-utils';
import { DiaryStore } from '../../../core/diary-store';
import { Todo } from '../../../core/models';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';

interface MonthCell {
  key: DateKey;
  day: number;
  outside: boolean;
  preview: Todo[];
  total: number;
  open: number;
  alerts: number;
  memories: number;
}

interface MonthWeek {
  number: number;
  cells: MonthCell[];
}

@Component({
  selector: 'app-month-view',
  imports: [RouterLink, Icon, DiaryDatePipe],
  templateUrl: './month-view.html',
  styleUrl: './month-view.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MonthView {
  readonly date = input.required<DateKey>();

  private readonly diary = inject(DiaryStore);
  protected readonly today = todayKey();
  protected readonly weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

  protected readonly weeks = computed<MonthWeek[]>(() => {
    const anchor = fromKey(this.date());
    const month = anchor.getMonth();
    const gridStart = startOfWeek(new Date(anchor.getFullYear(), month, 1));
    const weeks: MonthWeek[] = [];
    for (let w = 0; w < 6; w++) {
      const weekStart = addDays(gridStart, w * 7);
      if (w > 3 && weekStart.getMonth() !== month) break;
      weeks.push({
        number: isoWeek(weekStart),
        cells: Array.from({ length: 7 }, (_, i) => this.cell(addDays(weekStart, i), month)),
      });
    }
    return weeks;
  });

  private cell(d: Date, month: number): MonthCell {
    const key = toKey(d);
    const entry = this.diary.entry(key);
    return {
      key,
      day: d.getDate(),
      outside: d.getMonth() !== month,
      preview: entry.todos.slice(0, 2),
      total: entry.todos.length,
      open: entry.todos.filter((t) => !t.done).length,
      alerts: this.diary.alertsOn(key).length,
      memories: entry.memories.length,
    };
  }
}
