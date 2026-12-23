import { Component, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { form, FormField, FormRoot, required } from '@angular/forms/signals';
import { errorMessage } from '@core/api/api-client';
import { SavedSearch } from '@core/api/models';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideTrash2 } from '@ng-icons/lucide';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSpinnerImports } from '@spartan-ng/helm/spinner';

import { StatePanel } from '../../public/components/state-panel';
import { PublicApi } from '../../public/data/public-api';
import { SEEKER_API } from '../data/seeker-api';

const SELECT_CLASS =
  'border-input bg-background focus-visible:ring-ring/50 h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-[3px] focus-visible:outline-none';

@Component({
  selector: 'adm-saved-searches',
  imports: [
    FormField,
    FormRoot,
    NgIcon,
    HlmBadgeImports,
    HlmButtonImports,
    HlmCardImports,
    HlmFieldImports,
    HlmInputImports,
    HlmSpinnerImports,
    TranslocoDirective,
    StatePanel,
  ],
  providers: [provideIcons({ lucideTrash2 })],
  template: `
    <div *transloco="let t; prefix: 'seeker.savedSearches'" class="mx-auto flex w-full max-w-4xl flex-col gap-6">
      <header>
        <h1 class="text-2xl font-bold tracking-tight">{{ t('title') }}</h1>
        <p class="text-muted-foreground text-sm">{{ t('subtitle') }}</p>
      </header>

      <form hlmCard class="py-5" [formRoot]="createForm">
        <div hlmCardHeader>
          <div hlmCardTitle>{{ t('new') }}</div>
        </div>
        <div hlmCardContent class="grid gap-4 sm:grid-cols-2">
          <hlm-field>
            <hlm-field-label>{{ t('name') }}</hlm-field-label>
            <input hlmInput [formField]="createForm.name" />
            @for (error of createForm.name().errors(); track error.kind) {
              <hlm-field-error>{{ t('nameRequired') }}</hlm-field-error>
            }
          </hlm-field>
          <hlm-field>
            <hlm-field-label>{{ t('keywords') }}</hlm-field-label>
            <input hlmInput [formField]="createForm.keywords" />
          </hlm-field>
          <hlm-field>
            <hlm-field-label>{{ t('governorate') }}</hlm-field-label>
            <select [class]="selectClass" [formField]="createForm.governorate">
              <option value="">{{ t('any') }}</option>
              @for (g of filters.value()?.governorates ?? []; track g.code) {
                <option [value]="g.code">{{ g.label }}</option>
              }
            </select>
          </hlm-field>
          <hlm-field>
            <hlm-field-label>{{ t('contractType') }}</hlm-field-label>
            <select [class]="selectClass" [formField]="createForm.contractType">
              <option value="">{{ t('any') }}</option>
              @for (c of filters.value()?.contractTypes ?? []; track c.code) {
                <option [value]="c.code">{{ c.label }}</option>
              }
            </select>
          </hlm-field>
          <label class="flex items-center gap-2 text-sm sm:col-span-2">
            <input type="checkbox" [formField]="createForm.alertEnabled" />
            {{ t('alerts') }}
          </label>
        </div>
        <div hlmCardFooter>
          @if (createError()) {
            <p class="text-destructive me-auto text-sm" role="alert">{{ createError() }}</p>
          }
          <button type="submit" hlmBtn class="ms-auto" [disabled]="createForm().submitting()">
            @if (createForm().submitting()) {
              <hlm-spinner />
            }
            {{ t('create') }}
          </button>
        </div>
      </form>

      @if (list.isLoading() && !list.hasValue()) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (list.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('loadError')"
          [description]="message(list.error())"
          [actionLabel]="t('retry')"
          (action)="list.reload()"
        />
      } @else if (list.value(); as items) {
        @if (items.length) {
          <ul class="grid gap-3">
            @for (s of items; track s.id) {
              <li hlmCard class="py-4">
                <div hlmCardHeader>
                  <div hlmCardTitle>{{ s.name }}</div>
                  <div hlmCardDescription class="flex flex-wrap gap-1">
                    @if (s.criteria.keywords) {
                      <span hlmBadge variant="outline">{{ s.criteria.keywords }}</span>
                    }
                    @for (g of s.criteria.governorates ?? []; track g) {
                      <span hlmBadge variant="outline">{{ g }}</span>
                    }
                    @for (c of s.criteria.contractTypes ?? []; track c) {
                      <span hlmBadge variant="outline">{{ c }}</span>
                    }
                    <span hlmBadge [variant]="s.alertEnabled && !s.alertsSuspended ? 'default' : 'secondary'">
                      {{ s.alertEnabled ? (s.alertsSuspended ? t('alertsSuspended') : t('alertsOn')) : t('alertsOff') }}
                    </span>
                  </div>
                  <div hlmCardAction>
                    <button
                      type="button"
                      hlmBtn
                      variant="ghost"
                      size="icon"
                      [attr.aria-label]="t('delete')"
                      (click)="remove(s)"
                    >
                      <ng-icon name="lucideTrash2" />
                    </button>
                  </div>
                </div>
              </li>
            }
          </ul>
        } @else {
          <adm-state-panel kind="empty" [title]="t('emptyTitle')" [description]="t('emptyDescription')" />
        }
      }
    </div>
  `,
})
export default class SavedSearches {
  private readonly _api = inject(SEEKER_API);
  private readonly _public = inject(PublicApi);
  private readonly _transloco = inject(TranslocoService);

  protected readonly message = errorMessage;
  protected readonly selectClass = SELECT_CLASS;
  protected readonly createError = signal<string | null>(null);

  protected readonly list = rxResource({ stream: () => this._api.savedSearches() });
  protected readonly filters = rxResource({
    params: () => this._public.lang(),
    stream: ({ params }) => this._public.jobFilterValues(params),
  });

  protected readonly model = signal({ name: '', keywords: '', governorate: '', contractType: '', alertEnabled: true });
  protected readonly createForm = form(
    this.model,
    (schema) => {
      required(schema.name);
    },
    { submission: { action: async () => this._create() } }
  );

  protected remove(search: SavedSearch): void {
    this._api.deleteSavedSearch(search.id).subscribe({
      next: () => {
        toast.success(this._transloco.translate('seeker.savedSearches.deleted'));
        this.list.reload();
      },
      error: (e: unknown) => toast.error(errorMessage(e)),
    });
  }

  private _create(): Promise<void> {
    const v = this.model();
    this.createError.set(null);
    return new Promise<void>((resolve) => {
      this._api
        .createSavedSearch({
          name: v.name.trim(),
          criteria: {
            keywords: v.keywords.trim() || undefined,
            governorates: v.governorate ? [v.governorate] : undefined,
            contractTypes: v.contractType ? [v.contractType] : undefined,
          },
          alertEnabled: v.alertEnabled,
          alertDelivery: 'EMAIL',
        })
        .subscribe({
          next: () => {
            this.model.set({ name: '', keywords: '', governorate: '', contractType: '', alertEnabled: true });
            this.createForm().reset();
            this.list.reload();
            resolve();
          },
          error: (e: unknown) => {
            this.createError.set(errorMessage(e));
            resolve();
          },
        });
    });
  }
}
