import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import { describeError } from '../../../core/api/api-error';
import { isDateKey, todayKey } from '../../../core/date-utils';
import { DocumentStore } from '../../../core/document-store';
import { DOCUMENT_FORMAT_LABELS, formatFileSize } from '../../../core/models';
import { ShellState } from '../../../core/shell-state';
import { ToastService } from '../../../core/toast-service';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';
import { TopBar } from '../../../shared/top-bar/top-bar';
import { SharePanel } from '../share-panel/share-panel';

/** One scanned document: preview, details (title, linked date, notes), sharing and delete. */
@Component({
  selector: 'app-document-detail',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, Icon, DiaryDatePipe, TopBar, SharePanel],
  templateUrl: './document-detail.html',
  styleUrl: './document-detail.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocumentDetail {
  /** Bound from the `:id` route parameter. */
  readonly id = input.required<string>();

  private readonly store = inject(DocumentStore);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly shell = inject(ShellState);

  protected readonly formatLabels = DOCUMENT_FORMAT_LABELS;
  protected readonly fileSize = formatFileSize;
  protected readonly doc = computed(() => this.store.byId(this.id()));
  protected readonly previewUrl = signal<string | null>(null);
  protected readonly previewError = signal('');
  protected readonly saving = signal(false);
  protected readonly confirmingDelete = signal(false);
  protected readonly error = signal('');

  /** PDFs are shown in the browser's own viewer; the blob URL was created here from our own API response. */
  protected readonly pdfUrl = computed<SafeResourceUrl | null>(() => {
    const url = this.previewUrl();
    return url && this.doc()?.format === 'pdf' ? this.sanitizer.bypassSecurityTrustResourceUrl(url) : null;
  });

  protected readonly form = inject(NonNullableFormBuilder).group({
    title: [''],
    link: [false],
    linkedDate: [todayKey()],
    notes: [''],
  });

  constructor() {
    // Fill the form whenever a different document is shown.
    effect(() => {
      const doc = this.doc();
      if (!doc) return;
      untracked(() => {
        this.form.reset({
          title: doc.title,
          link: !!doc.linkedDate,
          linkedDate: doc.linkedDate || this.shell.contextDate(),
          notes: doc.notes,
        });
        if (doc.linkedDate) this.shell.contextDate.set(doc.linkedDate);
      });
    });

    // Load the file for the preview; release it when leaving or switching documents.
    effect((onCleanup) => {
      const id = this.id();
      let url: string | null = null;
      let cancelled = false;
      untracked(() => {
        this.previewUrl.set(null);
        this.previewError.set('');
      });
      this.store
        .file(id)
        .then((blob) => {
          if (cancelled) return;
          url = URL.createObjectURL(blob);
          this.previewUrl.set(url);
        })
        .catch((error) => !cancelled && this.previewError.set(describeError(error)));
      onCleanup(() => {
        cancelled = true;
        if (url) URL.revokeObjectURL(url);
      });
    });
  }

  protected async save(): Promise<void> {
    const doc = this.doc();
    if (!doc) return;
    const { title, link, linkedDate, notes } = this.form.getRawValue();
    if (!title.trim()) return this.error.set('Give the document a title.');
    if (link && !isDateKey(linkedDate)) return this.error.set('Choose a date to link to, or untick the box.');
    this.error.set('');
    this.saving.set(true);
    try {
      await this.store.update(doc.id, { title: title.trim(), linkedDate: link ? linkedDate : '', notes: notes.trim() });
      this.form.markAsPristine();
      this.toasts.show(link ? `Saved and linked to ${linkedDate}` : 'Saved', { icon: 'check' });
    } catch (error) {
      this.error.set(describeError(error));
    } finally {
      this.saving.set(false);
    }
  }

  protected async delete(): Promise<void> {
    const doc = this.doc();
    if (!doc) return;
    try {
      await this.store.remove(doc.id);
      this.toasts.show(`Deleted “${doc.title}”`);
      await this.router.navigateByUrl(doc.linkedDate ? `/day/${doc.linkedDate}` : '/calendar');
    } catch (error) {
      this.confirmingDelete.set(false);
      this.toasts.show(describeError(error), { title: 'Couldn’t delete the document', tone: 'alert' });
    }
  }
}
