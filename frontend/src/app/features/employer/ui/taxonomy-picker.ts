import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, input, model, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideX } from '@ng-icons/lucide';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { catchError, debounceTime, distinctUntilChanged, map, Observable, of, switchMap, tap } from 'rxjs';

import { problemDetail } from '../../admin/ui/problem';
import { TAXONOMY_API } from '../service/employer-service';

export interface PickedItem {
  code: string;
  label: string;
  /** Only used by skills: REQUIRED or PREFERRED. */
  importance?: 'REQUIRED' | 'PREFERRED';
}

interface Option {
  code: string;
  label: string;
}

interface Row {
  code: string;
  labelAr: string;
  labelEn: string;
}

let nextId = 0;

/**
 * Occupation / skill picker backed by the REAL public taxonomy endpoints
 * (`GET /api/v1/occupations?q=` and `GET /api/v1/skills?q=`), debounced and cancelling stale requests.
 * Because the taxonomy may be empty in a fresh environment, a typed code can be used as-is.
 */
@Component({
  selector: 'adm-taxonomy-picker',
  imports: [HlmInputImports, NgIcon, TranslocoPipe],
  providers: [provideIcons({ lucideX })],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-2">
      @if (selected().length) {
        <ul class="flex flex-wrap gap-2" [attr.aria-label]="label() | transloco">
          @for (item of selected(); track item.code) {
            <li class="bg-secondary text-secondary-foreground flex items-center gap-1 rounded-full py-1 ps-3 pe-1 text-xs">
              <span>{{ item.label }} <span class="text-muted-foreground" dir="ltr">({{ item.code }})</span></span>
              @if (withImportance()) {
                <button type="button" class="hover:bg-background/60 rounded-full px-2 py-0.5 font-medium" (click)="toggleImportance(item)">
                  {{ 'employer.postings.form.importance.' + item.importance | transloco }}
                </button>
              }
              <button type="button" class="hover:bg-background/60 rounded-full p-1" [attr.aria-label]="'admin.common.remove' | transloco" (click)="remove(item)">
                <ng-icon name="lucideX" class="size-3" />
              </button>
            </li>
          }
        </ul>
      }
      @if (multiple() || !selected().length) {
        <div class="relative">
          <input
            hlmInput
            type="search"
            class="w-full"
            autocomplete="off"
            role="combobox"
            [attr.aria-expanded]="open()"
            [attr.aria-controls]="listId"
            [placeholder]="placeholder() | transloco"
            [value]="query()"
            (input)="onInput($any($event.target).value)"
            (focus)="open.set(true)"
            (blur)="close()"
          />
          @if (open() && query().trim()) {
            <ul role="listbox" class="bg-popover text-popover-foreground absolute z-20 mt-1 max-h-60 w-full overflow-auto rounded-md border p-1 text-sm shadow-md" [id]="listId">
              @if (loading()) {
                <li class="text-muted-foreground px-2 py-1.5">{{ 'admin.common.loading' | transloco }}</li>
              } @else if (error()) {
                <li class="text-destructive px-2 py-1.5" role="alert">{{ error() }}</li>
              }
              @for (o of options(); track o.code) {
                <li role="option" aria-selected="false" class="hover:bg-accent cursor-pointer rounded-sm px-2 py-1.5" (mousedown)="$event.preventDefault(); pick(o)">
                  {{ o.label }} <span class="text-muted-foreground text-xs" dir="ltr">{{ o.code }}</span>
                </li>
              } @empty {
                @if (!loading() && !error()) {
                  <li class="text-muted-foreground px-2 py-1.5">{{ 'employer.postings.form.noMatches' | transloco }}</li>
                }
              }
              @if (!exactMatch()) {
                <li role="option" aria-selected="false" class="hover:bg-accent text-muted-foreground cursor-pointer rounded-sm px-2 py-1.5" (mousedown)="$event.preventDefault(); pick({ code: query().trim(), label: query().trim() })">
                  {{ 'employer.postings.form.useAsCode' | transloco: { code: query().trim() } }}
                </li>
              }
            </ul>
          }
        </div>
      }
    </div>
  `,
})
export class TaxonomyPicker {
  private readonly api = inject(TAXONOMY_API);
  private readonly transloco = inject(TranslocoService);
  private readonly destroyRef = inject(DestroyRef);

  public readonly kind = input.required<'occupation' | 'skill'>();
  public readonly multiple = input(false);
  public readonly withImportance = input(false);
  public readonly label = input('employer.postings.form.occupation');
  public readonly placeholder = input('employer.postings.form.searchTaxonomy');
  public readonly selected = model<PickedItem[]>([]);

  protected readonly listId = `taxonomy-list-${nextId++}`;
  protected readonly query = signal('');
  protected readonly open = signal(false);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly options = signal<Option[]>([]);
  protected readonly exactMatch = computed(() => {
    const q = this.query().trim().toLowerCase();
    return this.options().some((o) => o.code.toLowerCase() === q);
  });

  constructor() {
    toObservable(this.query)
      .pipe(
        map((q) => q.trim()),
        debounceTime(250),
        distinctUntilChanged(),
        tap((q) => {
          this.error.set(null);
          this.loading.set(!!q);
          if (!q) this.options.set([]);
        }),
        switchMap((q) => (q ? this.search(q) : of([] as Option[]))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((opts) => {
        this.options.set(opts);
        this.loading.set(false);
      });
  }

  private search(q: string): Observable<Option[]> {
    const lang = this.transloco.getActiveLang().startsWith('ar') ? 'ar' : 'en';
    const toOption = (x: { code: string; labelAr: string; labelEn: string }): Option => ({ code: x.code, label: (lang === 'ar' ? x.labelAr : x.labelEn) || x.labelEn || x.labelAr || x.code });
    const call: Observable<Row[]> = this.kind() === 'occupation' ? this.api.occupations(q, lang) : this.api.skills(q, lang);
    return call.pipe(
      map((rows) => rows.map(toOption)),
      catchError((err: unknown) => {
        this.error.set(problemDetail(err));
        return of([] as Option[]);
      }),
    );
  }

  protected onInput(value: string): void {
    this.query.set(value);
    this.open.set(true);
  }

  protected close(): void {
    this.open.set(false);
  }

  protected pick(o: Option): void {
    const item: PickedItem = { code: o.code, label: o.label, importance: this.withImportance() ? 'REQUIRED' : undefined };
    this.selected.update((list) => (this.multiple() ? (list.some((i) => i.code === o.code) ? list : [...list, item]) : [item]));
    this.query.set('');
    this.options.set([]);
    this.open.set(false);
  }

  protected remove(item: PickedItem): void {
    this.selected.update((list) => list.filter((i) => i.code !== item.code));
  }

  protected toggleImportance(item: PickedItem): void {
    this.selected.update((list) => list.map((i) => (i.code === item.code ? { ...i, importance: i.importance === 'REQUIRED' ? 'PREFERRED' : 'REQUIRED' } : i)));
  }
}
