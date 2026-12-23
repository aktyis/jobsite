import { NgOptimizedImage } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterModule } from '@angular/router';
import { AuthService } from '@core/auth/auth-service';
import { DirectionalityService } from '@core/config/directionality-service';
import { TranslocoModule } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmSidebarImports } from '@spartan-ng/helm/sidebar';
import { HlmTooltipImports } from '@spartan-ng/helm/tooltip';

import { NAV_ICONS } from '../../model/nav-icons';
import { navGroupsFor } from '../../model/navigation';
import { NavUser } from '../user/user';

@Component({
  selector: 'adm-navigation',
  imports: [
    HlmSidebarImports,
    HlmTooltipImports,
    HlmButtonImports,
    NgIcon,
    NavUser,
    RouterLink,
    RouterModule,
    NgOptimizedImage,
    TranslocoModule,
  ],
  templateUrl: './navigation.html',
  providers: [provideIcons(NAV_ICONS)],
})
export class Navigation {
  private readonly _dir = inject(DirectionalityService);
  private readonly _auth = inject(AuthService);

  protected readonly side = computed<'left' | 'right'>(() => (this._dir.isRtl() ? 'right' : 'left'));
  protected readonly user = this._auth.user;
  protected readonly groups = computed(() => navGroupsFor(this._auth.role()));
}
