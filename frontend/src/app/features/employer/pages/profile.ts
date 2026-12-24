import { ChangeDetectionStrategy, Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { HlmSpinnerImports } from '@spartan-ng/helm/spinner';
import { HlmTextareaImports } from '@spartan-ng/helm/textarea';
import { switchMap } from 'rxjs';

import { ErrorState } from '../../admin/ui/error-state';
import { problemDetail, resourceProblem } from '../../admin/ui/problem';
import { StatusBadge } from '../../admin/ui/status-badge';
import type { CompanyProfile, UpdateCompanyProfileRequest } from '../models';
import { EMPLOYER_API } from '../service/employer-service';

interface ProfileForm {
  name: string;
  description: string;
  descriptionLanguage: string;
  industryCode: string;
  companySizeCode: string;
  governorate: string;
  locality: string;
  website: string;
}

const toForm = (p: CompanyProfile | undefined): ProfileForm => ({
  name: p?.name ?? '',
  description: p?.description ?? '',
  descriptionLanguage: (p?.descriptionLanguage ?? 'EN').toUpperCase(),
  industryCode: p?.industryCode ?? '',
  companySizeCode: p?.companySizeCode ?? '',
  governorate: p?.governorate ?? '',
  locality: p?.locality ?? '',
  website: p?.website ?? '',
});

@Component({
  selector: 'adm-employer-profile',
  imports: [HlmButtonImports, HlmCardImports, HlmInputImports, HlmSkeletonImports, HlmSpinnerImports, HlmTextareaImports, ErrorState, StatusBadge, TranslocoPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex max-w-3xl flex-col gap-6">
      <header class="flex flex-col gap-1">
        <h1 class="text-2xl font-semibold tracking-tight">{{ 'employer.profile.title' | transloco }}</h1>
        <p class="text-muted-foreground text-sm">{{ 'employer.profile.subtitle' | transloco }}</p>
      </header>

      @if (profile.error()) {
        <adm-error-state [message]="loadError()" (retry)="profile.reload()" />
      } @else if (profile.isLoading() && !profile.value()) {
        <div hlmSkeleton class="h-96 w-full rounded-xl"></div>
      } @else {
        <form hlmCard class="p-0" (submit)="$event.preventDefault(); save()">
          <div hlmCardHeader>
            <h2 hlmCardTitle class="flex items-center gap-2">
              {{ profile.value()?.name }}
              @if (profile.value()?.verifiedBadge) {
                <adm-status-badge status="VERIFIED" />
              }
            </h2>
          </div>
          <div hlmCardContent class="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <label class="flex flex-col gap-1 text-sm font-medium sm:col-span-2">
              {{ 'employer.profile.name' | transloco }}
              <input hlmInput required [value]="form().name" [attr.aria-invalid]="nameInvalid()" (input)="patch('name', $any($event.target).value)" />
              @if (nameInvalid()) {
                <span class="text-destructive text-xs" role="alert">{{ 'employer.profile.nameRequired' | transloco }}</span>
              }
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium sm:col-span-2">
              {{ 'employer.profile.description' | transloco }}
              <textarea hlmTextarea rows="5" [value]="form().description" (input)="patch('description', $any($event.target).value)"></textarea>
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium">
              {{ 'employer.profile.descriptionLanguage' | transloco }}
              <select class="border-input bg-background h-9 rounded-md border px-3 text-sm" [value]="form().descriptionLanguage" (change)="patch('descriptionLanguage', $any($event.target).value)">
                <option value="EN">English</option>
                <option value="AR">العربية</option>
              </select>
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium">
              {{ 'employer.profile.website' | transloco }}
              <input hlmInput type="url" dir="ltr" placeholder="https://" [value]="form().website" (input)="patch('website', $any($event.target).value)" />
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium">
              {{ 'employer.profile.industry' | transloco }}
              <input hlmInput dir="ltr" [value]="form().industryCode" (input)="patch('industryCode', $any($event.target).value)" />
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium">
              {{ 'employer.profile.size' | transloco }}
              <input hlmInput dir="ltr" [value]="form().companySizeCode" (input)="patch('companySizeCode', $any($event.target).value)" />
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium">
              {{ 'employer.profile.governorate' | transloco }}
              <input hlmInput [value]="form().governorate" (input)="patch('governorate', $any($event.target).value)" />
            </label>
            <label class="flex flex-col gap-1 text-sm font-medium">
              {{ 'employer.profile.locality' | transloco }}
              <input hlmInput [value]="form().locality" (input)="patch('locality', $any($event.target).value)" />
            </label>
            @if (saveError(); as e) {
              <p role="alert" class="text-destructive text-sm sm:col-span-2" data-testid="save-error">{{ e }}</p>
            }
          </div>
          <div hlmCardFooter class="flex justify-end gap-2">
            <button type="button" hlmBtn variant="outline" [disabled]="saving()" (click)="reset()">{{ 'admin.common.reset' | transloco }}</button>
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
export default class EmployerProfile {
  private readonly api = inject(EMPLOYER_API);
  private readonly transloco = inject(TranslocoService);

  protected readonly profile = rxResource({
    stream: () => this.api.me().pipe(switchMap((me) => this.api.profile(me.employerId))),
  });
  protected readonly loadError = computed(() => resourceProblem(this.profile.error()));

  protected readonly form = linkedSignal<ProfileForm>(() => toForm(this.profile.value()));
  protected readonly saving = signal(false);
  protected readonly saveError = signal<string | null>(null);
  protected readonly touched = signal(false);
  protected readonly nameInvalid = computed(() => this.touched() && !this.form().name.trim());

  protected patch<K extends keyof ProfileForm>(key: K, value: ProfileForm[K]): void {
    this.form.update((f) => ({ ...f, [key]: value }));
  }

  protected reset(): void {
    this.form.set(toForm(this.profile.value()));
    this.touched.set(false);
    this.saveError.set(null);
  }

  protected save(): void {
    this.touched.set(true);
    const id = this.profile.value()?.employerId;
    const f = this.form();
    if (!id || !f.name.trim() || this.saving()) return;
    const req: UpdateCompanyProfileRequest = {
      name: f.name.trim(),
      description: { text: f.description, language: f.descriptionLanguage },
      industryCode: f.industryCode.trim() || undefined,
      companySizeCode: f.companySizeCode.trim() || undefined,
      address: { governorate: f.governorate.trim() || undefined, locality: f.locality.trim() || undefined },
      website: f.website.trim() || undefined,
    };
    this.saving.set(true);
    this.saveError.set(null);
    this.api.updateProfile(id, req).subscribe({
      next: () => {
        this.saving.set(false);
        toast.success(this.transloco.translate('employer.profile.saved'));
        this.profile.reload();
      },
      error: (err: unknown) => {
        this.saving.set(false);
        this.saveError.set(problemDetail(err));
      },
    });
  }
}
