import { inject, Injectable } from '@angular/core';
import { from, Observable, of, throwError } from 'rxjs';
import { DocumentChanges, DocumentUpload } from '../api/document-api';
import type { DocumentBackend } from '../data-source';
import { DocumentShare, ScannedDocument, ShareDuration } from '../models';
import { fileKey, GuestRepository } from './guest-repository';
import { GuestModeError } from './guest-mode-error';

const CONTENT_TYPES = { pdf: 'application/pdf', jpeg: 'image/jpeg', png: 'image/png' } as const;

const NEEDS_ACCOUNT = 'Share links need an account, because the file has to be stored online. Download it or use Share… instead, or sign in.';

/** Scanned documents for people without an account: details in the device diary, files as blobs in IndexedDB. */
@Injectable({ providedIn: 'root' })
export class LocalDocumentApi implements DocumentBackend {
  private readonly repo = inject(GuestRepository);

  list(): Observable<ScannedDocument[]> {
    return from(this.repo.read().then((s) => structuredClone(s.documents)));
  }

  upload(details: DocumentUpload, file: Blob, _fileName: string, thumbnail: Blob | null): Observable<ScannedDocument> {
    return from((async () => {
      const id = crypto.randomUUID();
      await this.repo.putFile(fileKey(id, 'file'), file);
      if (thumbnail) await this.repo.putFile(fileKey(id, 'thumb'), thumbnail);
      const now = new Date().toISOString();
      const doc: ScannedDocument = {
        id,
        title: details.title.trim(),
        format: details.format,
        contentType: CONTENT_TYPES[details.format],
        sizeBytes: file.size,
        pageCount: details.format === 'pdf' ? details.pageCount : 1,
        linkedDate: details.linkedDate,
        notes: details.notes.trim(),
        hasThumbnail: !!thumbnail,
        createdAt: now,
        updatedAt: now,
      };
      return this.repo.mutate((s) => {
        s.documents.push(doc);
        return doc;
      });
    })());
  }

  update(id: string, changes: DocumentChanges): Observable<ScannedDocument> {
    return from(this.repo.mutate((s) => {
      const doc = s.documents.find((d) => d.id === id);
      if (!doc) throw new GuestModeError('That document no longer exists.');
      Object.assign(doc, { title: changes.title.trim(), linkedDate: changes.linkedDate, notes: changes.notes.trim(), updatedAt: new Date().toISOString() });
      return doc;
    }));
  }

  remove(id: string): Observable<void> {
    return from((async () => {
      await this.repo.mutate((s) => {
        s.documents = s.documents.filter((d) => d.id !== id);
      });
      await this.repo.deleteFile(fileKey(id, 'file'));
      await this.repo.deleteFile(fileKey(id, 'thumb'));
    })());
  }

  file(id: string): Observable<Blob> {
    return from(this.blob(id, 'file'));
  }

  thumbnail(id: string): Observable<Blob> {
    return from(this.blob(id, 'thumb'));
  }

  shares(_id: string): Observable<DocumentShare[]> {
    return of([]);
  }

  createShare(_id: string, _expiresIn: ShareDuration): Observable<DocumentShare> {
    return throwError(() => new GuestModeError(NEEDS_ACCOUNT));
  }

  revokeShare(_id: string, _shareId: string): Observable<void> {
    return throwError(() => new GuestModeError(NEEDS_ACCOUNT));
  }

  private async blob(id: string, kind: 'file' | 'thumb'): Promise<Blob> {
    const blob = await this.repo.getFile(fileKey(id, kind));
    if (!blob) throw new GuestModeError('That file isn’t on this device any more.');
    return blob;
  }
}
