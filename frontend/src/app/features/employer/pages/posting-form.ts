import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { HlmSpinnerImports } from '@spartan-ng/helm/spinner';
import { HlmTextareaImports } from '@spartan-ng/helm/textarea';
import { of } from 'rxjs';

import { ErrorState } from '../../admin/ui/error-state';
import { problemDetail, resourceProblem } from '../../admin/ui/problem';
import { CONTRACT_TYPES, GENDER_REQUIREMENTS, type JobPosting, type JobPostingRequest, VISIBILITIES, WORK_ARRANGEMENTS } from '../models';
import { EMPLOYER_API } from '../service/employer-service';
import { PickedItem, TaxonomyPicker } from '../ui/taxonomy-picker';

export interface PostingForm {
  title: string;
  titleLanguage: 'AR' | 'EN';
  summary: string;
  summaryLanguage: 'AR' | 'EN';
  contractType: string;
  educationLevel: string;
  experienceMin: string;
  experienceMax: string;
  workArrangement: string;
  governorate: string;
  locality: string;
  genderRequirement: string;
  genderJustification: string;
  headcount: string;
  languages: { language: 'AR' | 'EN'; levelCode: string }[];
  salaryMin: string;
  salaryMax: string;
  salaryCurrency: string;
  deadline: string;
  autoClose: boolean;
  visibility: string;
  visibilityAudience: string;
  externalLink: string;
}

export const emptyForm = (): PostingForm => ({
  title: '',
  titleLanguage: 'EN',
  summary: '',
  summaryLanguage: 'EN',
  contractType: 'FULL_TIME',
  educationLevel: '',
  experienceMin: '',
  experienceMax: '',
  workArrangement: 'PHYSICAL',
  governorate: '',
  locality: '',
  genderRequirement: 'ANY',
  genderJustification: '',
  headcount: '1',
  languages: [],
  salaryMin: '',
  salaryMax: '',
  salaryCurrency: 'OMR',
  deadline: '',
  autoClose: true,
  visibility: 'PUBLIC',
  visibilityAudience: '',
  externalLink: '',
});

const str = (v: string | number | null | undefined): string => (v === null || v === undefined ? '' : String(v));
const num = (v: string): number | undefined => (v.trim() === '' ? undefined : Number(v));

export function formFromPosting(p: JobPosting): PostingForm {
  return {
    title: p.title,
    titleLanguage: p.titleLanguage as 'AR' | 'EN',
    summary: p.summary,
    summaryLanguage: p.summaryLanguage as 'AR' | 'EN',
    contractType: p.contractType,
    educationLevel: str(p.educationLevel),
    experienceMin: str(p.experienceMin),
    experienceMax: str(p.experienceMax),
    workArrangement: p.workArrangement,
    governorate: str(p.governorate),
    locality: str(p.locality),
    genderRequirement: p.genderRequirement,
    genderJustification: str(p.genderJustification),
    headcount: str(p.headcount),
    languages: p.languageRequirements.map((l) => ({ language: l.language as 'AR' | 'EN', levelCode: l.levelCode })),
    salaryMin: str(p.salaryMin),
    salaryMax: str(p.salaryMax),
    salaryCurrency: str(p.salaryCurrency),
    deadline: str(p.deadline),
    autoClose: p.autoClose,
    visibility: p.visibility,
    visibilityAudience: str(p.visibilityAudience),
    externalLink: str(p.externalLink),
  };
}

