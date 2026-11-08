import { inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ContactApi } from '../api/contact-api';
import { DiaryApi } from '../api/diary-api';
import { DocumentApi } from '../api/document-api';
import { documentFileName } from '../models';
import { fileKey, GuestRepository } from './guest-repository';

export interface CopySummary {
  entries: number;
  contacts: number;
  documents: number;
  /** Device id → new account id, for contacts and documents (so links to them can be updated). */
  newIds: Record<string, string>;
}

/**
 * Copies the diary kept on this device into the signed-in account through the regular API, then
 * clears the device copy. If anything fails, the device copy is kept so nothing is lost.
 */
@Injectable({ providedIn: 'root' })
export class DeviceDataCopy {
  private readonly repo = inject(GuestRepository);
  private readonly diary = inject(DiaryApi);
  private readonly contacts = inject(ContactApi);
  private readonly documents = inject(DocumentApi);

  /** Whether this device has entries the person made while trying the app. */
  hasDataToCopy(): Promise<boolean> {
    return this.repo.hasUserData();
  }

  async copyToAccount(): Promise<CopySummary> {
    const state = structuredClone(await this.repo.read());
    const summary: CopySummary = { entries: 0, contacts: 0, documents: 0, newIds: {} };

    for (const [date, entry] of Object.entries(state.entries)) {
      for (const todo of entry.todos) {
        const { id } = await firstValueFrom(this.diary.addTodo(date, todo.text));
        if (todo.done) await firstValueFrom(this.diary.updateTodo(id, { done: true }));
        if (todo.reminder) await firstValueFrom(this.diary.setReminder(id, todo.reminder));
        if (todo.alert) await firstValueFrom(this.diary.setAlert(id, todo.alert));
        summary.entries++;
      }
      for (const activity of entry.activities) {
        await firstValueFrom(this.diary.addActivity(date, { time: activity.time, text: activity.text, category: activity.category }));
        summary.entries++;
      }
      // Stored newest first; create oldest first so the account keeps the same order.
      for (const memory of [...entry.memories].reverse()) {
        const { id } = await firstValueFrom(this.diary.addMemory(date, { text: memory.text, mood: memory.mood }));
        if (memory.pinned) await firstValueFrom(this.diary.updateMemory(id, { pinned: true }));
        summary.entries++;
      }
    }

    for (const { id: oldId, createdAt: _createdAt, ...draft } of state.contacts) {
      summary.newIds[oldId] = (await firstValueFrom(this.contacts.create(draft))).id;
      summary.contacts++;
    }

    for (const doc of state.documents) {
      const file = await this.repo.getFile(fileKey(doc.id, 'file'));
      if (!file) continue;
      const thumbnail = (await this.repo.getFile(fileKey(doc.id, 'thumb'))) ?? null;
      const saved = await firstValueFrom(this.documents.upload(
        { title: doc.title, format: doc.format, pageCount: doc.pageCount, linkedDate: doc.linkedDate, notes: doc.notes },
        file, documentFileName(doc.title, doc.format), thumbnail,
      ));
      summary.newIds[doc.id] = saved.id;
      summary.documents++;
    }

    await this.repo.reset();
    return summary;
  }
}
