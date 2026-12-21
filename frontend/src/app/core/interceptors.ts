import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { ApiError } from './models';
import { ToastService } from './toast.service';

/** Attaches the JWT to API calls. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const token = inject(AuthService).token;
  if (token && req.url.startsWith('/api')) {
    req = req.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
  }
  return next(req);
};

/**
 * Central error handling: expired sessions go back to sign-in, server/network failures toast.
 * 4xx business errors are left to the calling screen, which knows how to present them in context.
 */
export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const toast = inject(ToastService);
  return next(req).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse) {
        const isAuthCall = req.url.startsWith('/api/auth/login') || req.url.startsWith('/api/auth/register');
        if (error.status === 401 && !isAuthCall) {
          auth.logout(false);
          toast.info('Your session has ended. Please sign in again.');
          void router.navigate(['/login'], { queryParams: { returnUrl: router.url } });
        } else if (error.status === 0) {
          toast.error('Cannot reach LoanFlow. Check that the server is running.');
        } else if (error.status >= 500) {
          toast.error(apiMessage(error, 'Something went wrong on our side. Please try again.'));
        }
      }
      return throwError(() => error);
    }),
  );
};

/** Extracts the human-readable message from an ApiError body. */
export function apiMessage(error: unknown, fallback = 'Something went wrong'): string {
  if (error instanceof HttpErrorResponse) {
    const body = error.error as Partial<ApiError> | null;
    if (body && typeof body === 'object') {
      if (body.fieldErrors && Object.keys(body.fieldErrors).length) {
        return Object.values(body.fieldErrors)[0] ?? body.message ?? fallback;
      }
      if (body.message) {
        return body.message;
      }
    }
    if (error.status === 403) {
      return 'You do not have permission to do that.';
    }
  }
  return fallback;
}

export function apiCode(error: unknown): string | null {
  if (error instanceof HttpErrorResponse && error.error && typeof error.error === 'object') {
    return (error.error as Partial<ApiError>).code ?? null;
  }
  return null;
}

export function apiDetails(error: unknown): string[] {
  if (error instanceof HttpErrorResponse && error.error && typeof error.error === 'object') {
    return (error.error as Partial<ApiError>).details ?? [];
  }
  return [];
}
