import { ChangeDetectionStrategy, Component, computed, inject, Injector, input, model, runInInjectionContext, TemplateRef, untracked } from '@angular/core';
import { translateSignal, TranslocoPipe } from '@jsverse/transloco';
import { DataTable } from '@shared/datatable/table/data-table';
import { DataTableFeatures } from '@shared/datatable/table/table-features';
import { HlmEmptyImports } from '@spartan-ng/helm/empty';
import { type CellContext, ColumnDef, createColumnHelper, PaginationState } from '@tanstack/angular-table';

export interface GridColumn<T> {
  id: string;
  /** i18n key of the header. */
  labelKey: string;
  /** Plain text cell. */
  text?: (row: T) => string;
  /** Rendered by the `cell` template (`let-ctx`, switch on `ctx.column.id`, row in `ctx.row.original`). */
  custom?: boolean;
}

/**
 * Server-paged table: a thin wrapper over the template's shared `adm-data-table` in server mode. The API pages
 * results (page/size query params) and offers no sort params, so sorting is switched off.
 */
@Component({
  selector: 'adm-paged-table',
  imports: [DataTable, TranslocoPipe, HlmEmptyImports],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <adm-data-table
      mode="server"
      [columns]="tableColumns()"
      [data]="rows()"
      [totalElements]="total()"
      [isLoading]="loading()"
      [getRowId]="rowId()"
      [pageSizeOptions]="[10, 20, 50]"
      [(pagination)]="pagination"
    />
    @if (!loading() && rows().length === 0) {
      <p class="text-muted-foreground py-2 text-center text-sm" data-testid="empty">{{ emptyKey() | transloco }}</p>
    }
  `,
})
export class PagedTable<T extends object> {
  private readonly injector = inject(Injector);

  public readonly columns = input.required<readonly GridColumn<T>[]>();
  public readonly rows = input.required<T[]>();
  public readonly total = input(0);
  public readonly loading = input(false);
  public readonly emptyKey = input('admin.common.empty');
  public readonly rowId = input<(row: T, index: number) => string>((_row, i) => String(i));
  public readonly cell = input<TemplateRef<CellContext<DataTableFeatures, T, unknown>>>();
  public readonly pagination = model<PaginationState>({ pageIndex: 0, pageSize: 10 });

  private readonly headers = new Map<string, () => string>();

  /** One translated-header signal per label key (translateSignal subscribes, so never create it twice). */
  private header(key: string): () => string {
    let h = this.headers.get(key);
    if (!h) {
      h = translateSignal(key) as () => string;
      this.headers.set(key, h);
    }
    return h;
  }

  private readonly helper = createColumnHelper<DataTableFeatures, T>();

  protected readonly tableColumns = computed<ColumnDef<DataTableFeatures, T>[]>(() => {
    const cols = this.columns();
    return untracked(() =>
      runInInjectionContext(this.injector, () =>
        cols.map((c) =>
          this.helper.display({
            id: c.id,
            header: this.header(c.labelKey),
            enableSorting: false,
            enableHiding: false,
            cell: c.custom ? () => this.cell() : (ctx) => (c.text ? c.text(ctx.row.original) : ''),
          }),
        ),
      ),
    ) as unknown as ColumnDef<DataTableFeatures, T>[];
  });
}
