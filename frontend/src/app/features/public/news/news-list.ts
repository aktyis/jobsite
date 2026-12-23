import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { errorMessage } from '@core/api/api-client';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmInputImports } from '@spartan-ng/helm/input';

import { StatePanel } from '../components/state-panel';
import { PublicApi } from '../data/public-api';

const PAGE_SIZE = 9;

@Component({
  selector: 'adm-news-list',
  imports: [
    FormsModule,
    RouterLink,
    DatePipe,
    HlmBadgeImports,
    HlmButtonImports,
    HlmCardImports,
    HlmInputImports,
    TranslocoDirective,
    StatePanel,
  ],
  template: `
    <div *transloco="let t; prefix: 'public.news'" class="mx-auto flex w-full max-w-6xl flex-col gap-6">
      <header>
        <h1 class="text-2xl font-bold tracking-tight">{{ t('title') }}</h1>
        <p class="text-muted-foreground text-sm">{{ t('subtitle') }}</p>
      </header>
      <form class="flex gap-2" (ngSubmit)="search()">
        <input
          hlmInput
          class="max-w-md flex-1"
          name="q"
          [placeholder]="t('search')"
          [attr.aria-label]="t('search')"
          [(ngModel)]="text"
        />
        <button type="submit" hlmBtn>{{ t('searchButton') }}</button>
      </form>

      @if (list.isLoading()) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (list.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('loadError')"
          [description]="message(list.error())"
          [actionLabel]="t('retry')"
          (action)="list.reload()"
        />
      } @else if (list.value(); as data) {
        @if (data.items.length) {
          <div class="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
            @for (a of data.items; track a.ref) {
              <article
                hlmCard
                class="gap-2 py-4"
                [attr.dir]="a.language === 'AR' ? 'rtl' : 'ltr'"
                [attr.lang]="a.language.toLowerCase()"
              >
                <div hlmCardHeader>
                  <div hlmCardTitle>
                    <a class="hover:underline" [routerLink]="['/news', a.slug]">{{ a.title }}</a>
                  </div>
                  <div hlmCardDescription>{{ a.publishedAt | date: 'mediumDate' }}</div>
                </div>
                <div hlmCardContent class="flex flex-col gap-2">
                  <p class="text-muted-foreground text-sm">{{ a.summary }}</p>
                  <div class="flex flex-wrap gap-1">
                    <span hlmBadge variant="secondary">{{ t('kind.' + a.kind) }}</span>
                    @for (c of a.categories; track c) {
                      <span hlmBadge variant="outline">{{ c }}</span>
                    }
                  </div>
                </div>
              </article>
            }
          </div>
          <nav class="flex items-center justify-between" [attr.aria-label]="t('pagination')">
            <button type="button" hlmBtn variant="outline" [disabled]="page() === 0" (click)="page.set(page() - 1)">
              {{ t('previous') }}
            </button>
            <span class="text-muted-foreground text-sm">{{ t('pageOf', { page: page() + 1, pages: totalPages() }) }}</span>
            <button
              type="button"
              hlmBtn
              variant="outline"
              [disabled]="page() + 1 >= totalPages()"
              (click)="page.set(page() + 1)"
            >
              {{ t('next') }}
            </button>
          </nav>
        } @else {
          <adm-state-panel kind="empty" [title]="t('emptyTitle')" [description]="t('emptyDescription')" />
        }
      }
    </div>
  `,
})
export default class NewsList {
  private readonly _api = inject(PublicApi);

  protected readonly message = errorMessage;
  protected text = '';
  protected readonly query = signal('');
  protected readonly page = signal(0);

  protected readonly list = rxResource({
    params: () => ({ q: this.query(), page: this.page(), lang: this._api.lang() }),
    stream: ({ params }) => this._api.searchNews(params.q, params.page, PAGE_SIZE, params.lang),
  });
  protected readonly totalPages = computed(() => Math.max(1, Math.ceil((this.list.value()?.totalItems ?? 0) / PAGE_SIZE)));

  protected search(): void {
    this.page.set(0);
    this.query.set(this.text.trim());
  }
}
