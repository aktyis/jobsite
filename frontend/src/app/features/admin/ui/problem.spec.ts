import { HttpErrorResponse } from '@angular/common/http';
import { describe, expect, it } from 'vitest';

import { endOfDayIso, humanize, problemDetail, resourceProblem, startOfDayIso } from './problem';

describe('problem helpers', () => {
  it('shows the RFC 7807 detail, then the title', () => {
    const withDetail = new HttpErrorResponse({ status: 400, error: { title: 'Bad Request', detail: 'The search text must have 1 to 100 characters.' } });
    expect(problemDetail(withDetail)).toBe('The search text must have 1 to 100 characters.');
    expect(problemDetail(new HttpErrorResponse({ status: 500, error: { title: 'Internal Server Error' } }))).toBe('Internal Server Error');
  });

  it('copes with non-problem bodies and plain errors', () => {
    expect(problemDetail(new HttpErrorResponse({ status: 502, error: 'Bad gateway' }))).toBe('Bad gateway');
    expect(problemDetail(new Error('boom'))).toBe('boom');
  });

  it('unwraps the cause the resource API adds', () => {
    const wrapped = Object.assign(new Error('resource'), { cause: new HttpErrorResponse({ status: 409, error: { detail: 'Already banned.' } }) });
    expect(resourceProblem(wrapped)).toBe('Already banned.');
  });

  it('formats names and date boundaries', () => {
    expect(humanize('active_postings')).toBe('Active postings');
    expect(startOfDayIso('2026-03-01')).toBe('2026-03-01T00:00:00Z');
    expect(endOfDayIso('2026-03-01')).toBe('2026-03-01T23:59:59Z');
    expect(startOfDayIso('')).toBe('');
  });
});
