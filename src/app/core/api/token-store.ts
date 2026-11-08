import { HttpBackend, HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { SecureStorage } from '@aparajita/capacitor-secure-storage';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { UserDto } from './api-types';

/** What the API returns from the token sign-in endpoints. */
export interface TokenResponse {
  accessToken: string;
  accessTokenExpiresAt: string;
  refreshToken: string;
  refreshTokenExpiresAt: string;
  user: UserDto;
}

interface StoredTokens {
  accessToken: string;
  accessTokenExpiresAt: string;
  refreshToken: string;
}

const STORAGE_KEY = 'inkday.tokens';
/** Refresh a little before the access token expires, so requests don't fail mid-flight. */
const REFRESH_MARGIN_MS = 60_000;

/**
 * The phone app's sign-in tokens, kept in the Android Keystore / iOS Keychain (never in web
 * storage). Hands out a valid access token, refreshing it when needed; concurrent callers share
 * one refresh so a rotated refresh token is never used twice.
 */
@Injectable({ providedIn: 'root' })
export class TokenStore {
  /** Bypasses the API interceptor, which itself asks this store for tokens. */
  private readonly http = new HttpClient(inject(HttpBackend));
  private cache: StoredTokens | null | undefined;
  private refreshing: Promise<StoredTokens | null> | null = null;

  async hasTokens(): Promise<boolean> {
    return (await this.read()) !== null;
  }

  async save(response: TokenResponse): Promise<void> {
    const tokens: StoredTokens = {
      accessToken: response.accessToken,
      accessTokenExpiresAt: response.accessTokenExpiresAt,
      refreshToken: response.refreshToken,
    };
    this.cache = tokens;
    await SecureStorage.set(STORAGE_KEY, JSON.stringify(tokens));
  }

  async clear(): Promise<void> {
    this.cache = null;
    try {
      await SecureStorage.remove(STORAGE_KEY);
    } catch {
      // Nothing stored.
    }
  }

  /** A current access token, refreshed first if it's about to expire. Null when signed out. */
  async accessToken(): Promise<string | null> {
    const tokens = await this.read();
    if (!tokens) return null;
    if (Date.parse(tokens.accessTokenExpiresAt) - Date.now() > REFRESH_MARGIN_MS) return tokens.accessToken;
    return (await this.refresh())?.accessToken ?? null;
  }

  /** Swaps the refresh token for new tokens. Null (and signed out) if the server refuses. */
  refresh(): Promise<StoredTokens | null> {
    this.refreshing ??= this.doRefresh().finally(() => (this.refreshing = null));
    return this.refreshing;
  }

  private async doRefresh(): Promise<StoredTokens | null> {
    const tokens = await this.read();
    if (!tokens) return null;
    try {
      const response = await firstValueFrom(
        this.http.post<TokenResponse>(`${environment.apiBaseUrl}/auth/token/refresh`, { refreshToken: tokens.refreshToken }),
      );
      await this.save(response);
      return this.cache ?? null;
    } catch (error) {
      // 401: the refresh token expired or was revoked. Network errors keep the tokens for later.
      if ((error as { status?: number }).status === 401) await this.clear();
      return null;
    }
  }

  private async read(): Promise<StoredTokens | null> {
    if (this.cache !== undefined) return this.cache;
    try {
      const raw = await SecureStorage.get(STORAGE_KEY);
      this.cache = typeof raw === 'string' ? (JSON.parse(raw) as StoredTokens) : null;
    } catch {
      this.cache = null;
    }
    return this.cache;
  }
}
