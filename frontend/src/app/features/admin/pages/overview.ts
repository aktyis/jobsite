import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { catchError, forkJoin, of } from 'rxjs';

import { type PageQuery } from '../models';
import { ADMIN_API } from '../service/admin-service';
import { BarChart, BarDatum } from '../ui/bar-chart';
import { ErrorState } from '../ui/error-state';
import { humanize, isoDateDaysAgo, resourceProblem } from '../ui/problem';

const ONE: PageQuery = { page: 0, size: 1 };
const EMPTY_REPORT = { columns: [] as string[], rows: [] as string[][] };

@Component({
  selector: 'adm-admin-overview',
  imports: [HlmCardImports, HlmButtonImports, HlmSkeletonImports, BarChart, ErrorState, RouterLink, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-6">
      <header class="flex flex-col gap-1">
        <h1 class="text-2xl font-semibold tracking-tight">{{ 'admin.overview.title' | transloco }}</h1>
        <p class="text-muted-foreground text-sm">{{ 'admin.overview.subtitle' | transloco }}</p>
      </header>

      @if (data.error()) {
        <adm-error-state [message]="errorText()" (retry)="data.reload()" />
      } @else {
        <section class="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4" aria-label="counters">
          @if (data.isLoading()) {
            @for (i of [1, 2, 3, 4]; track i) {
              <div hlmSkeleton class="h-28 rounded-xl"></div>
            }
          } @else {
            @for (c of counters(); track c.key) {
              <a hlmCard class="hover:bg-muted/40 transition-colors" [routerLink]="c.link">
                <div hlmCardHeader>
                  <p class="text-muted-foreground text-sm">{{ c.key | transloco }}</p>
                  <p class="text-3xl font-bold tabular-nums" data-testid="counter">{{ c.value }}</p>
                </div>
              </a>
            }
          }
        </section>

        <section class="grid grid-cols-1 gap-4 lg:grid-cols-2">
          <div hlmCard>
            <div hlmCardHeader>
              <h2 hlmCardTitle>{{ 'admin.overview.registrations' | transloco }}</h2>
              <p hlmCardDescription>{{ 'admin.overview.registrationsHint' | transloco }}</p>
            </div>
            <div hlmCardContent>
              @if (data.isLoading()) {
                <div hlmSkeleton class="h-52 w-full"></div>
              } @else if (registrations().length) {
                <adm-bar-chart [data]="registrations()" [seriesName]="'admin.overview.jobSeekers' | transloco" />
              } @else {
                <p class="text-muted-foreground text-sm">{{ 'admin.common.empty' | transloco }}</p>
              }
            </div>
          </div>
          <div hlmCard>
            <div hlmCardHeader>
              <h2 hlmCardTitle>{{ 'admin.overview.postingsByGovernorate' | transloco }}</h2>
              <p hlmCardDescription>{{ 'admin.overview.postingsHint' | transloco }}</p>
            </div>
            <div hlmCardContent>
              @if (data.isLoading()) {
                <div hlmSkeleton class="h-52 w-full"></div>
              } @else if (governorates().length) {
                <adm-bar-chart [data]="governorates()" [seriesName]="'admin.overview.postings' | transloco" />
              } @else {
                <p class="text-muted-foreground text-sm">{{ 'admin.common.empty' | transloco }}</p>
              }
            </div>
          </div>
        </section>

        <section hlmCard>
          <div hlmCardHeader>
            <h2 hlmCardTitle>{{ 'admin.overview.systemMetrics' | transloco }}</h2>
          </div>
          <dl hlmCardContent class="grid grid-cols-2 gap-4 md:grid-cols-4">
            @for (m of metrics(); track m.label) {
              <div>
                <dt class="text-muted-foreground text-xs">{{ m.label }}</dt>
                <dd class="text-xl font-semibold tabular-nums">{{ m.value }}</dd>
              </div>
            }
          </dl>
        </section>
      }
    </div>
  `,
})
export default class AdminOverview {
  private readonly api = inject(ADMIN_API);

  protected readonly data = rxResource({
    stream: () => {
      const range = { from: `${isoDateDaysAgo(180)}T00:00:00Z`, to: new Date().toISOString() };
      return forkJoin({
        queue: this.api.verificationQueue({ ...ONE, state: 'PENDING' }),
        suspended: this.api.postings({ ...ONE, status: ['SUSPENDED'] }),
        followUps: this.api.followUps({ ...ONE, status: 'PENDING' }),
        employers: this.api.employers(ONE),
        registrations: this.api.report('REGISTRATIONS', range),
        governorates: this.api.report('POSTINGS_BY_GOVERNORATE', range),
        // Not every report has a data source yet (503 BACK_OFFICE_REPORT_NOT_AVAILABLE): show an empty panel instead.
        metrics: this.api.report('SYSTEM_METRICS', range).pipe(catchError(() => of(EMPTY_REPORT))),
      });
    },
  });

  protected readonly errorText = computed(() => resourceProblem(this.data.error()));

  protected readonly counters = computed(() => {
    const d = this.data.value();
    if (!d) return [];
    return [
      { key: 'admin.overview.openVerifications', value: d.queue.totalItems, link: '/admin/employers' },
      { key: 'admin.overview.suspendedPostings', value: d.suspended.totalItems, link: '/admin/moderation' },
      { key: 'admin.overview.pendingFollowUps', value: d.followUps.totalItems, link: '/admin/follow-ups' },
      { key: 'admin.overview.employers', value: d.employers.totalItems, link: '/admin/employers' },
    ];
  });

  protected readonly registrations = computed<BarDatum[]>(() => {
    const t = this.data.value()?.registrations;
    if (!t) return [];
    const col = Math.max(t.columns.indexOf('job_seekers'), 1);
    return t.rows.map((r) => ({ label: r[0], value: Number(r[col]) || 0 }));
  });

  protected readonly governorates = computed<BarDatum[]>(() =>
    (this.data.value()?.governorates.rows ?? []).map((r) => ({ label: r[0], value: Number(r[1]) || 0 })),
  );

  protected readonly metrics = computed(() => (this.data.value()?.metrics.rows ?? []).map((r) => ({ label: humanize(r[0]), value: r[1] })));
}

