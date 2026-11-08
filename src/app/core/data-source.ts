import { inject, Injectable, signal } from '@angular/core';
import { ContactApi } from './api/contact-api';
import { DiaryApi } from './api/diary-api';
import { DocumentApi } from './api/document-api';
import { LocalContactApi } from './guest/local-contact-api';
import { LocalDiaryApi } from './guest/local-diary-api';
import { LocalDocumentApi } from './guest/local-document-api';

/** The public methods of each API, so the server version and the on-device version are interchangeable. */
export type DiaryBackend = { [K in keyof DiaryApi]: DiaryApi[K] };
export type ContactBackend = { [K in keyof ContactApi]: ContactApi[K] };
export type DocumentBackend = { [K in keyof DocumentApi]: DocumentApi[K] };

/** Where the diary lives: on this device (no account) or on the Inkfold server (signed in). */
export type DataMode = 'device' | 'account';

/** Hands each store the right backend for the current mode. The session switches the mode. */
@Injectable({ providedIn: 'root' })
export class DataSource {
  private readonly remote = { diary: inject(DiaryApi), contacts: inject(ContactApi), documents: inject(DocumentApi) };
  private readonly local = { diary: inject(LocalDiaryApi), contacts: inject(LocalContactApi), documents: inject(LocalDocumentApi) };

  readonly mode = signal<DataMode>('device');

  diary(): DiaryBackend {
    return this.mode() === 'account' ? this.remote.diary : this.local.diary;
  }

  contacts(): ContactBackend {
    return this.mode() === 'account' ? this.remote.contacts : this.local.contacts;
  }

  documents(): DocumentBackend {
    return this.mode() === 'account' ? this.remote.documents : this.local.documents;
  }
}
