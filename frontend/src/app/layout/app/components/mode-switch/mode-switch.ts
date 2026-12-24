import { Component, inject } from '@angular/core';
import { ModeService } from '@core/config/mode-service';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';

/** "Data: Mock | Live API" runtime toggle (plus the synthetic public jobs fallback). Switching reloads the page. */
@Component({
  selector: 'adm-mode-switch',
  imports: [HlmButtonImports, TranslocoDirective],
  template: `
    <div *transloco="let t; prefix: 'nav.dataMode'" class="flex flex-wrap items-center gap-2" role="group" [attr.aria-label]="t('label')">
      <span class="text-muted-foreground text-xs">{{ t('label') }}:</span>
      <div class="inline-flex rounded-md border p-0.5">
        <button
          type="button"
          hlmBtn
          size="sm"
          class="h-7 px-2 text-xs"
          [variant]="mode.isReal ? 'ghost' : 'default'"
          [attr.aria-pressed]="!mode.isReal"
          (click)="mode.setMode('mock')"
        >
          {{ t('mock') }}
        </button>
        <button
          type="button"
          hlmBtn
          size="sm"
          class="h-7 px-2 text-xs"
          [variant]="mode.isReal ? 'default' : 'ghost'"
          [attr.aria-pressed]="mode.isReal"
          (click)="mode.setMode('real')"
        >
          {{ t('real') }}
        </button>
      </div>
      <button
        type="button"
        hlmBtn
        variant="ghost"
        size="sm"
        class="h-7 px-2 text-xs"
        [attr.aria-pressed]="mode.syntheticJobs"
        (click)="mode.setSyntheticJobs(!mode.syntheticJobs)"
      >
        {{ t('syntheticJobs') }}: {{ mode.syntheticJobs ? t('on') : t('off') }}
      </button>
    </div>
  `,
})
export class ModeSwitch {
  protected readonly mode = inject(ModeService);
}
