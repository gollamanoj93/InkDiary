import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { DateKey } from '../../../core/date-utils';
import { DiaryStore } from '../../../core/diary-store';
import { MOODS } from '../../../core/models';
import { ToastService } from '../../../core/toast-service';
import { Icon } from '../../../shared/icon/icon';

@Component({
  selector: 'app-memory-journal',
  imports: [Icon],
  templateUrl: './memory-journal.html',
  styleUrl: './memory-journal.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MemoryJournal {
  readonly date = input.required<DateKey>();

  protected readonly diary = inject(DiaryStore);
  private readonly toasts = inject(ToastService);

  protected readonly moods = MOODS;
  protected readonly mood = signal<string>(MOODS[0]);

  /** Pinned memories first, otherwise newest first. */
  protected readonly memories = computed(() =>
    [...this.diary.entry(this.date()).memories].sort((a, b) => Number(b.pinned) - Number(a.pinned)),
  );

  protected async save(event: Event, field: HTMLTextAreaElement): Promise<void> {
    event.preventDefault();
    const text = field.value.trim();
    if (!text) return;
    if (await this.diary.addMemory(this.date(), { text, mood: this.mood() })) {
      field.value = '';
      this.toasts.show('Memory saved', { icon: 'book' });
    }
  }
}
