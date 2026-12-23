import { Service, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { LOCAL_STORAGE } from '@core/config/tokens';

import { DEMO_USERS, ROLE_HOME, Role, ROLES, SessionUser } from './auth.model';

const STORAGE_KEY = 'jobsite.session';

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

/** Mock session: the logged-in demo user lives in a signal and is mirrored to localStorage. */
@Service()
export class AuthService {
  private readonly _router = inject(Router);
  private readonly _storage = inject(LOCAL_STORAGE);

  private readonly _user = signal<SessionUser | null>(this._restore());

  public readonly user = this._user.asReadonly();
  /** Kept for template compatibility. */
  public readonly currentUser = this._user.asReadonly();
  public readonly role = computed<Role | null>(() => this._user()?.role ?? null);
  public readonly isAuthenticated = computed(() => this._user() !== null);
  public readonly demoUsers = DEMO_USERS;

  hasRole(...roles: Role[]): boolean {
    const role = this.role();
    return role !== null && roles.includes(role);
  }

  homeFor(role: Role): string {
    return ROLE_HOME[role];
  }

  /** Mock login: signs in as one of the demo users and returns the URL of that role's home. */
  login(user: SessionUser): string {
    this._user.set(user);
    this._storage?.setItem(STORAGE_KEY, JSON.stringify(user));
    return ROLE_HOME[user.role];
  }

  /** Mock login by email (password is not checked): returns the home URL, or null if the email is unknown. */
  loginWithEmail(email: string): string | null {
    const user = DEMO_USERS.find((u) => u.email.toLowerCase() === email.trim().toLowerCase());
    return user ? this.login(user) : null;
  }

  logout(): Promise<boolean> {
    this._user.set(null);
    this._storage?.removeItem(STORAGE_KEY);
    return this._router.navigate(['/home']);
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
