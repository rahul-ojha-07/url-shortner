import { HttpErrorResponse } from '@angular/common/http';

/** Prefers actionable field errors for client mistakes and uses the local fallback for server or network failures. */
export function apiErrorMessage({ status, error }: HttpErrorResponse, fallback: string): string {
  if (status >= 400 && status < 500) {
    const instructions = Object.values(error?.fields ?? {})
      .filter((value): value is string => typeof value === 'string' && value.length > 0);
    if (instructions.length) return instructions.join(' ');
    if (typeof error?.message === 'string' && error.message) return error.message;
  }
  return fallback;
}
