import { Component, inject } from '@angular/core';
import { Language, LanguageService } from '@core/config/language-service';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCheck, lucideLanguages } from '@ng-icons/lucide';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmDropdownMenuImports } from '@spartan-ng/helm/dropdown-menu';

/** EN / AR switcher (switching to Arabic flips the whole UI to RTL via LanguageService). */
@Component({
  selector: 'adm-language-switch',
  imports: [NgIcon, HlmButtonImports, HlmDropdownMenuImports],
  providers: [provideIcons({ lucideCheck, lucideLanguages })],
  template: `
    <button
      type="button"
      hlmBtn
      variant="outline"
      size="icon"
      class="size-9"
      aria-label="Language / اللغة"
      [hlmDropdownMenuTrigger]="menu"
    >
      <ng-icon name="lucideLanguages" />
    </button>
    <ng-template #menu>
      <hlm-dropdown-menu class="min-w-36">
        @for (lang of languages(); track lang.code) {
          <button type="button" hlmDropdownMenuItem (click)="set(lang.code)">
            <span [attr.lang]="lang.code">{{ lang.label }}</span>
            @if (current() === lang.code) {
              <ng-icon name="lucideCheck" class="ms-auto" />
            }
          </button>
        }
      </hlm-dropdown-menu>
    </ng-template>
  `,
})
export class LanguageSwitch {
  private readonly _language = inject(LanguageService);

  protected readonly languages = this._language.availableLanguages;
  protected readonly current = this._language.currentLang;

  protected set(lang: Language): void {
    if (lang !== this.current()) void this._language.setLanguage(lang);
  }
}
