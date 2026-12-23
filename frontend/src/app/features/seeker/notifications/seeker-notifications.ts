import { DatePipe } from '@angular/common';
import { Component, inject, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { AppNotification } from '@core/api/models';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { HlmButtonImports } from '@spartan-ng/helm/button';

import { StatePanel } from '../../public/components/state-panel';
import { NotificationStore } from '../data/notification-store';

@Component({
  selector: 'adm-seeker-notifications',
  imports: [DatePipe, HlmBadgeImports, HlmButtonImports, TranslocoDirective, StatePanel],
  template: `
    <div *transloco="let t; prefix: 'seeker.notifications'" class="mx-auto flex w-full max-w-3xl flex-col gap-4">
      <header class="flex flex-wrap items-end justify-between gap-2">
        <div>
          <h1 class="text-2xl font-bold tracking-tight">{{ t('title') }}</h1>
          <p class="text-muted-foreground text-sm">{{ t('unread', { count: store.unreadCount() }) }}</p>
        </div>
        <button type="button" hlmBtn variant="outline" [disabled]="!store.hasUnread()" (click)="store.markAllRead()">
          {{ t('markAllRead') }}
        </button>
      </header>

      @if (store.loading() && !store.items().length) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (store.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('loadError')"
          [description]="store.error()!"
          [actionLabel]="t('retry')"
          (action)="store.load()"
        />
      } @else if (store.items().length) {
        <ul class="divide-y rounded-lg border">
          @for (n of store.items(); track n.id) {
            <li>
              <button type="button" class="hover:bg-muted/50 flex w-full items-start gap-3 p-4 text-start" (click)="open(n)">
                <span class="mt-2 size-2 shrink-0 rounded-full" aria-hidden="true" [class.bg-primary]="!n.readAt"></span>
                <span class="flex-1">
                  <span class="block font-medium"
                    >{{ n.title }}
                    @if (!n.readAt) {
                      <span class="sr-only"> ({{ t('unreadLabel') }})</span>
                    }
                  </span>
                  <span class="text-muted-foreground block text-sm">{{ n.body }}</span>
                  <span class="text-muted-foreground block text-xs">{{ n.createdAt | date: 'medium' }}</span>
                </span>
                <span hlmBadge variant="outline">{{ n.category }}</span>
              </button>
            </li>
          }
        </ul>
      } @else {
        <adm-state-panel kind="empty" [title]="t('emptyTitle')" [description]="t('emptyDescription')" />
      }
    </div>
  `,
})
export default class SeekerNotifications implements OnInit {
  protected readonly store = inject(NotificationStore);
  private readonly _router = inject(Router);

  ngOnInit(): void {
    this.store.load();
  }

  protected open(n: AppNotification): void {
    this.store.markRead(n.id);
    if (n.actionPath?.startsWith('/')) void this._router.navigateByUrl(n.actionPath);
  }
}
