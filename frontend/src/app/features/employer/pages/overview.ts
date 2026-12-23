import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { forkJoin } from 'rxjs';

import { ErrorState } from '../../admin/ui/error-state';
import { resourceProblem } from '../../admin/ui/problem';
import { StatusBadge } from '../../admin/ui/status-badge';
import { EMPLOYER_API } from '../service/employer-service';

const ONE = { page: 0, size: 1 };

@Component({
  selector: 'adm-employer-overview',
  imports: [HlmCardImports, HlmButtonImports, HlmSkeletonImports, ErrorState, StatusBadge, RouterLink, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-6">
      <header class="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 class="text-2xl font-semibold tracking-tight">{{ 'employer.overview.title' | transloco }}</h1>
          <p class="text-muted-foreground text-sm">{{ data.value()?.me?.companyName ?? ('employer.overview.subtitle' | transloco) }}</p>
        </div>
        <a hlmBtn routerLink="/employer/postings/new">{{ 'employer.overview.newPosting' | transloco }}</a>
      </header>

      @if (data.error()) {
        <adm-error-state [message]="errorText()" (retry)="data.reload()" />
      } @else {
        <section class="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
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
        @if (data.value(); as d) {
          <section hlmCard>
            <div hlmCardHeader>
              <h2 hlmCardTitle>{{ 'employer.overview.account' | transloco }}</h2>
            </div>
            <dl hlmCardContent class="grid grid-cols-2 gap-4 md:grid-cols-4">
              <div>
                <dt class="text-muted-foreground text-xs">{{ 'admin.common.status' | transloco }}</dt>
                <dd><adm-status-badge [status]="d.me.status" /></dd>
              </div>
              <div>
                <dt class="text-muted-foreground text-xs">{{ 'employer.overview.verification' | transloco }}</dt>
                <dd><adm-status-badge [status]="d.me.verificationStatus" /></dd>
              </div>
              <div>
                <dt class="text-muted-foreground text-xs">{{ 'employer.overview.members' | transloco }}</dt>
                <dd class="font-semibold">{{ d.me.members.length }}</dd>
              </div>
              <div>
                <dt class="text-muted-foreground text-xs">{{ 'employer.overview.registration' | transloco }}</dt>
                <dd class="text-sm">{{ d.me.registrationStep }}</dd>
              </div>
            </dl>
          </section>
        }
      }
    </div>
  `,
})
export default class EmployerOverview {
  private readonly api = inject(EMPLOYER_API);

  protected readonly data = rxResource({
    stream: () =>
      forkJoin({
        me: this.api.me(),
        active: this.api.postings({ ...ONE, status: ['ACTIVE'] }),
        drafts: this.api.postings({ ...ONE, status: ['DRAFT'] }),
        submitted: this.api.applications({ ...ONE, status: 'SUBMITTED' }),
        applications: this.api.applications(ONE),
      }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.data.error()));

  protected readonly counters = computed(() => {
    const d = this.data.value();
    if (!d) return [];
    return [
      { key: 'employer.overview.activePostings', value: d.active.totalItems, link: '/employer/postings' },
      { key: 'employer.overview.draftPostings', value: d.drafts.totalItems, link: '/employer/postings' },
      { key: 'employer.overview.newApplications', value: d.submitted.totalItems, link: '/employer/applications' },
      { key: 'employer.overview.allApplications', value: d.applications.totalItems, link: '/employer/applications' },
    ];
  });
}
