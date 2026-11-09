import { ChangeDetectionStrategy, Component, inject, input, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { describeError } from '../../core/api/api-error';
import { CopySummary, DeviceDataCopy } from '../../core/guest/device-data-copy';
import { Session } from '../../core/session';
import { ToastService } from '../../core/toast-service';

type Mode = 'signin' | 'register';

function describeCopy(s: CopySummary): string {
  const parts = [
    s.entries && `${s.entries} ${s.entries === 1 ? 'entry' : 'entries'}`,
    s.contacts && `${s.contacts} ${s.contacts === 1 ? 'contact' : 'contacts'}`,
    s.documents && `${s.documents} ${s.documents === 1 ? 'document' : 'documents'}`,
  ].filter(Boolean);
  return parts.length ? parts.join(', ') : 'nothing new';
}

/**
 * Sign in or create an account to back up and sync the diary. Anyone can also go back and keep
 * using Inkfold without an account. Entries made on this device can be copied into the account.
 */
@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login-page.html',
  styleUrl: './login-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LoginPage implements OnInit {
  /** Query parameter: the page to open after signing in. */
  readonly returnUrl = input<string>();

  private readonly session = inject(Session);
  private readonly deviceData = inject(DeviceDataCopy);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);

  protected readonly mode = signal<Mode>('signin');
  protected readonly busy = signal('');
  protected readonly error = signal('');
  /** True when this device holds entries the person made while trying the app. */
  protected readonly hasDeviceData = signal(false);
  /** After signing in to an existing account: ask before copying this device's entries into it. */
  protected readonly offerCopy = signal(false);

  protected readonly form = inject(NonNullableFormBuilder).group({
    displayName: ['', [Validators.maxLength(80)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.maxLength(72)]],
  });

  async ngOnInit(): Promise<void> {
    this.hasDeviceData.set(await this.deviceData.hasDataToCopy());
  }

  protected setMode(mode: Mode): void {
    this.mode.set(mode);
    this.error.set('');
  }

  protected async submit(): Promise<void> {
    const { displayName, email, password } = this.form.getRawValue();
    const problem = this.checkInput(displayName, email, password);
    if (problem) {
      this.form.markAllAsTouched();
      this.error.set(problem);
      return;
    }
    this.error.set('');
    const bringData = await this.deviceData.hasDataToCopy();
    this.busy.set('Please wait…');
    try {
      if (this.mode() === 'signin') {
        await this.session.signIn(email, password);
        this.form.reset();
        if (bringData) {
          this.offerCopy.set(true);
          return;
        }
      } else {
        // A new account takes this device's entries instead of the examples.
        await this.session.register(displayName.trim(), email, password, !bringData);
        this.form.reset();
        if (bringData) {
          await this.copyDeviceData();
          return;
        }
      }
      await this.router.navigateByUrl(this.safeReturnUrl());
    } catch (error) {
      this.error.set(describeError(error));
    } finally {
      this.busy.set('');
    }
  }

  /** Copies this device's diary into the signed-in account, then opens the app. */
  protected async copyDeviceData(): Promise<void> {
    this.busy.set('Copying your entries to your account…');
    this.error.set('');
    try {
      const summary = await this.deviceData.copyToAccount();
      await this.session.refreshAccount();
      this.toasts.show(`Copied ${describeCopy(summary)} to your account.`, { icon: 'check' });
      await this.router.navigateByUrl(this.withNewIds(this.safeReturnUrl(), summary.newIds));
    } catch (error) {
      this.error.set(`${describeError(error)} Your entries are still saved on this device.`);
    } finally {
      this.busy.set('');
    }
  }

  /** A page for a copied contact or document now has the account's id, so point the address at it. */
  private withNewIds(url: string, newIds: Record<string, string>): string {
    const match = /^\/(contacts|documents)\/([^/?#]+)(.*)$/.exec(url);
    if (!match) return url;
    const newId = newIds[decodeURIComponent(match[2])];
    return newId ? `/${match[1]}/${newId}${match[3]}` : '/calendar';
  }

  /** Leaves this device's entries where they are; they come back if the person signs out. */
  protected async keepOnDevice(): Promise<void> {
    await this.router.navigateByUrl(this.safeReturnUrl());
  }

  /** Back to the app without an account; the diary is kept on this device. */
  protected async tryWithoutAccount(): Promise<void> {
    await this.router.navigateByUrl(this.safeReturnUrl());
  }

  private checkInput(displayName: string, email: string, password: string): string {
    if (this.form.controls.email.invalid) return 'Enter a valid email address.';
    if (!password) return 'Enter your password.';
    if (this.mode() === 'register') {
      if (!displayName.trim()) return 'Enter your name.';
      if (password.length < 12) return 'Use a password of at least 12 characters.';
    }
    return '';
  }

  /** Only same-app paths are allowed, so a crafted link can't send people to another site after sign-in. */
  private safeReturnUrl(): string {
    const target = this.returnUrl() ?? '';
    const isLocal = target.startsWith('/') && !target.startsWith('//') && !target.startsWith('/\\');
    return isLocal && !target.startsWith('/login') ? target : '/calendar';
  }
}
