import { TestBed } from '@angular/core/testing';

import { USE_MOCK_API } from '../api/api-config';
import { APP_MODE, AppMode, MODE_KEY, readMode, readSyntheticJobs, RELOAD_PAGE, SYNTHETIC_JOBS_KEY } from './app-mode';
import { ModeService } from './mode-service';
import { LOCAL_STORAGE, SESSION_STORAGE } from './tokens';

function mem(seed: Record<string, string> = {}) {
  const store = { ...seed };
  return {
    store,
    api: {
      getItem: (k: string) => store[k] ?? null,
      setItem: (k: string, v: string) => (store[k] = v),
      removeItem: (k: string) => delete store[k],
    } as unknown as Storage,
  };
}

describe('mode flags', () => {
  it('defaults to mock with synthetic jobs on', () => {
    const s = mem().api;
    expect(readMode(s)).toBe('mock');
    expect(readSyntheticJobs(s)).toBe(true);
  });

  it('real mode turns synthetic jobs off unless overridden', () => {
    expect(readSyntheticJobs(mem({ [MODE_KEY]: 'real' }).api)).toBe(false);
    expect(readSyntheticJobs(mem({ [MODE_KEY]: 'real', [SYNTHETIC_JOBS_KEY]: 'on' }).api)).toBe(true);
  });

  it('USE_MOCK_API follows the mode', () => {
    for (const [mode, expected] of [['mock', true], ['real', false]] as [AppMode, boolean][]) {
      TestBed.resetTestingModule();
      TestBed.configureTestingModule({ providers: [{ provide: APP_MODE, useValue: mode }] });
      expect(TestBed.inject(USE_MOCK_API)).toBe(expected);
    }
  });

  it('switching mode ends the session, stores the flag and reloads', () => {
    TestBed.resetTestingModule();
    const local = mem({ 'jobsite.session': '{}', [SYNTHETIC_JOBS_KEY]: 'on' });
    const session = mem({ 'jobsite.api-session': '{}' });
    const reload = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        { provide: APP_MODE, useValue: 'mock' },
        { provide: LOCAL_STORAGE, useValue: local.api },
        { provide: SESSION_STORAGE, useValue: session.api },
        { provide: RELOAD_PAGE, useValue: reload },
      ],
    });
    TestBed.inject(ModeService).setMode('real');
    expect(local.store[MODE_KEY]).toBe('real');
    expect(local.store['jobsite.session']).toBeUndefined();
    expect(local.store[SYNTHETIC_JOBS_KEY]).toBeUndefined();
    expect(session.store['jobsite.api-session']).toBeUndefined();
    expect(reload).toHaveBeenCalledOnce();
  });
});
