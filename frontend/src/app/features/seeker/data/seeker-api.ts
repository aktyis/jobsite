import { inject, InjectionToken } from '@angular/core';
import { ApiClient } from '@core/api/api-client';
import { LanguageService } from '@core/config/language-service';
import { USE_MOCK_API } from '@core/api/api-config';
import {
  AppNotification,
  JobCard,
  JobPreferenceRequest,
  PageResponse,
  ProfileCompleteness,
  SavedSearch,
  SavedSearchRequest,
  SeekerApplication,
} from '@core/api/models';
import { Observable } from 'rxjs';

import { SeekerHttpApi } from './seeker-http-api';
import { SeekerMockApi } from './seeker-mock-api';

/** GET /job-seekers/me is untyped (JsonNode) in the contract: this is the subset the UI edits/shows. */
export interface SeekerProfile {
  jobSeekerId: string;
  firstName: string;
  lastName: string;
  email: string;
  mobile: string;
  gender: 'FEMALE' | 'MALE';
  preferredLanguage: 'EN' | 'AR';
  bio: string;
  skills: string[];
  preferences: JobPreferenceRequest;
}

/** The part of the profile that can be edited (PUT /job-seekers/me/sections/PERSONAL + /preferences). */
export interface SeekerProfileEdit {
  firstName: string;
  lastName: string;
  gender: 'FEMALE' | 'MALE';
  preferredLanguage: 'EN' | 'AR';
  preferences: JobPreferenceRequest;
}

export interface SeekerApi {
  profile(): Observable<SeekerProfile>;
  saveProfile(edit: SeekerProfileEdit): Observable<SeekerProfile>;
  completeness(): Observable<ProfileCompleteness>;
  applications(page: number, size: number): Observable<PageResponse<SeekerApplication>>;
  recommendedJobs(): Observable<JobCard[]>;
  savedSearches(): Observable<SavedSearch[]>;
  createSavedSearch(request: SavedSearchRequest): Observable<SavedSearch>;
  deleteSavedSearch(id: string): Observable<void>;
  notifications(page: number, size: number, unreadOnly: boolean): Observable<PageResponse<AppNotification>>;
  unreadCount(): Observable<number>;
  markRead(id: string): Observable<void>;
  markAllRead(): Observable<void>;
}

/** Mock by default (no Keycloak locally); real HTTP when USE_MOCK_API is false. */
export const SEEKER_API = new InjectionToken<SeekerApi>('SEEKER_API', {
  providedIn: 'root',
  factory: () => {
    if (inject(USE_MOCK_API)) return new SeekerMockApi();
    const language = inject(LanguageService);
    return new SeekerHttpApi(inject(ApiClient), () => (language.currentLang() === 'ar' ? 'AR' : 'EN'));
  },
});
