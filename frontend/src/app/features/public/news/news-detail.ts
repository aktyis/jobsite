import { DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { errorMessage } from '@core/api/api-client';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { map } from 'rxjs';

import { StatePanel } from '../components/state-panel';
import { PublicApi } from '../data/public-api';

@Component({
  selector: 'adm-news-detail',
  imports: [RouterLink, DatePipe, HlmBadgeImports, HlmButtonImports, TranslocoDirective, StatePanel],
  template: `
    <div *transloco="let t; prefix: 'public.news'" class="mx-auto flex w-full max-w-3xl flex-col gap-4">
      <a hlmBtn variant="link" class="w-fit px-0" routerLink="/news">{{ t('back') }}</a>
      @if (article.isLoading()) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (article.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('detailError')"
          [description]="message(article.error())"
          [actionLabel]="t('retry')"
          (action)="article.reload()"
        />
      } @else if (article.value(); as a) {
        <article
          class="flex flex-col gap-4"
          [attr.dir]="a.language === 'AR' ? 'rtl' : 'ltr'"
          [attr.lang]="a.language.toLowerCase()"
        >
          <h1 class="text-3xl font-bold tracking-tight">{{ a.title }}</h1>
          <div class="text-muted-foreground flex flex-wrap items-center gap-2 text-sm">
            <time [attr.datetime]="a.publishedAt">{{ a.publishedAt | date: 'longDate' }}</time>
            @for (c of a.categories; track c) {
              <span hlmBadge variant="outline">{{ c }}</span>
            }
          </div>
          <p class="text-lg">{{ a.summary }}</p>
          <div class="prose-content flex flex-col gap-3" [innerHTML]="a.bodyHtml"></div>
        </article>
      }
    </div>
  `,
})
export default class NewsDetailPage {
  private readonly _api = inject(PublicApi);
  private readonly _slug = toSignal(inject(ActivatedRoute).paramMap.pipe(map((p) => p.get('slug') ?? '')), {
    requireSync: true,
  });
  protected readonly message = errorMessage;

  protected readonly article = rxResource({
    params: () => ({ slug: this._slug(), lang: this._api.lang() }),
    stream: ({ params }) => this._api.newsArticle(params.slug, params.lang),
  });
}
