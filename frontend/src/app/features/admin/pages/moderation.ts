import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideRefreshCcw } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { type PaginationState } from '@tanstack/angular-table';

import { MODERATION_REASON_CODES, type ModerationDecision, POSTING_STATUSES, type PostingSummary } from '../models';
import { ADMIN_API } from '../service/admin-service';
import { openActionDialog } from '../ui/action-dialog';
import { ErrorState } from '../ui/error-state';
import { GridColumn, PagedTable } from '../ui/paged-table';
import { resourceProblem, shortId } from '../ui/problem';
import { RowMenu, RowMenuItem } from '../ui/row-menu';
import { StatusBadge } from '../ui/status-badge';
import { PostingHistoryDialog } from './posting-history-dialog';

@Component({
  selector: 'adm-admin-moderation',
  imports: [PagedTable, StatusBadge, RowMenu, ErrorState, HlmButtonImports, NgIcon, DatePipe, TranslocoPipe],
  providers: [provideIcons({ lucideRefreshCcw })],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <header class="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 class="text-2xl font-semibold tracking-tight">{{ 'admin.moderation.title' | transloco }}</h1>
          <p class="text-muted-foreground text-sm">{{ 'admin.moderation.subtitle' | transloco }}</p>
        </div>
        <div class="flex items-center gap-2">
          <label class="sr-only" for="status-filter">{{ 'admin.common.status' | transloco }}</label>
          <select id="status-filter" class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="status()" (change)="setStatus($any($event.target).value)">
            <option value="">{{ 'admin.common.allStatuses' | transloco }}</option>
            @for (s of statuses; track s) {
              <option [value]="s">{{ 'admin.status.' + s | transloco }}</option>
            }
          </select>
          <button type="button" hlmBtn variant="secondary" (click)="postings.reload()">
            <ng-icon name="lucideRefreshCcw" />
            {{ 'admin.common.refresh' | transloco }}
          </button>
        </div>
      </header>

      @if (postings.error()) {
        <adm-error-state [message]="errorText()" (retry)="postings.reload()" />
      }
      <adm-paged-table
        emptyKey="admin.moderation.empty"
        [columns]="columns"
        [rows]="postings.value()?.items ?? []"
        [total]="postings.value()?.totalItems ?? 0"
        [loading]="postings.isLoading()"
        [rowId]="rowId"
        [cell]="cell"
        [(pagination)]="pagination"
      />

      <ng-template #cell let-ctx>
        @let p = ctx.row.original;
        @switch (ctx.column.id) {
          @case ('title') {
            <span class="font-medium">{{ p.title }}</span>
          }
          @case ('status') {
            <adm-status-badge [status]="p.status" />
          }
          @case ('employer') {
            <span class="text-muted-foreground text-xs" dir="ltr">{{ shortId(p.employerId) }}</span>
          }
          @case ('published') {
            {{ p.publishedAt ? (p.publishedAt | date: 'mediumDate') : '—' }}
          }
          @case ('actions') {
            <adm-row-menu [items]="menu(p)" />
          }
          @default {}
        }
      </ng-template>
    </div>
  `,
})
export default class AdminModeration {
  private readonly api = inject(ADMIN_API);
  private readonly dialogs = inject(HlmDialogService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly statuses = POSTING_STATUSES;
  protected readonly status = signal('');
  protected readonly pagination = signal<PaginationState>({ pageIndex: 0, pageSize: 10 });
  protected readonly shortId = shortId;
  protected readonly rowId = (p: PostingSummary) => p.jobPostingId;

  protected readonly postings = rxResource({
    params: () => ({ page: this.pagination().pageIndex, size: this.pagination().pageSize, status: this.status() }),
    stream: ({ params }) => this.api.postings({ page: params.page, size: params.size, status: params.status ? [params.status] : undefined }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.postings.error()));

  protected readonly columns: GridColumn<PostingSummary>[] = [
    { id: 'title', labelKey: 'admin.moderation.col.title', custom: true },
    { id: 'status', labelKey: 'admin.common.status', custom: true },
    { id: 'employer', labelKey: 'admin.moderation.col.employer', custom: true },
    { id: 'published', labelKey: 'admin.moderation.col.published', custom: true },
    { id: 'actions', labelKey: 'admin.common.actions', custom: true },
  ];

  protected setStatus(value: string): void {
    this.status.set(value);
    this.pagination.update((p) => ({ ...p, pageIndex: 0 }));
  }

  protected menu(p: PostingSummary): RowMenuItem[] {
    return [
      { labelKey: 'admin.moderation.view', run: () => this.view(p) },
      { labelKey: 'admin.decision.SUSPEND', run: () => this.decide(p, 'SUSPEND'), hidden: p.status !== 'ACTIVE' && p.status !== 'PAUSED', destructive: true },
      { labelKey: 'admin.decision.REMOVE', run: () => this.decide(p, 'REMOVE'), hidden: p.status === 'ARCHIVED', destructive: true },
      { labelKey: 'admin.decision.REINSTATE', run: () => this.decide(p, 'REINSTATE'), hidden: p.status !== 'SUSPENDED' && p.status !== 'ARCHIVED' },
    ];
  }

  private view(p: PostingSummary): void {
    this.dialogs.open(PostingHistoryDialog, { context: p, contentClass: 'sm:max-w-xl' });
  }

  private decide(p: PostingSummary, decision: ModerationDecision): void {
    const needsReason = decision !== 'REINSTATE';
    openActionDialog(this.dialogs, {
      titleKey: `admin.moderation.dialog.${decision}`,
      descriptionKey: needsReason ? 'admin.moderation.dialog.reasonHint' : undefined,
      confirmKey: `admin.decision.${decision}`,
      successKey: 'admin.moderation.done',
      target: p.title,
      destructive: needsReason,
      reason: needsReason ? 'required' : 'none',
      reasonCodes: needsReason ? MODERATION_REASON_CODES : undefined,
      submit: (v) => this.api.moderate({ jobPostingId: p.jobPostingId, decision, reasonCode: needsReason ? v.reasonCode : undefined, reason: needsReason ? v.reason : undefined }),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((done) => done && this.postings.reload());
  }
}
