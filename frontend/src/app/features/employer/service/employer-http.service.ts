import { HttpClient, HttpHeaders } from '@angular/common/http';
import { API_BASE } from '@core/api/api-config';

import type { Page, PageQuery } from '../../admin/models';
import { toParams } from '../../admin/service/paging';
import type {
  CandidateCard,
  CandidateSearchRequest,
  CompanyProfile,
  EmployerApplication,
  JobPosting,
  JobPostingRequest,
  MyEmployer,
  Occupation,
  PostingAction,
  PostingCreated,
  PostingListItem,
  SkillItem,
  UpdateCompanyProfileRequest,
} from '../models';
import { EmployerApi, TaxonomyApi } from './employer-api';

/** Real endpoints. Errors surface as RFC 7807 problem+json (see admin/ui/problem.ts). */
export class EmployerHttpService extends EmployerApi {
  constructor(private readonly http: HttpClient) {
    super();
  }

  me() {
    return this.http.get<MyEmployer>(`${API_BASE}/employers/me`);
  }
  profile(employerId: string) {
    return this.http.get<CompanyProfile>(`${API_BASE}/employers/${employerId}/profile`);
  }
  updateProfile(employerId: string, req: UpdateCompanyProfileRequest) {
    return this.http.put<CompanyProfile>(`${API_BASE}/employers/${employerId}/profile`, req);
  }

  postings(q: PageQuery & { status?: string[] }) {
    return this.http.get<Page<PostingListItem>>(`${API_BASE}/job-postings`, { params: toParams({ ...q }) });
  }
  posting(id: string) {
    return this.http.get<JobPosting>(`${API_BASE}/job-postings/${id}`);
  }
  createPosting(req: JobPostingRequest) {
    return this.http.post<PostingCreated>(`${API_BASE}/job-postings`, req);
  }
  editPosting(id: string, version: number, req: JobPostingRequest) {
    return this.http.put<unknown>(`${API_BASE}/job-postings/${id}`, req, { headers: new HttpHeaders({ 'If-Match': `"${version}"` }) });
  }
  postingAction(id: string, action: PostingAction) {
    return this.http.post<unknown>(`${API_BASE}/job-postings/${id}/${action}`, null);
  }

  applications(q: PageQuery & { status?: string; jobPostingId?: string }) {
    return this.http.get<Page<EmployerApplication>>(`${API_BASE}/employer-applications`, { params: toParams({ ...q }) });
  }
  changeApplicationStatus(applicationId: string, status: string) {
    return this.http.put<unknown>(`${API_BASE}/employer-applications/${applicationId}/status`, { status });
  }

  searchCandidates(req: CandidateSearchRequest, q: PageQuery) {
    return this.http.post<Page<CandidateCard>>(`${API_BASE}/candidate-searches`, req, { params: toParams({ ...q }) });
  }
}

export class TaxonomyHttpService extends TaxonomyApi {
  constructor(private readonly http: HttpClient) {
    super();
  }
  occupations(q: string, lang: 'ar' | 'en', limit = 10) {
    return this.http.get<Occupation[]>(`${API_BASE}/occupations`, { params: toParams({ q, lang, limit }) });
  }
  skills(q: string, lang: 'ar' | 'en', limit = 10) {
    return this.http.get<SkillItem[]>(`${API_BASE}/skills`, { params: toParams({ q, lang, limit }) });
  }
}
