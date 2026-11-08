import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { describeError } from '../../../core/api/api-error';
import { DocumentUpload } from '../../../core/api/document-api';
import { formatDate, isDateKey, timeOfDay, todayKey } from '../../../core/date-utils';
import { DocumentStore } from '../../../core/document-store';
import {
  DOCUMENT_FORMAT_LABELS, documentFileName, DocumentFormat, formatFileSize, MAX_DOCUMENT_BYTES, ScannedDocument,
} from '../../../core/models';
import { canvasToBlob, fullFrame, loadImageFile, Point, ScanFilter, thumbnailBlob } from '../../../core/scan/image-processing';
import { buildPdf } from '../../../core/scan/pdf-writer';
import { choosePhotosNatively, takePhotoNatively } from '../../../core/native/native-camera';
import { isNativeApp } from '../../../core/platform';
import { ShellState } from '../../../core/shell-state';
import { ToastService } from '../../../core/toast-service';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';
import { TopBar } from '../../../shared/top-bar/top-bar';
import { SharePanel } from '../share-panel/share-panel';
import { ScanCamera } from './scan-camera';
import { createPage, processPage, rotatePage, ScanPage } from './scan-page';
import { ScanPageEditor } from './scan-page-editor';

type Step = 'capture' | 'adjust' | 'save' | 'done';

const STEPS: { value: Step; label: string }[] = [
  { value: 'capture', label: 'Capture' },
  { value: 'adjust', label: 'Adjust' },
  { value: 'save', label: 'Save' },
  { value: 'done', label: 'Share' },
];

const FORMATS: { value: DocumentFormat; label: string; hint: string }[] = [
  { value: 'pdf', label: 'PDF document', hint: 'All pages in one file. Best for sharing and printing.' },
  { value: 'jpeg', label: 'JPEG image', hint: 'Smaller, photo-style files. One image per page.' },
  { value: 'png', label: 'PNG image', hint: 'Sharpest text, larger files. One image per page.' },
];

/**
 * DocScanner: capture pages with the camera or from photos, straighten and clean them up, then
 * save them as a PDF or images, optionally linked to a diary date, and share the result.
 */