/** Client-side checks mirroring the API rules; the server remains the authority (its `detail` is shown on failure). */
export function validatePosting(f: PostingForm, occupation: PickedItem[], today = new Date().toISOString().slice(0, 10)): Record<string, string> {
  const e: Record<string, string> = {};
  if (!f.title.trim()) e['title'] = 'required';
  if (!f.summary.trim()) e['summary'] = 'required';
  if (!occupation.length) e['occupation'] = 'required';
  if (!f.contractType) e['contractType'] = 'required';
  const int = (v: string) => v.trim() === '' || /^\d+$/.test(v.trim());
  if (!int(f.experienceMin)) e['experienceMin'] = 'integer';
  if (!int(f.experienceMax)) e['experienceMax'] = 'integer';
  if (!e['experienceMin'] && !e['experienceMax'] && f.experienceMin && f.experienceMax && Number(f.experienceMax) < Number(f.experienceMin)) e['experienceMax'] = 'range';
  if (!/^\d+$/.test(f.headcount.trim()) || Number(f.headcount) < 1) e['headcount'] = 'positive';
  const dec = (v: string) => v.trim() === '' || (!Number.isNaN(Number(v)) && Number(v) >= 0);
  if (!dec(f.salaryMin)) e['salaryMin'] = 'number';
  if (!dec(f.salaryMax)) e['salaryMax'] = 'number';
  if (!e['salaryMin'] && !e['salaryMax'] && f.salaryMin && f.salaryMax && Number(f.salaryMax) < Number(f.salaryMin)) e['salaryMax'] = 'range';
  if ((f.salaryMin || f.salaryMax) && !f.salaryCurrency.trim()) e['salaryCurrency'] = 'required';
  if (f.genderRequirement !== 'ANY' && !f.genderJustification.trim()) e['genderJustification'] = 'required';
  if (f.deadline && f.deadline < today) e['deadline'] = 'past';
  if (f.visibility === 'TARGETED' && !f.visibilityAudience.trim()) e['visibilityAudience'] = 'required';
  if (f.externalLink.trim() && !/^https?:\/\/\S+$/i.test(f.externalLink.trim())) e['externalLink'] = 'url';
  return e;
}

export function toRequest(f: PostingForm, occupation: PickedItem[], skills: PickedItem[]): JobPostingRequest {
  const t = (v: string) => (v.trim() === '' ? undefined : v.trim());
  return {
    title: f.title.trim(),
    titleLanguage: f.titleLanguage,
    summary: f.summary.trim(),
    summaryLanguage: f.summaryLanguage,
    occupationCode: occupation[0]?.code,
    requiredSkills: skills.map((s) => ({ skillCode: s.code, importance: s.importance ?? 'REQUIRED' })),
    contractType: f.contractType as JobPostingRequest['contractType'],
    educationLevel: t(f.educationLevel),
    experienceMin: num(f.experienceMin),
    experienceMax: num(f.experienceMax),
    workArrangement: f.workArrangement as JobPostingRequest['workArrangement'],
    governorate: t(f.governorate),
    locality: t(f.locality),
    genderRequirement: f.genderRequirement as JobPostingRequest['genderRequirement'],
    genderJustification: f.genderRequirement === 'ANY' ? undefined : t(f.genderJustification),
    headcount: num(f.headcount),
    languageRequirements: f.languages.filter((l) => l.levelCode.trim()).map((l) => ({ language: l.language, levelCode: l.levelCode.trim() })),
    salaryMin: num(f.salaryMin),
    salaryMax: num(f.salaryMax),
    salaryCurrency: f.salaryMin || f.salaryMax ? t(f.salaryCurrency) : undefined,
    deadline: t(f.deadline),
    autoClose: f.autoClose,
    visibility: f.visibility as JobPostingRequest['visibility'],
    visibilityAudience: f.visibility === 'TARGETED' ? t(f.visibilityAudience) : undefined,
    externalLink: t(f.externalLink),
  };
}

