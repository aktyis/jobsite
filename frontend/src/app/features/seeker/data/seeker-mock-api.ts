import {
  AppNotification,
  JobCard,
  PageResponse,
  ProfileCompleteness,
  SavedSearch,
  SavedSearchRequest,
  SeekerApplication,
} from '@core/api/models';
import { SYNTHETIC_JOBS, syntheticSearch } from '@core/api/synthetic-jobs';
import { delay, Observable, of, throwError } from 'rxjs';

import type { SeekerApi, SeekerProfile, SeekerProfileEdit } from './seeker-api';

const LATENCY = 250;
const iso = (daysAgo: number) => new Date(Date.now() - daysAgo * 86_400_000).toISOString();
const isoDate = (daysAhead: number) => new Date(Date.now() + daysAhead * 86_400_000).toISOString().slice(0, 10);
const reply = <T>(value: T): Observable<T> => of(structuredClone(value)).pipe(delay(LATENCY));

/** In-memory seeker backend: stateful for the lifetime of the page. All data conforms to core/api/models. */
export class SeekerMockApi implements SeekerApi {
  private _profile: SeekerProfile = {
    jobSeekerId: '00000000-0000-4000-8000-000000000002',
    firstName: 'Omar',
    lastName: 'Khalil',
    email: 'seeker@jobsite.test',
    mobile: '+970591234567',
    gender: 'MALE',
    preferredLanguage: 'EN',
    bio: '',
    skills: ['SKILL_JAVA', 'SKILL_SQL'],
    preferences: {
      jobTypes: ['FULL_TIME'],
      industryCodes: [],
      locations: [{ governorate: 'PS-RBH', locality: 'Ramallah' }],
      salaryRange: { min: 1200, max: 2400, currency: 'USD' },
      workArrangements: ['HYBRID'],
    },
  };

  private readonly _applications: SeekerApplication[] = (
    [
      [0, 'SUBMITTED', 2],
      [3, 'IN_REVIEW', 6],
      [8, 'SHORTLISTED', 11],
      [12, 'REJECTED', 20],
      [1, 'WITHDRAWN', 30],
    ] as const
  ).map(([jobIndex, status, ago], i) => ({
    applicationId: `10000000-0000-4000-8000-00000000000${i + 1}`,
    jobPostingId: SYNTHETIC_JOBS[jobIndex].jobPostingId,
    jobTitle: SYNTHETIC_JOBS[jobIndex].title,
    jobTitleLanguage: 'EN' as const,
    employerName: SYNTHETIC_JOBS[jobIndex].companyName,
    submittedAt: iso(ago),
    status,
    lastStatusChangeAt: iso(Math.max(0, ago - 1)),
  }));

  private readonly _recommended: JobCard[] = syntheticSearch({ size: 40 })
    .items.sort((a, b) => (b.matchPercentage ?? 0) - (a.matchPercentage ?? 0))
    .slice(0, 6);

  private _savedSearches: SavedSearch[] = [
    {
      id: '30000000-0000-4000-8000-000000000001',
      name: 'Java jobs in Ramallah',
      criteria: { keywords: 'java', governorates: ['PS-RBH'], contractTypes: ['FULL_TIME'] },
      alertEnabled: true,
      alertDelivery: 'EMAIL',
      alertsSuspended: false,
      version: 0,
    },
  ];

  private _notifications: AppNotification[] = [
    {
      id: '40000000-0000-4000-8000-000000000001',
      type: 'APPLICATION_STATUS_CHANGED',
      category: 'APPLICATIONS',
      title: 'Your application was shortlisted',
      body: 'Nablus Telecom shortlisted you for Support Specialist.',
      actionPath: '/seeker/applications',
      createdAt: iso(0.2),
      readAt: null,
    },
    {
      id: '40000000-0000-4000-8000-000000000002',
      type: 'JOB_RECOMMENDATION',
      category: 'RECOMMENDATIONS',
      title: 'New recommended jobs',
      body: '2 new jobs match your profile this week.',
      actionPath: '/jobs',
      createdAt: iso(1),
      readAt: null,
    },
    {
      id: '40000000-0000-4000-8000-000000000003',
      type: 'PROFILE_NUDGE',
      category: 'ACCOUNT',
      title: 'Complete your profile',
      body: 'Add your education to get better matches.',
      actionPath: '/seeker/profile',
      createdAt: iso(4),
      readAt: iso(3),
    },
  ];

  profile(): Observable<SeekerProfile> {
    return reply(this._profile);
  }

  saveProfile(edit: SeekerProfileEdit): Observable<SeekerProfile> {
    if (!edit.firstName.trim() || !edit.lastName.trim()) {
      return throwError(() => new Error('First and last name are required.'));
    }
    this._profile = { ...this._profile, ...edit };
    return reply(this._profile);
  }

  completeness(): Observable<ProfileCompleteness> {
    const p = this._profile;
    const parts = [p.firstName, p.lastName, p.mobile, p.skills.length, p.preferences.locations?.length, p.bio];
    const percent = Math.round((parts.filter(Boolean).length / parts.length) * 100);
    return reply({ percent, nextMissingSection: p.bio ? undefined : 'SOCIAL_AND_BIO', nudgesDismissed: false });
  }

  applications(page: number, size: number): Observable<PageResponse<SeekerApplication>> {
    const items = this._applications.slice(page * size, page * size + size);
    return reply({ items, page, size, totalItems: this._applications.length });
  }

  recommendedJobs(): Observable<JobCard[]> {
    return reply(this._recommended);
  }

  savedSearches(): Observable<SavedSearch[]> {
    return reply(this._savedSearches);
  }

  createSavedSearch(request: SavedSearchRequest): Observable<SavedSearch> {
    if (!request.name?.trim()) return throwError(() => new Error('A name is required.'));
    const created: SavedSearch = {
      id: crypto.randomUUID(),
      name: request.name.trim(),
      criteria: { ...request.criteria },
      alertEnabled: request.alertEnabled ?? false,
      alertDelivery: request.alertDelivery ?? 'EMAIL',
      alertsSuspended: false,
      version: 0,
    };
    this._savedSearches = [created, ...this._savedSearches];
    return reply(created);
  }

  deleteSavedSearch(id: string): Observable<void> {
    this._savedSearches = this._savedSearches.filter((s) => s.id !== id);
    return reply(undefined);
  }

  notifications(page: number, size: number, unreadOnly: boolean): Observable<PageResponse<AppNotification>> {
    const all = this._notifications.filter((n) => !unreadOnly || !n.readAt);
    return reply({ items: all.slice(page * size, page * size + size), page, size, totalItems: all.length });
  }

  unreadCount(): Observable<number> {
    return reply(this._notifications.filter((n) => !n.readAt).length);
  }

  markRead(id: string): Observable<void> {
    this._notifications = this._notifications.map((n) => (n.id === id && !n.readAt ? { ...n, readAt: iso(0) } : n));
    return reply(undefined);
  }

  markAllRead(): Observable<void> {
    this._notifications = this._notifications.map((n) => (n.readAt ? n : { ...n, readAt: iso(0) }));
    return reply(undefined);
  }
}
