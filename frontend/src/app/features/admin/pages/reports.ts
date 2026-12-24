import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideDownload } from '@ng-icons/lucide';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { HlmTableImports } from '@spartan-ng/helm/table';

import { REPORT_TYPES, type ReportType } from '../models';
import { ADMIN_API } from '../service/admin-service';
import { BarChart, BarDatum } from '../ui/bar-chart';
import { downloadBlob } from '../ui/download';
import { ErrorState } from '../ui/error-state';
import { endOfDayIso, humanize, isoDateDaysAgo, problemDetail, resourceProblem, startOfDayIso } from '../ui/problem';

@Component({
  selector: 'adm-admin-reports',
  imports: [HlmButtonImports, HlmCardImports, HlmInputImports, HlmSkeletonImports, HlmTableImports, BarChart, ErrorState, NgIcon, TranslocoPipe],
  providers: [provideIcons({ lucideDownload })],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <header class="flex flex-col gap-1">
        <h1 class="text-2xl font-semibold tracking-tight">{{ 'admin.reports.title' | transloco }}</h1>
        <p class="text-muted-foreground text-sm">{{ 'admin.reports.subtitle' | transloco }}</p>
      </header>

      <form class="flex flex-wrap items-end gap-3" (submit)="$event.preventDefault()">
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.reports.type' | transloco }}
          <select class="border-input bg-background h-9 min-w-56 rounded-md border px-2 text-sm" [value]="type()" (change)="type.set($any($event.target).value)">
            @for (t of types; track t) {
              <option [value]="t" [selected]="t === type()">{{ 'admin.reportType.' + t | transloco }}</option>
            }
          </select>
        </label>
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.common.from' | transloco }}
          <input hlmInput type="date" [value]="from()" [max]="to()" (input)="from.set($any($event.target).value)" />
        </label>
        <label class="flex flex-col gap-1 text-xs font-medium">
          {{ 'admin.common.to' | transloco }}
          <input hlmInput type="date" [value]="to()" [min]="from()" (input)="to.set($any($event.target).value)" />
        </label>
        <button type="button" hlmBtn variant="outline" [disabled]="!rangeOk() || exporting()" (click)="exportCsv()">
          <ng-icon name="lucideDownload" />
          {{ 'admin.reports.exportCsv' | transloco }}
        </button>
      </form>

      @if (!rangeOk()) {
        <p role="alert" class="text-destructive text-sm">{{ 'admin.reports.badRange' | transloco }}</p>
      } @else if (report.error()) {
        <adm-error-state [message]="errorText()" (retry)="report.reload()" />
      } @else if (report.isLoading()) {
        <div hlmSkeleton class="h-64 w-full"></div>
      } @else if (report.value(); as t) {
        @if (chart().length) {
          <section hlmCard>
            <div hlmCardHeader>
              <h2 hlmCardTitle>{{ 'admin.reportType.' + type() | transloco }}</h2>
            </div>
            <div hlmCardContent>
              <adm-bar-chart [data]="chart()" [seriesName]="seriesName()" />
            </div>
          </section>
        }
        <div class="overflow-x-auto rounded-lg border">
          <table hlmTable>
            <thead hlmTHead>
              <tr hlmTr>
                @for (c of t.columns; track c) {
                  <th hlmTh>{{ label(c) }}</th>
                }
              </tr>
            </thead>
            <tbody hlmTBody>
              @for (r of t.rows; track $index) {
                <tr hlmTr>
                  @for (c of r; track $index) {
                    <td hlmTd>{{ c }}</td>
                  }
                </tr>
              } @empty {
                <tr hlmTr>
                  <td hlmTd class="text-muted-foreground text-center" [attr.colspan]="t.columns.length">{{ 'admin.reports.empty' | transloco }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </div>
  `,
})
export default class AdminReports {
  private readonly api = inject(ADMIN_API);
  private readonly transloco = inject(TranslocoService);

  protected readonly types = REPORT_TYPES;
  protected readonly type = signal<ReportType>('REGISTRATIONS');
  protected readonly from = signal(isoDateDaysAgo(180));
  protected readonly to = signal(isoDateDaysAgo(0));
  protected readonly exporting = signal(false);
  protected readonly label = humanize;

  protected readonly rangeOk = computed(() => !!this.from() && !!this.to() && this.from() <= this.to());

  protected readonly report = rxResource({
    params: () => (this.rangeOk() ? { type: this.type(), from: startOfDayIso(this.from()), to: endOfDayIso(this.to()) } : undefined),
    stream: ({ params }) => this.api.report(params.type, { from: params.from, to: params.to }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.report.error()));

  /** Charts the first numeric column against the first column when the table is a simple label/value table. */
  protected readonly chart = computed<BarDatum[]>(() => {
    const t = this.report.value();
    if (!t || t.columns.length < 2 || !t.rows.length) return [];
    const numeric = t.columns.findIndex((_, i) => i > 0 && t.rows.every((r) => r[i] !== '' && !Number.isNaN(Number(r[i]))));
    return numeric < 1 ? [] : t.rows.map((r) => ({ label: r[0], value: Number(r[numeric]) }));
  });
  protected readonly seriesName = computed(() => this.label(this.report.value()?.columns[1] ?? ''));

  protected exportCsv(): void {
    this.exporting.set(true);
    this.api.reportCsv(this.type(), { from: startOfDayIso(this.from()), to: endOfDayIso(this.to()) }).subscribe({
      next: (blob) => {
        this.exporting.set(false);
        downloadBlob(blob, `${this.type()}-${this.from()}-${this.to()}.csv`);
      },
      error: (err: unknown) => {
        this.exporting.set(false);
        toast.error(problemDetail(err) || this.transloco.translate('admin.common.errorTitle'));
      },
    });
  }
}
