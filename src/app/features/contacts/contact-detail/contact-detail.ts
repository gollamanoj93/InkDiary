import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { describeError } from '../../../core/api/api-error';
import { ContactStore } from '../../../core/contact-store';
import { ToastService } from '../../../core/toast-service';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';
import { InitialsPipe } from '../../../shared/pipes/initials-pipe';
import { TopBar } from '../../../shared/top-bar/top-bar';

@Component({
  selector: 'app-contact-detail',
  imports: [RouterLink, Icon, DiaryDatePipe, InitialsPipe, TopBar],
  templateUrl: './contact-detail.html',
  styleUrl: './contact-detail.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContactDetail {
  /** Bound from the `:id` route parameter. */
  readonly id = input.required<string>();

  private readonly contacts = inject(ContactStore);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);

  protected readonly confirmingDelete = signal(false);
  protected readonly contact = computed(() => this.contacts.byId(this.id()));

  protected readonly details = computed(() => {
    const c = this.contact();
    if (!c) return [];
    return [
      ['Company', c.company],
      ['Role', c.role],
      ['Purpose', c.purpose],
      ['How you met', c.howMet],
      ['Reference', c.reference],
      ['Phone', c.phone],
      ['Email', c.email],
      ['Address', c.address],
      ['Tags', c.tags],
      ['Notes', c.notes],
    ].filter(([, value]) => value);
  });

  protected async delete(): Promise<void> {
    const c = this.contact();
    if (!c) return;
    try {
      await this.contacts.remove(c.id);
      this.toasts.show(`Deleted ${c.name}`);
      await this.router.navigate(['/calendar']);
    } catch (error) {
      this.confirmingDelete.set(false);
      this.toasts.show(describeError(error), { title: 'Couldn’t delete the contact', tone: 'alert' });
    }
  }
}
