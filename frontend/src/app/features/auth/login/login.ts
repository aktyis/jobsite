import { Component, inject, signal } from '@angular/core';
import { email, form, FormField, FormRoot, required } from '@angular/forms/signals';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '@core/auth/auth-service';
import { ROLE_HOME, SessionUser } from '@core/auth/auth.model';
import { TranslocoModule } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideBriefcase, lucideEye, lucideEyeOff, lucideShield, lucideUser } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCard } from '@spartan-ng/helm/card';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmInputGroupImports } from '@spartan-ng/helm/input-group';
import { HlmSpinnerImports } from '@spartan-ng/helm/spinner';

import { ModeSwitch } from '../../../layout/app/components/mode-switch/mode-switch';
import { AuthLayout } from '../layout';
import { LiveLogin } from './live-login';

@Component({
  selector: 'adm-login',
  imports: [
    HlmButtonImports,
    NgIcon,
    HlmFieldImports,
    HlmInputImports,
    HlmSpinnerImports,
    HlmInputGroupImports,
    TranslocoModule,
    HlmCard,
    RouterLink,
    AuthLayout,
    FormField,
    FormRoot,
    LiveLogin,
    ModeSwitch,
  ],
  providers: [provideIcons({ lucideEye, lucideEyeOff, lucideShield, lucideUser, lucideBriefcase })],
  templateUrl: './login.html',
})
export default class Login {
  private readonly _router = inject(Router);
  private readonly _route = inject(ActivatedRoute);
  private readonly _auth = inject(AuthService);

  protected readonly isReal = this._auth.isReal;
  protected readonly demoUsers = this._auth.demoUsers;
  protected readonly showPassword = signal(false);
  protected readonly loginError = signal(false);
  protected readonly roleIcon = { ADMIN: 'lucideShield', JOB_SEEKER: 'lucideUser', EMPLOYER: 'lucideBriefcase' } as const;

  protected readonly loginModel = signal({ email: 'seeker@jobsite.test', password: 'demo' });

  protected readonly loginForm = form(
    this.loginModel,
    (schema) => {
      required(schema.email);
      email(schema.email);
      required(schema.password);
    },
    { submission: { action: async () => this.onLogin() } }
  );

  /** One-click mock login as a demo user. */
  protected loginAs(user: SessionUser): void {
    this._finish(this._auth.login(user), user);
  }

  /** Mock login by e-mail: the password is not checked, only the demo e-mails are known. */
  protected onLogin(): void {
    this.loginError.set(false);
    const home = this._auth.loginWithEmail(this.loginModel().email);
    const user = this._auth.user();
    if (!home || !user) {
      this.loginError.set(true);
      return;
    }
    this._finish(home, user);
  }

  /** Live login finished: go to the return URL or the role home. */
  protected onLiveSignedIn(user: SessionUser): void {
    this._finish(ROLE_HOME[user.role], user);
  }

  private _finish(home: string, user: SessionUser): void {
    const returnUrl = this._route.snapshot.queryParamMap.get('returnUrl');
    // Only follow return URLs that stay inside the area of the user's role (or are public).
    const roleArea = ROLE_HOME[user.role];
    const allowed =
      !!returnUrl &&
      returnUrl.startsWith('/') &&
      !returnUrl.startsWith('//') &&
      (returnUrl === roleArea ||
        returnUrl.startsWith(`${roleArea}/`) ||
        !Object.values(ROLE_HOME).some((area) => returnUrl === area || returnUrl.startsWith(`${area}/`)));
    void this._router.navigateByUrl(allowed ? returnUrl : home);
  }
}
