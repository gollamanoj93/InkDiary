import { HttpErrorResponse } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { UserDto } from './api/api-types';
import { AuthApi } from './api/auth-api';
import { readCookie, XSRF_COOKIE } from './api/cookies';
import { ContactStore } from './contact-store';
import { DataSource } from './data-source';
import { DiaryStore } from './diary-store';
import { DocumentStore } from './document-store';
import { GuestRepository } from './guest/guest-repository';
import { ReminderScheduler } from './reminder-scheduler';
import { ToastService } from './toast-service';

/**
 * Who is using the app. Signed in, the diary lives on the Inkfold server and the session is an
 * HttpOnly cookie (nothing secret in JavaScript). Without an account, the diary lives on this
 * device, so anyone can try everything before signing up.
 */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly api = inject(AuthApi);
  private readonly source = inject(DataSource);
  private readonly device = inject(GuestRepository);
  private readonly contacts = inject(ContactStore);
  private readonly diary = inject(DiaryStore);
  private readonly documents = inject(DocumentStore);
  private readonly reminders = inject(ReminderScheduler);
  private readonly toasts = inject(ToastService);
  private readonly router = inject(Router);
  private starting: Promise<void> | null = null;
  private readonly deviceSampleData = signal(false);

  /** The signed-in account, or null when using the diary on this device. */
  readonly user = signal<UserDto | null>(null);
  readonly onDevice = computed(() => this.user() === null);
  /** Whether the example entries are still in place (in the account, or on this device). */
  readonly sampleData = computed(() => this.user()?.sampleData ?? this.deviceSampleData());

  /** Runs once at start-up: restores a signed-in session from its cookie, or opens the device diary. */
  ensureStarted(): Promise<void> {
    this.starting ??= this.start();
    return this.starting;
  }

  async signIn(email: string, password: string): Promise<void> {
    await this.ensureCsrfCookie();
    await this.useAccount(await firstValueFrom(this.api.login(email, password)));
  }

  /** `withExamples: false` starts the account empty, e.g. when this device's entries will be copied in. */
  async register(displayName: string, email: string, password: string, withExamples = true): Promise<void> {
    await this.ensureCsrfCookie();
    await this.useAccount(await firstValueFrom(this.api.register(displayName, email, password, withExamples)));
  }

  async signOut(): Promise<void> {
    try {
      await firstValueFrom(this.api.logout());
    } catch {
      // The session is dropped locally either way.
    }
    await this.useDevice();
    this.toasts.show('Signed out. You’re now using the diary saved on this device.');
    await this.router.navigate(['/calendar']);
  }

  /**
   * Deletes the account and everything in it (needs the password), then carries on with the diary
   * on this device.
   */
  async deleteAccount(password: string): Promise<void> {
    await firstValueFrom(this.api.deleteAccount(password));
    await this.useDevice();
    this.toasts.show('Your account and everything in it were deleted.', { icon: 'check' });
    await this.router.navigate(['/calendar']);
  }

  /** Reloads the signed-in account, e.g. after its email address was confirmed. */
  async reloadUser(): Promise<void> {
    if (!this.user()) return;
    this.user.set(await firstValueFrom(this.api.me()));
  }

  /** Called when the API answers 401: the session expired or was ended elsewhere. */
  async expired(): Promise<void> {
    if (!this.user()) return;
    const returnUrl = this.router.url;
    await this.useDevice();
    this.toasts.show('Your session ended. Sign in again to see your account’s diary.');
    await this.router.navigate(['/login'], { queryParams: { returnUrl } });
  }

  /** Deletes every entry and contact (examples included), in the account or on this device. */
  async clearAllData(): Promise<void> {
    if (this.user()) {
      this.user.set(await firstValueFrom(this.api.clearData()));
    } else {
      await this.device.clearEntries();
      this.deviceSampleData.set(false);
    }
    this.diary.reset();
    await this.contacts.load();
  }

  /** Reloads the account after entries were copied into it from this device. */
  async refreshAccount(): Promise<void> {
    if (!this.user()) return;
    this.user.set(await firstValueFrom(this.api.me()));
    this.diary.reset();
    await this.loadLists();
  }

  private async start(): Promise<void> {
    try {
      await this.useAccount(await firstValueFrom(this.api.me()));
      return;
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 0) {
        this.toasts.show('Can’t reach the Inkfold server, so you’re using the diary saved on this device.');
      }
    }
    try {
      await this.useDevice();
    } catch {
      this.toasts.show('This browser won’t let Inkfold save to this device.', { tone: 'alert' });
    }
  }

  private async useAccount(user: UserDto): Promise<void> {
    this.switchTo('account');
    this.user.set(user);
    await this.loadLists();
    this.reminders.start();
  }

  private async useDevice(): Promise<void> {
    this.switchTo('device');
    this.user.set(null);
    this.deviceSampleData.set((await this.device.read()).sampleData);
    await this.loadLists();
    this.reminders.start();
  }

  private switchTo(mode: 'account' | 'device'): void {
    this.reminders.stop();
    this.diary.reset();
    this.contacts.reset();
    this.documents.reset();
    this.source.mode.set(mode);
  }

  private async loadLists(): Promise<void> {
    await Promise.all([this.contacts.load(), this.documents.load()]);
  }

  private async ensureCsrfCookie(): Promise<void> {
    if (!readCookie(XSRF_COOKIE)) await firstValueFrom(this.api.csrf());
  }
}
