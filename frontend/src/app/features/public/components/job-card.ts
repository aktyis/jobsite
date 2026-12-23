import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { JobCard } from '@core/api/models';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideBadgeCheck, lucideBriefcase, lucideCalendar, lucideMapPin } from '@ng-icons/lucide';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { HlmCardImports } from '@spartan-ng/helm/card';

@Component({
  selector: 'adm-job-card',
  imports: [RouterLink, NgIcon, HlmBadgeImports, HlmCardImports, DatePipe, CurrencyPipe, TranslocoDirective],
  providers: [provideIcons({ lucideBadgeCheck, lucideBriefcase, lucideCalendar, lucideMapPin })],
  template: `
    <div *transloco="let t; prefix: 'public.jobs'" hlmCard class="gap-3 py-4">
      <div hlmCardHeader>
        <div hlmCardTitle class="flex flex-wrap items-center gap-2 text-base">
          <a class="hover:underline" [routerLink]="['/jobs', job().jobPostingId]">{{ job().title }}</a>
          @if (job().hasVerifiedBadge) {
            <ng-icon name="lucideBadgeCheck" class="text-primary" [attr.title]="t('verified')" />
          }
        </div>
        <div hlmCardDescription>{{ job().companyName }}</div>
        @if (job().matchPercentage !== undefined) {
          <div hlmCardAction>
            <span hlmBadge variant="secondary">{{ t('match', { percent: job().matchPercentage }) }}</span>
          </div>
        }
      </div>
      <div hlmCardContent class="text-muted-foreground flex flex-wrap items-center gap-x-4 gap-y-1 text-sm">
        @if (job().governorate) {
          <span class="inline-flex items-center gap-1">
            <ng-icon name="lucideMapPin" />{{ job().governorate }}
            @if (job().locality) {
              , {{ job().locality }}
            }
          </span>
        }
        @if (job().contractType) {
          <span class="inline-flex items-center gap-1"><ng-icon name="lucideBriefcase" />{{ job().contractType }}</span>
        }
        @if (job().deadline) {
          <span class="inline-flex items-center gap-1">
            <ng-icon name="lucideCalendar" />{{ t('deadline') }}: {{ job().deadline | date: 'mediumDate' }}
          </span>
        }
        @if (job().salaryMin || job().salaryMax) {
          <span>
            {{ job().salaryMin | currency: job().salaryCurrency || 'USD' : 'symbol' : '1.0-0' }}
            @if (job().salaryMax) {
              – {{ job().salaryMax | currency: job().salaryCurrency || 'USD' : 'symbol' : '1.0-0' }}
            }
          </span>
        }
      </div>
    </div>
  `,
})
export class JobCardView {
  public readonly job = input.required<JobCard>();
}