@Component({
  selector: 'adm-employer-posting-form',
  imports: [HlmButtonImports, HlmCardImports, HlmInputImports, HlmSkeletonImports, HlmSpinnerImports, HlmTextareaImports, ErrorState, TaxonomyPicker, RouterLink, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex max-w-4xl flex-col gap-6">
      <header class="flex flex-col gap-1">
        <h1 class="text-2xl font-semibold tracking-tight">{{ (editId ? 'employer.postings.form.editTitle' : 'employer.postings.form.createTitle') | transloco }}</h1>
        <p class="text-muted-foreground text-sm">{{ 'employer.postings.form.subtitle' | transloco }}</p>
      </header>

      @if (loaded.error()) {
        <adm-error-state [message]="loadError()" (retry)="loaded.reload()" />
      } @else if (loaded.isLoading()) {
        <div hlmSkeleton class="h-96 w-full rounded-xl"></div>
      } @else {
        <form hlmCard class="p-0" novalidate (submit)="$event.preventDefault(); submit()">
          <div hlmCardContent class="grid grid-cols-1 gap-4 pt-4 md:grid-cols-6">
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-4">
              {{ 'employer.postings.form.title' | transloco }}
              <input hlmInput [value]="f().title" [attr.aria-invalid]="!!err('title')" (input)="set('title', $any($event.target).value)" />
              @if (err('title'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.titleLanguage' | transloco }}
              <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="f().titleLanguage" (change)="set('titleLanguage', $any($event.target).value)">
                <option value="EN">English</option>
                <option value="AR">العربية</option>
              </select>
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-4">
              {{ 'employer.postings.form.summary' | transloco }}
              <textarea hlmTextarea rows="5" [value]="f().summary" [attr.aria-invalid]="!!err('summary')" (input)="set('summary', $any($event.target).value)"></textarea>
              @if (err('summary'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.summaryLanguage' | transloco }}
              <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="f().summaryLanguage" (change)="set('summaryLanguage', $any($event.target).value)">
                <option value="EN">English</option>
                <option value="AR">العربية</option>
              </select>
            </label>

            <div class="flex flex-col gap-1 text-sm font-medium md:col-span-3">
              {{ 'employer.postings.form.occupation' | transloco }}
              <adm-taxonomy-picker kind="occupation" label="employer.postings.form.occupation" [(selected)]="occupation" />
              @if (err('occupation'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </div>
            <div class="flex flex-col gap-1 text-sm font-medium md:col-span-3">
              {{ 'employer.postings.form.skills' | transloco }}
              <adm-taxonomy-picker kind="skill" label="employer.postings.form.skills" placeholder="employer.candidates.searchSkills" [multiple]="true" [withImportance]="true" [(selected)]="skills" />
            </div>

            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.contractType' | transloco }}
              <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="f().contractType" (change)="set('contractType', $any($event.target).value)">
                @for (c of contractTypes; track c) {
                  <option [value]="c" [selected]="c === f().contractType">{{ 'employer.enum.contractType.' + c | transloco }}</option>
                }
              </select>
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.workArrangement' | transloco }}
              <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="f().workArrangement" (change)="set('workArrangement', $any($event.target).value)">
                @for (w of arrangements; track w) {
                  <option [value]="w" [selected]="w === f().workArrangement">{{ 'employer.enum.workArrangement.' + w | transloco }}</option>
                }
              </select>
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.headcount' | transloco }}
              <input hlmInput type="number" min="1" [value]="f().headcount" [attr.aria-invalid]="!!err('headcount')" (input)="set('headcount', $any($event.target).value)" />
              @if (err('headcount'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>

            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.educationLevel' | transloco }}
              <input hlmInput dir="ltr" [value]="f().educationLevel" (input)="set('educationLevel', $any($event.target).value)" />
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.experienceMin' | transloco }}
              <input hlmInput type="number" min="0" [value]="f().experienceMin" (input)="set('experienceMin', $any($event.target).value)" />
              @if (err('experienceMin'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.experienceMax' | transloco }}
              <input hlmInput type="number" min="0" [value]="f().experienceMax" (input)="set('experienceMax', $any($event.target).value)" />
              @if (err('experienceMax'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>

            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-3">
              {{ 'employer.postings.form.governorate' | transloco }}
              <input hlmInput [value]="f().governorate" (input)="set('governorate', $any($event.target).value)" />
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-3">
              {{ 'employer.postings.form.locality' | transloco }}
              <input hlmInput [value]="f().locality" (input)="set('locality', $any($event.target).value)" />
            </label>

            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.salaryMin' | transloco }}
              <input hlmInput type="number" min="0" step="any" [value]="f().salaryMin" (input)="set('salaryMin', $any($event.target).value)" />
              @if (err('salaryMin'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.salaryMax' | transloco }}
              <input hlmInput type="number" min="0" step="any" [value]="f().salaryMax" (input)="set('salaryMax', $any($event.target).value)" />
              @if (err('salaryMax'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.salaryCurrency' | transloco }}
              <input hlmInput dir="ltr" maxlength="3" [value]="f().salaryCurrency" (input)="set('salaryCurrency', $any($event.target).value.toUpperCase())" />
              @if (err('salaryCurrency'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>

            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.genderRequirement' | transloco }}
              <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="f().genderRequirement" (change)="set('genderRequirement', $any($event.target).value)">
                @for (g of genders; track g) {
                  <option [value]="g" [selected]="g === f().genderRequirement">{{ 'employer.enum.gender.' + g | transloco }}</option>
                }
              </select>
            </label>
            @if (f().genderRequirement !== 'ANY') {
              <label class="flex flex-col gap-1 text-sm font-medium md:col-span-4">
                {{ 'employer.postings.form.genderJustification' | transloco }}
                <input hlmInput [value]="f().genderJustification" (input)="set('genderJustification', $any($event.target).value)" />
                @if (err('genderJustification'); as m) {
                  <span class="text-destructive text-xs" role="alert">{{ m }}</span>
                }
              </label>
            }

            <div class="flex flex-col gap-2 text-sm font-medium md:col-span-6">
              {{ 'employer.postings.form.languages' | transloco }}
              @for (l of f().languages; track $index; let i = $index) {
                <div class="flex items-center gap-2">
                  <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [attr.aria-label]="'employer.postings.form.language' | transloco" [value]="l.language" (change)="setLanguage(i, 'language', $any($event.target).value)">
                    <option value="EN">English</option>
                    <option value="AR">العربية</option>
                  </select>
                  <input hlmInput dir="ltr" class="max-w-40" [attr.aria-label]="'employer.postings.form.levelCode' | transloco" [placeholder]="'employer.postings.form.levelCode' | transloco" [value]="l.levelCode" (input)="setLanguage(i, 'levelCode', $any($event.target).value)" />
                  <button type="button" hlmBtn variant="ghost" size="sm" (click)="removeLanguage(i)">{{ 'admin.common.remove' | transloco }}</button>
                </div>
              }
              <div>
                <button type="button" hlmBtn variant="outline" size="sm" (click)="addLanguage()">{{ 'employer.postings.form.addLanguage' | transloco }}</button>
              </div>
            </div>

            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.deadline' | transloco }}
              <input hlmInput type="date" [value]="f().deadline" (input)="set('deadline', $any($event.target).value)" />
              @if (err('deadline'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>
            <label class="flex items-center gap-2 pt-6 text-sm font-medium md:col-span-2">
              <input type="checkbox" class="size-4" [checked]="f().autoClose" (change)="set('autoClose', $any($event.target).checked)" />
              {{ 'employer.postings.form.autoClose' | transloco }}
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-2">
              {{ 'employer.postings.form.visibility' | transloco }}
              <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="f().visibility" (change)="set('visibility', $any($event.target).value)">
                @for (v of visibilities; track v) {
                  <option [value]="v" [selected]="v === f().visibility">{{ 'employer.enum.visibility.' + v | transloco }}</option>
                }
              </select>
            </label>
            @if (f().visibility === 'TARGETED') {
              <label class="flex flex-col gap-1 text-sm font-medium md:col-span-6">
                {{ 'employer.postings.form.visibilityAudience' | transloco }}
                <input hlmInput [value]="f().visibilityAudience" (input)="set('visibilityAudience', $any($event.target).value)" />
                @if (err('visibilityAudience'); as m) {
                  <span class="text-destructive text-xs" role="alert">{{ m }}</span>
                }
              </label>
            }
            <label class="flex flex-col gap-1 text-sm font-medium md:col-span-6">
              {{ 'employer.postings.form.externalLink' | transloco }}
              <input hlmInput type="url" dir="ltr" placeholder="https://" [value]="f().externalLink" (input)="set('externalLink', $any($event.target).value)" />
              @if (err('externalLink'); as m) {
                <span class="text-destructive text-xs" role="alert">{{ m }}</span>
              }
            </label>

            @if (serverError(); as e) {
              <p role="alert" class="text-destructive text-sm md:col-span-6" data-testid="save-error">{{ e }}</p>
            }
          </div>
          <div hlmCardFooter class="flex justify-end gap-2">
            <a hlmBtn variant="outline" routerLink="/employer/postings">{{ 'admin.common.cancel' | transloco }}</a>
            <button type="submit" hlmBtn [disabled]="saving()">
              @if (saving()) {
                <hlm-spinner class="size-4" />
              }
              {{ 'admin.common.save' | transloco }}
            </button>
          </div>
        </form>
      }
    </div>
  `,
})
export default class EmployerPostingForm {
  private readonly api = inject(EMPLOYER_API);
  private readonly router = inject(Router);
  private readonly transloco = inject(TranslocoService);
  protected readonly editId = inject(ActivatedRoute).snapshot.paramMap.get('id');

  protected readonly contractTypes = CONTRACT_TYPES;
  protected readonly arrangements = WORK_ARRANGEMENTS;
  protected readonly genders = GENDER_REQUIREMENTS;
  protected readonly visibilities = VISIBILITIES;

  protected readonly f = signal<PostingForm>(emptyForm());
  protected readonly occupation = signal<PickedItem[]>([]);
  protected readonly skills = signal<PickedItem[]>([]);
  protected readonly saving = signal(false);
  protected readonly serverError = signal<string | null>(null);
  protected readonly submitted = signal(false);
  private version = 0;

  protected readonly loaded = rxResource({
    stream: () => (this.editId ? this.api.posting(this.editId) : of(null)),
  });
  protected readonly loadError = computed(() => resourceProblem(this.loaded.error()));

  private readonly errors = computed(() => validatePosting(this.f(), this.occupation()));

  constructor() {
    effect(() => {
      const p = this.loaded.value();
      if (!p) return;
      untracked(() => {
        this.f.set(formFromPosting(p));
        this.version = p.version;
        this.occupation.set([{ code: p.occupationCode, label: p.occupationCode }]);
        this.skills.set(p.requiredSkills.map((s) => ({ code: s.skillCode, label: s.skillCode, importance: s.importance === 'PREFERRED' ? 'PREFERRED' : 'REQUIRED' })));
      });
    });
  }

  protected set<K extends keyof PostingForm>(key: K, value: PostingForm[K]): void {
    this.f.update((f) => ({ ...f, [key]: value }));
  }

  protected setLanguage(i: number, key: 'language' | 'levelCode', value: string): void {
    this.f.update((f) => ({ ...f, languages: f.languages.map((l, idx) => (idx === i ? { ...l, [key]: value } : l)) }));
  }
  protected addLanguage(): void {
    this.f.update((f) => ({ ...f, languages: [...f.languages, { language: 'EN', levelCode: '' }] }));
  }
  protected removeLanguage(i: number): void {
    this.f.update((f) => ({ ...f, languages: f.languages.filter((_, idx) => idx !== i) }));
  }

  /** Translated message of a field error, only after the first submit attempt. */
  protected err(field: string): string | null {
    if (!this.submitted()) return null;
    const code = this.errors()[field];
    return code ? this.transloco.translate(`employer.postings.form.error.${code}`) : null;
  }

  protected submit(): void {
    this.submitted.set(true);
    this.serverError.set(null);
    if (Object.keys(this.errors()).length || this.saving()) return;
    const req = toRequest(this.f(), this.occupation(), this.skills());
    this.saving.set(true);
    const call = this.editId ? this.api.editPosting(this.editId, this.version, req) : this.api.createPosting(req);
    call.subscribe({
      next: () => {
        this.saving.set(false);
        toast.success(this.transloco.translate('employer.postings.form.saved'));
        void this.router.navigate(['/employer/postings']);
      },
      error: (err: unknown) => {
        this.saving.set(false);
        this.serverError.set(problemDetail(err));
      },
    });
  }
}
