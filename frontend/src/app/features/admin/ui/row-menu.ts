import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideEllipsisVertical } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDropdownMenuImports } from '@spartan-ng/helm/dropdown-menu';

export interface RowMenuItem {
  labelKey: string;
  run: () => void;
  destructive?: boolean;
  hidden?: boolean;
}

/** Per-row action menu (same dropdown as the template's table actions). */
@Component({
  selector: 'adm-row-menu',
  imports: [HlmButtonImports, HlmDropdownMenuImports, NgIcon, TranslocoPipe],
  providers: [provideIcons({ lucideEllipsisVertical })],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button type="button" hlmBtn variant="ghost" size="icon" [hlmDropdownMenuTrigger]="menu" [attr.aria-label]="'admin.common.rowActions' | transloco">
      <ng-icon name="lucideEllipsisVertical" />
    </button>
    <ng-template #menu>
      <hlm-dropdown-menu>
        <hlm-dropdown-menu-group>
          @for (item of visible(); track item.labelKey) {
            <button type="button" hlmDropdownMenuItem [variant]="item.destructive ? 'destructive' : 'default'" (click)="item.run()">
              {{ item.labelKey | transloco }}
            </button>
          }
        </hlm-dropdown-menu-group>
      </hlm-dropdown-menu>
    </ng-template>
  `,
})
export class RowMenu {
  public readonly items = input.required<readonly RowMenuItem[]>();
  protected visible() {
    return this.items().filter((i) => !i.hidden);
  }
}