@Component({
  selector: 'app-doc-scanner',
  imports: [ReactiveFormsModule, RouterLink, Icon, DiaryDatePipe, TopBar, ScanCamera, ScanPageEditor, SharePanel],
  templateUrl: './doc-scanner.html',
  styleUrl: './doc-scanner.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocScanner implements OnInit {
  /** Query parameters: the date to suggest linking to, and the page to go back to. */
  readonly date = input<string>();
  readonly returnTo = input<string>();

  private readonly documents = inject(DocumentStore);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);
  private readonly shell = inject(ShellState);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly steps = STEPS;
  protected readonly formats = FORMATS;
  protected readonly formatLabels = DOCUMENT_FORMAT_LABELS;
  protected readonly fileSize = formatFileSize;
  /** The phone apps use the system camera and photo picker instead of the in-page camera. */
  protected readonly native = isNativeApp();

  protected readonly step = signal<Step>('capture');
  protected readonly pages = signal<ScanPage[]>([]);
  protected readonly selectedId = signal<string | null>(null);
  protected readonly cameraOn = signal(false);
  protected readonly dragOver = signal(false);
  protected readonly busy = signal('');
  protected readonly error = signal('');
  protected readonly saved = signal<ScannedDocument[]>([]);

  protected readonly selected = computed<ScanPage | null>(
    () => this.pages().find((p) => p.id === this.selectedId()) ?? this.pages()[0] ?? null,
  );
  protected readonly stepIndex = computed(() => STEPS.findIndex((s) => s.value === this.step()));

  protected readonly form = inject(NonNullableFormBuilder).group({
    title: [''],
    format: ['pdf' as DocumentFormat],
    link: [false],
    linkedDate: [todayKey()],
    notes: [''],
  });

  ngOnInit(): void {
    const date = this.date();
    this.form.patchValue({
      title: this.defaultTitle(),
      linkedDate: isDateKey(date) ? date : todayKey(),
      // Opened from a diary page: link to that day unless the person unticks it.
      link: (this.returnTo() ?? '').startsWith('/day/'),
    });
    // Phone back button: don't silently throw away pages that haven't been saved yet.
    this.shell.backGuard = () => this.confirmDiscard();
    this.destroyRef.onDestroy(() => (this.shell.backGuard = null));
  }

  private discardWarnedAt = 0;

  /** First back press with unsaved pages warns; a second one within 3 seconds leaves. */
  private confirmDiscard(): boolean {
    const unsaved = this.step() !== 'done' ? this.pages().length : 0;
    if (!unsaved || Date.now() - this.discardWarnedAt < 3000) return false;
    this.discardWarnedAt = Date.now();
    this.toasts.show(`Press back again to discard ${unsaved} unsaved ${unsaved === 1 ? 'page' : 'pages'}.`);
    return true;
  }

  // --- Steps ---

  protected canGo(step: Step): boolean {
    if (this.busy()) return false;
    if (step === 'capture') return this.step() !== 'done';
    if (step === 'done') return this.step() === 'done';
    return this.pages().length > 0 && this.step() !== 'done';
  }

  protected goTo(step: Step): void {
    if (!this.canGo(step)) return;
    this.cameraOn.set(false);
    this.error.set('');
    this.step.set(step);
  }

  protected leave(): void {
    const back = this.returnTo();
    this.router.navigateByUrl(back?.startsWith('/') && !back.startsWith('//') ? back : '/calendar');
  }

  protected scanAnother(): void {
    this.pages.set([]);
    this.saved.set([]);
    this.selectedId.set(null);
    this.form.patchValue({ title: this.defaultTitle(), notes: '' });
    this.step.set('capture');
  }

  // --- Capture ---

  protected async addCanvas(canvas: HTMLCanvasElement): Promise<void> {
    await this.work('Processing page…', () => {
      const page = createPage(canvas);
      this.pages.update((list) => [...list, page]);
      this.selectedId.set(page.id);
    });
  }

  /** Phone app: one photo per press, so several pages can be shot in a row. */
  protected async takeNativePhoto(): Promise<void> {
    try {
      const photo = await takePhotoNatively();
      if (photo) await this.addFiles([photo]);
    } catch (error) {
      this.error.set(`The camera couldn’t be opened. ${error instanceof Error ? error.message : ''}`.trim());
    }
  }

  protected async chooseNativePhotos(): Promise<void> {
    try {
      await this.addFiles(await choosePhotosNatively());
    } catch (error) {
      this.error.set(`Your photos couldn’t be opened. ${error instanceof Error ? error.message : ''}`.trim());
    }
  }

  protected onFileInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    void this.addFiles(Array.from(input.files ?? []));
    input.value = '';
  }

  protected onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragOver.set(false);
    void this.addFiles(Array.from(event.dataTransfer?.files ?? []));
  }

  protected onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragOver.set(true);
  }

  private async addFiles(files: File[]): Promise<void> {
    const images = files.filter((f) => f.type.startsWith('image/'));
    if (images.length < files.length) {
      this.error.set('Only image files can be scanned. Other files were skipped.');
    }
    for (const [i, file] of images.entries()) {
      try {
        const canvas = await loadImageFile(file);
        await this.work(`Processing page ${i + 1} of ${images.length}…`, () => {
          const page = createPage(canvas);
          this.pages.update((list) => [...list, page]);
          this.selectedId.set(page.id);
        });
      } catch (error) {
        this.error.set(`${file.name}: ${error instanceof Error ? error.message : 'couldn’t be opened.'}`);
      }
    }
  }

  // --- Adjust ---

  protected select(id: string): void {
    this.selectedId.set(id);
    if (this.step() === 'capture' && !this.cameraOn()) this.step.set('adjust');
  }

  protected setCorners(id: string, corners: Point[]): void {
    void this.updatePage(id, (page) => processPage({ ...page, corners }));
  }

  protected setFilter(id: string, filter: ScanFilter): void {
    void this.updatePage(id, (page) => processPage({ ...page, filter }));
  }

  protected rotate(id: string, direction: 1 | -1): void {
    void this.updatePage(id, (page) => rotatePage(page, direction));
  }

  protected resetCrop(id: string): void {
    void this.updatePage(id, (page) => processPage({ ...page, corners: fullFrame(page.source) }));
  }

  protected move(id: string, delta: -1 | 1): void {
    this.pages.update((list) => {
      const i = list.findIndex((p) => p.id === id);
      const j = i + delta;
      if (i < 0 || j < 0 || j >= list.length) return list;
      const next = [...list];
      [next[i], next[j]] = [next[j], next[i]];
      return next;
    });
  }

  protected remove(id: string): void {
    this.pages.update((list) => list.filter((p) => p.id !== id));
    if (!this.pages().length && this.step() !== 'capture') this.step.set('capture');
  }

  private async updatePage(id: string, change: (page: ScanPage) => ScanPage): Promise<void> {
    await this.work('Updating page…', () => {
      this.pages.update((list) => list.map((p) => (p.id === id ? change(p) : p)));
    });
  }

  // --- Save ---

  protected async save(): Promise<void> {
    const { title, format, link, linkedDate, notes } = this.form.getRawValue();
    const cleanTitle = title.trim();
    if (!cleanTitle) return this.error.set('Give the scan a title.');
    if (link && !isDateKey(linkedDate)) return this.error.set('Choose the date to link this scan to, or untick the box.');
    const pages = this.pages();
    if (!pages.length) return this.error.set('Add at least one page first.');

    const details = (docTitle: string, pageCount: number): DocumentUpload => ({
      title: docTitle, format, pageCount, linkedDate: link ? linkedDate : '', notes: notes.trim(),
    });
    this.error.set('');
    try {
      const saved: ScannedDocument[] = [];
      if (format === 'pdf') {
        await this.work('Building the PDF…', async () => {
          const pdfPages = [];
          for (const page of pages) {
            const jpeg = await canvasToBlob(page.result, 'image/jpeg', 0.85);
            pdfPages.push({ jpeg: new Uint8Array(await jpeg.arrayBuffer()), width: page.result.width, height: page.result.height });
          }
          const pdf = buildPdf(pdfPages, cleanTitle);
          this.checkSize(pdf);
          this.busy.set('Uploading…');
          saved.push(await this.documents.upload(details(cleanTitle, pages.length), pdf,
            documentFileName(cleanTitle, 'pdf'), await thumbnailBlob(pages[0].result)));
        });
      } else {
        const type = format === 'png' ? 'image/png' : 'image/jpeg';
        for (const [i, page] of pages.entries()) {
          await this.work(`Saving image ${i + 1} of ${pages.length}…`, async () => {
            const docTitle = pages.length > 1 ? `${cleanTitle} (${i + 1})` : cleanTitle;
            const image = await canvasToBlob(page.result, type, 0.9);
            this.checkSize(image);
            saved.push(await this.documents.upload(details(docTitle, 1), image,
              documentFileName(docTitle, format), await thumbnailBlob(page.result)));
          });
        }
      }
      this.saved.set(saved);
      this.step.set('done');
      this.toasts.show(saved.length === 1 ? `Saved “${saved[0].title}”` : `Saved ${saved.length} images`, { icon: 'check' });
    } catch (error) {
      this.error.set(error instanceof Error && !('status' in error) ? error.message : describeError(error));
    }
  }

  private checkSize(file: Blob): void {
    if (file.size > MAX_DOCUMENT_BYTES) {
      throw new Error(`This scan is ${formatFileSize(file.size)}, over the ${formatFileSize(MAX_DOCUMENT_BYTES)} limit. ` +
        'Save it as JPEG, or split it into fewer pages.');
    }
  }

  private defaultTitle(): string {
    const now = new Date();
    return `Scan ${formatDate(now, 'dayShortMonth')} ${timeOfDay(now)}`;
  }

  /** Shows a status line while heavy canvas work runs, after letting the browser paint it. */
  private async work(label: string, action: () => void | Promise<void>): Promise<void> {
    this.busy.set(label);
    await new Promise((resolve) => setTimeout(resolve, 20));
    try {
      await action();
    } finally {
      this.busy.set('');
    }
  }
}
