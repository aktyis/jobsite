import { Component, computed, input } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';

type Variant = 'default' | 'secondary' | 'destructive' | 'outline';

const VARIANTS: Record<string, Variant> = {
  SUBMITTED: 'secondary',
  IN_REVIEW: 'outline',
  VIEWED: 'outline',
  CLOSED: 'outline',
  SHORTLISTED: 'default',
  INTERVIEW: 'default',
  HIRED: 'default',
  REJECTED: 'destructive',
  WITHDRAWN: 'outline',
};

@Component({
  selector: 'adm-application-status-badge',
  imports: [HlmBadgeImports, TranslocoDirective],
  template: `<span *transloco="let t; prefix: 'seeker.applications.status'" hlmBadge [variant]="variant()">{{
    label(t)
  }}</span>`,
})
export class ApplicationStatusBadge {
  public readonly status = input.required<string>();
  protected readonly variant = computed<Variant>(() => VARIANTS[this.status()] ?? 'secondary');

  /** Known statuses are translated; unknown ones from the API are shown as-is. */
  protected label(t: (key: string) => string): string {
    const key = this.status();
    const translated = t(key);
    return translated === key || translated.endsWith(`.${key}`) ? key : translated;
  }
}
