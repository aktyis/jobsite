import { Component, computed, effect, inject } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { errorMessage } from '@core/api/api-client';
import { JobSearchParams } from '@core/api/models';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideSearch, lucideX } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { map } from 'rxjs';

import { JobCardView } from '../components/job-card';
import { StatePanel } from '../components/state-panel';
import { PublicApi } from '../data/public-api';

const PAGE_SIZE = 10;
const SELECT_CLASS =
  'border-input bg-background focus-visible:ring-ring/50 h-9 w-full rounded-md border px-3 text-sm focus-visible:ring-[3px] focus-visible:outline-none';

@Component({
  selector: 'adm-jobs',
  imports: [FormsModule, NgIcon, HlmButtonImports, HlmInputImports, TranslocoDirective, JobCardView, StatePanel],
  providers: [provideIcons({ lucideSearch, lucideX })],
  template: `
    <div *transloco="let t; prefix: 'public.jobs'" class="mx-auto flex w-full max-w-6xl flex-col gap-6">
      <header>
        <h1 class="text-2xl font-bold tracking-tight">{{ t('title') }}</h1>
        <p class="text-muted-foreground text-sm">{{ t('subtitle') }}</p>
      </header>

      <form class="grid gap-3 rounded-lg border p-4 sm:grid-cols-2 lg:grid-cols-4" (ngSubmit)="apply()">
        <input
          hlmInput
          class="sm:col-span-2"
          name="keywords"
          [placeholder]="t('keywords')"
          [attr.aria-label]="t('keywords')"
          [(ngModel)]="keywords"
        />
        <select name="governorate" [class]="selectClass" [attr.aria-label]="t('governorate')" [(ngModel)]="governorate">
          <option value="">{{ t('anyGovernorate') }}</option>
          @for (g of filters.value()?.governorates ?? []; track g.code) {
            <option [value]="g.code">{{ g.label }}</option>
          }
        </select>
        <select name="contract" [class]="selectClass" [attr.aria-label]="t('contractType')" [(ngModel)]="contractType">
          <option value="">{{ t('anyContract') }}</option>
          @for (c of filters.value()?.contractTypes ?? []; track c.code) {
            <option [value]="c.code">{{ t('contract.' + c.code) }}</option>
          }
        </select>
        <select name="sector" [class]="selectClass" [attr.aria-label]="t('sector')" [(ngModel)]="sector">
          <option value="">{{ t('anySector') }}</option>
          @for (s of filters.value()?.sectors ?? []; track s.code) {
            <option [value]="s.code">{{ s.label }}</option>
          }
        </select>
        <select name="posted" [class]="selectClass" [attr.aria-label]="t('postedWithin')" [(ngModel)]="postedWithin">
          <option value="">{{ t('anyDate') }}</option>
          <option value="LAST_24_HOURS">{{ t('last24h') }}</option>
          <option value="LAST_7_DAYS">{{ t('last7d') }}</option>
          <option value="LAST_30_DAYS">{{ t('last30d') }}</option>
        </select>
        <select name="sort" [class]="selectClass" [attr.aria-label]="t('sortBy')" [(ngModel)]="sort">
          <option value="RELEVANCE_OR_MATCH">{{ t('sortRelevance') }}</option>
          <option value="DATE_POSTED">{{ t('sortDate') }}</option>
          <option value="DEADLINE">{{ t('sortDeadline') }}</option>
        </select>
        <div class="flex gap-2">
          <button type="submit" hlmBtn class="flex-1"><ng-icon name="lucideSearch" />{{ t('apply') }}</button>
          <button type="button" hlmBtn variant="outline" [attr.aria-label]="t('reset')" (click)="reset()">
            <ng-icon name="lucideX" />
          </button>
        </div>
      </form>

      @if (results.isLoading()) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (results.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('loadError')"
          [description]="message(results.error())"
          [actionLabel]="t('retry')"
          (action)="results.reload()"
        />
      } @else {
        @let data = results.value();
        @if (data && data.items.length) {
          <p class="text-muted-foreground text-sm" aria-live="polite">{{ t('resultCount', { count: data.total }) }}</p>
          <div class="grid gap-3">
            @for (job of data.items; track job.jobPostingId) {
              <adm-job-card [job]="job" />
            }
          </div>
          <nav class="flex items-center justify-between" [attr.aria-label]="t('pagination')">
            <button type="button" hlmBtn variant="outline" [disabled]="page() === 0" (click)="goTo(page() - 1)">
              {{ t('previous') }}
            </button>
            <span class="text-muted-foreground text-sm">{{ t('pageOf', { page: page() + 1, pages: totalPages() }) }}</span>
            <button
              type="button"
              hlmBtn
              variant="outline"
              [disabled]="page() + 1 >= totalPages()"
              (click)="goTo(page() + 1)"
            >
              {{ t('next') }}
            </button>
          </nav>
        } @else if (hasFilters()) {
          <adm-state-panel
            kind="empty"
            [title]="t('noMatchTitle')"
            [description]="t('noMatchDescription')"
            [actionLabel]="t('reset')"
            (action)="reset()"
          />
        } @else {
          <adm-state-panel kind="empty" [title]="t('noJobsTitle')" [description]="t('noJobsDescription')" />
        }
      }
    </div>
  `,
})
export default class Jobs {
  private readonly _api = inject(PublicApi);
  private readonly _router = inject(Router);
  private readonly _route = inject(ActivatedRoute);

