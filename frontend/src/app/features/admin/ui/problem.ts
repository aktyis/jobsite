import { HttpErrorResponse } from '@angular/common/http';

/** RFC 7807 problem+json as produced by the JobSite API. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  code?: string;
  correlationId?: string;
}

export function problemOf(err: unknown): ProblemDetail {
  if (err instanceof HttpErrorResponse) {
    const body = err.error;
    if (body && typeof body === 'object') return body as ProblemDetail;
    return { status: err.status, title: err.statusText, detail: typeof body === 'string' && body ? body : err.message };
  }
  if (err && typeof err === 'object' && 'detail' in err) return err as ProblemDetail;
  return { detail: err instanceof Error ? err.message : String(err) };
}

/** The human readable message: `detail` first, then `title`. */
export function problemDetail(err: unknown): string {
  const p = problemOf(err);
  return p.detail || p.title || 'Unexpected error';
}

/** Message for a failed Angular resource: unwraps the `cause` the resource API adds around the thrown error. */
export function resourceProblem(err: unknown): string {
  const inner = err && typeof err === 'object' && 'cause' in err && (err as { cause?: unknown }).cause ? (err as { cause: unknown }).cause : err;
  return problemDetail(inner);
}

/** Short id for tables ("0000…0064"). */
export function shortId(id: string | null | undefined): string {
  return id ? `${id.slice(0, 8)}…` : '';
}

/** `active_postings` -> `Active postings` (report column and metric names come from the API as snake_case). */
export function humanize(name: string): string {
  const s = name.replaceAll('_', ' ').trim();
  return s ? s.charAt(0).toUpperCase() + s.slice(1).toLowerCase() : s;
}

/** First day boundary helpers for `<input type="date">` values -> ISO instants the API expects. */
export function startOfDayIso(date: string): string {
  return date ? `${date}T00:00:00Z` : '';
}
export function endOfDayIso(date: string): string {
  return date ? `${date}T23:59:59Z` : '';
}
export function isoDateDaysAgo(days: number): string {
  return new Date(Date.now() - days * 86_400_000).toISOString().slice(0, 10);
}
