import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Session } from './session';

/** Waits for start-up (signed-in session or device diary) before showing any page. Nobody is turned away. */
export const sessionGuard: CanActivateFn = async () => {
  await inject(Session).ensureStarted();
  return true;
};

/** Sends people who are already signed in away from the sign-in page. */
export const signedOutGuard: CanActivateFn = async () => {
  const router = inject(Router);
  const session = inject(Session);
  await session.ensureStarted();
  return session.user() ? router.createUrlTree(['/calendar']) : true;
};
