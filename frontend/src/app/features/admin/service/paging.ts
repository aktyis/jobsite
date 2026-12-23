import { HttpParams } from '@angular/common/http';

import type { Page, PageQuery } from '../models';

export function paginate<T>(all: readonly T[], q: PageQuery): Page<T> {
  const start = q.page * q.size;
  return { items: all.slice(start, start + q.size), page: q.page, size: q.size, totalItems: all.length };
}

/** Builds query params, skipping empty values. Arrays become repeated params. */
export function toParams(values: Record<string, string | number | boolean | readonly string[] | null | undefined>): HttpParams {
  let params = new HttpParams();
  for (const [key, value] of Object.entries(values)) {
    if (value === undefined || value === null || value === '') continue;
    if (Array.isArray(value)) {
      for (const v of value) params = params.append(key, String(v));
    } else {
      params = params.set(key, String(value));
    }
  }
  return params;
}
