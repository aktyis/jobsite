import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { type PaginationState } from '@tanstack/angular-table';

import type { AccountSummary } from '../models';
import type { SeekerAction } from '../service/admin-api';
import { ADMIN_API } from '../service/admin-service';
import { openActionDialog } from '../ui/action-dialog';
import { ErrorState } from '../ui/error-state';
import { GridColumn, PagedTable } from '../ui/paged-table';
import { resourceProblem, shortId } from '../ui/problem';
import { RowMenu, RowMenuItem } from '../ui/row-menu';
import { StatusBadge } from '../ui/status-badge';

const STATUSES = ['ACTIVE', 'DEACTIVATED_BY_ADMIN'] as const;

@Component({
  selector: 'adm-admin-job-seekers',
  imports: [PagedTable, StatusBadge, RowMenu, ErrorState, HlmButtonImports, HlmInputImports, DatePipe, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <header class="flex flex-col gap-1">
        <h1 class="text-2xl font-semibold tracking-tight">{{ 'admin.jobSeekers.title' | transloco }}</h1>
        <p class="text-muted-foreground text-sm">{{ 'admin.jobSeekers.subtitle' | transloco }}</p>
      </header>
      <div class="flex flex-wrap items-center gap-2">
        <input hlmInput type="search" class="max-w-xs" [placeholder]="'admin.jobSeekers.searchPlaceholder' | transloco" [value]="search()" (input)="search.set($any($event.target).value)" />
        <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [attr.aria-label]="'admin.common.status' | transloco" [value]="status()" (change)="setStatus($any($event.target).value)">
          <option value="">{{ 'admin.common.allStatuses' | transloco }}</option>
          @for (s of statuses; track s) {
            <option [value]="s">{{ 'admin.status.' + s | transloco }}</option>
          }
        </select>
        <button type="button" hlmBtn variant="secondary" (click)="seekers.reload()">{{ 'admin.common.refresh' | transloco }}</button>
      </div>
      @if (seekers.error()) {
        <adm-error-state [message]="errorText()" (retry)="seekers.reload()" />
      }
      <adm-paged-table
        emptyKey="admin.jobSeekers.empty"
        [columns]="columns"
        [rows]="rows()"
        [total]="seekers.value()?.totalItems ?? 0"
        [loading]="seekers.isLoading()"
        [rowId]="rowId"
        [cell]="cell"
        [(pagination)]="pagination"
      />
      <ng-template #cell let-ctx>
        @let r = ctx.row.original;
        @switch (ctx.column.id) {
          @case ('name') {
            <span class="font-medium">{{ r.displayName }}</span>
          }
          @case ('id') {
            <span class="text-muted-foreground text-xs" dir="ltr">{{ short(r.id) }}</span>
          }
          @case ('status') {
            <adm-status-badge [status]="r.status" />
          }
          @case ('registered') {
            {{ r.registeredAt | date: 'mediumDate' }}
          }
          @case ('actions') {
            <adm-row-menu [items]="menu(r)" />
          }
          @default {}
        }
      </ng-template>
    </div>
  `,
})
export default class AdminJobSeekers {
  private readonly api = inject(ADMIN_API);
  private readonly dialogs = inject(HlmDialogService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly statuses = STATUSES;
  protected readonly short = shortId;
  protected readonly status = signal('');
  protected readonly search = signal('');
  protected readonly pagination = signal<PaginationState>({ pageIndex: 0, pageSize: 10 });
  protected readonly rowId = (a: AccountSummary) => a.id;

  protected readonly seekers = rxResource({
    params: () => ({ page: this.pagination().pageIndex, size: this.pagination().pageSize, status: this.status() }),
    stream: ({ params }) => this.api.jobSeekers({ ...params, status: params.status || undefined }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.seekers.error()));

  /** The API filters by status only; name search narrows the loaded page. */
  protected readonly rows = computed(() => {
    const term = this.search().trim().toLowerCase();
    const items = this.seekers.value()?.items ?? [];
    return term ? items.filter((s) => s.displayName.toLowerCase().includes(term)) : items;
  });

  protected readonly columns: GridColumn<AccountSummary>[] = [
    { id: 'name', labelKey: 'admin.jobSeekers.col.name', custom: true },
    { id: 'id', labelKey: 'admin.jobSeekers.col.id', custom: true },
    { id: 'status', labelKey: 'admin.common.status', custom: true },
    { id: 'registered', labelKey: 'admin.jobSeekers.col.registered', custom: true },
    { id: 'actions', labelKey: 'admin.common.actions', custom: true },
  ];

  protected setStatus(v: string): void {
    this.status.set(v);
    this.pagination.update((p) => ({ ...p, pageIndex: 0 }));
  }

  protected menu(s: AccountSummary): RowMenuItem[] {
    const active = s.status === 'ACTIVE';
    return [
      { labelKey: 'admin.jobSeekers.act.deactivation', run: () => this.act(s, 'deactivation'), hidden: !active, destructive: true },
      { labelKey: 'admin.jobSeekers.act.reactivation', run: () => this.act(s, 'reactivation'), hidden: active },
    ];
  }

  private act(s: AccountSummary, action: SeekerAction): void {
    const needsReason = action === 'deactivation';
    openActionDialog(this.dialogs, {
      titleKey: `admin.jobSeekers.act.${action}`,
      descriptionKey: `admin.jobSeekers.actDesc.${action}`,
      confirmKey: `admin.jobSeekers.act.${action}`,
      successKey: 'admin.jobSeekers.done',
      target: s.displayName,
      destructive: needsReason,
      reason: needsReason ? 'required' : 'none',
      submit: (v) => this.api.seekerAction(s.id, action, needsReason ? v.reason : undefined),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((done) => done && this.seekers.reload());
  }
}
