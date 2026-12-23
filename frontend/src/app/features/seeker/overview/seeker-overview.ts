import { DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { errorMessage } from '@core/api/api-client';
import { AuthService } from '@core/auth/auth-service';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmProgressImports } from '@spartan-ng/helm/progress';

import { JobCardView } from '../../public/components/job-card';
import { StatePanel } from '../../public/components/state-panel';
import { ApplicationStatusBadge } from '../applications/status-badge';
import { SEEKER_API } from '../data/seeker-api';

@Component({
  selector: 'adm-seeker-overview',
  imports: [
    RouterLink,
    DatePipe,
    HlmButtonImports,
    HlmCardImports,
    HlmProgressImports,
    TranslocoDirective,
    JobCardView,
    StatePanel,
    ApplicationStatusBadge,
  ],
  template: `
    <div *transloco="let t; prefix: 'seeker.overview'" class="flex flex-col gap-6">
      <header>
        <h1 class="text-2xl font-bold tracking-tight">{{ t('welcome', { name: firstName() }) }}</h1>
        <p class="text-muted-foreground text-sm">{{ t('subtitle') }}</p>
      </header>

      <div class="grid gap-4 lg:grid-cols-3">
        <section hlmCard class="py-5">
          <div hlmCardHeader>
            <div hlmCardTitle>{{ t('completeness') }}</div>
            <div hlmCardDescription>{{ t('completenessHint') }}</div>
          </div>
          <div hlmCardContent class="flex flex-col gap-3">
            @if (completeness.isLoading()) {
              <adm-state-panel kind="loading" [title]="t('loading')" />
            } @else if (completeness.error()) {
              <adm-state-panel kind="error" [title]="t('loadError')" [description]="message(completeness.error())" />
            } @else if (completeness.value(); as c) {
              <div class="text-3xl font-bold">{{ c.percent ?? 0 }}%</div>
              <hlm-progress [value]="c.percent ?? 0" [attr.aria-label]="t('completeness')">
                <hlm-progress-indicator />
              </hlm-progress>
              @if (c.nextMissingSection) {
                <p class="text-muted-foreground text-sm">{{ t('nextSection', { section: c.nextMissingSection }) }}</p>
              }
              <a hlmBtn variant="outline" size="sm" routerLink="/seeker/profile">{{ t('editProfile') }}</a>
            }
          </div>
        </section>

        <section hlmCard class="py-5 lg:col-span-2">
          <div hlmCardHeader>
            <div hlmCardTitle>{{ t('recentApplications') }}</div>
            <div hlmCardAction>
              <a hlmBtn variant="link" routerLink="/seeker/applications">{{ t('viewAll') }}</a>
            </div>
          </div>
          <div hlmCardContent>
            @if (applications.isLoading()) {
              <adm-state-panel kind="loading" [title]="t('loading')" />
            } @else if (applications.error()) {
              <adm-state-panel
                kind="error"
                [title]="t('loadError')"
                [description]="message(applications.error())"
                [actionLabel]="t('retry')"
                (action)="applications.reload()"
              />
            } @else if (applications.value(); as page) {
              @if (page.items.length) {
                <ul class="divide-y">
                  @for (a of page.items; track a.applicationId) {
                    <li class="flex flex-wrap items-center justify-between gap-2 py-2">
                      <div>
                        <div class="font-medium">{{ a.jobTitle }}</div>
                        <div class="text-muted-foreground text-xs">
                          {{ a.employerName }} · {{ a.submittedAt | date: 'mediumDate' }}
                        </div>
                      </div>
                      <adm-application-status-badge [status]="a.status" />
                    </li>
                  }
                </ul>
              } @else {
                <adm-state-panel kind="empty" [title]="t('noApplications')" [description]="t('noApplicationsHint')" />
              }
            }
          </div>
        </section>
      </div>

      <section class="flex flex-col gap-3">
        <h2 class="text-xl font-semibold">{{ t('recommended') }}</h2>
        @if (recommended.isLoading()) {
          <adm-state-panel kind="loading" [title]="t('loading')" />
        } @else if (recommended.error()) {
          <adm-state-panel
            kind="error"
            [title]="t('loadError')"
            [description]="message(recommended.error())"
            [actionLabel]="t('retry')"
            (action)="recommended.reload()"
          />
        } @else if (recommended.value()?.length) {
          <div class="grid gap-3 md:grid-cols-2">
            @for (job of recommended.value(); track job.jobPostingId) {
              <adm-job-card [job]="job" />
            }
          </div>
        } @else {
          <adm-state-panel kind="empty" [title]="t('noRecommended')" [description]="t('noRecommendedHint')" />
        }
      </section>
    </div>
  `,
})
export default class SeekerOverview {
  private readonly _api = inject(SEEKER_API);
  private readonly _auth = inject(AuthService);

  protected readonly message = errorMessage;
  protected readonly firstName = () => this._auth.user()?.name.split(' ')[0] ?? '';

  protected readonly completeness = rxResource({ stream: () => this._api.completeness() });
  protected readonly applications = rxResource({ stream: () => this._api.applications(0, 3) });
  protected readonly recommended = rxResource({ stream: () => this._api.recommendedJobs() });
}
