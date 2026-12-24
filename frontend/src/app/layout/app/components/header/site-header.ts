import { Component } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { BreadcrumbsHeader } from '@shared/components/breadcrumbs-header/breadcrumbs-header';
import { ThemeSwitch } from '@shared/components/theme-switch/theme-switch';
import { HlmBreadcrumbImports } from '@spartan-ng/helm/breadcrumb';
import { HlmSeparatorImports } from '@spartan-ng/helm/separator';
import { HlmSidebarImports } from '@spartan-ng/helm/sidebar';
import { HlmTooltipImports } from '@spartan-ng/helm/tooltip';

import { CommandPalette } from '../command-palette/command-palette';
import { LanguageSwitch } from '../language-switch/language-switch';
import { Notifications } from '../notifications/notifications';
import { ModeSwitch } from '../mode-switch/mode-switch';
import { RoleSwitch } from '../role-switch/role-switch';

@Component({
  selector: 'adm-site-header',
  imports: [
    HlmSidebarImports,
    HlmSeparatorImports,
    HlmBreadcrumbImports,
    HlmTooltipImports,
    Notifications,
    LanguageSwitch,
    RoleSwitch,
    ModeSwitch,
    BreadcrumbsHeader,
    ThemeSwitch,
    CommandPalette,
    TranslocoDirective,
  ],
  template: `
    <header
      class="bg-background/95 sticky top-0 z-30 flex h-14 w-full shrink-0 items-center justify-between gap-2 border-b px-6 backdrop-blur"
    >
      <div class="flex items-center gap-2">
        <button type="button" hlmSidebarTrigger>
          <span *transloco="let t" class="sr-only">{{ t('common.toggleSidebar') }}</span>
        </button>
        <hlm-separator orientation="vertical" class="me-2" />
        <adm-breadcrumbs-header />
      </div>
      <div class="flex items-center gap-4">
        <adm-mode-switch class="hidden lg:block" />
        <adm-role-switch />
        <adm-command-palette />
        <adm-language-switch />
        <adm-theme-switch />
        <adm-notifications />
      </div>
    </header>
  `,
})
export class SiteHeader {}
