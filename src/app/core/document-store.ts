import { computed, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { DocumentChanges, DocumentUpload } from './api/document-api';
import { DataSource } from './data-source';
import { DateKey } from './date-utils';
import { ScannedDocument } from './models';

/** Dated documents first (newest date first), then undated ones, newest first: the same order as the API. */
function byDateThenCreated(a: ScannedDocument, b: ScannedDocument): number {
  if (!!a.linkedDate !== !!b.linkedDate) return a.linkedDate ? -1 : 1;
  return b.linkedDate.localeCompare(a.linkedDate) || b.createdAt.localeCompare(a.createdAt);
}

/** Scanned documents, loaded once per sign-in. Preview images are fetched on demand and cached. */
@Injectable({ providedIn: 'root' })
export class DocumentStore {
  private readonly source = inject(DataSource);
  private readonly documents = signal<ScannedDocument[]>([]);
  private readonly thumbnails = signal<Record<string, string>>({});
  private readonly requestedThumbnails = new Set<string>();

  /** The server when signed in, otherwise this device. */
  private get api() {
    return this.source.documents();
  }

  readonly all = computed(() => [...this.documents()].sort(byDateThenCreated));

  async load(): Promise<void> {
    this.documents.set(await firstValueFrom(this.api.list()));
  }

  reset(): void {
    Object.values(this.thumbnails()).forEach((url) => URL.revokeObjectURL(url));
    this.thumbnails.set({});
    this.requestedThumbnails.clear();
    this.documents.set([]);
  }

  byId(id: string): ScannedDocument | undefined {
    return this.documents().find((d) => d.id === id);
  }

  linkedTo(date: DateKey): ScannedDocument[] {
    return this.all().filter((d) => d.linkedDate === date);
  }

  /** The preview image's object URL, or null while it loads (or when there is none). */
  thumbnailUrl(doc: ScannedDocument): string | null {
    const url = this.thumbnails()[doc.id];
    if (!url && doc.hasThumbnail && !this.requestedThumbnails.has(doc.id)) {
      this.requestedThumbnails.add(doc.id);
      firstValueFrom(this.api.thumbnail(doc.id))
        .then((blob) => this.cacheThumbnail(doc.id, blob))
        .catch(() => this.requestedThumbnails.delete(doc.id));
    }
    return url ?? null;
  }

  /** Rejects with the API error on failure. */
  async upload(details: DocumentUpload, file: Blob, fileName: string, thumbnail: Blob | null): Promise<ScannedDocument> {
    const saved = await firstValueFrom(this.api.upload(details, file, fileName, thumbnail));
    if (thumbnail) {
      this.requestedThumbnails.add(saved.id);
      this.cacheThumbnail(saved.id, thumbnail);
    }
    this.documents.update((list) => [...list, saved]);
    return saved;
  }

  /** Rejects with the API error on failure. */
  async update(id: string, changes: DocumentChanges): Promise<ScannedDocument> {
    const saved = await firstValueFrom(this.api.update(id, changes));
    this.documents.update((list) => list.map((d) => (d.id === id ? saved : d)));
    return saved;
  }

  /** Rejects with the API error on failure. */
  async remove(id: string): Promise<void> {
    await firstValueFrom(this.api.remove(id));
    const url = this.thumbnails()[id];
    if (url) URL.revokeObjectURL(url);
    this.thumbnails.update(({ [id]: _removed, ...rest }) => rest);
    this.documents.update((list) => list.filter((d) => d.id !== id));
  }

  /** Downloads the file itself (for previewing, sharing or saving). */
  file(id: string): Promise<Blob> {
    return firstValueFrom(this.api.file(id));
  }

  private cacheThumbnail(id: string, blob: Blob): void {
    this.thumbnails.update((all) => ({ ...all, [id]: URL.createObjectURL(blob) }));
  }
}
