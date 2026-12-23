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

const PAGE_SIZE = 10;
const KINDS = ['', 'FAQ', 'HELP', 'LAW_REGULATION', 'CONTRACT_TYPE'] as const;

@Component({
  selector: 'adm-help-list',
  imports: [
    FormsModule,
    RouterLink,
    HlmBadgeImports,
    HlmButtonImports,
    HlmCardImports,
    HlmInputImports,
    TranslocoDirective,
    StatePanel,
  ],
  template: `
    <div *transloco="let t; prefix: 'public.help'" class="mx-auto flex w-full max-w-4xl flex-col gap-6">
      <header>
        <h1 class="text-2xl font-bold tracking-tight">{{ t('title') }}</h1>
        <p class="text-muted-foreground text-sm">{{ t('subtitle') }}</p>
      </header>
      <form class="flex gap-2" (ngSubmit)="search()">
        <input
          hlmInput
          class="flex-1"
          name="q"
          [placeholder]="t('search')"
          [attr.aria-label]="t('search')"
          [(ngModel)]="text"
        />
        <button type="submit" hlmBtn>{{ t('searchButton') }}</button>
      </form>
      <div class="flex flex-wrap gap-2" role="group" [attr.aria-label]="t('kindFilter')">
        @for (k of kinds; track k) {
          <button type="button" hlmBtn size="sm" [variant]="kind() === k ? 'default' : 'outline'" (click)="setKind(k)">
            {{ t('kind.' + (k || 'ALL')) }}
          </button>
        }
      </div>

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
          <ul class="grid gap-3">
            @for (a of data.items; track a.ref) {
              <li
                hlmCard
                class="gap-1 py-4"
                [attr.dir]="a.language === 'AR' ? 'rtl' : 'ltr'"
                [attr.lang]="a.language.toLowerCase()"
              >
                <div hlmCardHeader>
                  <div hlmCardTitle>
                    <a class="hover:underline" [routerLink]="['/help', a.slug]">{{ a.title }}</a>
                  </div>
                  <div hlmCardDescription class="flex gap-2">
                    <span hlmBadge variant="secondary">{{ t('kind.' + a.kind) }}</span>
                    <span hlmBadge variant="outline">{{ a.topic }}</span>
                  </div>
                </div>
              </li>
            }
          </ul>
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
export default class HelpList {
  private readonly _api = inject(PublicApi);

  protected readonly kinds = KINDS;
  protected readonly message = errorMessage;
  protected text = '';
  protected readonly query = signal('');
  protected readonly kind = signal<string>('');
  protected readonly page = signal(0);

  protected readonly list = rxResource({
    params: () => ({ q: this.query(), kind: this.kind(), page: this.page(), lang: this._api.lang() }),
    stream: ({ params }) => this._api.searchHelp({ q: params.q, kind: params.kind, page: params.page, size: PAGE_SIZE }),
  });
  protected readonly totalPages = computed(() => Math.max(1, Math.ceil((this.list.value()?.totalItems ?? 0) / PAGE_SIZE)));

  protected search(): void {
    this.page.set(0);
    this.query.set(this.text.trim());
  }

  protected setKind(kind: string): void {
    this.page.set(0);
    this.kind.set(kind);
  }
}
