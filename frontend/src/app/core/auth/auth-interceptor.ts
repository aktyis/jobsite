import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { APP_MODE } from '@core/config/app-mode';
import { catchError, throwError } from 'rxjs';

import { isSessionExpiredCode } from './api-session';
import { AuthService } from './auth-service';

/** Only same-origin API calls (`/api/...`) ever receive the bearer token. */
export function isApiUrl(url: string): boolean {
  return url.startsWith('/api/');
}

/**
 * Live mode only: adds `Authorization: Bearer <token>` to `/api/` requests when a token exists, and clears the
 * session (then redirects to /login) when the API answers 401 with a session-expired / unauthenticated problem.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (inject(APP_MODE) !== 'real' || !isApiUrl(req.url)) return next(req);
  const auth = inject(AuthService);
  const token = auth.token();
  const outgoing = token && !req.headers.has('Authorization') ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
  return next(outgoing).pipe(
    catchError((error: unknown) => {
      if (
        error instanceof HttpErrorResponse &&
        error.status === 401 &&
        !!token &&
        isSessionExpiredCode((error.error as { code?: string } | null)?.code)
      ) {
        auth.sessionExpired();
      }
      return throwError(() => error);
    })
  );
};
