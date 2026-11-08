import { TitleCasePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, untracked } from '@angular/core';
import { Router } from '@angular/router';
import {
  addDays, DateKey, formatDate, fromKey, isDateKey, isoWeek, shiftKey, startOfWeek, toKey, todayKey,
} from '../../core/date-utils';
import { DiaryStore } from '../../core/diary-store';
import { CALENDAR_VIEWS, CalendarView } from '../../core/models';
import { ShellState } from '../../core/shell-state';
import { Icon } from '../../shared/icon/icon';
import { TopBar } from '../../shared/top-bar/top-bar';
import { DayView } from './day-view/day-view';
import { MonthView } from './month-view/month-view';
import { WeekView } from './week-view/week-view';

/** Day, week and month calendar, driven by the `view` and `date` query parameters. */
@Component({
  selector: 'app-calendar-page',
  imports: [TitleCasePipe, Icon, TopBar, MonthView, WeekView, DayView],
  templateUrl: './calendar-page.html',
  styleUrl: './calendar-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CalendarPage {
  /** Bound from the query string. */
  readonly view = input<string>();
  readonly date = input<string>();

  private readonly router = inject(Router);
  private readonly shell = inject(ShellState);

  protected readonly views = CALENDAR_VIEWS;
  protected readonly activeView = computed<CalendarView>(() => {
    const v = this.view();
    return CALENDAR_VIEWS.find((x) => x === v) ?? 'month';
  });
  protected readonly selected = computed<DateKey>(() => {
    const d = this.date();
    return isDateKey(d) ? d : todayKey();
  });

  protected readonly heading = computed(() => {
    const d = fromKey(this.selected());
    switch (this.activeView()) {
      case 'month':
        return { main: formatDate(d, 'month'), sub: String(d.getFullYear()) };
      case 'week': {
        const start = startOfWeek(d);
        return {
          main: `Week ${isoWeek(d)}`,
          sub: `${formatDate(start, 'dayShortMonth')} – ${formatDate(addDays(start, 6), 'dayShortMonth')}`,
        };
      }
      case 'day':
        return { main: formatDate(d, 'weekday'), sub: formatDate(d, 'dayShortMonth') };
    }
  });

  /** The dates the current view shows: the six-week month grid, the week, or the day. */
  private readonly visibleRange = computed(() => {
    const d = fromKey(this.selected());
    switch (this.activeView()) {
      case 'month': {
        const start = startOfWeek(new Date(d.getFullYear(), d.getMonth(), 1));
        return { from: toKey(start), to: toKey(addDays(start, 41)) };
      }
      case 'week': {
        const start = startOfWeek(d);
        return { from: toKey(start), to: toKey(addDays(start, 6)) };
      }
      case 'day':
        return { from: this.selected(), to: this.selected() };
    }
  });

  constructor() {
    const diary = inject(DiaryStore);
    effect(() => this.shell.contextDate.set(this.selected()));
    effect(() => {
      const { from, to } = this.visibleRange();
      diary.generation(); // reload after signing in or out
      untracked(() => diary.load(from, to));
    });
  }

  protected setView(view: CalendarView): void {
    this.go(view, this.selected());
  }

  protected step(direction: -1 | 1): void {
    const view = this.activeView();
    if (view === 'month') {
      const d = fromKey(this.selected());
      this.go(view, toKey(new Date(d.getFullYear(), d.getMonth() + direction, 1)));
    } else {
      this.go(view, shiftKey(this.selected(), view === 'week' ? 7 * direction : direction));
    }
  }

  protected goToday(): void {
    this.go(this.activeView(), todayKey());
  }

  private go(view: CalendarView, date: DateKey): void {
    this.router.navigate(['/calendar'], { queryParams: { view, date } });
  }
}
