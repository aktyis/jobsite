import { Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '@core/auth/auth-service';
import { ROLE_HOME, SessionUser } from '@core/auth/auth.model';
import { Language, LanguageService } from '@core/config/language-service';
import { ThemeService } from '@core/config/theme-service';
import { TranslocoModule } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import {
  lucideChevronsUpDown,
  lucideGlobe,
  lucideLayoutDashboard,
  lucideLogOut,
  lucideMoon,
  lucidePalette,
  lucideSun,
} from '@ng-icons/lucide';
import { InitialsPipe } from '@shared/pipes/initials/initials.pipe';
import { HlmAvatarImports } from '@spartan-ng/helm/avatar';
import { HlmDropdownMenuImports } from '@spartan-ng/helm/dropdown-menu';
import { HlmSidebarImports, HlmSidebarService } from '@spartan-ng/helm/sidebar';

@Component({
  selector: 'adm-user',
  imports: [HlmSidebarImports, HlmAvatarImports, NgIcon, HlmDropdownMenuImports, TranslocoModule, InitialsPipe, RouterLink],
  templateUrl: './user.html',
  providers: [
    provideIcons({
      lucideChevronsUpDown,
      lucideLayoutDashboard,
      lucideLogOut,
      lucideGlobe,
      lucidePalette,
      lucideMoon,
      lucideSun,
    }),
  ],
})
export class NavUser {
  // ==========================================
  // Services
  // ==========================================

  private readonly _sidebarService = inject(HlmSidebarService);
  private readonly _languageService = inject(LanguageService);
  private readonly _themeService = inject(ThemeService);
  private readonly _authService = inject(AuthService);

  // ==========================================
  // Inputs
  // ==========================================

  public readonly user = input.required<SessionUser>();

  // ==========================================
  // State
  // ==========================================

  protected readonly currentTheme = this._themeService.theme;
  protected readonly currentLang = this._languageService.currentLang;
  protected readonly availableLanguages = this._languageService.availableLanguages;

  protected readonly homeUrl = computed(() => ROLE_HOME[this.user().role]);
  protected readonly _menuSide = computed(() => (this._sidebarService.isMobile() ? 'top' : 'right'));

  // ==========================================
  // Public Methods
  // ==========================================

  protected setLang(lang: Language): void {
    if (lang === this.currentLang()) return;
    this._languageService.setLanguage(lang);
  }
  protected setTheme(theme: 'light' | 'dark'): void {
    this._themeService.setTheme(theme);
  }

  protected onLogout(): void {
    this._authService.logout();
  }
}
