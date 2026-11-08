import { UpperCasePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { describeError } from '../../../core/api/api-error';
import { DateKey } from '../../../core/date-utils';
import { DocumentStore } from '../../../core/document-store';
import { ToastService } from '../../../core/toast-service';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';

/** Documents linked to this diary date: open one, scan a new one for the day, or link one you already have. */
@Component({
  selector: 'app-day-documents',
  imports: [UpperCasePipe, RouterLink, Icon, DiaryDatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="sec-h">
      <h2 class="panel-title">Documents</h2>
      <span class="count">{{ linked().length }} linked to {{ date() | diaryDate }}</span>
    </div>
    <div class="docs">
      @for (d of linked(); track d.id) {
        <a class="doc" [routerLink]="['/documents', d.id]">
          @if (store.thumbnailUrl(d); as thumb) {
            <img [src]="thumb" alt="" />
          } @else {
            <span class="ph"><app-icon name="file" /></span>
          }
          <span class="title">{{ d.title }}</span>
          <span class="sub">{{ d.format | uppercase }} · {{ d.pageCount }} {{ d.pageCount === 1 ? 'page' : 'pages' }}</span>
        </a>
      }
      <button class="doc add" type="button" (click)="scan()">
        <span class="ph"><app-icon name="scan" /></span>
        <span class="title">Scan a document for this day</span>
      </button>
    </div>
    @if (linkable().length) {
      <form class="link-existing" (submit)="link($event, picker)">
        <label for="link-doc-{{ date() }}">Link a document you already scanned</label>
        <select #picker id="link-doc-{{ date() }}">
          @for (d of linkable(); track d.id) {
            <option [value]="d.id">{{ d.title }}{{ d.linkedDate ? ' (now ' + (d.linkedDate | diaryDate) + ')' : '' }}</option>
          }
        </select>
        <button class="btn sm" type="submit" [disabled]="linking()"><app-icon name="link" /> Link to this day</button>
      </form>
    }
  `,
  styles: `
    .docs { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 12px; }
    .doc {
      display: flex; flex-direction: column; gap: 6px; padding: 10px;
      border: 1px solid var(--line); border-radius: 10px; background: none; text-align: left; min-width: 0;
    }
    .doc:hover { border-color: var(--accent); }
    .doc img, .ph { width: 100%; aspect-ratio: 3 / 4; max-width: 100%; border-radius: 6px; }
    .doc img { object-fit: cover; object-position: top; background: #fff; border: 1px solid var(--rule); }
    .ph { display: grid; place-items: center; background: var(--accent-soft); color: var(--accent); --icon-size: 28px; }
    .title { font-weight: 600; font-size: 14px; overflow-wrap: anywhere; }
    .sub { font-size: 12px; color: var(--muted); }
    .add { border-style: dashed; color: var(--accent); }
    .link-existing { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-top: 14px; font-size: 13px; color: var(--muted); }
    .link-existing select { min-width: 0; max-width: 100%; padding: 6px 8px; border: 1px solid var(--line); border-radius: 8px; background: var(--paper); color: var(--ink); }
  `,
})
export class DayDocuments {
  readonly date = input.required<DateKey>();

  protected readonly store = inject(DocumentStore);
  private readonly router = inject(Router);
  private readonly toasts = inject(ToastService);

  protected readonly linking = signal(false);
  protected readonly linked = computed(() => this.store.linkedTo(this.date()));
  protected readonly linkable = computed(() => this.store.all().filter((d) => d.linkedDate !== this.date()));

  protected scan(): void {
    this.router.navigate(['/scan'], { queryParams: { date: this.date(), returnTo: this.router.url } });
  }

  protected async link(event: Event, picker: HTMLSelectElement): Promise<void> {
    event.preventDefault();
    const doc = this.store.byId(picker.value);
    if (!doc) return;
    this.linking.set(true);
    try {
      await this.store.update(doc.id, { title: doc.title, linkedDate: this.date(), notes: doc.notes });
      this.toasts.show(`Linked “${doc.title}” to this day`, { icon: 'link' });
    } catch (error) {
      this.toasts.show(describeError(error), { title: 'Couldn’t link the document', tone: 'alert' });
    } finally {
      this.linking.set(false);
    }
  }
}
