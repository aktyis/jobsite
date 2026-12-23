import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { BrnDialogRef, injectBrnDialogContext } from '@spartan-ng/brain/dialog';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDialogImports } from '@spartan-ng/helm/dialog';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';

import type { PostingSummary } from '../models';
import { ADMIN_API } from '../service/admin-service';
import { ErrorState } from '../ui/error-state';
import { resourceProblem } from '../ui/problem';
import { StatusBadge } from '../ui/status-badge';

/** Status history and moderation cases of one posting. */
@Component({
  selector: 'adm-posting-history-dialog',
  imports: [HlmDialogImports, HlmButtonImports, HlmSkeletonImports, StatusBadge, ErrorState, DatePipe, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'flex flex-col gap-4' },
  template: `
    <hlm-dialog-header>
      <h3 hlmDialogTitle>{{ 'admin.moderation.historyTitle' | transloco }}</h3>
      <p hlmDialogDescription>{{ posting.title }}</p>
    </hlm-dialog-header>

    @if (history.error()) {
      <adm-error-state [message]="errorText()" (retry)="history.reload()" />
    } @else if (history.isLoading()) {
      <div hlmSkeleton class="h-32 w-full"></div>
    } @else if (history.value(); as h) {
      <div class="max-h-[60vh] overflow-y-auto">
        <h4 class="mb-2 text-sm font-semibold">{{ 'admin.moderation.statusHistory' | transloco }}</h4>
        <ol class="mb-4 flex flex-col gap-2">
          @for (c of h.statusHistory; track c.sequence) {
            <li class="flex flex-wrap items-center gap-2 text-sm">
              @if (c.fromStatus) {
                <adm-status-badge [status]="c.fromStatus" />
                <span aria-hidden="true">→</span>
              }
              <adm-status-badge [status]="c.toStatus" />
              <span class="text-muted-foreground text-xs">{{ c.at | date: 'medium' }} · {{ c.actorType }}</span>
            </li>
          }
        </ol>
        <h4 class="mb-2 text-sm font-semibold">{{ 'admin.moderation.cases' | transloco }}</h4>
        @for (c of h.cases; track c.id) {
          <div class="mb-2 rounded-md border p-2 text-sm">
            <div class="flex items-center justify-between gap-2">
              <span class="font-medium">{{ 'admin.decision.' + c.decision | transloco }}</span>
              <adm-status-badge [status]="c.outcome" />
            </div>
            @if (c.reasonCode) {
              <p class="text-muted-foreground text-xs">{{ 'admin.reasonCode.' + c.reasonCode | transloco }}</p>
            }
            @if (c.reason) {
              <p class="mt-1">{{ c.reason }}</p>
            }
            <p class="text-muted-foreground mt-1 text-xs">{{ c.decidedAt | date: 'medium' }}</p>
          </div>
        } @empty {
          <p class="text-muted-foreground text-sm">{{ 'admin.moderation.noCases' | transloco }}</p>
        }
      </div>
    }
    <hlm-dialog-footer>
      <button type="button" hlmBtn variant="outline" (click)="ref.close()">{{ 'admin.common.close' | transloco }}</button>
    </hlm-dialog-footer>
  `,
})
export class PostingHistoryDialog {
  protected readonly ref = inject(BrnDialogRef);
  private readonly api = inject(ADMIN_API);
  protected readonly posting = injectBrnDialogContext<PostingSummary>();

  protected readonly history = rxResource({ stream: () => this.api.postingHistory(this.posting.jobPostingId) });
  protected readonly errorText = computed(() => resourceProblem(this.history.error()));
}
