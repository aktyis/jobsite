import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { type PaginationState } from '@tanstack/angular-table';

import type { FollowUp } from '../models';
import { ADMIN_API } from '../service/admin-service';
import { ErrorState } from '../ui/error-state';
import { GridColumn, PagedTable } from '../ui/paged-table';
import { resourceProblem, shortId } from '../ui/problem';
import { StatusBadge } from '../ui/status-badge';

const STATUSES = ['PENDING', 'DONE', 'GAVE_UP'] as const;

/** Admin follow-ups: identity-access steps of composite actions that failed and are retried in the background. */
@Component({
  selector: 'adm-admin-follow-ups',
  imports: [PagedTable, StatusBadge, ErrorState, HlmButtonImports, HlmCardImports, DatePipe, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <header class="flex flex-col gap-1">
        <h1 class="text-2xl font-semibold tracking-tight">{{ 'admin.followUps.title' | transloco }}</h1>
        <p class="text-muted-foreground text-sm">{{ 'admin.followUps.subtitle' | transloco }}</p>
      </header>

      <div class="flex flex-wrap items-center gap-2">
        <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [attr.aria-label]="'admin.common.status' | transloco" [value]="status()" (change)="setStatus($any($event.target).value)">
          <option value="">{{ 'admin.common.allStatuses' | transloco }}</option>
          @for (s of statuses; track s) {
            <option [value]="s">{{ 'admin.status.' + s | transloco }}</option>
          }
        </select>
        <button type="button" hlmBtn variant="secondary" (click)="followUps.reload()">{{ 'admin.common.refresh' | transloco }}</button>
        <span class="text-muted-foreground text-sm">{{ 'admin.followUps.total' | transloco: { count: followUps.value()?.totalItems ?? 0 } }}</span>
      </div>

      @if (followUps.error()) {
        <adm-error-state [message]="errorText()" (retry)="followUps.reload()" />
      }
      <adm-paged-table
        emptyKey="admin.followUps.empty"
        [columns]="columns"
        [rows]="followUps.value()?.items ?? []"
        [total]="followUps.value()?.totalItems ?? 0"
        [loading]="followUps.isLoading()"
        [rowId]="rowId"
        [cell]="cell"
        [(pagination)]="pagination"
      />
      <ng-template #cell let-ctx>
        @let r = ctx.row.original;
        @switch (ctx.column.id) {
          @case ('action') {
            <span class="font-medium">{{ r.action }}</span>
          }
          @case ('target') {
            <span class="text-xs" dir="ltr">{{ short(r.targetUserAccountId) }}</span>
          }
          @case ('status') {
            <adm-status-badge [status]="r.status" />
          }
          @case ('next') {
            {{ r.nextAttemptAt ? (r.nextAttemptAt | date: 'medium') : '—' }}
          }
          @case ('error') {
            <span class="text-xs">{{ r.lastErrorCode ?? '—' }}</span>
          }
          @case ('created') {
            {{ r.createdAt | date: 'medium' }}
          }
          @default {}
        }
      </ng-template>
    </div>
  `,
})
export default class AdminFollowUps {
  private readonly api = inject(ADMIN_API);

  protected readonly statuses = STATUSES;
  protected readonly short = shortId;
  protected readonly status = signal('');
  protected readonly pagination = signal<PaginationState>({ pageIndex: 0, pageSize: 10 });
  protected readonly rowId = (f: FollowUp) => f.id;

  protected readonly followUps = rxResource({
    params: () => ({ page: this.pagination().pageIndex, size: this.pagination().pageSize, status: this.status() }),
    stream: ({ params }) => this.api.followUps({ ...params, status: params.status || undefined }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.followUps.error()));

  protected readonly columns: GridColumn<FollowUp>[] = [
    { id: 'action', labelKey: 'admin.followUps.col.action', custom: true },
    { id: 'target', labelKey: 'admin.followUps.col.target', custom: true },
    { id: 'status', labelKey: 'admin.common.status', custom: true },
    { id: 'attempts', labelKey: 'admin.followUps.col.attempts', text: (f) => String(f.attempts) },
    { id: 'next', labelKey: 'admin.followUps.col.next', custom: true },
    { id: 'error', labelKey: 'admin.followUps.col.error', custom: true },
    { id: 'created', labelKey: 'admin.followUps.col.created', custom: true },
  ];

  protected setStatus(v: string): void {
    this.status.set(v);
    this.pagination.update((p) => ({ ...p, pageIndex: 0 }));
  }
}
