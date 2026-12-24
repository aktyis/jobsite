import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { type PaginationState } from '@tanstack/angular-table';

import type { AccountSummary, VerificationQueueItem } from '../models';
import { type EmployerAction, type VerificationAction } from '../service/admin-api';
import { ADMIN_API } from '../service/admin-service';
import { openActionDialog } from '../ui/action-dialog';
import { ErrorState } from '../ui/error-state';
import { GridColumn, PagedTable } from '../ui/paged-table';
import { resourceProblem, shortId } from '../ui/problem';
import { RowMenu, RowMenuItem } from '../ui/row-menu';
import { StatusBadge } from '../ui/status-badge';

const ACCOUNT_STATUSES = ['ACTIVE', 'DEACTIVATED_BY_ADMIN', 'BANNED'] as const;
const QUEUE_STATES = ['PENDING', 'CONTACTED'] as const;

@Component({
  selector: 'adm-admin-employers',
  imports: [PagedTable, StatusBadge, RowMenu, ErrorState, HlmButtonImports, HlmInputImports, DatePipe, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <header class="flex flex-col gap-1">
        <h1 class="text-2xl font-semibold tracking-tight">{{ 'admin.employers.title' | transloco }}</h1>
        <p class="text-muted-foreground text-sm">{{ 'admin.employers.subtitle' | transloco }}</p>
      </header>

      <div class="flex flex-wrap items-center gap-2" role="tablist">
        <button type="button" role="tab" hlmBtn [variant]="view() === 'accounts' ? 'default' : 'outline'" [attr.aria-selected]="view() === 'accounts'" (click)="setView('accounts')">
          {{ 'admin.employers.accounts' | transloco }}
        </button>
        <button type="button" role="tab" hlmBtn [variant]="view() === 'queue' ? 'default' : 'outline'" [attr.aria-selected]="view() === 'queue'" (click)="setView('queue')">
          {{ 'admin.employers.queue' | transloco }}
        </button>
      </div>

      @if (view() === 'accounts') {
        <div class="flex flex-wrap items-center gap-2">
          <input hlmInput type="search" class="max-w-xs" [placeholder]="'admin.employers.searchPlaceholder' | transloco" [value]="search()" (input)="search.set($any($event.target).value)" />
          <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [attr.aria-label]="'admin.common.status' | transloco" [value]="status()" (change)="setStatus($any($event.target).value)">
            <option value="">{{ 'admin.common.allStatuses' | transloco }}</option>
            @for (s of accountStatuses; track s) {
              <option [value]="s">{{ 'admin.status.' + s | transloco }}</option>
            }
          </select>
          <button type="button" hlmBtn variant="secondary" (click)="employers.reload()">{{ 'admin.common.refresh' | transloco }}</button>
        </div>
        @if (employers.error()) {
          <adm-error-state [message]="employersError()" (retry)="employers.reload()" />
        }
        <adm-paged-table
          emptyKey="admin.employers.empty"
          [columns]="accountColumns"
          [rows]="accountRows()"
          [total]="employers.value()?.totalItems ?? 0"
          [loading]="employers.isLoading()"
          [rowId]="accountId"
          [cell]="cell"
          [(pagination)]="pagination"
        />
      } @else {
        <div class="flex flex-wrap items-center gap-2">
          <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [attr.aria-label]="'admin.common.status' | transloco" [value]="queueState()" (change)="setQueueState($any($event.target).value)">
            <option value="">{{ 'admin.common.allStatuses' | transloco }}</option>
            @for (s of queueStates; track s) {
              <option [value]="s">{{ 'admin.status.' + s | transloco }}</option>
            }
          </select>
          <button type="button" hlmBtn variant="secondary" (click)="queue.reload()">{{ 'admin.common.refresh' | transloco }}</button>
        </div>
        @if (queue.error()) {
          <adm-error-state [message]="queueError()" (retry)="queue.reload()" />
        }
        <adm-paged-table
          emptyKey="admin.employers.queueEmpty"
          [columns]="queueColumns"
          [rows]="queue.value()?.items ?? []"
          [total]="queue.value()?.totalItems ?? 0"
          [loading]="queue.isLoading()"
          [rowId]="queueId"
          [cell]="cell"
          [(pagination)]="pagination"
        />
      }

      <ng-template #cell let-ctx>
        @let r = ctx.row.original;
        @switch (ctx.column.id) {
          @case ('name') {
            <span class="font-medium">{{ r.displayName }}</span>
          }
          @case ('status') {
            <adm-status-badge [status]="r.status" />
          }
          @case ('verification') {
            <adm-status-badge [status]="r.verificationStatus" />
          }
          @case ('registered') {
            {{ r.registeredAt | date: 'mediumDate' }}
          }
          @case ('employer') {
            <span class="text-xs" dir="ltr">{{ short(r.employerId) }}</span>
          }
          @case ('state') {
            <adm-status-badge [status]="r.state" />
          }
          @case ('enqueued') {
            {{ r.enqueuedAt | date: 'medium' }}
          }
          @case ('actions') {
            <adm-row-menu [items]="view() === 'accounts' ? accountMenu(r) : queueMenu(r)" />
          }
          @default {}
        }
      </ng-template>
    </div>
  `,
})
export default class AdminEmployers {
  private readonly api = inject(ADMIN_API);
  private readonly dialogs = inject(HlmDialogService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly accountStatuses = ACCOUNT_STATUSES;
  protected readonly queueStates = QUEUE_STATES;
  protected readonly short = shortId;
  protected readonly view = signal<'accounts' | 'queue'>('accounts');
  protected readonly status = signal('');
  protected readonly queueState = signal('');
  protected readonly search = signal('');
  protected readonly pagination = signal<PaginationState>({ pageIndex: 0, pageSize: 10 });
  protected readonly accountId = (a: AccountSummary) => a.id;
  protected readonly queueId = (q: VerificationQueueItem) => q.employerId;

  protected readonly employers = rxResource({
    params: () => (this.view() === 'accounts' ? { page: this.pagination().pageIndex, size: this.pagination().pageSize, status: this.status() } : undefined),
    stream: ({ params }) => this.api.employers({ ...params, status: params.status || undefined }),
  });
  protected readonly queue = rxResource({
    params: () => (this.view() === 'queue' ? { page: this.pagination().pageIndex, size: this.pagination().pageSize, state: this.queueState() } : undefined),
    stream: ({ params }) => this.api.verificationQueue({ ...params, state: params.state || undefined }),
  });
  protected readonly employersError = computed(() => resourceProblem(this.employers.error()));
  protected readonly queueError = computed(() => resourceProblem(this.queue.error()));

  /** The API filters by status only; name search narrows the loaded page. */
  protected readonly accountRows = computed(() => {
    const term = this.search().trim().toLowerCase();
    const items = this.employers.value()?.items ?? [];
    return term ? items.filter((e) => e.displayName.toLowerCase().includes(term)) : items;
  });

  protected readonly accountColumns: GridColumn<AccountSummary>[] = [
    { id: 'name', labelKey: 'admin.employers.col.name', custom: true },
    { id: 'status', labelKey: 'admin.common.status', custom: true },
    { id: 'verification', labelKey: 'admin.employers.col.verification', custom: true },
    { id: 'members', labelKey: 'admin.employers.col.members', text: (a) => String(a.memberCount) },
    { id: 'registered', labelKey: 'admin.employers.col.registered', custom: true },
    { id: 'actions', labelKey: 'admin.common.actions', custom: true },
  ];
  protected readonly queueColumns: GridColumn<VerificationQueueItem>[] = [
    { id: 'employer', labelKey: 'admin.employers.col.employer', custom: true },
    { id: 'reason', labelKey: 'admin.employers.col.reason', text: (q) => q.reason },
    { id: 'state', labelKey: 'admin.common.status', custom: true },
    { id: 'enqueued', labelKey: 'admin.employers.col.enqueued', custom: true },
    { id: 'actions', labelKey: 'admin.common.actions', custom: true },
  ];

  protected setView(v: 'accounts' | 'queue'): void {
    this.view.set(v);
    this.pagination.set({ pageIndex: 0, pageSize: this.pagination().pageSize });
  }
  protected setStatus(v: string): void {
    this.status.set(v);
    this.pagination.update((p) => ({ ...p, pageIndex: 0 }));
  }
  protected setQueueState(v: string): void {
    this.queueState.set(v);
    this.pagination.update((p) => ({ ...p, pageIndex: 0 }));
  }

  protected accountMenu(e: AccountSummary): RowMenuItem[] {
    const active = e.status === 'ACTIVE';
    return [
      { labelKey: 'admin.employers.act.deactivation', run: () => this.accountAction(e, 'deactivation'), hidden: !active, destructive: true },
      { labelKey: 'admin.employers.act.ban', run: () => this.accountAction(e, 'ban'), hidden: !active, destructive: true },
      { labelKey: 'admin.employers.act.reinstatement', run: () => this.accountAction(e, 'reinstatement'), hidden: active },
      { labelKey: 'admin.employers.act.verification-revocation', run: () => this.accountAction(e, 'verification-revocation'), hidden: e.verificationStatus !== 'VERIFIED', destructive: true },
    ];
  }

  protected queueMenu(q: VerificationQueueItem): RowMenuItem[] {
    return [
      { labelKey: 'admin.employers.vact.approval', run: () => this.queueAction(q, 'approval') },
      { labelKey: 'admin.employers.vact.rejection', run: () => this.queueAction(q, 'rejection'), destructive: true },
      { labelKey: 'admin.employers.vact.contact', run: () => this.queueAction(q, 'contact'), hidden: q.state === 'CONTACTED' },
      { labelKey: 'admin.employers.vact.return-to-review', run: () => this.queueAction(q, 'return-to-review'), hidden: q.state !== 'CONTACTED' },
    ];
  }

  private accountAction(e: AccountSummary, action: EmployerAction): void {
    const needsReason = action !== 'reinstatement';
    openActionDialog(this.dialogs, {
      titleKey: `admin.employers.act.${action}`,
      descriptionKey: `admin.employers.actDesc.${action}`,
      confirmKey: `admin.employers.act.${action}`,
      successKey: 'admin.employers.done',
      target: e.displayName,
      destructive: needsReason,
      reason: needsReason ? 'required' : 'none',
      submit: (v) => this.api.employerAction(e.id, action, needsReason ? v.reason : undefined),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((done) => done && this.employers.reload());
  }

  private queueAction(q: VerificationQueueItem, action: VerificationAction): void {
    const mode = action === 'rejection' ? 'required' : action === 'contact' ? 'optional' : 'none';
    openActionDialog(this.dialogs, {
      titleKey: `admin.employers.vact.${action}`,
      descriptionKey: `admin.employers.vactDesc.${action}`,
      confirmKey: `admin.employers.vact.${action}`,
      successKey: 'admin.employers.done',
      target: q.employerId,
      destructive: action === 'rejection',
      reason: mode,
      reasonLabelKey: action === 'contact' ? 'admin.common.note' : undefined,
      submit: (v) => this.api.verificationAction(q.employerId, action, mode === 'none' ? undefined : v.reason),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((done) => done && this.queue.reload());
  }
}
