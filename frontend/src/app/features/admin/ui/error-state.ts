import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCircleAlert } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';

/** Inline error box showing the problem `detail`, with an optional retry. */
@Component({
  selector: 'adm-error-state',
  imports: [HlmButtonImports, NgIcon, TranslocoPipe],
  providers: [provideIcons({ lucideCircleAlert })],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div role="alert" class="border-destructive/40 bg-destructive/5 text-destructive flex items-center gap-3 rounded-lg border p-4 text-sm">
      <ng-icon name="lucideCircleAlert" class="size-5 shrink-0" />
      <div class="flex-1">
        <p class="font-medium">{{ 'admin.common.errorTitle' | transloco }}</p>
        <p class="text-muted-foreground">{{ message() }}</p>
      </div>
      @if (retryable()) {
        <button type="button" hlmBtn variant="outline" size="sm" (click)="retry.emit()">{{ 'admin.common.retry' | transloco }}</button>
      }
    </div>
  `,
})
export class ErrorState {
  public readonly message = input.required<string>();
  public readonly retryable = input(true);
  public readonly retry = output();
}
