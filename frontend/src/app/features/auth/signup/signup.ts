import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { email, form, FormField, FormRoot, required, validate } from '@angular/forms/signals';
import { RouterLink } from '@angular/router';
import { ApiClient, errorMessage } from '@core/api/api-client';
import { RegisterJobSeekerRequest } from '@core/api/models';
import { LanguageService } from '@core/config/language-service';
import { TranslocoModule } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCheck, lucideCircle, lucideEye, lucideEyeOff } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCard } from '@spartan-ng/helm/card';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmInputGroupImports } from '@spartan-ng/helm/input-group';
import { HlmSpinnerImports } from '@spartan-ng/helm/spinner';

import { PublicApi } from '../../public/data/public-api';
import { AuthLayout } from '../layout';

const SELECT_CLASS =
  'border-input bg-background focus-visible:ring-ring/50 h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-[3px] focus-visible:outline-none';

/** Job seeker sign-up: POST /api/v1/job-seekers (real API). The password rules come from GET /password-policy. */
@Component({
  selector: 'adm-signup',
  imports: [
    HlmButtonImports,
    NgIcon,
    HlmFieldImports,
    HlmInputImports,
    HlmSpinnerImports,
    HlmInputGroupImports,
    FormField,
    FormRoot,
    TranslocoModule,
    HlmCard,
    RouterLink,
    AuthLayout,
  ],
  providers: [provideIcons({ lucideEye, lucideEyeOff, lucideCheck, lucideCircle })],
  templateUrl: './signup.html',
})
export default class Signup {
  private readonly _api = inject(ApiClient);
  private readonly _public = inject(PublicApi);
  private readonly _language = inject(LanguageService);

  protected readonly selectClass = SELECT_CLASS;
  protected readonly message = errorMessage;
  protected readonly showPassword = signal(false);
  protected readonly showConfirmPassword = signal(false);
  protected readonly submitError = signal<string | null>(null);
  protected readonly registered = signal(false);

  protected readonly policy = rxResource({ stream: () => this._public.passwordPolicy() });

  protected readonly signupModel = signal({
    firstName: '',
    lastName: '',
    email: '',
    mobile: '',
    gender: 'FEMALE',
    password: '',
    confirmPassword: '',
  });

  /** Each rule of the policy with its current pass/fail state (shown as a live checklist). */
  protected readonly rules = computed(() => {
    const policy = this.policy.value();
    const pw = this.signupModel().password;
    if (!policy) return [];
    return [
      { key: 'minLength', params: { min: policy.minLength }, ok: pw.length >= policy.minLength },
      ...(policy.requireUpper ? [{ key: 'upper', params: {}, ok: /[A-Z]/.test(pw) }] : []),
      ...(policy.requireLower ? [{ key: 'lower', params: {}, ok: /[a-z]/.test(pw) }] : []),
      ...(policy.requireDigit ? [{ key: 'digit', params: {}, ok: /\d/.test(pw) }] : []),
      ...(policy.requireSymbol ? [{ key: 'symbol', params: {}, ok: /[^A-Za-z0-9]/.test(pw) }] : []),
    ];
  });

  protected readonly signupForm = form(
    this.signupModel,
    (schema) => {
      required(schema.firstName);
      required(schema.lastName);
      required(schema.email);
      email(schema.email);
      required(schema.mobile);
      required(schema.password);
      validate(schema.password, () => (this.rules().some((r) => !r.ok) ? { kind: 'passwordPolicy' } : null));
      required(schema.confirmPassword);
      validate(schema.confirmPassword, ({ value, valueOf }) =>
        value() !== valueOf(schema.password) ? { kind: 'passwordMismatch' } : null
      );
    },
    { submission: { action: async () => this.onSignup() } }
  );

  protected onSignup(): Promise<void> {
    const v = this.signupModel();
    const body: RegisterJobSeekerRequest = {
      firstName: v.firstName.trim(),
      lastName: v.lastName.trim(),
      email: v.email.trim(),
      mobile: v.mobile.trim(),
      password: v.password,
      gender: v.gender,
      preferredLanguage: this._language.currentLang() === 'ar' ? 'AR' : 'EN',
    };
    this.submitError.set(null);
    return new Promise<void>((resolve) => {
      this._api.post('/job-seekers', body).subscribe({
        next: () => {
          this.registered.set(true);
          resolve();
        },
        error: (e: unknown) => {
          this.submitError.set(errorMessage(e));
          resolve();
        },
      });
    });
  }
}
