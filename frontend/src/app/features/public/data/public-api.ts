import { inject, Service } from '@angular/core';
import { ApiClient } from '@core/api/api-client';
import {
  HelpDetail,
  HelpSummary,
  HomepageJobs,
  JobDetail,
  JobFilterValues,
  JobSearchParams,
  JobSearchResult,
  NewsDetail,
  NewsSummary,
  Occupation,
  PageResponse,
  PasswordPolicy,
  Skill,
} from '@core/api/models';
import { LanguageService } from '@core/config/language-service';
import { Observable } from 'rxjs';

/** Public (anonymous) endpoints. These always hit the real API through the dev proxy. */
@Service()
export class PublicApi {
  private readonly _api = inject(ApiClient);
  private readonly _language = inject(LanguageService);

  /** Content language follows the UI language (API expects EN / AR). */
  public readonly lang = (): 'EN' | 'AR' => (this._language.currentLang() === 'ar' ? 'AR' : 'EN');

  homepageJobs(limit = 6): Observable<HomepageJobs> {
    return this._api.get('/homepage-jobs', { limit });
  }

  searchJobs(params: JobSearchParams): Observable<JobSearchResult> {
    return this._api.get('/job-listings', { ...params, lang: this.lang() });
  }

  jobDetail(id: string, lang = this.lang()): Observable<JobDetail> {
    return this._api.get(`/job-listings/${encodeURIComponent(id)}`, { lang });
  }

  jobFilterValues(lang = this.lang()): Observable<JobFilterValues> {
    return this._api.get('/job-filter-values', { lang });
  }

  latestNews(limit = 3, lang = this.lang()): Observable<NewsSummary[]> {
    return this._api.get('/news-articles/latest', { limit, lang });
  }

  searchNews(q: string, page: number, size: number, lang = this.lang()): Observable<PageResponse<NewsSummary>> {
    return this._api.get('/news-articles', { q, page, size, lang });
  }

  newsArticle(slug: string, lang = this.lang()): Observable<NewsDetail> {
    return this._api.get(`/news-articles/${encodeURIComponent(slug)}`, { lang });
  }

  searchHelp(query: { q: string; kind: string; page: number; size: number }): Observable<PageResponse<HelpSummary>> {
    return this._api.get('/help-articles', { ...query, lang: this.lang() });
  }

  helpArticle(refOrSlug: string, lang = this.lang()): Observable<HelpDetail> {
    return this._api.get(`/help-articles/${encodeURIComponent(refOrSlug)}`, { lang });
  }

  /** `q` must be 1..100 characters (the API answers 400 otherwise). */
  searchOccupations(q: string, limit = 20): Observable<Occupation[]> {
    return this._api.get('/occupations', { q, limit });
  }

  searchSkills(q: string, limit = 20): Observable<Skill[]> {
    return this._api.get('/skills', { q, limit });
  }

  passwordPolicy(): Observable<PasswordPolicy> {
    return this._api.get('/password-policy');
  }
}
