import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { APP_MODE, AppMode, SESSION_STORAGE_KEY } from '@core/config/app-mode';
import { LOCAL_STORAGE, SESSION_STORAGE } from '@core/config/tokens';

import { authInterceptor } from './auth-interceptor';
import { AuthService } from './auth-service';
import { areaForRoles } from './auth.model';

@Component({ template: '' })
class Stub {}

function memoryStorage(seed: Record<string, string> = {}) {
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

const CURRENT = {
  userAccountId: 'u-1',
  roles: ['EMPLOYER_OWNER'],
  idleExpiresAt: '2999-01-01T00:30:00Z',
  warnAt: '2999-01-01T00:28:00Z',
};
const TOKENS = { accessToken: 'tok-1', expiresAt: '2999-01-01T00:00:00Z', mfaRequired: false, mfaEnrollmentRequired: false };

describe('areaForRoles', () => {
  it('maps API roles to UI areas', () => {
    expect(areaForRoles(['VERIFICATION_OFFICER'])).toBe('ADMIN');
    expect(areaForRoles(['EMPLOYER_RECRUITER'])).toBe('EMPLOYER');
    expect(areaForRoles(['JOB_SEEKER'])).toBe('JOB_SEEKER');
    expect(areaForRoles(['PARTNER'])).toBeNull();
  });
});

describe('live auth', () => {
  let session: ReturnType<typeof memoryStorage>;
  let http: HttpTestingController;
  let router: Router;

  function setup(mode: AppMode = 'real', seed: Record<string, string> = {}) {
    session = memoryStorage(seed);
    TestBed.configureTestingModule({
      providers: [
        { provide: APP_MODE, useValue: mode },
        { provide: LOCAL_STORAGE, useValue: memoryStorage().api },
        { provide: SESSION_STORAGE, useValue: session.api },
        provideRouter([
          { path: 'home', component: Stub },
          { path: 'login', component: Stub },
          { path: 'employer', component: Stub },
        ]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    return TestBed.inject(AuthService);
  }

  afterEach(() => http.verify());

  it('login success stores the token in sessionStorage and builds the session user', async () => {
    const auth = setup();
    const result = auth.signIn('hr@example.com', 'pw');
    http.expectOne('/api/v1/sessions').flush(TOKENS);
    await Promise.resolve();
    await vi.waitFor(() => http.expectOne('/api/v1/sessions/current').flush(CURRENT));
    const step = await result;
    expect(step.kind).toBe('done');
    expect(auth.user()).toMatchObject({ id: 'u-1', email: 'hr@example.com', role: 'EMPLOYER', roles: ['EMPLOYER_OWNER'] });
    expect(auth.hasRole('EMPLOYER')).toBe(true);
    expect(auth.hasRole('EMPLOYER_OWNER')).toBe(true);
    expect(auth.hasRole('ADMIN')).toBe(false);
    expect(JSON.parse(session.store[SESSION_STORAGE_KEY]).accessToken).toBe('tok-1');
    expect(auth.token()).toBe('tok-1');
  });

  it('reports MFA required', async () => {
    const auth = setup();
    const result = auth.signIn('a@example.com', 'pw');
    http.expectOne('/api/v1/sessions').flush({ mfaRequired: true, mfaChallengeToken: 'ch-1' });
    expect(await result).toEqual({ kind: 'mfa', challengeToken: 'ch-1' });
    expect(auth.isAuthenticated()).toBe(false);

    const verify = auth.verifyMfa('ch-1', '123456');
    const req = http.expectOne('/api/v1/sessions/mfa-verifications');
    expect(req.request.body).toEqual({ mfaChallengeToken: 'ch-1', code: '123456' });
    req.flush(TOKENS);
    await vi.waitFor(() => http.expectOne('/api/v1/sessions/current').flush({ ...CURRENT, roles: ['ADMIN'] }));
    expect((await verify).kind).toBe('done');
    expect(auth.role()).toBe('ADMIN');
  });

  it('handles MFA enrollment on first login', async () => {
    const auth = setup();
    const result = auth.signIn('admin@jobsite.local', 'pw');
    http.expectOne('/api/v1/sessions').flush({ mfaEnrollmentRequired: true, mfaEnrollmentToken: 'en-1' });
    expect(await result).toEqual({ kind: 'enroll', enrollmentToken: 'en-1' });

    const start = auth.startMfaEnrollment('en-1');
    http.expectOne('/api/v1/sessions/mfa-enrollments').flush({ otpauthUri: 'otpauth://totp/x?secret=ABC', secretForManualEntry: 'ABC' });
    expect(await start).toEqual({ otpauthUri: 'otpauth://totp/x?secret=ABC', secretForManualEntry: 'ABC' });

    const confirm = auth.confirmMfaEnrollment('en-1', '654321');
    const req = http.expectOne('/api/v1/sessions/mfa-enrollments/confirmations');
    expect(req.request.body).toEqual({ mfaEnrollmentToken: 'en-1', code: '654321' });
    req.flush(TOKENS);
    await vi.waitFor(() => http.expectOne('/api/v1/sessions/current').flush({ ...CURRENT, roles: ['ADMIN'] }));
    expect((await confirm).kind).toBe('done');
  });

  it('shows the problem detail for bad credentials', async () => {
    const auth = setup();
    const result = auth.signIn('a@example.com', 'bad');
    http
      .expectOne('/api/v1/sessions')
      .flush({ detail: 'The login name or password is wrong.', code: 'IDENTITY_ACCESS_INVALID_CREDENTIALS' }, { status: 401, statusText: 'Unauthorized' });
    await expect(result).rejects.toMatchObject({ status: 401, message: 'The login name or password is wrong.' });
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('a 401 session-expired answer clears the session and goes to /login with returnUrl', async () => {
    const stored = { accessToken: 'tok-1', expiresAt: '2999-01-01T00:00:00Z', user: { id: 'u-1', name: 'x', email: 'x', role: 'EMPLOYER', roles: ['EMPLOYER_OWNER'] } };
    const auth = setup('real', { [SESSION_STORAGE_KEY]: JSON.stringify(stored) });
    await Promise.resolve();
    http.expectOne('/api/v1/sessions/current').flush(CURRENT); // revalidation
    await router.navigateByUrl('/employer');
    expect(auth.isAuthenticated()).toBe(true);

    TestBed.inject(HttpClient).get('/api/v1/employers/me').subscribe({ error: () => undefined });
    http
      .expectOne('/api/v1/employers/me')
      .flush({ code: 'IDENTITY_ACCESS_SESSION_EXPIRED', detail: 'expired' }, { status: 401, statusText: 'Unauthorized' });
    await vi.waitFor(() => expect(router.url).toBe('/login?returnUrl=%2Femployer'));
    expect(auth.isAuthenticated()).toBe(false);
    expect(session.store[SESSION_STORAGE_KEY]).toBeUndefined();
  });

  it('logout calls DELETE /sessions/current and clears storage', async () => {
    const stored = { accessToken: 'tok-1', expiresAt: '2999-01-01T00:00:00Z', user: { id: 'u-1', name: 'x', email: 'x', role: 'EMPLOYER' } };
    const auth = setup('real', { [SESSION_STORAGE_KEY]: JSON.stringify(stored) });
    await Promise.resolve();
    http.expectOne('/api/v1/sessions/current').flush(CURRENT);
    const done = auth.logout();
    const del = http.expectOne((r) => r.method === 'DELETE' && r.url === '/api/v1/sessions/current');
    expect(del.request.headers.get('Authorization')).toBe('Bearer tok-1');
    del.flush(null, { status: 204, statusText: 'No Content' });
    await done;
    expect(auth.user()).toBeNull();
    expect(session.store[SESSION_STORAGE_KEY]).toBeUndefined();
  });
});

describe('authInterceptor', () => {
  function create(mode: AppMode, token: boolean) {
    const session = memoryStorage(
      token
        ? { [SESSION_STORAGE_KEY]: JSON.stringify({ accessToken: 'tok-9', expiresAt: '2999-01-01T00:00:00Z', user: { id: 'u', name: 'n', email: 'e', role: 'JOB_SEEKER' } }) }
        : {}
    );
    TestBed.configureTestingModule({
      providers: [
        { provide: APP_MODE, useValue: mode },
        { provide: LOCAL_STORAGE, useValue: memoryStorage().api },
        { provide: SESSION_STORAGE, useValue: session.api },
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    TestBed.inject(AuthService);
    return TestBed.inject(HttpTestingController);
  }

  it('adds the bearer header only to /api/ URLs', async () => {
    const http = create('real', true);
    await Promise.resolve();
    http.match('/api/v1/sessions/current').forEach((r) => r.flush(CURRENT));
    const client = TestBed.inject(HttpClient);
    client.get('/api/v1/job-seekers/me').subscribe();
    client.get('https://other.example.com/api/v1/x').subscribe();
    client.get('/assets/i18n/en.json').subscribe();
    expect(http.expectOne('/api/v1/job-seekers/me').request.headers.get('Authorization')).toBe('Bearer tok-9');
    expect(http.expectOne('https://other.example.com/api/v1/x').request.headers.has('Authorization')).toBe(false);
    expect(http.expectOne('/assets/i18n/en.json').request.headers.has('Authorization')).toBe(false);
  });

  it('adds nothing without a token or in mock mode', () => {
    const anon = create('real', false);
    TestBed.inject(HttpClient).get('/api/v1/job-listings').subscribe();
    expect(anon.expectOne('/api/v1/job-listings').request.headers.has('Authorization')).toBe(false);
  });

  it('adds nothing in mock mode', () => {
    TestBed.resetTestingModule();
    const http = create('mock', true);
    TestBed.inject(HttpClient).get('/api/v1/job-listings').subscribe();
    expect(http.expectOne('/api/v1/job-listings').request.headers.has('Authorization')).toBe(false);
  });
});
