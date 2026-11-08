import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject, Injector } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { isNativeApp } from '../platform';
import { Session } from '../session';
import { readCookie, XSRF_COOKIE, XSRF_HEADER } from './cookies';
import { TokenStore } from './token-store';

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);
/** Token endpoints authenticate with a password or refresh token, not a bearer token. */
const TOKEN_ENDPOINTS = ['/auth/token/login', '/auth/token/register', '/auth/token/refresh'];

/**
 * For calls to the Inkfold API only.
 *
 * Website: sends the session cookie (`withCredentials`) and echoes the CSRF cookie in
 * X-XSRF-TOKEN on state-changing requests (Angular's built-in XSRF support skips absolute URLs).
 *
 * Phone apps: sends `Authorization: Bearer <access token>` from secure storage; if the API says the
 * token is no longer valid, refreshes it once and retries.
 *
 * Either way, a 401 that can't be fixed ends the session.
 */
export const apiInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(environment.apiBaseUrl)) return next(req);
  const injector = inject(Injector);
  const isAuthCall = req.url.startsWith(`${environment.apiBaseUrl}/auth/`);
  const signOutOn401 = (error: unknown) => {
    if (error instanceof HttpErrorResponse && error.status === 401 && !isAuthCall) {
      void injector.get(Session).expired();
    }
    return throwError(() => error);
  };

  if (!isNativeApp()) {
    let headers = req.headers;
    if (!SAFE_METHODS.has(req.method)) {
      const token = readCookie(XSRF_COOKIE);
      if (token) headers = headers.set(XSRF_HEADER, token);
    }
    return next(req.clone({ withCredentials: true, headers })).pipe(catchError(signOutOn401));
  }

  if (TOKEN_ENDPOINTS.some((path) => req.url.startsWith(environment.apiBaseUrl + path))) return next(req);

  const tokens = injector.get(TokenStore);
  const withToken = (r: HttpRequest<unknown>, token: string | null) =>
    token ? r.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : r;

  return from(tokens.accessToken()).pipe(
    switchMap((token) => next(withToken(req, token)).pipe(
      catchError((error: unknown) => {
        if (!(error instanceof HttpErrorResponse) || error.status !== 401 || !token) return throwError(() => error);
        // The access token was rejected (expired early or revoked): refresh once and retry.
        return from(tokens.refresh()).pipe(
          switchMap((fresh) => (fresh ? next(withToken(req, fresh.accessToken)) : throwError(() => error))),
        );
      }),
    )),
    catchError(signOutOn401),
  );
};
