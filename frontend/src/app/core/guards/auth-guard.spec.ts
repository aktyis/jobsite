import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AuthService } from '@core/auth/auth-service';
import { DEMO_USERS } from '@core/auth/auth.model';
import { LOCAL_STORAGE } from '@core/config/tokens';

import { authGuard, roleGuard } from './auth-guard';

@Component({ template: '<h1>Admin Page</h1>' })
class AdminPage {}
@Component({ template: '<h1>Login Page</h1>' })
class LoginPage {}
@Component({ template: '<h1>Unauthorized</h1>' })
class UnauthorizedPage {}

describe('guards', () => {
  let auth: AuthService;
  let router: Router;
  let harness: RouterTestingHarness;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        { provide: LOCAL_STORAGE, useValue: null },
        provideRouter([
          { path: 'admin', component: AdminPage, canActivate: [roleGuard('ADMIN')] },
          { path: 'any', component: AdminPage, canActivate: [authGuard] },
          { path: 'login', component: LoginPage },
          { path: '401-unauthorized', component: UnauthorizedPage },
        ]),
      ],
    });
    auth = TestBed.inject(AuthService);
    router = TestBed.inject(Router);
    harness = await RouterTestingHarness.create();
  });

  it('redirects anonymous users to /login with returnUrl', async () => {
    await harness.navigateByUrl('/admin');
    expect(router.url).toBe('/login?returnUrl=%2Fadmin');
  });

  it('lets the matching role in', async () => {
    auth.login(DEMO_USERS.find((u) => u.role === 'ADMIN')!);
    await harness.navigateByUrl('/admin');
    expect(router.url).toBe('/admin');
  });

  it('sends a user with the wrong role to the 401 page', async () => {
    auth.login(DEMO_USERS.find((u) => u.role === 'JOB_SEEKER')!);
    await harness.navigateByUrl('/admin');
    expect(router.url).toBe('/401-unauthorized');
  });

  it('authGuard accepts any logged-in user', async () => {
    auth.login(DEMO_USERS.find((u) => u.role === 'EMPLOYER')!);
    await harness.navigateByUrl('/any');
    expect(router.url).toBe('/any');
  });
});
