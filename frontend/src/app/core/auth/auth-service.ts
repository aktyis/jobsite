import { Injector, Service, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { APP_MODE, MOCK_SESSION_KEY } from '@core/config/app-mode';
import { LOCAL_STORAGE } from '@core/config/tokens';

import { ApiSession, LoginStep, MfaEnrollment } from './api-session';

import { DEMO_USERS, ROLE_HOME, Role, ROLES, SessionUser } from './auth.model';

const STORAGE_KEY = MOCK_SESSION_KEY;

function isSessionUser(value: unknown): value is SessionUser {
  if (!value || typeof value !== 'object') return false;
  const v = value as Record<string, unknown>;
  return (
    typeof v['id'] === 'string' &&
    typeof v['name'] === 'string' &&
    typeof v['email'] === 'string' &&
    typeof v['role'] === 'string' &&
    (ROLES as readonly string[]).includes(v['role'])
  );
}

/**
 * Session facade used by guards, layout and pages. Backend strategy chosen by the runtime mode flag:
 * - `mock`: the logged-in demo user lives in a signal mirrored to localStorage (unchanged behaviour).
 * - `real`: {@link ApiSession} signs in against `POST /api/v1/sessions` (Keycloak, optional MFA).
 */
@Service()
export class AuthService {
  private readonly _router = inject(Router);
  private readonly _storage = inject(LOCAL_STORAGE);
  private readonly _injector = inject(Injector);

  /** `true` in live mode. */
  public readonly isReal = inject(APP_MODE) === 'real';
  private readonly _api: ApiSession | null = this.isReal ? this._injector.get(ApiSession) : null;

  private readonly _mockUser = signal<SessionUser | null>(this.isReal ? null : this._restore());

  public readonly user = computed(() => (this._api ? this._api.user() : this._mockUser()));
  /** Kept for template compatibility. */
  public readonly currentUser = this.user;
  public readonly role = computed<Role | null>(() => this.user()?.role ?? null);
  public readonly isAuthenticated = computed(() => this.user() !== null);
  public readonly demoUsers: readonly SessionUser[] = this.isReal ? [] : DEMO_USERS;

  constructor() {
    // Deferred: the interceptor injects this service, so the request must not start inside the constructor.
    if (this._api) queueMicrotask(() => void this._api?.revalidate());
  }

  /** Bearer token of the live session (null in mock mode or when signed out). */
  token(): string | null {
    return this._api?.token() ?? null;
  }

  /** True when the user holds the UI area role (`ADMIN`, `JOB_SEEKER`, `EMPLOYER`) or the API role of that name. */
  hasRole(...roles: string[]): boolean {
    const user = this.user();
    if (!user) return false;
    return roles.includes(user.role) || (user.roles?.some((r) => roles.includes(r)) ?? false);
  }

  homeFor(role: Role): string {
    return ROLE_HOME[role];
  }

  /** Mock login: signs in as one of the demo users and returns the URL of that role's home. */
  login(user: SessionUser): string {
    this._mockUser.set(user);
    this._storage?.setItem(STORAGE_KEY, JSON.stringify(user));
    return ROLE_HOME[user.role];
  }

  /** Mock login by email (password is not checked): returns the home URL, or null if the email is unknown. */
  loginWithEmail(email: string): string | null {
    const user = DEMO_USERS.find((u) => u.email.toLowerCase() === email.trim().toLowerCase());
    return user ? this.login(user) : null;
  }

  async logout(): Promise<boolean> {
    if (this._api) {
      await this._api.logout();
    } else {
      this._mockUser.set(null);
      this._storage?.removeItem(STORAGE_KEY);
    }
    return this._router.navigate(['/home']);
  }

  // ---- live mode ----

  signIn(loginName: string, password: string): Promise<LoginStep> {
    return this._live().login(loginName, password);
  }
  verifyMfa(challengeToken: string, code: string): Promise<LoginStep> {
    return this._live().verifyMfa(challengeToken, code);
  }
  startMfaEnrollment(enrollmentToken: string): Promise<MfaEnrollment> {
    return this._live().startEnrollment(enrollmentToken);
  }
  confirmMfaEnrollment(enrollmentToken: string, code: string): Promise<LoginStep> {
    return this._live().confirmEnrollment(enrollmentToken, code);
  }
  /** The API reported an expired/missing session: clear it and go to /login?returnUrl=. */
  sessionExpired(): void {
    this._api?.expire();
  }

  private _live(): ApiSession {
    if (!this._api) throw new Error('Live login is only available in real mode.');
    return this._api;
  }

  private _restore(): SessionUser | null {
    try {
      const raw = this._storage?.getItem(STORAGE_KEY);
      if (!raw) return null;
      const parsed: unknown = JSON.parse(raw);
      return isSessionUser(parsed) ? parsed : null;
    } catch {
      return null;
    }
  }
}
