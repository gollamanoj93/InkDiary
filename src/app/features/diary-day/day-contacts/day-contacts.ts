import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ContactStore } from '../../../core/contact-store';
import { DateKey } from '../../../core/date-utils';
import { ShellState } from '../../../core/shell-state';
import { Icon } from '../../../shared/icon/icon';
import { DiaryDatePipe } from '../../../shared/pipes/diary-date-pipe';
import { InitialsPipe } from '../../../shared/pipes/initials-pipe';

/** Contacts linked to this diary date, plus a shortcut to add another. */
@Component({
  selector: 'app-day-contacts',
  imports: [RouterLink, Icon, DiaryDatePipe, InitialsPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="sec-h">
      <h2 class="panel-title">People added this day</h2>
      <span class="count">{{ people().length }} linked to {{ date() | diaryDate }}</span>
    </div>
    <div class="people">
      @for (c of people(); track c.id) {
        <a class="pcard" [routerLink]="['/contacts', c.id]">
          <span class="av">{{ c.name | initials }}</span>
          <span class="who">
            <b>{{ c.name }}</b>
            <span class="sub">{{ c.company }}@if (c.company && c.purpose) { · }{{ c.purpose }}</span>
          </span>
        </a>
      }
      <button class="pcard add" type="button" (click)="shell.addContact()">
        <span class="av"><app-icon name="plus" /></span>
        <span>Add contact to this day</span>
      </button>
    </div>
  `,
  styles: `
    .people { display: grid; grid-template-columns: repeat(auto-fill, minmax(230px, 1fr)); gap: 10px; }
    .pcard {
      display: grid;
      grid-template-columns: 34px minmax(0, 1fr);
      gap: 10px;
      align-items: center;
      padding: 10px 12px;
      border: 1px solid var(--line);
      border-radius: 10px;
      background: none;
      text-align: left;
    }
    .pcard:hover { border-color: var(--accent); }
    .pcard.add { border-style: dashed; color: var(--accent); font-weight: 600; }
    .who { display: flex; flex-direction: column; min-width: 0; }
    .sub { font-size: 12.5px; color: var(--muted); overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
  `,
})
export class DayContacts {
  readonly date = input.required<DateKey>();

  protected readonly shell = inject(ShellState);
  private readonly contacts = inject(ContactStore);

  protected readonly people = computed(() => this.contacts.linkedTo(this.date()));
}
