import { Observable } from 'rxjs';

import type { Page, PageQuery } from '../../admin/models';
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

/** Employer area API contract implemented by the mock and the HTTP service. */
export abstract class EmployerApi {
  abstract me(): Observable<MyEmployer>;
  abstract profile(employerId: string): Observable<CompanyProfile>;
  abstract updateProfile(employerId: string, req: UpdateCompanyProfileRequest): Observable<CompanyProfile>;

  abstract postings(q: PageQuery & { status?: string[] }): Observable<Page<PostingListItem>>;
  abstract posting(id: string): Observable<JobPosting>;
  abstract createPosting(req: JobPostingRequest): Observable<PostingCreated>;
  abstract editPosting(id: string, version: number, req: JobPostingRequest): Observable<unknown>;
  abstract postingAction(id: string, action: PostingAction): Observable<unknown>;

  abstract applications(q: PageQuery & { status?: string; jobPostingId?: string }): Observable<Page<EmployerApplication>>;
  abstract changeApplicationStatus(applicationId: string, status: string): Observable<unknown>;

  abstract searchCandidates(req: CandidateSearchRequest, q: PageQuery): Observable<Page<CandidateCard>>;
}

/** Public taxonomy pickers (always the real endpoints: they need no login). */
export abstract class TaxonomyApi {
  abstract occupations(q: string, lang: 'ar' | 'en', limit?: number): Observable<Occupation[]>;
  abstract skills(q: string, lang: 'ar' | 'en', limit?: number): Observable<SkillItem[]>;
}
