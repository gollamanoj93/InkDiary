import { LowerCasePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { DateKey, formatKey } from '../../../core/date-utils';
import { DiaryStore } from '../../../core/diary-store';
import { ALERT_LEAD_LABELS, AlertLead, REPEAT_LABELS, RepeatRule, Todo } from '../../../core/models';
import { ToastService } from '../../../core/toast-service';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';

type Editor = 'reminder' | 'alert';

/** One to-do row, with inline editors for its reminder and its calendar alert. */
@Component({
  selector: 'li[app-todo-item]',
  imports: [LowerCasePipe, Icon, DiaryDatePipe],
  templateUrl: './todo-item.html',
  styleUrl: './todo-item.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class.done]': 'todo().done' },
})
export class TodoItem {
  readonly todo = input.required<Todo>();
  readonly date = input.required<DateKey>();

  protected readonly diary = inject(DiaryStore);
  private readonly toasts = inject(ToastService);

  protected readonly editing = signal<Editor | null>(null);
  protected readonly repeatLabels = REPEAT_LABELS;
  protected readonly leadLabels = ALERT_LEAD_LABELS;
  protected readonly repeatOptions = Object.entries(REPEAT_LABELS) as [RepeatRule, string][];
  protected readonly leadOptions = Object.entries(ALERT_LEAD_LABELS) as [AlertLead, string][];

  protected toggleEditor(editor: Editor): void {
    this.editing.update((current) => (current === editor ? null : editor));
  }

  protected async saveReminder(event: Event, time: string, repeat: string): Promise<void> {
    event.preventDefault();
    if (!time) return;
    if (await this.diary.setReminder(this.date(), this.todo().id, { time, repeat: repeat as RepeatRule })) {
      this.editing.set(null);
      this.toasts.show(`Reminder set for ${time}`, { icon: 'bell' });
    }
  }

  protected async saveAlert(event: Event, date: string, time: string, before: string): Promise<void> {
    event.preventDefault();
    if (!date || !time) return;
    if (await this.diary.setAlert(this.date(), this.todo().id, { date, time, before: before as AlertLead })) {
      this.editing.set(null);
      this.toasts.show(`Calendar alert added on ${formatKey(date, 'short')}`, { icon: 'calendarClock' });
    }
  }

  protected async removeReminder(): Promise<void> {
    if (await this.diary.setReminder(this.date(), this.todo().id, null)) {
      this.editing.set(null);
      this.toasts.show('Reminder removed');
    }
  }

  protected async removeAlert(): Promise<void> {
    if (await this.diary.setAlert(this.date(), this.todo().id, null)) {
      this.editing.set(null);
      this.toasts.show('Calendar alert removed');
    }
  }
}
