import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { addDays, DateKey, fromKey, startOfWeek, toKey, todayKey } from '../../../core/date-utils';
import { DiaryStore } from '../../../core/diary-store';
import { DiaryEntry, Memory, TodoRef } from '../../../core/models';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';

interface WeekDay {
  key: DateKey;
  day: number;
  entry: DiaryEntry;
  alerts: TodoRef[];
  memory: Memory | undefined;
}

@Component({
  selector: 'app-week-view',
  imports: [RouterLink, Icon, DiaryDatePipe],
  templateUrl: './week-view.html',
  styleUrl: './week-view.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WeekView {
  readonly date = input.required<DateKey>();

  private readonly diary = inject(DiaryStore);
  protected readonly today = todayKey();

  protected readonly days = computed<WeekDay[]>(() => {
    const monday = startOfWeek(fromKey(this.date()));
    return Array.from({ length: 7 }, (_, i) => {
      const d = addDays(monday, i);
      const key = toKey(d);
      const entry = this.diary.entry(key);
      return { key, day: d.getDate(), entry, alerts: this.diary.alertsOn(key), memory: entry.memories[0] };
    });
  });
}
