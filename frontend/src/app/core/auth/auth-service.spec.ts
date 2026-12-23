import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { LOCAL_STORAGE } from '@core/config/tokens';

import { AuthService } from './auth-service';
import { DEMO_USERS } from './auth.model';

@Component({ template: '' })
class HomeStub {}

describe('AuthService', () => {
  let store: Record<string, string>;

  function create(): AuthService {
    TestBed.resetTestingModule();
    const storage = {
      getItem: (k: string) => store[k] ?? null,
      setItem: (k: string, v: string) => (store[k] = v),
      removeItem: (k: string) => delete store[k],
    };
    TestBed.configureTestingModule({
      providers: [{ provide: LOCAL_STORAGE, useValue: storage }, provideRouter([{ path: 'home', component: HomeStub }])],
    });
    return TestBed.inject(AuthService);
  }

  beforeEach(() => (store = {}));

  it('starts anonymous', () => {
    const auth = create();
    expect(auth.user()).toBeNull();
    expect(auth.role()).toBeNull();
    expect(auth.hasRole('ADMIN')).toBe(false);
  });

  it('login exposes role/user, persists the session and returns the role home', () => {
    const auth = create();
    const seeker = DEMO_USERS.find((u) => u.role === 'JOB_SEEKER')!;
    expect(auth.login(seeker)).toBe('/seeker');
    expect(auth.role()).toBe('JOB_SEEKER');
    expect(auth.hasRole('JOB_SEEKER', 'ADMIN')).toBe(true);
    expect(auth.hasRole('EMPLOYER')).toBe(false);
    expect(create().user()).toEqual(seeker);
  });

  it('ignores a corrupt stored session', () => {
    store['jobsite.session'] = '{"role":"ROOT"}';
    expect(create().user()).toBeNull();
  });

  it('logout clears the session', async () => {
    const auth = create();
    auth.login(DEMO_USERS[0]);
    await auth.logout();
    expect(auth.user()).toBeNull();
    expect(store['jobsite.session']).toBeUndefined();
  });

  it('loginWithEmail maps known demo emails', () => {
    const auth = create();
    expect(auth.loginWithEmail('EMPLOYER@jobsite.test')).toBe('/employer');
    expect(auth.loginWithEmail('nobody@x.test')).toBeNull();
  });
});
