import { Routes } from '@angular/router';
import { sessionGuard, signedOutGuard } from './core/auth-guards';

export const routes: Routes = [
  {
    // ?returnUrl=/where/they/were/going
    path: 'login',
    title: 'Sign in · Inkfold',
    canActivate: [signedOutGuard],
    loadComponent: () => import('./features/auth/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'forgot-password',
    title: 'Forgot password · Inkfold',
    loadComponent: () => import('./features/auth/forgot-password-page').then((m) => m.ForgotPasswordPage),
  },
  {
    // ?token=… from the emailed link
    path: 'reset-password',
    title: 'New password · Inkfold',
    loadComponent: () => import('./features/auth/reset-password-page').then((m) => m.ResetPasswordPage),
  },
  {
    // ?token=… from the emailed link
    path: 'verify-email',
    title: 'Confirm email · Inkfold',
    canActivate: [sessionGuard],
    loadComponent: () => import('./features/auth/verify-email-page').then((m) => m.VerifyEmailPage),
  },
  {
    path: '',
    canActivateChild: [sessionGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'calendar' },
      {
        // ?view=day|week|month&date=YYYY-MM-DD
        path: 'calendar',
        title: 'Calendar · Inkfold',
        loadComponent: () => import('./features/calendar/calendar-page').then((m) => m.CalendarPage),
      },
      {
        path: 'day/:date',
        title: 'Diary page · Inkfold',
        loadComponent: () => import('./features/diary-day/diary-page').then((m) => m.DiaryPage),
      },
      {
        // ?date=YYYY-MM-DD (the day to link to) &returnTo=/previous/url
        path: 'contacts/new',
        title: 'New contact · Inkfold',
        loadComponent: () => import('./features/contacts/contact-form/contact-form').then((m) => m.ContactForm),
      },
      {
        path: 'contacts/:id/edit',
        title: 'Edit contact · Inkfold',
        loadComponent: () => import('./features/contacts/contact-form/contact-form').then((m) => m.ContactForm),
      },
      {
        // ?date=YYYY-MM-DD (suggested date to link to) &returnTo=/previous/url
        path: 'scan',
        title: 'DocScanner · Inkfold',
        loadComponent: () => import('./features/documents/doc-scanner/doc-scanner').then((m) => m.DocScanner),
      },
      {
        path: 'documents/:id',
        title: 'Document · Inkfold',
        loadComponent: () => import('./features/documents/document-detail/document-detail').then((m) => m.DocumentDetail),
      },
      {
        path: 'account',
        title: 'Account · Inkfold',
        loadComponent: () => import('./features/account/account-page').then((m) => m.AccountPage),
      },
      {
        path: 'contacts/:id',
        title: 'Contact · Inkfold',
        loadComponent: () => import('./features/contacts/contact-detail/contact-detail').then((m) => m.ContactDetail),
      },
    ],
  },
  { path: '**', redirectTo: 'calendar' },
];
