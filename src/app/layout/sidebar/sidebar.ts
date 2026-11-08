import { UpperCasePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { ContactStore } from '../../core/contact-store';
import { formatKey, todayKey } from '../../core/date-utils';
import { DocumentStore } from '../../core/document-store';
import { describeError } from '../../core/api/api-error';
import { Contact, ScannedDocument } from '../../core/models';
import { Session } from '../../core/session';
import { ShellState } from '../../core/shell-state';
import { ToastService } from '../../core/toast-service';
import { Icon } from '../../shared/icon/icon';
import { DiaryDatePipe } from '../../shared/pipes/diary-date-pipe';
import { InitialsPipe } from '../../shared/pipes/initials-pipe';

interface ContactGroup {
  label: string;
  contacts: Contact[];
}

interface DocumentGroup {
  label: string;
  documents: ScannedDocument[];
}

/** The ledger: contacts and scanned documents, searchable, grouped by the month of their linked date. */
@Component({
  selector: 'app-sidebar',
  imports: [UpperCasePipe, RouterLink, RouterLinkActive, Icon, DiaryDatePipe, InitialsPipe],
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-label': 'Contacts and documents', role: 'complementary', '[class.open]': 'shell.navOpen()' },
})
export class Sidebar {
  protected readonly shell = inject(ShellState);
  protected readonly contacts = inject(ContactStore);
  protected readonly documents = inject(DocumentStore);
  protected readonly session = inject(Session);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);

  protected readonly today = todayKey();
  protected readonly query = signal('');

  protected readonly groups = computed<ContactGroup[]>(() => {
    const q = this.query().trim().toLowerCase();
    const matches = this.contacts
      .all()
      .filter((c) => !q || [c.name, c.company, c.purpose, c.tags].join(' ').toLowerCase().includes(q))
      .sort((a, b) => b.linkedDate.localeCompare(a.linkedDate) || a.name.localeCompare(b.name));

    const groups: ContactGroup[] = [];
    for (const contact of matches) {
      const label = formatKey(contact.linkedDate, 'monthYear');
      const group = groups.find((g) => g.label === label);
      if (group) group.contacts.push(contact);
      else groups.push({ label, contacts: [contact] });
    }
    return groups;
  });

  protected readonly documentGroups = computed<DocumentGroup[]>(() => {
    const q = this.query().trim().toLowerCase();
    const groups: DocumentGroup[] = [];
    for (const doc of this.documents.all()) {
      if (q && !`${doc.title} ${doc.notes}`.toLowerCase().includes(q)) continue;
      const label = doc.linkedDate ? formatKey(doc.linkedDate, 'monthYear') : 'Not linked to a date';
      const group = groups.find((g) => g.label === label);
      if (group) group.documents.push(doc);
      else groups.push({ label, documents: [doc] });
    }
    return groups;
  });

  protected search(event: Event): void {
    this.query.set((event.target as HTMLInputElement).value);
  }

  protected async clearExamples(): Promise<void> {
    try {
      await this.session.clearAllData();
      this.router.navigate(['/calendar']);
      this.toasts.show('Examples cleared. Your diary is blank.');
    } catch (error) {
      this.toasts.show(describeError(error), { title: 'Couldn’t clear the examples', tone: 'alert' });
    }
  }
}
