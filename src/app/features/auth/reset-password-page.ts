import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { describeError } from '../../core/api/api-error';
import { AuthApi } from '../../core/api/auth-api';

/** Opened from the emailed link (/reset-password?token=…): choose a new password. */
@Component({
  selector: 'app-reset-password-page',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <section class="card panel">
      <div class="brand"><b>Inkfold</b><span>Diary</span></div>
      @if (done()) {
        <h1 class="period">Password changed</h1>
        <p class="lede">You’ve been signed out on all your devices. Sign in with your new password.</p>
        <a class="btn primary submit" routerLink="/login">Sign in</a>
      } @else if (!token()) {
        <h1 class="period">This link is incomplete</h1>
        <p class="lede">Open the link from the email again, or ask for a new one.</p>
        <a class="btn primary submit" routerLink="/forgot-password">Send a new link</a>
      } @else {
        <h1 class="period">Choose a new password</h1>
        <p class="lede">Use at least 12 characters. A short phrase works well.</p>
        <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <label class="fld">
            New password
            <input id="reset-password" type="password" formControlName="password" autocomplete="new-password" />
          </label>
          <label class="fld">
            Type it again
            <input id="reset-password-again" type="password" formControlName="again" autocomplete="new-password" />
          </label>
          @if (error()) {
            <p class="err" role="alert">{{ error() }}</p>
          }
          <button class="btn primary submit" type="submit" [disabled]="busy()">
            {{ busy() ? 'Saving…' : 'Save new password' }}
          </button>
        </form>
        <a class="btn ghost submit" routerLink="/forgot-password">Send a new link instead</a>
      }
    </section>
  `,
  styleUrl: './login-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ResetPasswordPage {
  /** Query parameter from the emailed link. */
  readonly token = input<string>();

  private readonly api = inject(AuthApi);

  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly done = signal(false);
  protected readonly form = inject(NonNullableFormBuilder).group({
    password: ['', [Validators.required, Validators.minLength(12), Validators.maxLength(72)]],
    again: ['', [Validators.required]],
  });

  protected async submit(): Promise<void> {
    const { password, again } = this.form.getRawValue();
    if (password.length < 12) {
      this.error.set('Use a password of at least 12 characters.');
      return;
    }
    if (password !== again) {
      this.error.set('The two passwords don’t match.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(this.api.resetPassword(this.token() ?? '', password));
      this.form.reset();
      this.done.set(true);
    } catch (error) {
      this.error.set(describeError(error));
    } finally {
      this.busy.set(false);
    }
  }
}
