import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { BrnDialogRef, injectBrnDialogContext } from '@spartan-ng/brain/dialog';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDialogImports, HlmDialogService } from '@spartan-ng/helm/dialog';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSpinnerImports } from '@spartan-ng/helm/spinner';
import { HlmTextareaImports } from '@spartan-ng/helm/textarea';
import { map, Observable } from 'rxjs';

import { type AdminActionResult, type AdminStep, REASON_MAX, REASON_MIN } from '../models';
import { AdminSteps } from './admin-steps';
import { problemDetail } from './problem';

export interface ActionDialogValue {
  reason: string;
  reasonCode: string;
}

export interface ActionDialogData {
  titleKey: string;
  descriptionKey?: string;
  confirmKey: string;
  successKey: string;
  /** Shown under the title: who or what the action targets. */
  target?: string;
  destructive?: boolean;
  /** none: plain confirmation; required: a reason (min/max enforced); optional: free text. */
  reason: 'none' | 'required' | 'optional';
  reasonLabelKey?: string;
  /** When given a reason code must be chosen (labels: `admin.reasonCode.<CODE>`). */
  reasonCodes?: readonly string[];
  submit: (value: ActionDialogValue) => Observable<unknown>;
}

function stepsOf(result: unknown): AdminStep[] {
  const steps = (result as Partial<AdminActionResult> | null)?.steps;
  return Array.isArray(steps) ? steps : [];
}

/**
 * Confirmation dialog with a reason form. Runs the action itself so an RFC 7807 `detail` can be shown inline and the
 * composite per-step outcome can be displayed before closing. Closes with `true` when the action was accepted.
 */
@Component({
  selector: 'adm-action-dialog',
  imports: [HlmDialogImports, HlmButtonImports, HlmTextareaImports, HlmInputImports, HlmSpinnerImports, AdminSteps, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'flex flex-col gap-4' },
  template: `
    <hlm-dialog-header>
      <h3 hlmDialogTitle>{{ data.titleKey | transloco }}</h3>
      @if (data.descriptionKey) {
        <p hlmDialogDescription>{{ data.descriptionKey | transloco }}</p>
      }
      @if (data.target) {
        <p class="text-sm font-medium break-words">{{ data.target }}</p>
      }
    </hlm-dialog-header>

    @if (result(); as r) {
      <div class="flex flex-col gap-2" data-testid="action-result">
        <p class="text-sm font-medium">{{ 'admin.common.stepsTitle' | transloco }}</p>
        <adm-steps [steps]="r" />
      </div>
      <hlm-dialog-footer>
        <button type="button" hlmBtn (click)="finish()">{{ 'admin.common.done' | transloco }}</button>
      </hlm-dialog-footer>
    } @else {
      <form class="flex flex-col gap-4" (submit)="$event.preventDefault(); confirm()">
        @if (data.reasonCodes) {
          <div class="flex flex-col gap-1.5">
            <label class="text-sm font-medium" for="reason-code">{{ 'admin.common.reasonCode' | transloco }}</label>
            <select id="reason-code" class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="code()" (change)="code.set($any($event.target).value)">
              <option value="">{{ 'admin.common.choose' | transloco }}</option>
              @for (c of data.reasonCodes; track c) {
                <option [value]="c">{{ 'admin.reasonCode.' + c | transloco }}</option>
              }
            </select>
          </div>
        }
        @if (data.reason !== 'none') {
          <div class="flex flex-col gap-1.5">
            <label class="text-sm font-medium" for="reason">{{ (data.reasonLabelKey ?? 'admin.common.reason') | transloco }}</label>
            <textarea id="reason" hlmTextarea rows="4" [attr.maxlength]="max" [value]="reason()" (input)="reason.set($any($event.target).value)"></textarea>
            <div class="text-muted-foreground flex justify-between text-xs">
              <span [class.text-destructive]="touched() && reasonError()">
                @if (data.reason === 'required') {
                  {{ 'admin.common.reasonHint' | transloco: { min: min, max: max } }}
                }
              </span>
              <span>{{ reason().length }}/{{ max }}</span>
            </div>
          </div>
        }
        @if (error(); as e) {
          <p role="alert" class="text-destructive text-sm" data-testid="action-error">{{ e }}</p>
        }
        <hlm-dialog-footer>
          <button type="button" hlmBtn variant="outline" [disabled]="busy()" (click)="cancel()">{{ 'admin.common.cancel' | transloco }}</button>
          <button type="submit" hlmBtn [variant]="data.destructive ? 'destructive' : 'default'" [disabled]="busy()">
            @if (busy()) {
              <hlm-spinner class="size-4" />
            }
            {{ data.confirmKey | transloco }}
          </button>
        </hlm-dialog-footer>
      </form>
    }
  `,
})
export class ActionDialog {
  private readonly ref = inject<BrnDialogRef<boolean>>(BrnDialogRef);
  private readonly transloco = inject(TranslocoService);
  protected readonly data = injectBrnDialogContext<ActionDialogData>();

  protected readonly min = REASON_MIN;
  protected readonly max = REASON_MAX;
  protected readonly reason = signal('');
  protected readonly code = signal('');
  protected readonly touched = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly result = signal<AdminStep[] | null>(null);

  protected readonly reasonError = computed(() => {
    if (this.data.reasonCodes && !this.code()) return 'code';
    if (this.data.reason !== 'required') return null;
    const len = this.reason().trim().length;
    return len < REASON_MIN || len > REASON_MAX ? 'length' : null;
  });

  protected confirm(): void {
    this.touched.set(true);
    if (this.reasonError() || this.busy()) {
      this.error.set(null);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.data.submit({ reason: this.reason().trim(), reasonCode: this.code() }).subscribe({
      next: (res) => {
        this.busy.set(false);
        toast.success(this.transloco.translate(this.data.successKey));
        const steps = stepsOf(res);
        if (steps.length > 1) this.result.set(steps);
        else this.ref.close(true);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(problemDetail(err));
      },
    });
  }

  protected cancel(): void {
    this.ref.close(false);
  }

  protected finish(): void {
    this.ref.close(true);
  }
}

/** Opens the dialog; the returned stream emits `true` if the action was performed. */
export function openActionDialog(dialogs: HlmDialogService, data: ActionDialogData): Observable<boolean> {
  const ref = dialogs.open<boolean, ActionDialogData>(ActionDialog, { context: data, contentClass: 'sm:max-w-lg' });
  return ref.closed$.pipe(map((r) => r === true));
}
