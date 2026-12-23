import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { catchError, Observable, throwError } from 'rxjs';

import { API_BASE } from './api-config';

type Primitive = string | number | boolean;
export type QueryParams = Record<string, Primitive | readonly Primitive[] | null | undefined>;

/** RFC 7807 problem+json as returned by the JobSite API. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  code?: string;
  correlationId?: string;
}

/** Normalised error thrown by {@link ApiClient}. `message` is safe to show to the user. */
export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
    public readonly problem?: ProblemDetail
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error;
  // Angular resources wrap the thrown value: unwrap `cause`.
  const cause = (error as { cause?: unknown } | null)?.cause;
  if (cause instanceof ApiError) return cause;
  if (error instanceof HttpErrorResponse) {
    const body = error.error as ProblemDetail | null;
    const problem = body && typeof body === 'object' ? body : undefined;
    if (error.status === 0) return new ApiError(0, 'The server is not reachable. Check your connection and try again.');
    const message = problem?.detail || problem?.title || error.statusText || `Request failed (${error.status})`;
    return new ApiError(error.status, message, problem);
  }
  return new ApiError(-1, error instanceof Error ? error.message : 'Unexpected error');
}

/** Message to show in an error state (RFC 7807 `detail` when present). */
export function errorMessage(error: unknown): string {
  return toApiError(error).message;
}

/** Small typed wrapper over HttpClient: base path, query params, problem+json errors. */
@Service()
export class ApiClient {
  private readonly _http = inject(HttpClient);

  get<T>(path: string, params?: QueryParams, headers?: Record<string, string>): Observable<T> {
    return this._http
      .get<T>(this._url(path), { params: this._params(params), headers: this._headers(headers) })
      .pipe(catchError((e) => throwError(() => toApiError(e))));
  }

  post<T>(path: string, body?: unknown, params?: QueryParams): Observable<T> {
    return this._http
      .post<T>(this._url(path), body ?? {}, { params: this._params(params) })
      .pipe(catchError((e) => throwError(() => toApiError(e))));
  }

  put<T>(path: string, body: unknown, headers?: Record<string, string>): Observable<T> {
    return this._http
      .put<T>(this._url(path), body, { headers: this._headers(headers) })
      .pipe(catchError((e) => throwError(() => toApiError(e))));
  }

  delete<T = void>(path: string): Observable<T> {
    return this._http.delete<T>(this._url(path)).pipe(catchError((e) => throwError(() => toApiError(e))));
  }

  private _url(path: string): string {
    return `${API_BASE}${path.startsWith('/') ? path : `/${path}`}`;
  }

  private _headers(headers?: Record<string, string>): HttpHeaders | undefined {
    return headers ? new HttpHeaders(headers) : undefined;
  }

  private _params(params?: QueryParams): HttpParams {
    let result = new HttpParams();
    if (!params) return result;
    for (const [key, value] of Object.entries(params)) {
      if (value === null || value === undefined || value === '') continue;
      if (Array.isArray(value)) {
        for (const v of value) result = result.append(key, String(v));
      } else {
        result = result.set(key, String(value));
      }
    }
    return result;
  }
}
