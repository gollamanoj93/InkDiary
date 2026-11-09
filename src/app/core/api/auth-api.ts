import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { defer, firstValueFrom, from, map, Observable, of, switchMap, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { appPlatform, isNativeApp } from '../platform';
import { UserDto } from './api-types';
import { TokenResponse, TokenStore } from './token-store';

/**
 * Sign-in for both kinds of client: the website uses a cookie session (with CSRF protection);
 * the phone apps use tokens kept in secure storage. Callers don't need to know which.
 */
@Injectable({ providedIn: 'root' })
export class AuthApi {
  private readonly http = inject(HttpClient);
  private readonly tokens = inject(TokenStore);
  private readonly base = environment.apiBaseUrl;
  private readonly native = isNativeApp();

  /** Picks up the CSRF cookie before the first sign-in (website only). */
  csrf(): Observable<void> {
    return this.native ? of(undefined) : this.http.get<void>(`${this.base}/auth/csrf`);
  }

  /** The signed-in user; fails with 401 when nobody is signed in. */
  me(): Observable<UserDto> {
    if (!this.native) return this.http.get<UserDto>(`${this.base}/auth/me`);
    return from(this.tokens.hasTokens()).pipe(
      switchMap((has) => (has ? this.http.get<UserDto>(`${this.base}/auth/me`) : throwError(() => new HttpErrorResponse({ status: 401 })))),
    );
  }

  login(email: string, password: string): Observable<UserDto> {
    if (!this.native) return this.http.post<UserDto>(`${this.base}/auth/login`, { email, password });
    return this.withTokens(this.http.post<TokenResponse>(`${this.base}/auth/token/login`, {
      credentials: { email, password },
      deviceName: this.deviceName(),
    }));
  }

  /** `sampleData: false` creates an empty account, e.g. when copying in entries from this device. */
  register(displayName: string, email: string, password: string, sampleData = true): Observable<UserDto> {
    const account = { displayName, email, password, sampleData };
    if (!this.native) return this.http.post<UserDto>(`${this.base}/auth/register`, account);
    return this.withTokens(this.http.post<TokenResponse>(`${this.base}/auth/token/register`, {
      account,
      deviceName: this.deviceName(),
    }));
  }

  logout(): Observable<void> {
    if (!this.native) return this.http.post<void>(`${this.base}/auth/logout`, null);
    // Revoke on the server (needs the token), then forget it here even if the server can't be reached.
    return defer(async () => {
      try {
        await firstValueFrom(this.http.post<void>(`${this.base}/auth/token/logout`, null));
      } finally {
        await this.tokens.clear();
      }
    });
  }

  /** Deletes every entry and contact, including the examples. */
  clearData(): Observable<UserDto> {
    return this.http.delete<UserDto>(`${this.base}/account/data`);
  }

  /** Emails a reset link if the address has an account (the answer is the same either way). */
  requestPasswordReset(email: string): Observable<void> {
    return this.http.post<void>(`${this.base}/auth/password-reset`, { email });
  }

  /** Sets a new password from an emailed link. Signs the account out everywhere. */
  resetPassword(token: string, newPassword: string): Observable<void> {
    return this.http.post<void>(`${this.base}/auth/password-reset/confirm`, { token, newPassword });
  }

  /** Confirms the email address from the emailed link. */
  verifyEmail(token: string): Observable<void> {
    return this.http.post<void>(`${this.base}/auth/verify-email`, { token });
  }

  resendVerification(): Observable<void> {
    return this.http.post<void>(`${this.base}/account/verify-email/resend`, null);
  }

  /** A ZIP with everything in the account. */
  exportData(): Observable<Blob> {
    return this.http.get(`${this.base}/account/export`, { responseType: 'blob' });
  }

  /** Deletes the account and everything in it. On the phone, also forgets this device's sign-in. */
  deleteAccount(password: string): Observable<void> {
    const request = this.http.post<void>(`${this.base}/account/delete`, { password });
    if (!this.native) return request;
    return defer(async () => {
      await firstValueFrom(request);
      await this.tokens.clear();
    });
  }

  private withTokens(request: Observable<TokenResponse>): Observable<UserDto> {
    return request.pipe(
      switchMap((response) => from(this.tokens.save(response)).pipe(map(() => response.user))),
    );
  }

  private deviceName(): string {
    return `Inkfold for ${appPlatform() === 'ios' ? 'iPhone' : 'Android'}`;
  }
}
