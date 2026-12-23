import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideDownload } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { type PaginationState } from '@tanstack/angular-table';

import { AUDIT_ACTIONS, AUDIT_TARGET_TYPES, type AuditEntry, type AuditFilter } from '../models';
import { ADMIN_API } from '../service/admin-service';
import { downloadBlob, toCsv } from '../ui/download';
import { ErrorState } from '../ui/error-state';
import { GridColumn, PagedTable } from '../ui/paged-table';
import { endOfDayIso, resourceProblem, shortId, startOfDayIso } from '../ui/problem';
import { StatusBadge } from '../ui/status-badge';

const EMPTY = { action: '', targetType: '', targetId: '', adminId: '', from: '', to: '' };

/** Audit log (read only: the API refuses PUT/PATCH/DELETE/POST on audit entries). */
@Component({
  selector: 'adm-admin-audit',
  imports: [PagedTable, StatusBadge, ErrorState, HlmButtonImports, HlmInputImports, NgIcon, DatePipe, TranslocoPipe],
  providers: [provideIcons({ lucideDownload })],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <header class="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 class="text-2xl font-semibold tracking-tight">{{ 'admin.audit.title' | transloco }}</h1>
          <p class="text-muted-foreground text-sm">{{ 'admin.audit.subtitle' | transloco }}</p>
        </div>
        <button type="button" hlmBtn variant="outline" [disabled]="!entries.value()?.items?.length" (click)="exportCsv()">
          <ng-icon name="lucideDownload" />
          {{ 'admin.audit.export' | transloco }}
        </button>
      </header>

      <form class="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6" (submit)="$event.preventDefault(); apply()">
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.audit.action' | transloco }}
          <select class="border-input bg-background h-9 rounded-md border px-2 text-sm" [value]="draft().action" (change)="patch('action', $any($event.target).value)">
            <option value="">{{ 'admin.common.all' | transloco }}</option>
            @for (a of actions; track a) {
              <option [value]="a">{{ 'admin.auditAction.' + a | transloco }}</option>
            }
          </select>
        </label>
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.audit.targetType' | transloco }}
          <select class="border-input bg-background h-9 rounded-md border px-2 text-sm" [value]="draft().targetType" (change)="patch('targetType', $any($event.target).value)">
            <option value="">{{ 'admin.common.all' | transloco }}</option>
            @for (t of targetTypes; track t) {
              <option [value]="t">{{ 'admin.targetType.' + t | transloco }}</option>
            }
          </select>
        </label>
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.audit.targetId' | transloco }}
          <input hlmInput dir="ltr" [value]="draft().targetId" (input)="patch('targetId', $any($event.target).value)" />
        </label>
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.audit.adminId' | transloco }}
          <input hlmInput dir="ltr" [value]="draft().adminId" (input)="patch('adminId', $any($event.target).value)" />
        </label>
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.common.from' | transloco }}
          <input hlmInput type="date" [value]="draft().from" [max]="draft().to || null" (input)="patch('from', $any($event.target).value)" />
        </label>
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.common.to' | transloco }}
          <input hlmInput type="date" [value]="draft().to" [min]="draft().from || null" (input)="patch('to', $any($event.target).value)" />
        </label>
        <div class="flex gap-2 sm:col-span-2 lg:col-span-3 xl:col-span-6">
          <button type="submit" hlmBtn>{{ 'admin.common.apply' | transloco }}</button>
          <button type="button" hlmBtn variant="outline" (click)="reset()">{{ 'admin.common.reset' | transloco }}</button>
        </div>
      </form>

      @if (entries.error()) {
        <adm-error-state [message]="errorText()" (retry)="entries.reload()" />
      }
      <adm-paged-table
        emptyKey="admin.audit.empty"
        [columns]="columns"
        [rows]="entries.value()?.items ?? []"
        [total]="entries.value()?.totalItems ?? 0"
        [loading]="entries.isLoading()"
        [rowId]="rowId"
        [cell]="cell"
        [(pagination)]="pagination"
      />
      <ng-template #cell let-ctx>
        @let r = ctx.row.original;
        @switch (ctx.column.id) {
          @case ('at') {
            {{ r.at | date: 'medium' }}
          }
          @case ('action') {
            <span class="font-medium">{{ 'admin.auditAction.' + r.action | transloco }}</span>
          }
          @case ('target') {
            <span class="text-xs">{{ r.targetType }} <span dir="ltr" class="text-muted-foreground">{{ short(r.targetId) }}</span></span>
          }
          @case ('outcome') {
            <adm-status-badge [status]="r.outcome" />
          }
          @case ('reason') {
            <span class="line-clamp-2 max-w-xs text-xs" [title]="r.reason ?? ''">{{ r.reason ?? '—' }}</span>
          }
          @case ('admin') {
            <span class="text-xs" dir="ltr">{{ short(r.adminId) }}</span>
          }
          @default {}
        }
      </ng-template>
    </div>
  `,
})
export default class AdminAudit {
  private readonly api = inject(ADMIN_API);

  protected readonly actions = AUDIT_ACTIONS;
  protected readonly targetTypes = AUDIT_TARGET_TYPES;
  protected readonly short = shortId;
  protected readonly draft = signal({ ...EMPTY });
  protected readonly applied = signal({ ...EMPTY });
  protected readonly pagination = signal<PaginationState>({ pageIndex: 0, pageSize: 10 });
  protected readonly rowId = (a: AuditEntry) => a.id;

  protected readonly entries = rxResource({
    params: () => ({ page: this.pagination().pageIndex, size: this.pagination().pageSize, f: this.applied() }),
    stream: ({ params }) => this.api.auditEntries({ page: params.page, size: params.size, ...toFilter(params.f) }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.entries.error()));

  protected readonly columns: GridColumn<AuditEntry>[] = [
    { id: 'at', labelKey: 'admin.audit.col.at', custom: true },
    { id: 'action', labelKey: 'admin.audit.action', custom: true },
    { id: 'target', labelKey: 'admin.audit.col.target', custom: true },
    { id: 'outcome', labelKey: 'admin.audit.col.outcome', custom: true },
    { id: 'reason', labelKey: 'admin.common.reason', custom: true },
    { id: 'admin', labelKey: 'admin.audit.adminId', custom: true },
  ];

  protected patch(key: keyof typeof EMPTY, value: string): void {
    this.draft.update((d) => ({ ...d, [key]: value }));
  }

  protected apply(): void {
    const d = this.draft();
    if (d.from && d.to && d.from > d.to) return;
    this.applied.set({ ...d });
    this.pagination.update((p) => ({ ...p, pageIndex: 0 }));
  }

  protected reset(): void {
    this.draft.set({ ...EMPTY });
    this.apply();
  }

  /** Exports the rows currently shown (the audit endpoint has no CSV representation; only reports do). */
  protected exportCsv(): void {
    const rows = this.entries.value()?.items ?? [];
    const csv = toCsv(
      ['at', 'adminId', 'action', 'targetType', 'targetId', 'outcome', 'ownerErrorCode', 'reason', 'before', 'after', 'source', 'correlationId'],
      rows.map((r) => [r.at, r.adminId, r.action, r.targetType, r.targetId, r.outcome, r.ownerErrorCode, r.reason, r.before, r.after, r.source, r.correlationId]),
    );
    downloadBlob(new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' }), `audit-entries-${new Date().toISOString().slice(0, 10)}.csv`);
  }
}

export function toFilter(f: typeof EMPTY): AuditFilter {
  return {
    action: f.action || undefined,
    targetType: f.targetType || undefined,
    targetId: f.targetId.trim() || undefined,
    adminId: f.adminId.trim() || undefined,
    from: f.from ? startOfDayIso(f.from) : undefined,
    to: f.to ? endOfDayIso(f.to) : undefined,
  };
}
