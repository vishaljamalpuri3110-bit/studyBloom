import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';

function readCookie(name: string): string | null {
  if (typeof document === 'undefined') return null;
  const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const match = document.cookie.match(new RegExp(`(?:^|; )${escaped}=([^;]*)`));
  return match ? decodeURIComponent(match[1]) : null;
}

export const apiCredentialsInterceptor: HttpInterceptorFn = (req, next) => {
  const isApiRequest = req.url.startsWith('/api');
  if (!isApiRequest) {
    return next(req);
  }

  const isMutating = ['POST', 'PUT', 'PATCH', 'DELETE'].includes(req.method.toUpperCase());
  const xsrfToken = isMutating ? readCookie('XSRF-TOKEN') : null;

  const cloned = req.clone({
    withCredentials: true,
    setHeaders: xsrfToken && !req.headers.has('X-XSRF-TOKEN')
      ? { 'X-XSRF-TOKEN': xsrfToken }
      : {},
  });

  return next(cloned).pipe(
    catchError((err: HttpErrorResponse) => throwError(() => err))
  );
};

export function extractApiErrorMessage(err: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (err instanceof HttpErrorResponse) {
    const body = err.error as { message?: string; fieldErrors?: Record<string, string> } | null;
    if (body?.fieldErrors) {
      const firstField = Object.values(body.fieldErrors)[0];
      if (firstField) return firstField;
    }
    if (body?.message) {
      return body.message;
    }
    if (err.status === 0) {
      return 'Unable to reach the StudyBloom server. Make sure the backend is running.';
    }
  }
  return fallback;
}
