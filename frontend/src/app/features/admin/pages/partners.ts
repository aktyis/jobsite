import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmDialogService } from '@spartan-ng/helm/dialog';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { type PaginationState } from '@tanstack/angular-table';

import type { PartnerSummary } from '../models';
import type { PartnerAction } from '../service/admin-api';
import { ADMIN_API } from '../service/admin-service';
import { openActionDialog } from '../ui/action-dialog';
import { ErrorState } from '../ui/error-state';
import { GridColumn, PagedTable } from '../ui/paged-table';
import { problemDetail, resourceProblem } from '../ui/problem';
import { RowMenu, RowMenuItem } from '../ui/row-menu';
import { StatusBadge } from '../ui/status-badge';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

@Component({
  selector: 'adm-admin-partners',
  imports: [PagedTable, StatusBadge, RowMenu, ErrorState, HlmButtonImports, HlmCardImports, HlmInputImports, HlmSkeletonImports, DatePipe, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-6">
      <header class="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 class="text-2xl font-semibold tracking-tight">{{ 'admin.partners.title' | transloco }}</h1>
          <p class="text-muted-foreground text-sm">{{ 'admin.partners.subtitle' | transloco }}</p>
        </div>
        <span class="text-muted-foreground text-sm">{{ 'admin.partners.onboarded' | transloco: { count: onboarded.value()?.totalItems ?? 0 } }}</span>
      </header>

      @if (partners.error()) {
        <adm-error-state [message]="errorText()" (retry)="partners.reload()" />
      }
      <adm-paged-table
        emptyKey="admin.partners.empty"
        [columns]="columns"
        [rows]="partners.value()?.items ?? []"
        [total]="partners.value()?.totalItems ?? 0"
        [loading]="partners.isLoading()"
        [rowId]="rowId"
        [cell]="cell"
        [(pagination)]="pagination"
      />
      <ng-template #cell let-ctx>
        @let r = ctx.row.original;
        @switch (ctx.column.id) {
          @case ('name') {
            <div class="flex flex-col">
              <span class="font-medium">{{ r.organizationName }}</span>
              @if (r.website) {
                <span class="text-muted-foreground text-xs" dir="ltr">{{ r.website }}</span>
              }
            </div>
          }
          @case ('status') {
            <adm-status-badge [status]="r.status" />
          }
          @case ('recommended') {
            {{ (r.molRecommended ? 'admin.common.yes' : 'admin.common.no') | transloco }}
          }
          @case ('mapping') {
            {{ r.activeMappingVersion ? 'v' + r.activeMappingVersion : '—' }}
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

      <section hlmCard>
        <div hlmCardHeader>
          <h2 hlmCardTitle>{{ 'admin.partners.runs.title' | transloco }}</h2>
          <p hlmCardDescription>{{ 'admin.partners.runs.hint' | transloco }}</p>
        </div>
        <div hlmCardContent class="flex flex-col gap-4">
          <form class="flex flex-wrap items-end gap-3" (submit)="$event.preventDefault(); lookup()">
            <label class="flex flex-col gap-1 text-xs font-medium">
              {{ 'admin.partners.runs.partner' | transloco }}
              <select class="border-input bg-background h-9 min-w-56 rounded-md border px-2 text-sm" [value]="runPartner()" (change)="runPartner.set($any($event.target).value)">
                <option value="">{{ 'admin.common.choose' | transloco }}</option>
                @for (p of partners.value()?.items ?? []; track p.partnerId) {
                  <option [value]="p.partnerId">{{ p.organizationName }}</option>
                }
              </select>
            </label>
            <label class="flex flex-col gap-1 text-xs font-medium">
              {{ 'admin.partners.runs.runId' | transloco }}
              <input hlmInput dir="ltr" class="min-w-72" [value]="runIdDraft()" (input)="runIdDraft.set($any($event.target).value)" />
            </label>
            <button type="submit" hlmBtn [disabled]="!runPartner() || !validRunId()">{{ 'admin.partners.runs.lookup' | transloco }}</button>
          </form>
          @if (runIdDraft() && !validRunId()) {
            <p class="text-destructive text-sm" role="alert">{{ 'admin.partners.runs.badId' | transloco }}</p>
          }
          @if (run.isLoading()) {
            <div hlmSkeleton class="h-24 w-full"></div>
          } @else if (run.error()) {
            <adm-error-state [message]="runError()" [retryable]="false" />
          } @else if (run.value(); as r) {
            <div class="grid grid-cols-2 gap-3 sm:grid-cols-5" data-testid="import-run">
              <div><p class="text-muted-foreground text-xs">{{ 'admin.common.status' | transloco }}</p><adm-status-badge [status]="r.status" /></div>
              <div><p class="text-muted-foreground text-xs">{{ 'admin.partners.runs.total' | transloco }}</p><p class="font-semibold">{{ r.totalRows }}</p></div>
              <div><p class="text-muted-foreground text-xs">{{ 'admin.partners.runs.accepted' | transloco }}</p><p class="font-semibold">{{ r.accepted }}</p></div>
              <div><p class="text-muted-foreground text-xs">{{ 'admin.partners.runs.rejected' | transloco }}</p><p class="font-semibold">{{ r.rejected }}</p></div>
              <div><p class="text-muted-foreground text-xs">{{ 'admin.partners.runs.unchanged' | transloco }}</p><p class="font-semibold">{{ r.unchanged }}</p></div>
            </div>
            @if (r.rowErrors.length) {
              <ul class="flex flex-col gap-1 text-sm">
                @for (e of r.rowErrors; track $index) {
                  <li class="text-destructive">#{{ e.row }} · {{ e.code }} — {{ e.message }}</li>
                }
              </ul>
            }
          }
        </div>
      </section>
    </div>
  `,
})
export default class AdminPartners {
  private readonly api = inject(ADMIN_API);
  private readonly dialogs = inject(HlmDialogService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly pagination = signal<PaginationState>({ pageIndex: 0, pageSize: 10 });
  protected readonly rowId = (p: PartnerSummary) => p.partnerId;
  protected readonly runPartner = signal('');
  protected readonly runIdDraft = signal('');
  private readonly runQuery = signal<{ partnerId: string; runId: string } | undefined>(undefined);

  protected readonly partners = rxResource({
    params: () => ({ page: this.pagination().pageIndex, size: this.pagination().pageSize }),
    stream: ({ params }) => this.api.partners(params),
  });
  protected readonly onboarded = rxResource({ stream: () => this.api.onboardedPartners({ page: 0, size: 1 }) });
  protected readonly errorText = computed(() => resourceProblem(this.partners.error()));

  protected readonly run = rxResource({
    params: () => this.runQuery(),
    stream: ({ params }) => this.api.importRun(params.partnerId, params.runId),
  });
  protected readonly runError = computed(() => problemDetail((this.run.error() as { cause?: unknown } | undefined)?.cause ?? this.run.error()));
  protected readonly validRunId = computed(() => UUID.test(this.runIdDraft().trim()));

  protected readonly columns: GridColumn<PartnerSummary>[] = [
    { id: 'name', labelKey: 'admin.partners.col.name', custom: true },
    { id: 'status', labelKey: 'admin.common.status', custom: true },
    { id: 'recommended', labelKey: 'admin.partners.col.recommended', custom: true },
    { id: 'mapping', labelKey: 'admin.partners.col.mapping', custom: true },
    { id: 'registered', labelKey: 'admin.partners.col.registered', custom: true },
    { id: 'actions', labelKey: 'admin.common.actions', custom: true },
  ];

  protected lookup(): void {
    if (this.runPartner() && this.validRunId()) this.runQuery.set({ partnerId: this.runPartner(), runId: this.runIdDraft().trim() });
  }

  protected menu(p: PartnerSummary): RowMenuItem[] {
    return [
      { labelKey: 'admin.partners.act.approval', run: () => this.act(p, 'approval'), hidden: p.status !== 'PENDING_APPROVAL' },
      { labelKey: 'admin.partners.act.suspension', run: () => this.act(p, 'suspension'), hidden: p.status !== 'ACTIVE', destructive: true },
      { labelKey: 'admin.partners.act.reinstatement', run: () => this.act(p, 'reinstatement'), hidden: p.status !== 'SUSPENDED' },
      { labelKey: p.molRecommended ? 'admin.partners.act.unrecommend' : 'admin.partners.act.recommend', run: () => this.recommend(p), hidden: p.status !== 'ACTIVE' },
    ];
  }

  private act(p: PartnerSummary, action: PartnerAction): void {
    const needsReason = action === 'suspension';
    openActionDialog(this.dialogs, {
      titleKey: `admin.partners.act.${action}`,
      descriptionKey: `admin.partners.actDesc.${action}`,
      confirmKey: `admin.partners.act.${action}`,
      successKey: 'admin.partners.done',
      target: p.organizationName,
      destructive: needsReason,
      reason: needsReason ? 'required' : 'none',
      submit: (v) => this.api.partnerAction(p.partnerId, action, needsReason ? v.reason : undefined),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((done) => done && this.partners.reload());
  }

  private recommend(p: PartnerSummary): void {
    const next = !p.molRecommended;
    openActionDialog(this.dialogs, {
      titleKey: next ? 'admin.partners.act.recommend' : 'admin.partners.act.unrecommend',
      confirmKey: next ? 'admin.partners.act.recommend' : 'admin.partners.act.unrecommend',
      successKey: 'admin.partners.done',
      target: p.organizationName,
      reason: 'none',
      submit: () => this.api.partnerRecommend(p.partnerId, next),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((done) => done && this.partners.reload());
  }
}
