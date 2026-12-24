import { inject, Service } from '@angular/core';

import { APP_MODE, AppMode, MOCK_SESSION_KEY, MODE_KEY, RELOAD_PAGE, SESSION_STORAGE_KEY, SYNTHETIC_JOBS_KEY, USE_SYNTHETIC_JOBS } from './app-mode';
import { LOCAL_STORAGE, SESSION_STORAGE } from './tokens';

/** Runtime "Data: Mock | Live API" switch. Changing it logs out (sessions never mix) and reloads the page. */
@Service()
export class ModeService {
  private readonly _local = inject(LOCAL_STORAGE);
  private readonly _session = inject(SESSION_STORAGE);
  private readonly _reload = inject(RELOAD_PAGE);
  public readonly mode: AppMode = inject(APP_MODE);
  public readonly syntheticJobs: boolean = inject(USE_SYNTHETIC_JOBS);
  public readonly isReal = this.mode === 'real';


  setMode(mode: AppMode): void {
    if (mode === this.mode) return;
    this._endSession();
    this._local?.setItem(MODE_KEY, mode);
    // The synthetic-jobs default depends on the mode: drop an explicit override.
    this._local?.removeItem(SYNTHETIC_JOBS_KEY);
    this._reload();
  }

  setSyntheticJobs(on: boolean): void {
    this._local?.setItem(SYNTHETIC_JOBS_KEY, on ? 'on' : 'off');
    this._reload();
  }

  private _endSession(): void {
    // Best effort server logout for a live session (fire and forget: the page reloads right away).
    try {
      const raw = this._session?.getItem(SESSION_STORAGE_KEY);
      const token = raw ? (JSON.parse(raw) as { accessToken?: string }).accessToken : null;
      if (token && typeof fetch === 'function') {
        void fetch('/api/v1/sessions/current', { method: 'DELETE', headers: { Authorization: `Bearer ${token}` }, keepalive: true }).catch(
          () => undefined
        );
      }
    } catch {
      // ignore
    }
    this._session?.removeItem(SESSION_STORAGE_KEY);
    this._local?.removeItem(MOCK_SESSION_KEY);
  }
}
