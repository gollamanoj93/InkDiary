import { inject, Injectable } from '@angular/core';
import { from, Observable } from 'rxjs';
import type { ContactBackend } from '../data-source';
import { Contact, ContactDraft } from '../models';
import { GuestRepository } from './guest-repository';
import { GuestModeError } from './guest-mode-error';

/** Trims every text field, as the server does. */
function clean(draft: ContactDraft): ContactDraft {
  const out = { ...draft };
  for (const key of Object.keys(out) as (keyof ContactDraft)[]) {
    if (typeof out[key] === 'string') (out[key] as string) = (out[key] as string).trim();
  }
  return out;
}

/** The contacts API for people without an account, stored on this device. */
@Injectable({ providedIn: 'root' })
export class LocalContactApi implements ContactBackend {
  private readonly repo = inject(GuestRepository);

  list(): Observable<Contact[]> {
    return from(this.repo.read().then((s) => structuredClone(
      [...s.contacts].sort((a, b) => b.linkedDate.localeCompare(a.linkedDate) || a.name.localeCompare(b.name)),
    )));
  }

  create(draft: ContactDraft): Observable<Contact> {
    return from(this.repo.mutate((s) => {
      const contact: Contact = { ...clean(draft), id: crypto.randomUUID(), createdAt: new Date().toISOString() };
      s.contacts.push(contact);
      return contact;
    }));
  }

  update(id: string, draft: ContactDraft): Observable<Contact> {
    return from(this.repo.mutate((s) => {
      const i = s.contacts.findIndex((c) => c.id === id);
      if (i < 0) throw new GuestModeError('That contact no longer exists.');
      s.contacts[i] = { ...s.contacts[i], ...clean(draft) };
      return s.contacts[i];
    }));
  }

  remove(id: string): Observable<void> {
    return from(this.repo.mutate((s) => {
      s.contacts = s.contacts.filter((c) => c.id !== id);
    }));
  }
}
