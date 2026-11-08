import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { DateKey } from '../date-utils';
import { DocumentFormat, DocumentShare, ScannedDocument, ShareDuration } from '../models';

interface DocumentDto extends Omit<ScannedDocument, 'linkedDate'> {
  linkedDate: DateKey | null;
}

export interface DocumentUpload {
  title: string;
  format: DocumentFormat;
  pageCount: number;
  linkedDate: DateKey | '';
  notes: string;
}

export interface DocumentChanges {
  title: string;
  linkedDate: DateKey | '';
  notes: string;
}

/** The app uses '' for "not linked to a date"; the API uses null. */
const fromDto = (dto: DocumentDto): ScannedDocument => ({ ...dto, linkedDate: dto.linkedDate ?? '' });

@Injectable({ providedIn: 'root' })
export class DocumentApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiBaseUrl}/documents`;

  list() {
    return this.http.get<DocumentDto[]>(this.base).pipe(map((list) => list.map(fromDto)));
  }

  /** Sends the file, an optional JPEG preview and the details as one multipart request. */
  upload(details: DocumentUpload, file: Blob, fileName: string, thumbnail: Blob | null) {
    const form = new FormData();
    form.append('file', file, fileName);
    if (thumbnail) form.append('thumbnail', thumbnail, 'thumbnail.jpg');
    const metadata = { ...details, linkedDate: details.linkedDate || null, notes: details.notes || null };
    form.append('metadata', new Blob([JSON.stringify(metadata)], { type: 'application/json' }));
    return this.http.post<DocumentDto>(this.base, form).pipe(map(fromDto));
  }

  update(id: string, changes: DocumentChanges) {
    const body = { ...changes, linkedDate: changes.linkedDate || null };
    return this.http.put<DocumentDto>(this.url(id), body).pipe(map(fromDto));
  }

  remove(id: string) {
    return this.http.delete<void>(this.url(id));
  }

  file(id: string) {
    return this.http.get(`${this.url(id)}/file`, { responseType: 'blob' });
  }

  thumbnail(id: string) {
    return this.http.get(`${this.url(id)}/thumbnail`, { responseType: 'blob' });
  }

  shares(id: string) {
    return this.http.get<DocumentShare[]>(`${this.url(id)}/shares`);
  }

  createShare(id: string, expiresIn: ShareDuration) {
    return this.http.post<DocumentShare>(`${this.url(id)}/shares`, { expiresIn });
  }

  revokeShare(id: string, shareId: string) {
    return this.http.delete<void>(`${this.url(id)}/shares/${encodeURIComponent(shareId)}`);
  }

  private url(id: string): string {
    return `${this.base}/${encodeURIComponent(id)}`;
  }
}
