import { ChangeDetectionStrategy, Component, inject, input, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { describeError } from '../../core/api/api-error';
import { AuthApi } from '../../core/api/auth-api';
import { Session } from '../../core/session';

/** Opened from the emailed link (/verify-email?token=…): confirms the address straight away. */
@Component({
  selector: 'app-verify-email-page',
  imports: [RouterLink],
  template: `
    <section class="card panel">
      <div class="brand"><b>Inkfold</b><span>Diary</span></div>
      @switch (state()) {
        @case ('working') {
          <h1 class="period">Confirming…</h1>
        }
        @case ('done') {
          <h1 class="period">Email confirmed</h1>
          <p class="lede">Thanks. If you ever forget your password, we can send a reset link to this address.</p>
          <a class="btn primary submit" routerLink="/calendar">Open my diary</a>
        }
        @case ('failed') {
          <h1 class="period">That link didn’t work</h1>
          <p class="lede">{{ error() }}</p>
          <a class="btn primary submit" routerLink="/account">Go to my account</a>
        }
      }
    </section>
  `,
  styleUrl: './login-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VerifyEmailPage implements OnInit {
  /** Query parameter from the emailed link. */
  readonly token = input<string>();

  private readonly api = inject(AuthApi);
  private readonly session = inject(Session);

  protected readonly state = signal<'working' | 'done' | 'failed'>('working');
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    try {
      await firstValueFrom(this.api.verifyEmail(this.token() ?? ''));
      this.state.set('done');
      await this.session.reloadUser();
    } catch (error) {
      this.error.set(describeError(error));
      this.state.set('failed');
    }
  }
}
