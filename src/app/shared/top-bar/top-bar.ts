import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Session } from '../../core/session';
import { ShellState } from '../../core/shell-state';
import { Icon } from '../icon/icon';

/** Page header: drawer toggle on small screens, page-specific controls, Scan and Add contact, and Sign in when not signed in. */
@Component({
  selector: 'app-top-bar',
  imports: [Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button class="iconbtn menu-btn" type="button" aria-label="Open contacts" (click)="shell.openNav()">
      <app-icon name="menu" />
    </button>
    <ng-content />
    <span class="grow"></span>
    <span class="actions">
      <button class="btn" type="button" aria-label="Scan a document" (click)="shell.scanDocument()">
        <app-icon name="scan" /><span class="txt">Scan</span>
      </button>
      <button class="btn" type="button" aria-label="Add contact" (click)="shell.addContact()">
        <app-icon name="userPlus" /><span class="txt">Contact</span>
      </button>
      @if (session.onDevice()) {
        <button class="btn primary" type="button" (click)="shell.signIn()"><app-icon name="user" /> Sign in</button>
      }
    </span>
  `,
  styles: `
    :host { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin-bottom: 22px; }
    .grow { flex: 1; }
    .actions { display: flex; gap: 8px; margin-left: auto; }
    .menu-btn { display: none; }
    @media (max-width: 880px) { .menu-btn { display: inline-grid; } }
    /* Phones: Scan and Contact become icon buttons so the bar fits; their names stay for screen readers. */
    @media (max-width: 560px) {
      :host { gap: 8px; margin-bottom: 16px; }
      .txt { display: none; }
      .actions .btn:not(.primary) { padding-inline: 10px; }
    }
  `,
})
export class TopBar {
  protected readonly shell = inject(ShellState);
  protected readonly session = inject(Session);
}
