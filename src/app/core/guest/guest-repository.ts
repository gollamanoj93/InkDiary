import { inject, Injectable } from '@angular/core';
import { ActivityDto, MemoryDto } from '../api/api-types';
import { DateKey } from '../date-utils';
import { Contact, ScannedDocument, TodoRef } from '../models';
import { GuestDatabase } from './guest-database';
import { guestSampleState } from './guest-sample-data';

export interface GuestEntry {
  todos: TodoRef[];
  activities: ActivityDto[];
  /** Newest first. */
  memories: MemoryDto[];
}

/** Everything in the device-only diary. Scanned files are stored separately, keyed by document id. */
export interface GuestState {
  version: 1;
  entries: Record<DateKey, GuestEntry>;
  contacts: Contact[];
  documents: ScannedDocument[];
  /** True while the example entries are still in place. */
  sampleData: boolean;
  /** True once the person has added or changed anything, so there is something worth copying to an account. */
  edited: boolean;
}

const STATE_KEY = 'state';

export const fileKey = (documentId: string, kind: 'file' | 'thumb') => `${documentId}:${kind}`;

/**
 * The diary kept on this device for people using Inkfold without an account. Changes run one at a
 * time and are saved before they resolve; callers receive copies, never the live state.
 */
@Injectable({ providedIn: 'root' })
export class GuestRepository {
  private readonly db = inject(GuestDatabase);
  private state: Promise<GuestState> | null = null;
  private queue: Promise<unknown> = Promise.resolve();

  read(): Promise<GuestState> {
    this.state ??= this.load();
    return this.state;
  }

  /** Applies a change and saves it. Returns a copy of whatever the change returns. */
  mutate<T>(change: (state: GuestState) => T, options: { userEdit?: boolean } = {}): Promise<T> {
    const run = this.queue.then(async () => {
      const state = await this.read();
      const result = change(state);
      if (options.userEdit !== false) state.edited = true;
      await this.db.put('kv', STATE_KEY, state);
      return result === undefined ? result : (structuredClone(result) as T);
    });
    this.queue = run.catch(() => undefined);
    return run;
  }

  /** Whether the person created anything here that they would want copied into an account. */
  async hasUserData(): Promise<boolean> {
    const s = await this.read();
    const hasEntries = Object.values(s.entries).some((e) => e.todos.length || e.activities.length || e.memories.length);
    return s.edited && (hasEntries || s.contacts.length > 0 || s.documents.length > 0);
  }

  /** Removes the diary entries and contacts (documents stay), like clearing examples in an account. */
  clearEntries(): Promise<void> {
    return this.mutate((s) => {
      s.entries = {};
      s.contacts = [];
      s.sampleData = false;
    }, { userEdit: false });
  }

  putFile(key: string, blob: Blob): Promise<void> {
    return this.db.put('files', key, blob);
  }

  getFile(key: string): Promise<Blob | undefined> {
    return this.db.get<Blob>('files', key);
  }

  deleteFile(key: string): Promise<void> {
    return this.db.delete('files', key);
  }

  /** Deletes everything on this device. The next read starts again with example entries. */
  async reset(): Promise<void> {
    await this.queue;
    await this.db.clear('files');
    await this.db.delete('kv', STATE_KEY);
    this.state = null;
  }

  private async load(): Promise<GuestState> {
    const saved = await this.db.get<GuestState>('kv', STATE_KEY);
    if (saved?.version === 1) return saved;
    const fresh = guestSampleState(new Date());
    await this.db.put('kv', STATE_KEY, fresh);
    return fresh;
  }
}
