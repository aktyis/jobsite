import { Component, computed, effect, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '@core/auth/auth-service';
import { TranslocoModule } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideBell } from '@ng-icons/lucide';
import { HlmBadge } from '@spartan-ng/helm/badge';
import { HlmButton } from '@spartan-ng/helm/button';

import { NotificationStore } from '../../../../features/seeker/data/notification-store';

/** Header bell: shown for job seekers only, with the unread count (mock by default). */
@Component({
  selector: 'adm-notifications',
  imports: [HlmBadge, HlmButton, NgIcon, RouterLink, TranslocoModule],
  providers: [provideIcons({ lucideBell })],
  template: `
    @if (visible()) {
      <a
        *transloco="let t; prefix: 'nav'"
        routerLink="/seeker/notifications"
        variant="outline"
        size="icon"
        class="relative size-9"
        hlmBtn
        [attr.aria-label]="t('notifications') + (unread() ? ' (' + unread() + ')' : '')"
      >
        <ng-icon name="lucideBell" />
        @if (unread() > 0) {
          <span
            hlmBadge
            class="absolute start-full -top-2 flex min-w-5 -translate-x-1/2 items-center justify-center px-1 py-px rtl:translate-x-1/2"
          >
            {{ unread() }}
          </span>
        }
      </a>
    }
  `,
})
export class Notifications {
  private readonly _auth = inject(AuthService);
  private readonly _store = inject(NotificationStore);

  protected readonly visible = computed(() => this._auth.hasRole('JOB_SEEKER'));
  protected readonly unread = this._store.unreadCount;

  constructor() {
    effect(() => {
      if (this.visible()) this._store.refreshCount();
    });
  }
}
