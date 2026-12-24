import { ChangeDetectionStrategy, Component, inject, output, signal } from '@angular/core';
import { form, FormField, FormRoot, required } from '@angular/forms/signals';
import { RouterLink } from '@angular/router';
import { errorMessage, toApiError } from '@core/api/api-client';
import { LoginStep } from '@core/auth/api-session';
import { AuthService } from '@core/auth/auth-service';
import { SessionUser } from '@core/auth/auth.model';
import { TranslocoModule } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideEye, lucideEyeOff } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmInputGroupImports } from '@spartan-ng/helm/input-group';
import { HlmSpinnerImports } from '@spartan-ng/helm/spinner';

type Step = 'credentials' | 'mfa' | 'enroll';

/** Live login: loginName + password, then the MFA code or the first-login MFA enrollment step. */
@Component({
  selector: 'adm-live-login',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    HlmButtonImports,
    HlmFieldImports,
    HlmInputImports,
    HlmInputGroupImports,
    HlmSpinnerImports,
    NgIcon,
    TranslocoModule,
    RouterLink,
    FormField,
    FormRoot,
  ],
  providers: [provideIcons({ lucideEye, lucideEyeOff })],
  templateUrl: './live-login.html',
})
export class LiveLogin {
  private readonly _auth = inject(AuthService);

  public readonly signedIn = output<SessionUser>();

  protected readonly step = signal<Step>('credentials');
  protected readonly error = signal<string | null>(null);
  protected readonly showPassword = signal(false);
  protected readonly challengeToken = signal('');
  protected readonly enrollmentToken = signal('');
  protected readonly enrollment = signal<{ otpauthUri: string; secretForManualEntry: string } | null>(null);

  protected readonly credentialsModel = signal({ loginName: '', password: '' });
  protected readonly credentialsForm = form(
    this.credentialsModel,
    (schema) => {
      required(schema.loginName);
      required(schema.password);
    },
    { submission: { action: async () => this.submitCredentials() } }
  );

  protected readonly codeModel = signal({ code: '' });
  protected readonly codeForm = form(
    this.codeModel,
    (schema) => {
      required(schema.code);
    },
    { submission: { action: async () => this.submitCode() } }
  );

  protected async submitCredentials(): Promise<void> {
    const { loginName, password } = this.credentialsModel();
    await this._run(() => this._auth.signIn(loginName, password));
  }

  protected async submitCode(): Promise<void> {
    const code = this.codeModel().code.trim();
    if (this.step() === 'mfa') {
      await this._run(() => this._auth.verifyMfa(this.challengeToken(), code));
    } else {
      await this._run(() => this._auth.confirmMfaEnrollment(this.enrollmentToken(), code));
    }
  }

  protected async showEnrollment(): Promise<void> {
    this.error.set(null);
    try {
      this.enrollment.set(await this._auth.startMfaEnrollment(this.enrollmentToken()));
    } catch (e) {
      this.error.set(errorMessage(e));
    }
  }

  protected back(): void {
    this.step.set('credentials');
    this.error.set(null);
    this.enrollment.set(null);
    this.codeModel.set({ code: '' });
    this.credentialsModel.update((m) => ({ ...m, password: '' }));
  }

  private async _run(action: () => Promise<LoginStep>): Promise<void> {
    this.error.set(null);
    try {
      const result = await action();
      if (result.kind === 'done') {
        this.signedIn.emit(result.user);
        return;
      }
      this.codeModel.set({ code: '' });
      if (result.kind === 'mfa') {
        this.challengeToken.set(result.challengeToken);
        this.step.set('mfa');
      } else {
        this.enrollmentToken.set(result.enrollmentToken);
        this.enrollment.set(null);
        this.step.set('enroll');
        await this.showEnrollment();
      }
    } catch (e) {
      this.error.set(toApiError(e).message);
    }
  }
}
