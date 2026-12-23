import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';

import type { AdminStep } from '../models';
import { StatusBadge } from './status-badge';

/** Per-step outcome of a composite admin action: each member step is independent, so some can be rejected. */
@Component({
  selector: 'adm-steps',
  imports: [StatusBadge, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ul class="flex flex-col gap-2" data-testid="steps">
      @for (s of steps(); track $index) {
        <li class="flex items-center justify-between gap-3 rounded-md border p-2 text-sm">
          <div class="min-w-0">
            <p class="truncate font-medium">{{ s.action }}</p>
            <p class="text-muted-foreground truncate text-xs" dir="ltr">{{ s.targetId }}</p>
            @if (s.ownerErrorCode) {
              <p class="text-destructive text-xs">{{ 'admin.common.errorCode' | transloco }}: {{ s.ownerErrorCode }}</p>
            }
          </div>
          <adm-status-badge [status]="s.outcome" />
        </li>
      }
    </ul>
  `,
})
export class AdminSteps {
  public readonly steps = input.required<readonly AdminStep[]>();
}
