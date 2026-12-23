import { Component, computed, effect, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { form, FormField, FormRoot, required } from '@angular/forms/signals';
import { errorMessage } from '@core/api/api-client';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSpinnerImports } from '@spartan-ng/helm/spinner';

import { StatePanel } from '../../public/components/state-panel';
import { SEEKER_API, SeekerProfile } from '../data/seeker-api';

const SELECT_CLASS =
  'border-input bg-background focus-visible:ring-ring/50 h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-[3px] focus-visible:outline-none';

@Component({
  selector: 'adm-seeker-profile',
  imports: [
    FormField,
    FormRoot,
    HlmBadgeImports,
    HlmButtonImports,
    HlmCardImports,
    HlmFieldImports,
    HlmInputImports,
    HlmSpinnerImports,
    TranslocoDirective,
    StatePanel,
  ],
  template: `
    <div *transloco="let t; prefix: 'seeker.profile'" class="mx-auto flex w-full max-w-3xl flex-col gap-4">
      <header>
        <h1 class="text-2xl font-bold tracking-tight">{{ t('title') }}</h1>
        <p class="text-muted-foreground text-sm">{{ t('subtitle') }}</p>
      </header>

      @if (profile.isLoading() && !profile.hasValue()) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (profile.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('loadError')"
          [description]="message(profile.error())"
          [actionLabel]="t('retry')"
          (action)="profile.reload()"
        />
      } @else if (profile.value(); as p) {
        <section hlmCard class="py-5">
          <div hlmCardHeader>
            <div hlmCardTitle>{{ t('account') }}</div>
          </div>
          <dl hlmCardContent class="grid gap-3 text-sm sm:grid-cols-2">
            <div>
              <dt class="text-muted-foreground">{{ t('email') }}</dt>
              <dd>{{ p.email }}</dd>
            </div>
            <div>
              <dt class="text-muted-foreground">{{ t('mobile') }}</dt>
              <dd dir="ltr" class="text-start">{{ p.mobile }}</dd>
            </div>
            <div class="sm:col-span-2">
              <dt class="text-muted-foreground">{{ t('skills') }}</dt>
              <dd class="mt-1 flex flex-wrap gap-1">
                @for (s of p.skills; track s) {
                  <span hlmBadge variant="secondary">{{ s }}</span>
                } @empty {
                  <span class="text-muted-foreground">{{ t('noSkills') }}</span>
                }
              </dd>
            </div>
          </dl>
        </section>

        <form hlmCard class="py-5" [formRoot]="editForm">
          <div hlmCardHeader>
            <div hlmCardTitle>{{ t('editTitle') }}</div>
          </div>
          <div hlmCardContent class="grid gap-4 sm:grid-cols-2">
            <hlm-field>
              <hlm-field-label>{{ t('firstName') }}</hlm-field-label>
              <input hlmInput autocomplete="given-name" [formField]="editForm.firstName" />
              @for (error of editForm.firstName().errors(); track error.kind) {
                <hlm-field-error>{{ t('required') }}</hlm-field-error>
              }
            </hlm-field>
            <hlm-field>
              <hlm-field-label>{{ t('lastName') }}</hlm-field-label>
              <input hlmInput autocomplete="family-name" [formField]="editForm.lastName" />
              @for (error of editForm.lastName().errors(); track error.kind) {
                <hlm-field-error>{{ t('required') }}</hlm-field-error>
              }
            </hlm-field>
            <hlm-field>
              <hlm-field-label>{{ t('gender') }}</hlm-field-label>
              <select [class]="selectClass" [formField]="editForm.gender">
                <option value="FEMALE">{{ t('female') }}</option>
                <option value="MALE">{{ t('male') }}</option>
              </select>
            </hlm-field>
            <hlm-field>
              <hlm-field-label>{{ t('preferredLanguage') }}</hlm-field-label>
              <select [class]="selectClass" [formField]="editForm.preferredLanguage">
                <option value="EN">English</option>
                <option value="AR">العربية</option>
              </select>
            </hlm-field>
            <hlm-field>
              <hlm-field-label>{{ t('salaryMin') }}</hlm-field-label>
              <input hlmInput type="number" [formField]="editForm.salaryMin" />
            </hlm-field>
            <hlm-field>
              <hlm-field-label>{{ t('salaryMax') }}</hlm-field-label>
              <input hlmInput type="number" [formField]="editForm.salaryMax" />
            </hlm-field>
          </div>
          <div hlmCardFooter class="gap-2">
            @if (saveError()) {
              <p class="text-destructive me-auto text-sm" role="alert">{{ saveError() }}</p>
            }
            <button type="submit" hlmBtn class="ms-auto" [disabled]="editForm().submitting()">
              @if (editForm().submitting()) {
                <hlm-spinner />
              }
              {{ t('save') }}
            </button>
          </div>
        </form>
      }
    </div>
  `,
})
export default class SeekerProfilePage {
  private readonly _api = inject(SEEKER_API);
  private readonly _transloco = inject(TranslocoService);

  protected readonly message = errorMessage;
  protected readonly selectClass = SELECT_CLASS;
  protected readonly saveError = signal<string | null>(null);

  protected readonly profile = rxResource({ stream: () => this._api.profile() });

  protected readonly model = signal({
    firstName: '',
    lastName: '',
    gender: 'FEMALE' as SeekerProfile['gender'],
    preferredLanguage: 'EN' as SeekerProfile['preferredLanguage'],
    salaryMin: 0,
    salaryMax: 0,
  });

  protected readonly editForm = form(
    this.model,
    (schema) => {
      required(schema.firstName);
      required(schema.lastName);
    },
    { submission: { action: async () => this._save() } }
  );

  protected readonly hasProfile = computed(() => this.profile.hasValue());

  constructor() {
    effect(() => {
      const p = this.profile.value();
      if (!p) return;
      this.model.set({
        firstName: p.firstName,
        lastName: p.lastName,
        gender: p.gender,
        preferredLanguage: p.preferredLanguage,
        salaryMin: p.preferences.salaryRange?.min ?? 0,
        salaryMax: p.preferences.salaryRange?.max ?? 0,
      });
    });
  }

  private _save(): Promise<void> {
    const p = this.profile.value();
    const v = this.model();
    this.saveError.set(null);
    if (!p) return Promise.resolve();
    return new Promise<void>((resolve) => {
      this._api
        .saveProfile({
          firstName: v.firstName,
          lastName: v.lastName,
          gender: v.gender,
          preferredLanguage: v.preferredLanguage,
          preferences: {
            ...p.preferences,
            salaryRange: { currency: 'USD', ...p.preferences.salaryRange, min: v.salaryMin, max: v.salaryMax },
          },
        })
        .subscribe({
          next: () => {
            toast.success(this._transloco.translate('seeker.profile.saved'));
            this.profile.reload();
            resolve();
          },
          error: (e: unknown) => {
            this.saveError.set(errorMessage(e));
            resolve();
          },
        });
    });
  }
}
