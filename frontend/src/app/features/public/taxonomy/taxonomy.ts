import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { errorMessage } from '@core/api/api-client';
import { Occupation, Skill } from '@core/api/models';
import { LanguageService } from '@core/config/language-service';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { of } from 'rxjs';

import { StatePanel } from '../components/state-panel';
import { PublicApi } from '../data/public-api';

type Tab = 'occupations' | 'skills';

/** Occupations & skills search (API requires `q` of 1..100 characters). */
@Component({
  selector: 'adm-taxonomy',
  imports: [FormsModule, HlmBadgeImports, HlmButtonImports, HlmInputImports, TranslocoDirective, StatePanel],
  template: `
    <div *transloco="let t; prefix: 'public.taxonomy'" class="mx-auto flex w-full max-w-4xl flex-col gap-6">
      <header>
        <h1 class="text-2xl font-bold tracking-tight">{{ t('title') }}</h1>
        <p class="text-muted-foreground text-sm">{{ t('subtitle') }}</p>
      </header>

      <div class="flex gap-2" role="tablist">
        @for (tb of tabs; track tb) {
          <button
            type="button"
            role="tab"
            hlmBtn
            size="sm"
            [variant]="tab() === tb ? 'default' : 'outline'"
            [attr.aria-selected]="tab() === tb"
            (click)="tab.set(tb)"
          >
            {{ t(tb) }}
          </button>
        }
      </div>

      <form class="flex flex-col gap-1" (ngSubmit)="submit()">
        <div class="flex gap-2">
          <input
            hlmInput
            class="flex-1"
            name="q"
            maxlength="100"
            [ngModel]="text()"
            [placeholder]="t('placeholder')"
            [attr.aria-label]="t('placeholder')"
            (ngModelChange)="text.set($event)"
          />
          <button type="submit" hlmBtn [disabled]="!valid()">{{ t('search') }}</button>
        </div>
        <p class="text-muted-foreground text-xs">{{ t('hint') }}</p>
      </form>

      @if (!query()) {
        <adm-state-panel kind="empty" [title]="t('startTitle')" [description]="t('startDescription')" />
      } @else if (results.isLoading()) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (results.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('loadError')"
          [description]="message(results.error())"
          [actionLabel]="t('retry')"
          (action)="results.reload()"
        />
      } @else if (results.value(); as items) {
        @if (items.length) {
          <ul class="grid gap-2">
            @for (item of items; track item.code) {
              <li class="flex flex-wrap items-center justify-between gap-2 rounded-lg border p-3">
                <div>
                  <div class="font-medium">{{ label(item) }}</div>
                  <div class="text-muted-foreground text-xs">{{ item.code }}</div>
                </div>
                <div class="flex gap-1">
                  @if (skillType(item); as st) {
                    <span hlmBadge variant="secondary">{{ st }}</span>
                  }
                  <span hlmBadge variant="outline">{{ item.status }}</span>
                </div>
              </li>
            }
          </ul>
        } @else {
          <adm-state-panel kind="empty" [title]="t('noResultsTitle')" [description]="t('noResultsDescription')" />
        }
      }
    </div>
  `,
})
export default class TaxonomyPage {
  private readonly _api = inject(PublicApi);
  private readonly _language = inject(LanguageService);

  protected readonly tabs: Tab[] = ['occupations', 'skills'];
  protected readonly message = errorMessage;
  protected readonly tab = signal<Tab>('occupations');
  protected readonly text = signal('');
  /** The submitted search text (1..100 chars) */
  protected readonly query = signal('');
  protected readonly valid = computed(() => {
    const n = this.text().trim().length;
    return n >= 1 && n <= 100;
  });

  protected readonly results = rxResource<(Occupation | Skill)[], { tab: Tab; q: string }>({
    params: () => ({ tab: this.tab(), q: this.query() }),
    stream: ({ params }) => {
      if (!params.q) return of([]);
      return params.tab === 'occupations' ? this._api.searchOccupations(params.q) : this._api.searchSkills(params.q);
    },
  });

  protected submit(): void {
    if (this.valid()) this.query.set(this.text().trim());
  }

  protected label(item: Occupation | Skill): string {
    return this._language.currentLang() === 'ar' ? item.labelAr : item.labelEn;
  }

  protected skillType(item: Occupation | Skill): string | null {
    return 'skillType' in item ? item.skillType : null;
  }
}
