import { computed, inject, Service, signal } from '@angular/core';
import { errorMessage } from '@core/api/api-client';
import { AppNotification } from '@core/api/models';

import { SEEKER_API } from './seeker-api';

/** Shared notification state for the header bell and the notifications page. */
@Service()
export class NotificationStore {
  private readonly _api = inject(SEEKER_API);

  private readonly _items = signal<AppNotification[]>([]);
  private readonly _loading = signal(false);
  private readonly _error = signal<string | null>(null);
  private readonly _unread = signal(0);

  public readonly items = this._items.asReadonly();
  public readonly loading = this._loading.asReadonly();
  public readonly error = this._error.asReadonly();
  public readonly unreadCount = this._unread.asReadonly();
  public readonly hasUnread = computed(() => this._unread() > 0);

  load(): void {
    this._loading.set(true);
    this._error.set(null);
    this._api.notifications(0, 50, false).subscribe({
      next: (page) => {
        this._items.set(page.items);
        this._loading.set(false);
      },
      error: (e: unknown) => {
        this._error.set(errorMessage(e));
        this._loading.set(false);
      },
    });
    this.refreshCount();
  }

  refreshCount(): void {
    this._api.unreadCount().subscribe({ next: (n) => this._unread.set(n), error: () => undefined });
  }

  markRead(id: string): void {
    const target = this._items().find((n) => n.id === id);
    if (!target || target.readAt) return;
    this._items.update((list) => list.map((n) => (n.id === id ? { ...n, readAt: new Date().toISOString() } : n)));
    this._unread.update((n) => Math.max(0, n - 1));
    this._api.markRead(id).subscribe({ error: () => this.load() });
  }

  markAllRead(): void {
    const now = new Date().toISOString();
    this._items.update((list) => list.map((n) => (n.readAt ? n : { ...n, readAt: now })));
    this._unread.set(0);
    this._api.markAllRead().subscribe({ error: () => this.load() });
  }
}
