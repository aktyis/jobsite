import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { TranslocoPipe } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';

import { ErrorState } from '../../admin/ui/error-state';
import { resourceProblem, shortId } from '../../admin/ui/problem';
import { StatusBadge } from '../../admin/ui/status-badge';
import type { CandidateSearchRequest } from '../models';
import { EMPLOYER_API } from '../service/employer-service';
import { PickedItem, TaxonomyPicker } from '../ui/taxonomy-picker';

const PAGE_SIZE = 6;

/** Candidate search (`POST /api/v1/candidate-searches`): ranked cards with fit explanation. */
@Component({
  selector: 'adm-employer-candidates',
  imports: [HlmButtonImports, HlmCardImports, HlmInputImports, HlmSkeletonImports, ErrorState, StatusBadge, TaxonomyPicker, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-6">
      <header class="flex flex-col gap-1">
        <h1 class="text-2xl font-semibold tracking-tight">{{ 'employer.candidates.title' | transloco }}</h1>
        <p class="text-muted-foreground text-sm">{{ 'employer.candidates.subtitle' | transloco }}</p>
      </header>

      <form hlmCard class="p-0" (submit)="$event.preventDefault(); search()">
        <div hlmCardContent class="grid grid-cols-1 gap-4 pt-4 md:grid-cols-2">
          <div class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
            {{ 'employer.candidates.skills' | transloco }}
            <adm-taxonomy-picker kind="skill" label="employer.candidates.skills" placeholder="employer.candidates.searchSkills" [multiple]="true" [(selected)]="skills" />
          </div>
          <label class="flex flex-col gap-1 text-sm font-medium">
            {{ 'employer.candidates.minYears' | transloco }}
            <input hlmInput type="number" min="0" max="60" [value]="minYears()" (input)="minYears.set($any($event.target).value)" />
          </label>
          <label class="flex flex-col gap-1 text-sm font-medium">
            {{ 'employer.candidates.minEducation' | transloco }}
            <input hlmInput dir="ltr" [value]="education()" (input)="education.set($any($event.target).value)" />
          </label>
          <label class="flex flex-col gap-1 text-sm font-medium">
            {{ 'employer.candidates.governorates' | transloco }}
            <input hlmInput [placeholder]="'employer.candidates.governoratesHint' | transloco" [value]="governorates()" (input)="governorates.set($any($event.target).value)" />
          </label>
          <label class="flex flex-col gap-1 text-sm font-medium">
            {{ 'employer.candidates.availability' | transloco }}
            <input hlmInput dir="ltr" [value]="availability()" (input)="availability.set($any($event.target).value)" />
          </label>
          @if (yearsInvalid()) {
            <p role="alert" class="text-destructive text-sm md:col-span-2">{{ 'employer.candidates.yearsInvalid' | transloco }}</p>
          }
        </div>
        <div hlmCardFooter class="flex justify-end gap-2">
          <button type="button" hlmBtn variant="outline" (click)="reset()">{{ 'admin.common.reset' | transloco }}</button>
          <button type="submit" hlmBtn [disabled]="yearsInvalid()">{{ 'employer.candidates.search' | transloco }}</button>
        </div>
      </form>

      @if (results.error()) {
        <adm-error-state [message]="errorText()" (retry)="results.reload()" />
      } @else if (results.isLoading()) {
        <div class="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
          @for (i of [1, 2, 3]; track i) {
            <div hlmSkeleton class="h-44 rounded-xl"></div>
          }
        </div>
      } @else if (results.value(); as page) {
        <p class="text-muted-foreground text-sm">{{ 'employer.candidates.found' | transloco: { count: page.totalItems } }}</p>
        <div class="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
          @for (c of page.items; track c.jobSeekerId) {
            <article hlmCard data-testid="candidate">
              <div hlmCardHeader>
                <div class="flex items-center justify-between gap-2">
                  <h2 hlmCardTitle dir="ltr">{{ short(c.jobSeekerId) }}</h2>
                  <span class="text-2xl font-bold tabular-nums">{{ c.matchPercentage ?? '—' }}<span class="text-sm">%</span></span>
                </div>
                @if (c.fit) {
                  <adm-status-badge [status]="c.fit" />
                }
              </div>
              <div hlmCardContent class="flex flex-col gap-2 text-sm">
                <p class="text-muted-foreground">
                  {{ 'employer.candidates.experience' | transloco: { years: c.totalExperienceYears ?? 0 } }}
                  @if (c.locations[0]?.governorateCode) {
                    · {{ c.locations[0].governorateCode }}
                  }
                  @if (c.educationLevelCode) {
                    · {{ c.educationLevelCode }}
                  }
                </p>
                <div class="flex flex-wrap gap-1">
                  @for (s of c.strengths; track s.skillCode) {
                    <span class="rounded-full bg-emerald-500/15 px-2 py-0.5 text-xs text-emerald-700 dark:text-emerald-400">{{ s.skillCode }}</span>
                  }
                  @for (g of c.gaps; track g.skillCode) {
                    <span class="bg-destructive/10 text-destructive rounded-full px-2 py-0.5 text-xs">{{ g.skillCode }}</span>
                  }
                  @if (!c.strengths.length && !c.gaps.length) {
                    @for (code of c.skillCodes; track code) {
                      <span class="bg-muted rounded-full px-2 py-0.5 text-xs">{{ code }}</span>
                    }
                  }
                </div>
                @if (c.availability) {
                  <p class="text-xs">{{ 'employer.candidates.availability' | transloco }}: {{ c.availability }}</p>
                }
              </div>
            </article>
          } @empty {
            <p class="text-muted-foreground col-span-full text-center text-sm">{{ 'employer.candidates.empty' | transloco }}</p>
          }
        </div>
        @if (page.totalItems > pageSize) {
          <div class="flex items-center justify-center gap-3">
            <button type="button" hlmBtn variant="outline" [disabled]="pageIndex() === 0" (click)="pageIndex.set(pageIndex() - 1)">{{ 'admin.common.previous' | transloco }}</button>
            <span class="text-sm tabular-nums">{{ pageIndex() + 1 }} / {{ Math.ceil(page.totalItems / pageSize) }}</span>
            <button type="button" hlmBtn variant="outline" [disabled]="(pageIndex() + 1) * pageSize >= page.totalItems" (click)="pageIndex.set(pageIndex() + 1)">{{ 'admin.common.next' | transloco }}</button>
          </div>
        }
      } @else {
        <p class="text-muted-foreground text-center text-sm">{{ 'employer.candidates.prompt' | transloco }}</p>
      }
    </div>
  `,
})
export default class EmployerCandidates {
  private readonly api = inject(EMPLOYER_API);

  protected readonly Math = Math;
  protected readonly pageSize = PAGE_SIZE;
  protected readonly short = shortId;
  protected readonly skills = signal<PickedItem[]>([]);
  protected readonly minYears = signal('');
  protected readonly education = signal('');
  protected readonly governorates = signal('');
  protected readonly availability = signal('');
  protected readonly pageIndex = signal(0);
  private readonly submitted = signal<CandidateSearchRequest | undefined>(undefined);

  protected readonly yearsInvalid = computed(() => {
    const y = this.minYears().trim();
    return y !== '' && (!/^\d+$/.test(y) || Number(y) > 60);
  });

  protected readonly results = rxResource({
    params: () => {
      const req = this.submitted();
      return req ? { req, page: this.pageIndex() } : undefined;
    },
    stream: ({ params }) => this.api.searchCandidates(params.req, { page: params.page, size: PAGE_SIZE }),
  });
  protected readonly errorText = computed(() => resourceProblem(this.results.error()));

  protected search(): void {
    if (this.yearsInvalid()) return;
    const years = this.minYears().trim();
    const gov = this.governorates()
      .split(',')
      .map((g) => g.trim())
      .filter(Boolean);
    this.pageIndex.set(0);
    this.submitted.set({
      skillCodes: this.skills().map((s) => s.code),
      minYearsExperience: years ? Number(years) : undefined,
      minEducationLevel: this.education().trim() || undefined,
      governorateCodes: gov.length ? gov : undefined,
      availability: this.availability().trim() || undefined,
    });
  }

  protected reset(): void {
    this.skills.set([]);
    this.minYears.set('');
    this.education.set('');
    this.governorates.set('');
    this.availability.set('');
    this.submitted.set(undefined);
  }
}
