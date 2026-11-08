import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { DateKey } from '../../../core/date-utils';
import { DiaryStore } from '../../../core/diary-store';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';
import { TodoItem } from '../todo-item/todo-item';

@Component({
  selector: 'app-todo-list',
  imports: [Icon, DiaryDatePipe, TodoItem],
  templateUrl: './todo-list.html',
  styleUrl: './todo-list.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TodoList {
  readonly date = input.required<DateKey>();

  private readonly diary = inject(DiaryStore);

  protected readonly todos = computed(() => this.diary.entry(this.date()).todos);
  protected readonly openCount = computed(() => this.todos().filter((t) => !t.done).length);
  /** Alerts written on other days that land on this one. */
  protected readonly incomingAlerts = computed(() =>
    this.diary.alertsOn(this.date()).filter((t) => t.entryDate !== this.date()),
  );

  protected async add(event: Event, field: HTMLInputElement): Promise<void> {
    event.preventDefault();
    const text = field.value.trim();
    if (!text) return;
    if (await this.diary.addTodo(this.date(), text)) field.value = '';
    field.focus();
  }
}
