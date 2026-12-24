import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '@core/auth/auth-service';
import { SessionUser } from '@core/auth/auth.model';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCheck, lucideChevronDown, lucideUserRoundCog } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDropdownMenuImports } from '@spartan-ng/helm/dropdown-menu';

/** Demo helper: jump between the Admin, Job seeker and Employer areas (mock login, no Keycloak locally). */
@Component({
  selector: 'adm-role-switch',
  imports: [NgIcon, HlmButtonImports, HlmDropdownMenuImports, TranslocoDirective],
  providers: [provideIcons({ lucideCheck, lucideChevronDown, lucideUserRoundCog })],
  template: `
    @if (!auth.isReal) {
    <ng-container *transloco="let t">
      <button type="button" hlmBtn variant="outline" size="sm" class="gap-2" [hlmDropdownMenuTrigger]="menu">
        <ng-icon name="lucideUserRoundCog" />
        <span class="hidden sm:inline">
          {{ t('nav.viewAs') }}: {{ auth.role() ? t('nav.roles.' + auth.role()) : '' }}
        </span>
        <ng-icon name="lucideChevronDown" />
      </button>
      <ng-template #menu>
        <hlm-dropdown-menu class="min-w-48">
          @for (u of auth.demoUsers; track u.id) {
            <button type="button" hlmDropdownMenuItem (click)="switchTo(u)">
              <span>{{ t('nav.roles.' + u.role) }}</span>
              <span class="text-muted-foreground ms-2 text-xs">{{ u.name }}</span>
              @if (auth.role() === u.role) {
                <ng-icon name="lucideCheck" class="ms-auto" />
              }
            </button>
          }
        </hlm-dropdown-menu>
      </ng-template>
    </ng-container>
    }
  `,
})
export class RoleSwitch {
  protected readonly auth = inject(AuthService);
  private readonly _router = inject(Router);

  protected switchTo(user: SessionUser): void {
    if (this.auth.role() === user.role) return;
    void this._router.navigateByUrl(this.auth.login(user));
  }
}
