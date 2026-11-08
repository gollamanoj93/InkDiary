import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { describeError } from '../../../core/api/api-error';
import { DataSource } from '../../../core/data-source';
import { DocumentStore } from '../../../core/document-store';
import {
  documentFileName, DocumentShare, ScannedDocument, SHARE_DURATION_LABELS, ShareDuration,
} from '../../../core/models';
import { saveFileNatively, shareFileNatively } from '../../../core/native/native-files';
import { isNativeApp } from '../../../core/platform';
import { ShellState } from '../../../core/shell-state';
import { ToastService } from '../../../core/toast-service';
import { Icon } from '../../../shared/icon/icon';

/** Whether files can go to the system share sheet: always in the phone apps; in most phone browsers and Chrome/Edge on Windows. */
function canShareFiles(): boolean {
  if (isNativeApp()) return true;
  try {
    return typeof navigator.canShare === 'function'
      && navigator.canShare({ files: [new File(['x'], 'scan.pdf', { type: 'application/pdf' })] });
  } catch {
    return false;
  }
}

/** Share one document: the system share sheet, a download, or a link that expires. */
@Component({
  selector: 'app-share-panel',
  imports: [DatePipe, Icon],
  templateUrl: './share-panel.html',
  styleUrl: './share-panel.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SharePanel {
  readonly document = input.required<ScannedDocument>();

  private readonly store = inject(DocumentStore);
  private readonly source = inject(DataSource);
  protected readonly shell = inject(ShellState);
  private readonly toasts = inject(ToastService);

  protected readonly canShareFiles = canShareFiles();
  /** The phone apps save into Documents instead of downloading. */
  protected readonly native = isNativeApp();
  protected readonly durations = Object.entries(SHARE_DURATION_LABELS) as [ShareDuration, string][];
  protected readonly duration = signal<ShareDuration>('1d');
  protected readonly links = signal<DocumentShare[]>([]);
  protected readonly busy = signal('');
  /** Share links need the file stored online, so they are only offered with an account. */
  protected readonly linksAvailable = computed(() => this.source.mode() === 'account');

  constructor() {
    effect(() => {
      const id = this.document().id;
      if (!this.linksAvailable()) return;
      untracked(() => this.loadLinks(id));
    });
  }

  protected async share(): Promise<void> {
    const doc = this.document();
    await this.run('Preparing…', async () => {
      if (this.native) {
        await shareFileNatively(await this.store.file(doc.id), documentFileName(doc.title, doc.format), doc.title);
        return;
      }
      const file = new File([await this.store.file(doc.id)], documentFileName(doc.title, doc.format), { type: doc.contentType });
      if (!navigator.canShare?.({ files: [file] })) {
        this.toasts.show('This browser can’t share files. Download it or create a link instead.');
        return;
      }
      try {
        await navigator.share({ files: [file], title: doc.title });
      } catch (error) {
        if (error instanceof DOMException && error.name === 'AbortError') return;
        throw error;
      }
    });
  }

  protected async download(): Promise<void> {
    const doc = this.document();
    await this.run('Downloading…', async () => {
      if (this.native) {
        const where = await saveFileNatively(await this.store.file(doc.id), documentFileName(doc.title, doc.format));
        this.toasts.show(`Saved to ${where}`, { icon: 'download' });
        return;
      }
      const url = URL.createObjectURL(await this.store.file(doc.id));
      const link = Object.assign(document.createElement('a'), { href: url, download: documentFileName(doc.title, doc.format) });
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 30_000);
    });
  }

  protected async createLink(): Promise<void> {
    await this.run('Creating link…', async () => {
      const link = await firstValueFrom(this.source.documents().createShare(this.document().id, this.duration()));
      this.links.update((list) => [link, ...list]);
      if (link.url) await this.copy(link.url);
    });
  }

  protected async copy(url: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(url);
      this.toasts.show('Link copied. Anyone with it can download this document until it expires.', { icon: 'link' });
    } catch {
      this.toasts.show('Copy the link from the box below.');
    }
  }

  protected async revoke(link: DocumentShare): Promise<void> {
    await this.run('Revoking…', async () => {
      await firstValueFrom(this.source.documents().revokeShare(this.document().id, link.id));
      this.links.update((list) => list.filter((l) => l.id !== link.id));
      this.toasts.show('Link revoked. It no longer works.');
    });
  }

  protected setDuration(event: Event): void {
    this.duration.set((event.target as HTMLSelectElement).value as ShareDuration);
  }

  private async loadLinks(id: string): Promise<void> {
    try {
      this.links.set(await firstValueFrom(this.source.documents().shares(id)));
    } catch {
      this.links.set([]);
    }
  }

  private async run(label: string, action: () => Promise<void>): Promise<void> {
    if (this.busy()) return;
    this.busy.set(label);
    try {
      await action();
    } catch (error) {
      this.toasts.show(describeError(error), { title: 'Couldn’t share the document', tone: 'alert' });
    } finally {
      this.busy.set('');
    }
  }
}
