import { HttpErrorResponse } from '@angular/common/http';
import { GuestModeError } from '../guest/guest-mode-error';

interface ProblemBody {
  detail?: string;
  errors?: Record<string, string>;
}

const FIELD_LABELS: Record<string, string> = {
  displayName: 'Name',
  linkedDate: 'Linked date',
  followUp: 'Follow-up date',
  howMet: 'How you met',
};

/** Turns an API failure into one sentence for the person using the app. */
export function describeError(error: unknown): string {
  if (error instanceof GuestModeError) return error.message;
  if (!(error instanceof HttpErrorResponse)) return 'Something went wrong. Try again.';
  if (error.status === 0) {
    return 'Can’t reach the Inkfold server. Make sure the backend is running on port 8080.';
  }
  const body = (typeof error.error === 'object' ? error.error : null) as ProblemBody | null;
  if (body?.errors && Object.keys(body.errors).length) {
    const fields = Object.entries(body.errors).map(([field, message]) => `${fieldLabel(field)} ${message}`);
    return `${fields.join('; ')}.`;
  }
  if (body?.detail) return body.detail;
  if (error.status === 403) return 'The server refused the request. Reload the page and try again.';
  if (error.status === 429) return 'Too many attempts. Wait a few minutes and try again.';
  return 'Something went wrong on the server. Try again.';
}

function fieldLabel(field: string): string {
  const label = FIELD_LABELS[field] ?? field.replace(/([A-Z])/g, ' $1').toLowerCase();
  return label.charAt(0).toUpperCase() + label.slice(1);
}