  protected readonly selectClass = SELECT_CLASS;
  protected readonly message = errorMessage;

  private readonly _query = toSignal(this._route.queryParamMap.pipe(map((m) => ({ get: (k: string) => m.get(k) }))), {
    requireSync: true,
  });

  // form fields (initialised from the URL)
  protected keywords = '';
  protected governorate = '';
  protected contractType = '';
  protected sector = '';
  protected postedWithin = '';
  protected sort = 'RELEVANCE_OR_MATCH';

  protected readonly page = computed(() => Math.max(0, Number(this._query().get('page') ?? 0) || 0));

  private readonly _params = computed<JobSearchParams>(() => {
    const q = this._query();
    const list = (k: string) => (q.get(k) ? [q.get(k) as string] : undefined);
    return {
      keywords: q.get('keywords') ?? undefined,
      governorates: list('governorate'),
      contractTypes: list('contractType'),
      sectors: list('sector'),
      postedWithin: q.get('postedWithin') ?? undefined,
      sort: q.get('sort') ?? 'RELEVANCE_OR_MATCH',
      page: this.page(),
      size: PAGE_SIZE,
    };
  });

  protected readonly hasFilters = computed(() => {
    const p = this._params();
    return !!(p.keywords || p.governorates || p.contractTypes || p.sectors || p.postedWithin);
  });

  protected readonly filters = rxResource({
    params: () => this._api.lang(),
    stream: ({ params }) => this._api.jobFilterValues(params),
  });

  protected readonly results = rxResource({
    params: () => ({ params: this._params(), lang: this._api.lang() }),
    stream: ({ params }) => this._api.searchJobs(params.params),
  });

  protected readonly totalPages = computed(() => Math.max(1, Math.ceil((this.results.value()?.total ?? 0) / PAGE_SIZE)));

  constructor() {
    effect(() => {
      const q = this._query();
      this.keywords = q.get('keywords') ?? '';
      this.governorate = q.get('governorate') ?? '';
      this.contractType = q.get('contractType') ?? '';
      this.sector = q.get('sector') ?? '';
      this.postedWithin = q.get('postedWithin') ?? '';
      this.sort = q.get('sort') ?? 'RELEVANCE_OR_MATCH';
    });
  }

  protected apply(): void {
    void this._router.navigate([], {
      queryParams: {
        keywords: this.keywords.trim() || null,
        governorate: this.governorate || null,
        contractType: this.contractType || null,
        sector: this.sector || null,
        postedWithin: this.postedWithin || null,
        sort: this.sort !== 'RELEVANCE_OR_MATCH' ? this.sort : null,
        page: null,
      },
    });
  }

  protected reset(): void {
    void this._router.navigate([], { queryParams: {} });
  }

  protected goTo(page: number): void {
    void this._router.navigate([], { queryParams: { page: page || null }, queryParamsHandling: 'merge' });
  }
}
