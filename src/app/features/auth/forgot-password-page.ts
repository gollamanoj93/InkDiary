import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { describeError } from '../../core/api/api-error';
import { AuthApi } from '../../core/api/auth-api';

/** Asks for an email address and sends a password reset link to it (if it has an account). */
@Component({
  selector: 'app-forgot-password-page',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <section class="card panel">
      <div class="brand"><b>Inkfold</b><span>Diary</span></div>
      @if (sentTo(); as email) {
        <h1 class="period">Check your email</h1>
        <p class="lede">
          If <b>{{ email }}</b> has an Inkfold account, a link to choose a new password is on its way. It works once,
          for 30 minutes. Check your spam folder if it doesn’t arrive in a few minutes.
        </p>
        <a class="btn primary submit" routerLink="/login">Back to sign in</a>
      } @else {
        <h1 class="period">Forgot your password?</h1>
        <p class="lede">Enter the email address you signed up with. We’ll send you a link to choose a new password.</p>
        <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <label class="fld">
            Email
            <input id="forgot-email" type="email" formControlName="email" autocomplete="email" />
          </label>
          @if (error()) {
            <p class="err" role="alert">{{ error() }}</p>
          }
          <button class="btn primary submit" type="submit" [disabled]="busy()">
            {{ busy() ? 'Sending…' : 'Send reset link' }}
          </button>
        </form>
        <a class="btn ghost submit" routerLink="/login">Back to sign in</a>
      }
    </section>
  `,
  styleUrl: './login-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ForgotPasswordPage {
  private readonly api = inject(AuthApi);

  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly sentTo = signal('');
  protected readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
  });

  protected async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Enter a valid email address.');
      return;
    }
    const email = this.form.getRawValue().email.trim();
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(this.api.requestPasswordReset(email));
      this.sentTo.set(email);
    } catch (error) {
      this.error.set(describeError(error));
    } finally {
      this.busy.set(false);
    }
  }
}
