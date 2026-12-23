import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { type PaginationState } from '@tanstack/angular-table';

import { openActionDialog } from '../../admin/ui/action-dialog';
import { ErrorState } from '../../admin/ui/error-state';
import { GridColumn, PagedTable } from '../../admin/ui/paged-table';
import { resourceProblem } from '../../admin/ui/problem';
import { RowMenu, RowMenuItem } from '../../admin/ui/row-menu';
import { StatusBadge } from '../../admin/ui/status-badge';
import { POSTING_STATUSES, type PostingAction, type PostingListItem } from '../models';
import { EMPLOYER_API } from '../service/employer-service';

@Component({
  selector: 'adm-employer-postings',
  imports: [PagedTable, StatusBadge, RowMenu, ErrorState, HlmButtonImports, RouterLink, DatePipe, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <header class="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 class="text-2xl font-semibold tracking-tight">{{ 'employer.postings.title' | transloco }}</h1>
          <p class="text-muted-foreground text-sm">{{ 'employer.postings.subtitle' | transloco }}</p>
        </div>
        <div class="flex items-center gap-2">
          <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [attr.aria-label]="'admin.common.status' | transloco" [value]="status()" (change)="setStatus($any($event.target).value)">
            <option value="">{{ 'admin.common.allStatuses' | transloco }}</option>
            @for (s of statuses; track s) {
              <option [value]="s">{{ 'admin.status.' + s | transloco }}</option>
            }
          </select>
          <a hlmBtn routerLink="/employer/postings/new">{{ 'employer.postings.new' | transloco }}</a>
        </div>
      </header>

      @if (postings.error()) {
        <adm-error-state [message]="errorText()" (retry)="postings.reload()" />
      }
      <adm-paged-table
        emptyKey="employer.postings.empty"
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
            <a class="font-medium hover:underline" [routerLink]="['/employer/postings', p.id, 'edit']">{{ p.title }}</a>
            @if (p.hasFlaggedCodes) {
              <span class="text-destructive ms-2 text-xs">{{ 'employer.postings.flagged' | transloco }}</span>
            }
          }
          @case ('status') {
            <adm-status-badge [status]="p.status" />
          }
          @case ('deadline') {
            {{ p.deadline ? (p.deadline | date: 'mediumDate') : '—' }}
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
export default class EmployerPostings {
  private readonly api = inject(EMPLOYER_API);
  private readonly dialogs = inject(HlmDialogService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly statuses = POSTING_STATUSES;
  protected readonly status = signal('');
  protected readonly pagination = signal<PaginationState>({ pageIndex: 0, pageSize: 10 });
  protected readonly rowId = (p: PostingListItem) => p.id;

  protected readonly postings = rxResource({
    params: () => ({ page: this.pagination().pageIndex, size: this.pagination().pageSize, status: this.status() }),
    stream: ({ params }) => this.api.postings({ page: params.page, size: params.size, status: params.status ? [params.status] : undefined }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.postings.error()));

  protected readonly columns: GridColumn<PostingListItem>[] = [
    { id: 'title', labelKey: 'employer.postings.col.title', custom: true },
    { id: 'status', labelKey: 'admin.common.status', custom: true },
    { id: 'deadline', labelKey: 'employer.postings.col.deadline', custom: true },
    { id: 'published', labelKey: 'employer.postings.col.published', custom: true },
    { id: 'actions', labelKey: 'admin.common.actions', custom: true },
  ];

  protected setStatus(v: string): void {
    this.status.set(v);
    this.pagination.update((p) => ({ ...p, pageIndex: 0 }));
  }

  protected menu(p: PostingListItem): RowMenuItem[] {
    const editable = p.status !== 'ARCHIVED' && p.status !== 'SUSPENDED';
    return [
      { labelKey: 'employer.postings.act.edit', run: () => void this.router.navigate(['/employer/postings', p.id, 'edit']), hidden: !editable },
      { labelKey: 'employer.postings.act.publish', run: () => this.act(p, 'publish'), hidden: p.status !== 'DRAFT' },
      { labelKey: 'employer.postings.act.pause', run: () => this.act(p, 'pause'), hidden: p.status !== 'ACTIVE' },
      { labelKey: 'employer.postings.act.resume', run: () => this.act(p, 'resume'), hidden: p.status !== 'PAUSED' },
      { labelKey: 'employer.postings.act.archive', run: () => this.act(p, 'archive'), hidden: !['DRAFT', 'ACTIVE', 'PAUSED', 'EXPIRED'].includes(p.status), destructive: true },
    ];
  }

  private act(p: PostingListItem, action: PostingAction): void {
    openActionDialog(this.dialogs, {
      titleKey: `employer.postings.act.${action}`,
      descriptionKey: `employer.postings.actDesc.${action}`,
      confirmKey: `employer.postings.act.${action}`,
      successKey: 'employer.postings.done',
      target: p.title,
      destructive: action === 'archive',
      reason: 'none',
      submit: () => this.api.postingAction(p.id, action),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((done) => done && this.postings.reload());
  }
}
