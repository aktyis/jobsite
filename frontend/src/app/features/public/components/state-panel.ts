import { Component, input, output } from '@angular/core';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideAlertCircle, lucideInbox, lucideLoader } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmEmptyImports } from '@spartan-ng/helm/empty';

/** Loading / empty / error block used by every data-driven page. */
@Component({
  selector: 'adm-state-panel',
  imports: [HlmEmptyImports, HlmButtonImports, NgIcon],
  providers: [provideIcons({ lucideAlertCircle, lucideInbox, lucideLoader })],
  template: `
    <div hlmEmpty class="border border-dashed" [attr.role]="kind() === 'error' ? 'alert' : 'status'">
      <div hlmEmptyHeader>
        <div hlmEmptyMedia variant="icon">
          <ng-icon
            [name]="kind() === 'error' ? 'lucideAlertCircle' : kind() === 'loading' ? 'lucideLoader' : 'lucideInbox'"
            [class.animate-spin]="kind() === 'loading'"
          />
        </div>
        <div hlmEmptyTitle>{{ title() }}</div>
        @if (description()) {
          <div hlmEmptyDescription>{{ description() }}</div>
        }
      </div>
      @if (actionLabel()) {
        <div hlmEmptyContent>
          <button type="button" hlmBtn variant="outline" (click)="action.emit()">{{ actionLabel() }}</button>
        </div>
      }
    </div>
  `,
})
export class StatePanel {
  public readonly kind = input<'loading' | 'empty' | 'error'>('empty');
  public readonly title = input.required<string>();
  public readonly description = input<string>();
  public readonly actionLabel = input<string>();
  public readonly action = output<void>();
}
