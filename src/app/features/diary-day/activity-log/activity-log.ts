import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { DateKey, timeOfDay } from '../../../core/date-utils';
import { DiaryStore } from '../../../core/diary-store';
import { ACTIVITY_CATEGORIES } from '../../../core/models';
import { Icon } from '../../../shared/icon/icon';

@Component({
  selector: 'app-activity-log',
  imports: [Icon],
  templateUrl: './activity-log.html',
  styleUrl: './activity-log.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ActivityLog {
  readonly date = input.required<DateKey>();

  protected readonly diary = inject(DiaryStore);
  protected readonly categories = ACTIVITY_CATEGORIES;
  protected readonly defaultTime = timeOfDay(new Date());

  protected readonly activities = computed(() =>
    [...this.diary.entry(this.date()).activities].sort((a, b) => a.time.localeCompare(b.time)),
  );

  protected async add(event: Event, time: HTMLInputElement, category: HTMLSelectElement, text: HTMLInputElement): Promise<void> {
    event.preventDefault();
    const value = text.value.trim();
    if (!value || !time.value) return;
    if (await this.diary.addActivity(this.date(), { time: time.value, category: category.value, text: value })) {
      text.value = '';
    }
    text.focus();
  }
}
