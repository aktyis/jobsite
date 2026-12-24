import { HttpClient, HttpHeaders } from '@angular/common/http';
import { DestroyRef, DOCUMENT, inject, Injector, Service, signal } from '@angular/core';
import { Router } from '@angular/router';
import { API_BASE } from '@core/api/api-config';
import { ApiError, toApiError } from '@core/api/api-client';
import { SESSION_STORAGE_KEY } from '@core/config/app-mode';
import { SESSION_STORAGE } from '@core/config/tokens';
import { firstValueFrom } from 'rxjs';

import { areaForRoles, SessionUser } from './auth.model';

/** Response of `POST /sessions`, `/sessions/mfa-verifications` and `/sessions/mfa-enrollments/confirmations`. */
export interface SessionTokens {
  accessToken?: string | null;
  idToken?: string | null;
  expiresAt?: string | null;
  mfaRequired?: boolean;
  mfaChallengeToken?: string | null;
  mfaEnrollmentRequired?: boolean;
  mfaEnrollmentToken?: string | null;
}

export interface MfaEnrollment {
  otpauthUri: string;
  secretForManualEntry: string;
}

/** Outcome of a login step: signed in, or another factor is needed. */
export type LoginStep =
  | { kind: 'done'; user: SessionUser }
  | { kind: 'mfa'; challengeToken: string }
  | { kind: 'enroll'; enrollmentToken: string };

interface CurrentSession {
  userAccountId: string;
  roles: string[];
  idleExpiresAt?: string;
  warnAt?: string;
}

interface StoredSession {
  accessToken: string;
  expiresAt: string | null;
  user: SessionUser;
  idleExpiresAt?: string | null;
  warnAt?: string | null;
}

const SESSION_URL = `${API_BASE}/sessions`;
const EXTEND_EVERY_MS = 60_000;
const TICK_MS = 15_000;
const ACTIVITY_EVENTS = ['click', 'keydown', 'pointerdown', 'scroll'] as const;
/** Problem codes that mean "the session is gone". */
const EXPIRED_CODES = ['IDENTITY_ACCESS_SESSION_EXPIRED', 'COMMON_UNAUTHENTICATED'];

export function isSessionExpiredCode(code: string | undefined): boolean {
  return !!code && EXPIRED_CODES.includes(code);
}

/**
 * Live (Keycloak-backed) session: login with optional MFA, bearer token in sessionStorage, idle keep-alive.
 * Only instantiated by AuthService in `real` mode.
 */
@Service()
export class ApiSession {
  private readonly _http = inject(HttpClient);
  private readonly _storage = inject(SESSION_STORAGE);
  private readonly _injector = inject(Injector);
  private readonly _document = inject(DOCUMENT);
  private readonly _destroyRef = inject(DestroyRef);

  private readonly _stored = signal<StoredSession | null>(null);
  private _lastExtension = 0;
  private _loginName = '';

  public readonly user = signal<SessionUser | null>(null);

  constructor() {
    const restored = this._restore();
    if (restored) {
      this._stored.set(restored);
      this.user.set(restored.user);
    }
    this._startIdleWatch();
  }

  token(): string | null {
    const s = this._stored();
    if (!s) return null;
    if (s.expiresAt && Date.parse(s.expiresAt) <= Date.now()) return null;
    return s.accessToken;
  }

  /** Re-validates a restored session against the API (clears it when the server says it is gone). */
  async revalidate(): Promise<void> {
    if (!this.token()) {
      if (this._stored()) this._clear();
      return;
    }
    try {
      await this._loadCurrent(this._stored()!.accessToken, this._stored()!.user.email, this._stored()!.expiresAt);
    } catch (e) {
      const err = toApiError(e);
      if (err.status === 401) this._clear();
    }
  }

  async login(loginName: string, password: string): Promise<LoginStep> {
    this._loginName = loginName.trim();
    const tokens = await this._post<SessionTokens>(SESSION_URL, { loginName: this._loginName, password });
    return this._handleTokens(tokens);
  }

  async verifyMfa(challengeToken: string, code: string): Promise<LoginStep> {
    const tokens = await this._post<SessionTokens>(`${SESSION_URL}/mfa-verifications`, {
      mfaChallengeToken: challengeToken,
      code,
    });
    return this._handleTokens(tokens);
  }

  startEnrollment(enrollmentToken: string): Promise<MfaEnrollment> {
    return this._post<MfaEnrollment>(`${SESSION_URL}/mfa-enrollments`, { mfaEnrollmentToken: enrollmentToken });
  }

  async confirmEnrollment(enrollmentToken: string, code: string): Promise<LoginStep> {
    const tokens = await this._post<SessionTokens>(`${SESSION_URL}/mfa-enrollments/confirmations`, {
      mfaEnrollmentToken: enrollmentToken,
      code,
    });
    return this._handleTokens(tokens);
  }

