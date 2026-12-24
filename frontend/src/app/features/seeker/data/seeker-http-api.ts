import { ApiClient } from '@core/api/api-client';
import {
  AppNotification,
  JobCard,
  PageResponse,
  ProfileCompleteness,
  SavedSearch,
  SavedSearchRequest,
  SeekerApplication,
} from '@core/api/models';
import { catchError, forkJoin, map, Observable, of, switchMap } from 'rxjs';

import type { SeekerApi, SeekerProfile, SeekerProfileEdit } from './seeker-api';

function str(v: unknown): string {
  return typeof v === 'string' ? v : '';
}

/** `gender` is a `{code, label}` object in the live API (a bare code in older shapes). */
function genderCode(v: unknown): string {
  if (typeof v === 'string') return v;
  const code = (v as { code?: unknown } | null)?.code;
  return typeof code === 'string' ? code : '';
}

/** Item of GET /job-seekers/me/job-recommendations: only ids and match data, no job fields. */
interface Recommendation {
  jobPostingId: string;
  matchPercentage?: number;
}

/** Maps the untyped GET /job-seekers/me JSON onto the fields the UI uses (MyProfileDto in the backend). */
function toProfile(json: Record<string, unknown>): SeekerProfile {
  const skills = Array.isArray(json['skills']) ? (json['skills'] as Record<string, unknown>[]) : [];
  // The live response has flat salaryMin/salaryMax/currency; the request type uses a nested salaryRange.
  const raw = (json['preferences'] ?? {}) as Record<string, unknown>;
  const { salaryMin, salaryMax, currency, ...rest } = raw;
  const prefs = {
    ...rest,
    ...(typeof salaryMin === 'number' || typeof salaryMax === 'number'
      ? { salaryRange: { min: salaryMin as number, max: salaryMax as number, currency: typeof currency === 'string' ? currency : 'ILS' } }
      : {}),
  } as SeekerProfile['preferences'];
  return {
    jobSeekerId: str(json['jobSeekerId']),
    firstName: str(json['firstName']),
    lastName: str(json['lastName']),
    email: str(json['email']),
    mobile: str(json['mobile']),
    gender: genderCode(json['gender']) === 'MALE' ? 'MALE' : 'FEMALE',
    preferredLanguage: json['preferredLanguage'] === 'AR' ? 'AR' : 'EN',
    bio: str(json['bio']),
    skills: skills.map((s) => str(s['skillCode'] ?? s['code'] ?? s['name'])).filter(Boolean),
    preferences: prefs,
  };
}

/** Real REST implementation (needs a Keycloak-style bearer token in front of the API). */
export class SeekerHttpApi implements SeekerApi {
  constructor(
    private readonly _api: ApiClient,
    private readonly _lang: () => 'EN' | 'AR' = () => 'EN'
  ) {}

  profile(): Observable<SeekerProfile> {
    return this._api.get<Record<string, unknown>>('/job-seekers/me').pipe(map(toProfile));
  }

  saveProfile(edit: SeekerProfileEdit): Observable<SeekerProfile> {
    return this._api
      .put('/job-seekers/me/sections/PERSONAL', {
        firstName: edit.firstName,
        lastName: edit.lastName,
        gender: edit.gender,
        preferredLanguage: edit.preferredLanguage,
      })
      .pipe(
        switchMap(() => this._api.put('/job-seekers/me/preferences', edit.preferences)),
        switchMap(() => this.profile())
      );
  }

  completeness(): Observable<ProfileCompleteness> {
    return this._api.get('/job-seekers/me/completeness');
  }

  applications(page: number, size: number): Observable<PageResponse<SeekerApplication>> {
    return this._api.get('/job-seekers/me/applications', { page, size });
  }

  /** Recommendations carry only ids + match %: each job card is completed from the public job listing. */
  recommendedJobs(): Observable<JobCard[]> {
    return this._api.get<{ items?: Recommendation[] }>('/job-seekers/me/job-recommendations', { page: 0, size: 5 }).pipe(
      map((r) => r.items ?? []),
      switchMap((items) =>
        items.length
          ? forkJoin(
              items.map((rec) =>
                this._api.get<JobCard>(`/job-listings/${encodeURIComponent(rec.jobPostingId)}`, { lang: this._lang() }).pipe(
                  map((job): JobCard | null => ({ ...job, jobPostingId: rec.jobPostingId, matchPercentage: rec.matchPercentage })),
                  catchError(() => of(null as JobCard | null))
                )
              )
            ).pipe(map((cards) => cards.filter((c): c is JobCard => c !== null)))
          : of([] as JobCard[])
      )
    );
  }

  savedSearches(): Observable<SavedSearch[]> {
    return this._api.get('/saved-searches');
  }

  createSavedSearch(request: SavedSearchRequest): Observable<SavedSearch> {
    return this._api.post('/saved-searches', request);
  }

  deleteSavedSearch(id: string): Observable<void> {
    return this._api.delete(`/saved-searches/${encodeURIComponent(id)}`);
  }

  notifications(page: number, size: number, unreadOnly: boolean): Observable<PageResponse<AppNotification>> {
    return this._api.get('/notifications', { page, size, unreadOnly });
  }

  unreadCount(): Observable<number> {
    return this._api.get<{ count: number }>('/notifications/unread-count').pipe(map((r) => r.count));
  }

  markRead(id: string): Observable<void> {
    return this._api.post<void>(`/notifications/${encodeURIComponent(id)}/read`);
  }

  markAllRead(): Observable<void> {
    return this._api.post<unknown>('/notifications/read-all').pipe(map(() => undefined));
  }
}
