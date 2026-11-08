import { inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { DataSource } from './data-source';
import { DateKey } from './date-utils';
import { Contact, ContactDraft } from './models';

/** The contact list, loaded once per sign-in (or from this device) and kept in sync with every change. */
@Injectable({ providedIn: 'root' })
export class ContactStore {
  private readonly source = inject(DataSource);
  private readonly contacts = signal<Contact[]>([]);
  readonly all = this.contacts.asReadonly();

  /** The server when signed in, otherwise this device. */
  private get api() {
    return this.source.contacts();
  }

  async load(): Promise<void> {
    this.contacts.set(await firstValueFrom(this.api.list()));
  }

  reset(): void {
    this.contacts.set([]);
  }

  byId(id: string): Contact | undefined {
    return this.contacts().find((c) => c.id === id);
  }

  linkedTo(date: DateKey): Contact[] {
    return this.contacts().filter((c) => c.linkedDate === date);
  }

  /** Creates a contact, or updates the one with `id`. Rejects with the API error on failure. */
  async save(draft: ContactDraft, id?: string): Promise<Contact> {
    const saved = await firstValueFrom(id ? this.api.update(id, draft) : this.api.create(draft));
    this.contacts.update((list) => (id ? list.map((c) => (c.id === id ? saved : c)) : [...list, saved]));
    return saved;
  }

  /** Rejects with the API error on failure. */
  async remove(id: string): Promise<void> {
    await firstValueFrom(this.api.remove(id));
    this.contacts.update((list) => list.filter((c) => c.id !== id));
  }
}