  /** Logs out on the server (best effort) and clears the local session. */
  async logout(): Promise<void> {
    const token = this.token();
    if (token) {
      try {
        await firstValueFrom(this._http.delete(`${SESSION_URL}/current`));
      } catch {
        // Already expired or unreachable: the local session is cleared either way.
      }
    }
    this._clear();
  }

  /** The API said the session is over: clear it and go to the login page. */
  expire(): void {
    if (!this._stored() && !this.user()) return;
    this._clear();
    const router = this._injector.get(Router);
    const url = router.url;
    if (url.startsWith('/login')) return;
    void router.navigate(['/login'], { queryParams: url && url !== '/' ? { returnUrl: url } : {} });
  }

  /** User activity: extends the idle session at most once a minute while it is in its warning window. */
  async onActivity(now = Date.now()): Promise<void> {
    const s = this._stored();
    if (!s || !this.token()) return;
    if (now - this._lastExtension < EXTEND_EVERY_MS) return;
    const warnAt = s.warnAt ? Date.parse(s.warnAt) : NaN;
    if (Number.isNaN(warnAt) || now < warnAt) return;
    this._lastExtension = now;
    try {
      const current = await firstValueFrom(this._http.post<CurrentSession>(`${SESSION_URL}/current/extensions`, {}));
      this._update(s, current);
    } catch (e) {
      if (toApiError(e).status === 401) this.expire();
    }
  }

  private async _handleTokens(tokens: SessionTokens): Promise<LoginStep> {
    if (tokens.mfaRequired && tokens.mfaChallengeToken) {
      return { kind: 'mfa', challengeToken: tokens.mfaChallengeToken };
    }
    if (tokens.mfaEnrollmentRequired && tokens.mfaEnrollmentToken) {
      return { kind: 'enroll', enrollmentToken: tokens.mfaEnrollmentToken };
    }
    if (!tokens.accessToken) throw new ApiError(-1, 'The server did not return a session.');
    const user = await this._loadCurrent(tokens.accessToken, this._loginName, tokens.expiresAt ?? null);
    return { kind: 'done', user };
  }

  private async _loadCurrent(accessToken: string, loginName: string, expiresAt: string | null): Promise<SessionUser> {
    const headers = new HttpHeaders({ Authorization: `Bearer ${accessToken}` });
    const current = await firstValueFrom(this._http.get<CurrentSession>(`${SESSION_URL}/current`, { headers }));
    const role = areaForRoles(current.roles ?? []);
    if (!role) {
      try {
        await firstValueFrom(this._http.delete(`${SESSION_URL}/current`, { headers }));
      } catch {
        // ignore
      }
      throw new ApiError(403, 'This account has no area in the web app.');
    }
    const user: SessionUser = {
      id: current.userAccountId,
      name: loginName || current.userAccountId,
      email: loginName,
      role,
      roles: current.roles,
    };
    const stored: StoredSession = { accessToken, expiresAt, user, idleExpiresAt: current.idleExpiresAt, warnAt: current.warnAt };
    this._persist(stored);
    return user;
  }

  private _update(prev: StoredSession, current: CurrentSession): void {
    this._persist({ ...prev, idleExpiresAt: current.idleExpiresAt, warnAt: current.warnAt });
  }

  private _persist(stored: StoredSession): void {
    this._stored.set(stored);
    this.user.set(stored.user);
    this._storage?.setItem(SESSION_STORAGE_KEY, JSON.stringify(stored));
  }

  private _clear(): void {
    this._stored.set(null);
    this.user.set(null);
    this._storage?.removeItem(SESSION_STORAGE_KEY);
  }

  private async _post<T>(url: string, body: unknown): Promise<T> {
    try {
      return await firstValueFrom(this._http.post<T>(url, body));
    } catch (e) {
      throw toApiError(e);
    }
  }

  private _restore(): StoredSession | null {
    try {
      const raw = this._storage?.getItem(SESSION_STORAGE_KEY);
      if (!raw) return null;
      const s = JSON.parse(raw) as StoredSession;
      if (typeof s.accessToken !== 'string' || !s.user || typeof s.user.id !== 'string') return null;
      if (s.expiresAt && Date.parse(s.expiresAt) <= Date.now()) {
        this._storage?.removeItem(SESSION_STORAGE_KEY);
        return null;
      }
      return s;
    } catch {
      return null;
    }
  }

  private _startIdleWatch(): void {
    const doc = this._document;
    if (!doc?.addEventListener) return;
    const onActivity = () => void this.onActivity();
    for (const ev of ACTIVITY_EVENTS) doc.addEventListener(ev, onActivity, { passive: true });
    const timer = setInterval(() => {
      const s = this._stored();
      if (!s) return;
      const expired = (s.idleExpiresAt && Date.parse(s.idleExpiresAt) <= Date.now()) || !this.token();
      if (expired) this.expire();
    }, TICK_MS);
    this._destroyRef.onDestroy(() => {
      clearInterval(timer);
      for (const ev of ACTIVITY_EVENTS) doc.removeEventListener(ev, onActivity);
    });
  }
}
