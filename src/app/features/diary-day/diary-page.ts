import { ChangeDetectionStrategy, Component, computed, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DateKey, dayOfYear, daysInYear, fromKey, isDateKey, isoWeek, shiftKey, todayKey } from '../../core/date-utils';
import { DiaryStore } from '../../core/diary-store';
import { ShellState } from '../../core/shell-state';
import { Icon } from '../../shared/icon/icon';
import { DiaryDatePipe } from '../../shared/pipes/diary-date-pipe';
import { TopBar } from '../../shared/top-bar/top-bar';
import { ActivityLog } from './activity-log/activity-log';
import { DayContacts } from './day-contacts/day-contacts';
import { DayDocuments } from './day-documents/day-documents';
import { MemoryJournal } from './memory-journal/memory-journal';
import { TodoList } from './todo-list/todo-list';

/** The diary page for one date: to-dos, activities, memories and the people added that day. */
@Component({
  selector: 'app-diary-page',
  imports: [RouterLink, Icon, DiaryDatePipe, TopBar, TodoList, ActivityLog, MemoryJournal, DayContacts, DayDocuments],
  templateUrl: './diary-page.html',
  styleUrl: './diary-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DiaryPage {
  /** Bound from the `:date` route parameter. */
  readonly date = input<string>();

  private readonly shell = inject(ShellState);

  protected readonly day = computed<DateKey>(() => {
    const d = this.date();
    return isDateKey(d) ? d : todayKey();
  });
  protected readonly previous = computed(() => shiftKey(this.day(), -1));
  protected readonly next = computed(() => shiftKey(this.day(), 1));
  protected readonly isToday = computed(() => this.day() === todayKey());
  protected readonly meta = computed(() => {
    const d = fromKey(this.day());
    return { dayOfYear: dayOfYear(d), daysInYear: daysInYear(d.getFullYear()), week: isoWeek(d) };
  });

  constructor() {
    const diary = inject(DiaryStore);
    effect(() => this.shell.contextDate.set(this.day()));
    effect(() => {
      const day = this.day();
      diary.generation(); // reload after signing in or out
      untracked(() => diary.load(day, day));
    });
  }
}
