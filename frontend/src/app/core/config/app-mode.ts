import { InjectionToken } from '@angular/core';

/** `mock`: in-memory demo data and demo users. `real`: live API behind Keycloak login. */
export type AppMode = 'mock' | 'real';

export const MODE_KEY = 'jobsite.mode';
export const SYNTHETIC_JOBS_KEY = 'jobsite.syntheticJobs';
export const SESSION_STORAGE_KEY = 'jobsite.api-session';
export const MOCK_SESSION_KEY = 'jobsite.session';

function safeLocal(): Storage | null {
  try {
    return typeof localStorage !== 'undefined' ? localStorage : null;
  } catch {
    return null;
  }
}

/** Reads the runtime mode flag (default `mock`). */
export function readMode(storage: Pick<Storage, 'getItem'> | null = safeLocal()): AppMode {
  return storage?.getItem(MODE_KEY) === 'real' ? 'real' : 'mock';
}

/** Public synthetic-jobs fallback: explicit flag wins, otherwise on in mock mode and off in real mode. */
export function readSyntheticJobs(storage: Pick<Storage, 'getItem'> | null = safeLocal()): boolean {
  const flag = storage?.getItem(SYNTHETIC_JOBS_KEY);
  if (flag === 'on') return true;
  if (flag === 'off') return false;
  return readMode(storage) === 'mock';
}

/** Current mode, injectable so specs can override it. */
export const APP_MODE = new InjectionToken<AppMode>('APP_MODE', {
  providedIn: 'root',
  factory: () => readMode(),
});

export const USE_SYNTHETIC_JOBS = new InjectionToken<boolean>('USE_SYNTHETIC_JOBS', {
  providedIn: 'root',
  factory: () => readSyntheticJobs(),
});

/** Page reload hook (replaced in specs). */
export const RELOAD_PAGE = new InjectionToken<() => void>('RELOAD_PAGE', {
  providedIn: 'root',
  factory: () => () => {
    if (typeof window !== 'undefined') window.location.assign('/home');
  },
});
