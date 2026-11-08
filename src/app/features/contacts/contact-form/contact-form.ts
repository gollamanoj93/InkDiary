import { ChangeDetectionStrategy, Component, computed, ElementRef, inject, input, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { describeError } from '../../../core/api/api-error';
import { ContactStore } from '../../../core/contact-store';
import { formatKey, isDateKey, todayKey } from '../../../core/date-utils';
import { ContactDraft, HOW_MET_OPTIONS } from '../../../core/models';
import { ToastService } from '../../../core/toast-service';
import { Icon } from '../../../shared/icon/icon';
import { TopBar } from '../../../shared/top-bar/top-bar';

type ContactField = Exclude<keyof ContactDraft, 'linkedDate'>;

interface FieldDef {
  key: ContactField;
  label: string;
  type: 'text' | 'tel' | 'email' | 'date' | 'textarea' | 'select';
  required?: boolean;
  placeholder?: string;
}

interface FieldSection {
  title: string;
  fields: FieldDef[];
}

const SECTIONS: FieldSection[] = [
  {
    title: 'Who',
    fields: [
      { key: 'name', label: 'Full name', type: 'text', required: true },
      { key: 'company', label: 'Company / organisation', type: 'text' },
      { key: 'role', label: 'Role or title', type: 'text' },
      { key: 'tags', label: 'Tags', type: 'text', placeholder: 'Friend, Vendor, Health' },
    ],
  },
  {
    title: 'Why you met',
    fields: [
      { key: 'purpose', label: 'Purpose', type: 'text', required: true, placeholder: 'e.g. Renovation quote, job referral' },
      { key: 'howMet', label: 'How you met', type: 'select' },
      { key: 'reference', label: 'Reference / referred by', type: 'text', placeholder: 'Who introduced you' },
      { key: 'followUp', label: 'Follow-up date', type: 'date' },
    ],
  },
  {
    title: 'How to reach them',
    fields: [
      { key: 'phone', label: 'Phone', type: 'tel' },
      { key: 'email', label: 'Email', type: 'email' },
      { key: 'address', label: 'Address', type: 'textarea' },
    ],
  },
  {
    title: 'Notes',
    fields: [{ key: 'notes', label: 'Notes', type: 'textarea', placeholder: 'Anything worth remembering about this person' }],
  },
];

/** Add or edit a contact. New contacts are linked to the diary date they were added from. */
@Component({
  selector: 'app-contact-form',
  imports: [ReactiveFormsModule, Icon, TopBar],
  templateUrl: './contact-form.html',
  styleUrl: './contact-form.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContactForm implements OnInit {
  /** Route parameter, present when editing. */
  readonly id = input<string>();
  /** Query parameters, present when adding. */
  readonly date = input<string>();
  readonly returnTo = input<string>();

  private readonly contacts = inject(ContactStore);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly sections = SECTIONS;
  protected readonly howMetOptions = HOW_MET_OPTIONS;
  protected readonly error = signal('');
  protected readonly saving = signal(false);

  protected readonly form = inject(NonNullableFormBuilder).group({
    linkedDate: ['', Validators.required],
    name: ['', Validators.required],
    company: [''],
    role: [''],
    tags: [''],
    purpose: ['', Validators.required],
    howMet: [''],
    reference: [''],
    followUp: [''],
    phone: [''],
    email: ['', Validators.email],
    address: [''],
    notes: [''],
  });

  protected readonly existing = computed(() => {
    const id = this.id();
    return id ? this.contacts.byId(id) : undefined;
  });

  protected readonly origin = computed(() => {
    const from = this.returnTo() ?? '';
    if (from.startsWith('/day/')) return 'this diary page';
    if (from.startsWith('/contacts/')) return 'a contact';
    return 'the calendar';
  });

  ngOnInit(): void {
    const contact = this.existing();
    if (contact) {
      this.form.patchValue(contact);
    } else {
      const date = this.date();
      this.form.patchValue({ linkedDate: isDateKey(date) ? date : todayKey() });
    }
  }

  protected async save(): Promise<void> {
    if (this.saving()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      const c = this.form.controls;
      const missing = [
        c.name.invalid && 'a name',
        c.purpose.invalid && 'a purpose',
        c.linkedDate.invalid && 'a linked date',
      ].filter(Boolean);
      this.error.set(
        missing.length ? `Add ${missing.join(' and ')} to save this contact.` : 'Check the email address; it doesn’t look complete.',
      );
      this.host.nativeElement.querySelector<HTMLElement>('.ng-invalid:not(form)')?.focus();
      return;
    }
    this.saving.set(true);
    this.error.set('');
    try {
      const saved = await this.contacts.save(this.form.getRawValue(), this.existing()?.id);
      this.toasts.show(`${saved.name} saved and linked to ${formatKey(saved.linkedDate, 'short')}`, { icon: 'user' });
      await this.router.navigate(['/contacts', saved.id]);
    } catch (error) {
      this.error.set(describeError(error));
    } finally {
      this.saving.set(false);
    }
  }

  protected cancel(): void {
    const back = this.returnTo();
    const existing = this.existing();
    if (back?.startsWith('/')) this.router.navigateByUrl(back);
    else if (existing) this.router.navigate(['/contacts', existing.id]);
    else this.router.navigate(['/calendar']);
  }
}
