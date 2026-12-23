import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { DirectionalityService } from '@core/config/directionality-service';
import { HLM_CHART_THEME, HlmChartImports, hlmChartTooltip } from '@spartan-ng/helm/chart';
import { barY, ChartPoint, ChartTooltipContent, defineChart } from '@tanstack/charts';
import { scaleBand } from '@tanstack/charts/scales/band';
import { scaleLinear } from '@tanstack/charts/scales/linear';

export interface BarDatum {
  label: string;
  value: number;
}

/** Simple vertical bar chart (same TanStack chart setup as the template dashboards, RTL aware). */
@Component({
  selector: 'adm-bar-chart',
  imports: [HlmChartImports],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<tanstack-chart hlmChart [options]="options()" />`,
})
export class BarChart {
  private readonly dir = inject(DirectionalityService);

  public readonly data = input.required<readonly BarDatum[]>();
  public readonly seriesName = input('');
  public readonly height = input(220);

  protected readonly options = computed(() => {
    let rows = [...this.data()];
    if (this.dir.isRtl()) rows = rows.reverse();
    const name = this.seriesName();
    return {
      definition: defineChart(
        {
          marks: [barY(rows, { id: 'bars', x: 'label', y: 'value', radius: 4, fill: 'var(--chart-2)' })],
          scales: {
            x: { scale: () => scaleBand<string>().paddingInner(0.4).paddingOuter(0.2), axis: { line: false, ticks: { size: 0, padding: 10 } } },
            y: { scale: scaleLinear, nice: true, grid: true, axis: false },
          },
          theme: HLM_CHART_THEME,
        },
        {
          focus: 'group-x',
          tooltip: hlmChartTooltip({
            content: (points: readonly ChartPoint<BarDatum, string, number>[]): ChartTooltipContent => ({
              title: points[0]?.datum.label ?? '',
              rows: points.map((p) => ({ label: name, value: String(p.datum.value) })),
            }),
          }),
        },
      ),
      ariaLabel: name,
      ariaDescription: name,
      height: this.height(),
    };
  });
}
