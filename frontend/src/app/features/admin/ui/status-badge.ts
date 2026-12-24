import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';

const GOOD = new Set(['ACTIVE', 'VERIFIED', 'ACCEPTED', 'DONE', 'COMPLETED', 'APPROVED', 'HIRED', 'SHORTLISTED']);
const BAD = new Set(['BANNED', 'SUSPENDED', 'REJECTED', 'GAVE_UP', 'FAILED', 'REMOVED', 'DEACTIVATED_BY_ADMIN', 'DEACTIVATED', 'REVOKED', 'WITHDRAWN']);
const WARN = new Set(['PENDING', 'PENDING_REVIEW', 'PENDING_APPROVAL', 'PARTIAL', 'OPEN', 'CONTACTED', 'PAUSED', 'DRAFT', 'SUBMITTED', 'VIEWED', 'EXPIRED']);

/** Status chip: colour from the status family, label from `admin.status.<STATUS>` (falls back to the raw value). */
@Component({
  selector: 'adm-status-badge',
  imports: [HlmBadgeImports, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <hlm-badge [variant]="variant()" [class]="extra()">{{ label() | transloco }}</hlm-badge>
  `,
})
export class StatusBadge {
  public readonly status = input.required<string | null | undefined>();

  protected readonly label = computed(() => (this.status() ? `admin.status.${this.status()}` : 'admin.status.UNKNOWN'));
  protected readonly variant = computed<'default' | 'secondary' | 'destructive' | 'outline'>(() => {
    const s = this.status() ?? '';
    if (BAD.has(s)) return 'destructive';
    if (GOOD.has(s)) return 'secondary';
    return 'outline';
  });
  protected readonly extra = computed(() => {
    const s = this.status() ?? '';
    if (GOOD.has(s)) return 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-400';
    if (WARN.has(s)) return 'bg-amber-500/15 text-amber-700 dark:text-amber-400 border-transparent';
    return '';
  });
}
