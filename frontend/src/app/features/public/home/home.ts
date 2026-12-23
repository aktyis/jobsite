import { DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { errorMessage } from '@core/api/api-client';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideSearch } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmInputImports } from '@spartan-ng/helm/input';

import { JobCardView } from '../components/job-card';
import { StatePanel } from '../components/state-panel';
import { PublicApi } from '../data/public-api';

@Component({
  selector: 'adm-home',
  imports: [
    FormsModule,
    RouterLink,
    NgIcon,
    DatePipe,
    HlmButtonImports,
    HlmCardImports,
    HlmInputImports,
    TranslocoDirective,
    JobCardView,
    StatePanel,
  ],
  providers: [provideIcons({ lucideSearch })],
  template: `
    <div *transloco="let t; prefix: 'public.home'" class="mx-auto flex w-full max-w-6xl flex-col gap-10">
      <section class="bg-muted/40 flex flex-col items-center gap-4 rounded-xl border px-6 py-12 text-center">
        <h1 class="text-3xl font-bold tracking-tight sm:text-4xl">{{ t('heroTitle') }}</h1>
        <p class="text-muted-foreground max-w-xl">{{ t('heroSubtitle') }}</p>
        <form class="flex w-full max-w-xl gap-2" (ngSubmit)="search()">
          <input
            hlmInput
            class="flex-1"
            name="keywords"
            [placeholder]="t('searchPlaceholder')"
            [attr.aria-label]="t('searchPlaceholder')"
            [(ngModel)]="keywords"
          />
          <button type="submit" hlmBtn><ng-icon name="lucideSearch" />{{ t('search') }}</button>
        </form>
      </section>

      <section class="flex flex-col gap-4">
        <div class="flex items-center justify-between">
          <h2 class="text-xl font-semibold">{{ t('featuredJobs') }}</h2>
          <a hlmBtn variant="link" routerLink="/jobs">{{ t('allJobs') }}</a>
        </div>
        @if (jobs.isLoading()) {
          <adm-state-panel kind="loading" [title]="t('loading')" />
        } @else if (jobs.error()) {
          <adm-state-panel
            kind="error"
            [title]="t('loadError')"
            [description]="message(jobs.error())"
            [actionLabel]="t('retry')"
            (action)="jobs.reload()"
          />
        } @else {
          @let data = jobs.value();
          @if (data?.featured?.length) {
            <div class="grid gap-3 md:grid-cols-2">
              @for (job of data?.featured; track job.jobPostingId) {
                <adm-job-card [job]="job" />
              }
            </div>
          }
          <h3 class="text-lg font-semibold">{{ t('latestJobs') }}</h3>
          @if (data?.latest?.length) {
            <div class="grid gap-3 md:grid-cols-2">
              @for (job of data?.latest; track job.jobPostingId) {
                <adm-job-card [job]="job" />
              }
            </div>
          } @else if (!data?.featured?.length) {
            <adm-state-panel kind="empty" [title]="t('noJobsTitle')" [description]="t('noJobsDescription')" />
          }
        }
      </section>

      <section class="flex flex-col gap-4">
        <div class="flex items-center justify-between">
          <h2 class="text-xl font-semibold">{{ t('latestNews') }}</h2>
          <a hlmBtn variant="link" routerLink="/news">{{ t('allNews') }}</a>
        </div>
        @if (news.isLoading()) {
          <adm-state-panel kind="loading" [title]="t('loading')" />
        } @else if (news.error()) {
          <adm-state-panel
            kind="error"
            [title]="t('loadError')"
            [description]="message(news.error())"
            [actionLabel]="t('retry')"
            (action)="news.reload()"
          />
        } @else if (news.value()?.length) {
          <div class="grid gap-3 md:grid-cols-3">
            @for (article of news.value(); track article.ref) {
              <article hlmCard class="gap-2 py-4" [attr.dir]="article.language === 'AR' ? 'rtl' : 'ltr'">
                <div hlmCardHeader>
                  <div hlmCardTitle>
                    <a class="hover:underline" [routerLink]="['/news', article.slug]">{{ article.title }}</a>
                  </div>
                  <div hlmCardDescription>{{ article.publishedAt | date: 'mediumDate' }}</div>
                </div>
                <p hlmCardContent class="text-muted-foreground text-sm">{{ article.summary }}</p>
              </article>
            }
          </div>
        } @else {
          <adm-state-panel kind="empty" [title]="t('noNews')" />
        }
      </section>

      <section class="grid gap-3 md:grid-cols-2">
        <a hlmCard routerLink="/help" class="hover:bg-muted/40 py-4 transition-colors">
          <div hlmCardHeader>
            <div hlmCardTitle>{{ t('helpTitle') }}</div>
            <div hlmCardDescription>{{ t('helpText') }}</div>
          </div>
        </a>
        <a hlmCard routerLink="/taxonomy" class="hover:bg-muted/40 py-4 transition-colors">
          <div hlmCardHeader>
            <div hlmCardTitle>{{ t('taxonomyTitle') }}</div>
            <div hlmCardDescription>{{ t('taxonomyText') }}</div>
          </div>
        </a>
      </section>
    </div>
  `,
})
export default class Home {
  private readonly _api = inject(PublicApi);
  private readonly _router = inject(Router);

  protected keywords = '';
  protected readonly message = errorMessage;

  protected readonly jobs = rxResource({
    params: () => this._api.lang(),
    stream: () => this._api.homepageJobs(6),
  });
  protected readonly news = rxResource({
    params: () => this._api.lang(),
    stream: () => this._api.latestNews(3),
  });

  protected search(): void {
    void this._router.navigate(['/jobs'], { queryParams: { keywords: this.keywords.trim() || null } });
  }
}
