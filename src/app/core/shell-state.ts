import { computed, inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { DateKey, todayKey } from './date-utils';

/** App-wide UI state: the mobile contacts drawer and the date the user is currently looking at. */
@Injectable({ providedIn: 'root' })
export class ShellState {
  private readonly router = inject(Router);

  readonly navOpen = signal(false);
  /** The current page address, kept in sync with navigation. */
  readonly url = signal('/');
  /** Sign-in and the emailed-link pages are shown on their own, without the sidebar. */
  readonly onSignInPage = computed(() => /^\/(login|forgot-password|reset-password|verify-email)\b/.test(this.url()));
  /** The date a new contact gets linked to. Calendar and diary pages keep it in sync. */
  readonly contextDate = signal<DateKey>(todayKey());
  /**
   * Set by a page with unsaved work (e.g. DocScanner with captured pages). Called on the phone's
   * back button; returning true means the page handled it, so the app doesn't navigate away.
   */
  backGuard: (() => boolean) | null = null;

  constructor() {
    this.router.events
      .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd), takeUntilDestroyed())
      .subscribe((event) => {
        this.navOpen.set(false);
        this.url.set(event.urlAfterRedirects);
      });
  }

  openNav(): void {
    this.navOpen.set(true);
  }

  closeNav(): void {
    this.navOpen.set(false);
  }

  /** Opens the new-contact form from any page, linked to the current date. */
  addContact(): void {
    this.closeNav();
    if (this.router.url.startsWith('/contacts/new')) return;
    this.router.navigate(['/contacts/new'], {
      queryParams: { date: this.contextDate(), returnTo: this.router.url },
    });
  }

  /** Opens the sign-in page, coming back here afterwards. */
  signIn(): void {
    this.closeNav();
    if (this.onSignInPage()) return;
    this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
  }

  /** Opens DocScanner from any page; scans can be linked to the current date. */
  scanDocument(): void {
    this.closeNav();
    if (this.router.url.startsWith('/scan')) return;
    this.router.navigate(['/scan'], {
      queryParams: { date: this.contextDate(), returnTo: this.router.url },
    });
  }
}
