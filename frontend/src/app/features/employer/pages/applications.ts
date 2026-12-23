import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { type PaginationState } from '@tanstack/angular-table';

import { openActionDialog } from '../../admin/ui/action-dialog';
import { ErrorState } from '../../admin/ui/error-state';
import { GridColumn, PagedTable } from '../../admin/ui/paged-table';
import { resourceProblem, shortId } from '../../admin/ui/problem';
import { RowMenu, RowMenuItem } from '../../admin/ui/row-menu';
import { StatusBadge } from '../../admin/ui/status-badge';
import { APPLICATION_STATUSES, EMPLOYER_APPLICATION_TARGETS, type EmployerApplication, FINAL_APPLICATION_STATUSES } from '../models';
import { EMPLOYER_API } from '../service/employer-service';

@Component({
  selector: 'adm-employer-applications',
  imports: [PagedTable, StatusBadge, RowMenu, ErrorState, HlmButtonImports, DatePipe, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <header class="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 class="text-2xl font-semibold tracking-tight">{{ 'employer.applications.title' | transloco }}</h1>
          <p class="text-muted-foreground text-sm">{{ 'employer.applications.subtitle' | transloco }}</p>
        </div>
        <div class="flex items-center gap-2">
          <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [attr.aria-label]="'admin.common.status' | transloco" [value]="status()" (change)="setStatus($any($event.target).value)">
            <option value="">{{ 'admin.common.allStatuses' | transloco }}</option>
            @for (s of statuses; track s) {
              <option [value]="s">{{ 'admin.status.' + s | transloco }}</option>
            }
          </select>
          <button type="button" hlmBtn variant="secondary" (click)="applications.reload()">{{ 'admin.common.refresh' | transloco }}</button>
        </div>
      </header>

      @if (applications.error()) {
        <adm-error-state [message]="errorText()" (retry)="applications.reload()" />
      }
      <adm-paged-table
        emptyKey="employer.applications.empty"
        [columns]="columns"
        [rows]="applications.value()?.items ?? []"
        [total]="applications.value()?.totalItems ?? 0"
        [loading]="applications.isLoading()"
        [rowId]="rowId"
        [cell]="cell"
        [(pagination)]="pagination"
      />
      <ng-template #cell let-ctx>
        @let a = ctx.row.original;
        @switch (ctx.column.id) {
          @case ('job') {
            <span class="font-medium">{{ a.jobTitle }}</span>
          }
          @case ('seeker') {
            <span class="text-xs" dir="ltr">{{ short(a.jobSeekerId) }}</span>
          }
          @case ('submitted') {
            {{ a.submittedAt | date: 'medium' }}
          }
          @case ('status') {
            <adm-status-badge [status]="a.status" />
          }
          @case ('actions') {
            <adm-row-menu [items]="menu(a)" />
          }
          @default {}
        }
      </ng-template>
    </div>
  `,
})
export default class EmployerApplications {
  private readonly api = inject(EMPLOYER_API);
  private readonly dialogs = inject(HlmDialogService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly statuses = APPLICATION_STATUSES;
  protected readonly short = shortId;
  protected readonly status = signal('');
  protected readonly pagination = signal<PaginationState>({ pageIndex: 0, pageSize: 10 });
  protected readonly rowId = (a: EmployerApplication) => a.applicationId;

  protected readonly applications = rxResource({
    params: () => ({ page: this.pagination().pageIndex, size: this.pagination().pageSize, status: this.status() }),
    stream: ({ params }) => this.api.applications({ ...params, status: params.status || undefined }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.applications.error()));

  protected readonly columns: GridColumn<EmployerApplication>[] = [
    { id: 'job', labelKey: 'employer.applications.col.job', custom: true },
    { id: 'seeker', labelKey: 'employer.applications.col.seeker', custom: true },
    { id: 'submitted', labelKey: 'employer.applications.col.submitted', custom: true },
    { id: 'status', labelKey: 'admin.common.status', custom: true },
    { id: 'actions', labelKey: 'admin.common.actions', custom: true },
  ];

  protected setStatus(v: string): void {
    this.status.set(v);
    this.pagination.update((p) => ({ ...p, pageIndex: 0 }));
  }

  protected menu(a: EmployerApplication): RowMenuItem[] {
    const final = FINAL_APPLICATION_STATUSES.includes(a.status);
    return EMPLOYER_APPLICATION_TARGETS.map((target) => ({
      labelKey: `employer.applications.act.${target}`,
      run: () => this.change(a, target),
      hidden: final || a.status === target,
      destructive: target === 'REJECTED',
    }));
  }

  private change(a: EmployerApplication, target: string): void {
    openActionDialog(this.dialogs, {
      titleKey: `employer.applications.act.${target}`,
      descriptionKey: 'employer.applications.confirm',
      confirmKey: `employer.applications.act.${target}`,
      successKey: 'employer.applications.done',
      target: a.jobTitle,
      destructive: target === 'REJECTED',
      reason: 'none',
      submit: () => this.api.changeApplicationStatus(a.applicationId, target),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((done) => done && this.applications.reload());
  }
}
