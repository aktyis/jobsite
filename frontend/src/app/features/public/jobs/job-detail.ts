import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { errorMessage } from '@core/api/api-client';
import { AuthService } from '@core/auth/auth-service';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { map } from 'rxjs';

import { StatePanel } from '../components/state-panel';
import { PublicApi } from '../data/public-api';

@Component({
  selector: 'adm-job-detail',
  imports: [
    RouterLink,
    DatePipe,
    CurrencyPipe,
    HlmBadgeImports,
    HlmButtonImports,
    HlmCardImports,
    TranslocoDirective,
    StatePanel,
  ],
  template: `
    <div *transloco="let t; prefix: 'public.jobs'" class="mx-auto flex w-full max-w-3xl flex-col gap-4">
      <a hlmBtn variant="link" class="w-fit px-0" routerLink="/jobs">{{ t('backToJobs') }}</a>
      @if (job.isLoading()) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (job.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('detailError')"
          [description]="message(job.error())"
          [actionLabel]="t('retry')"
          (action)="job.reload()"
        />
      } @else if (job.value(); as j) {
        <article hlmCard class="py-6">
          <div hlmCardHeader>
            <h1 hlmCardTitle class="text-2xl">{{ j.title }}</h1>
            <div hlmCardDescription>
              {{ j.companyName }}
              @if (j.hasVerifiedBadge) {
                <span hlmBadge variant="secondary" class="ms-2">{{ t('verified') }}</span>
              }
            </div>
          </div>
          <div hlmCardContent class="flex flex-col gap-4">
            <dl class="grid gap-3 text-sm sm:grid-cols-2">
              @if (j.governorate) {
                <div>
                  <dt class="text-muted-foreground">{{ t('governorate') }}</dt>
                  <dd>
                    {{ j.governorate }}
                    @if (j.locality) {
                      , {{ j.locality }}
                    }
                  </dd>
                </div>
              }
              @if (j.contractType) {
                <div>
                  <dt class="text-muted-foreground">{{ t('contractType') }}</dt>
                  <dd>{{ j.contractType }}</dd>
                </div>
              }
              @if (j.workArrangement) {
                <div>
                  <dt class="text-muted-foreground">{{ t('workArrangement') }}</dt>
                  <dd>{{ j.workArrangement }}</dd>
                </div>
              }
              @if (j.salaryMin || j.salaryMax) {
                <div>
                  <dt class="text-muted-foreground">{{ t('salary') }}</dt>
                  <dd>
                    {{ j.salaryMin | currency: j.salaryCurrency || 'USD' : 'symbol' : '1.0-0' }}
                    @if (j.salaryMax) {
                      – {{ j.salaryMax | currency: j.salaryCurrency || 'USD' : 'symbol' : '1.0-0' }}
                    }
                  </dd>
                </div>
              }
              @if (j.deadline) {
                <div>
                  <dt class="text-muted-foreground">{{ t('deadline') }}</dt>
                  <dd>{{ j.deadline | date: 'mediumDate' }}</dd>
                </div>
              }
              @if (j.publishedAt) {
                <div>
                  <dt class="text-muted-foreground">{{ t('published') }}</dt>
                  <dd>{{ j.publishedAt | date: 'mediumDate' }}</dd>
                </div>
              }
              @if (j.educationLevel) {
                <div>
                  <dt class="text-muted-foreground">{{ t('education') }}</dt>
                  <dd>{{ j.educationLevel }}</dd>
                </div>
              }
              @if (j.experienceMin !== undefined) {
                <div>
                  <dt class="text-muted-foreground">{{ t('experience') }}</dt>
                  <dd>
                    {{ j.experienceMin }}
                    @if (j.experienceMax) {
                      –{{ j.experienceMax }}
                    }
                    {{ t('years') }}
                  </dd>
                </div>
              }
            </dl>
            @if (j.summary) {
              <p class="whitespace-pre-line">{{ j.summary }}</p>
            }
            @if (j.skillCodes?.length) {
              <div class="flex flex-wrap gap-1">
                @for (code of j.skillCodes; track code) {
                  <span hlmBadge variant="outline">{{ code }}</span>
                }
              </div>
            }
            <div>
              @if (canApply()) {
                <a hlmBtn routerLink="/seeker/applications">{{ t('applyNow') }}</a>
              } @else if (!isLoggedIn()) {
                <a hlmBtn routerLink="/login" [queryParams]="{ returnUrl: '/jobs/' + j.jobPostingId }">{{
                  t('loginToApply')
                }}</a>
              }
              @if (j.backlinkUrl) {
                <a hlmBtn variant="outline" class="ms-2" target="_blank" rel="noopener noreferrer" [href]="j.backlinkUrl">
                  {{ t('viewSource') }}
                </a>
              }
            </div>
          </div>
        </article>
      }
    </div>
  `,
})
export default class JobDetailPage {
  private readonly _api = inject(PublicApi);
  private readonly _auth = inject(AuthService);
  private readonly _id = toSignal(inject(ActivatedRoute).paramMap.pipe(map((p) => p.get('id') ?? '')), {
    requireSync: true,
  });

  protected readonly message = errorMessage;
  protected readonly isLoggedIn = this._auth.isAuthenticated;
  protected readonly canApply = computed(() => this._auth.hasRole('JOB_SEEKER'));

  protected readonly job = rxResource({
    params: () => ({ id: this._id(), lang: this._api.lang() }),
    stream: ({ params }) => this._api.jobDetail(params.id, params.lang),
  });
}
