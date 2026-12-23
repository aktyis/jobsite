import type { Schemas } from './types';

/**
 * Response shapes of the public/seeker endpoints.
 *
 * The OpenAPI contract types most responses as a bare `object` (only request bodies and a few DTOs are typed), so
 * the response shapes below mirror the backend DTO records (verified against the running API). Request bodies and
 * the typed DTOs are re-exported from the generated schema.
 */

export type Language = 'EN' | 'AR';

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
}

export interface JobCard {
  jobPostingId: string;
  title: string;
  companyName: string;
  logoUrl?: string;
  hasVerifiedBadge: boolean;
  governorate?: string;
  locality?: string;
  workArrangement?: string;
  contractType?: string;
  salaryMin?: number;
  salaryMax?: number;
  salaryCurrency?: string;
  deadline?: string;
  publishedAt?: string;
  postingSourceType?: string;
  sourceName?: string;
  backlinkUrl?: string;
  matchPercentage?: number;
}

export interface JobDetail extends JobCard {
  summary?: string;
  skillCodes?: string[];
  educationLevel?: string;
  experienceMin?: number;
  experienceMax?: number;
  occupationCode?: string;
  sectorCode?: string;
  seo?: { title?: string; description?: string; canonicalPath?: string };
}

export interface HomepageJobs {
  latest: JobCard[];
  featured: JobCard[];
}

export interface JobSearchResult {
  items: JobCard[];
  total: number;
  page: number;
  size: number;
  recommendedForYou: JobCard[];
  suggestions: { type: string; value: string }[];
  activeFilters: Record<string, unknown>;
  matchDegraded: boolean;
  expansionDegraded: boolean;
}

export interface FilterValue {
  code: string;
  label: string;
}

export interface JobFilterValues {
  governorates: FilterValue[];
  sectors: FilterValue[];
  skills: FilterValue[];
  educationLevels: FilterValue[];
  contractTypes: FilterValue[];
  trainings: FilterValue[];
}

export interface JobSearchParams {
  keywords?: string;
  governorates?: string[];
  sectors?: string[];
  contractTypes?: string[];
  skills?: string[];
  educationLevel?: string;
  salaryMin?: number;
  postedWithin?: string;
  sort?: string;
  page?: number;
  size?: number;
}

export interface Media {
  type: 'IMAGE' | 'VIDEO' | 'EMBED' | 'PLACEHOLDER';
  url?: string;
  altText?: string;
  captionsUrl?: string;
  transcript?: string;
}

export interface NewsSummary {
  ref: string;
  slug: string;
  kind: 'NEWS' | 'CAREER_ADVICE';
  language: Language;
  title: string;
  summary: string;
  categories: string[];
  tags: string[];
  publishedAt: string;
}

export interface NewsDetail extends NewsSummary {
  availableLanguages: Language[];
  bodyHtml: string;
  media: Media[];
  updatedAt: string;
}

export interface HelpSummary {
  ref: string;
  slug: string;
  kind: 'FAQ' | 'HELP' | 'LAW_REGULATION' | 'CONTRACT_TYPE';
  title: string;
  topic: string;
  language: Language;
  lastUpdatedAt: string;
}

export interface HelpDetail extends HelpSummary {
  availableLanguages: Language[];
  bodyHtml: string;
  media: Media[];
}

/** GET /occupations returns a plain array. */
export interface Occupation {
  code: string;
  labelAr: string;
  labelEn: string;
  parent?: string | null;
  status: string;
  replacedBy?: string | null;
}

/** GET /skills returns a plain array. */
export interface Skill {
  code: string;
  labelAr: string;
  labelEn: string;
  skillType: string;
  status: string;
  replacedBy?: string | null;
  synonyms: { language: string; term: string }[];
  lastChangedInVersion: number;
}

export interface PasswordPolicy {
  minLength: number;
  requireUpper: boolean;
  requireLower: boolean;
  requireDigit: boolean;
  requireSymbol: boolean;
}

// ---- seeker area ----

export type ApplicationStatus = string;

export interface SeekerApplication {
  applicationId: string;
  jobPostingId: string;
  jobTitle: string;
  jobTitleLanguage: string;
  employerName: string;
  submittedAt: string;
  status: ApplicationStatus;
  lastStatusChangeAt: string;
}

export interface SavedSearchCriteria {
  keywords?: string;
  governorates?: string[];
  sectors?: string[];
  salaryMin?: number;
  salaryMax?: number;
  contractTypes?: string[];
  postedWithin?: string;
  deadlineBefore?: string;
  skills?: string[];
  educationLevel?: string;
  trainings?: string[];
  experienceMin?: number;
  experienceMax?: number;
}

export interface SavedSearch {
  id: string;
  name: string;
  criteria: SavedSearchCriteria;
  alertEnabled: boolean;
  alertDelivery: string;
  alertsSuspended: boolean;
  version: number;
}

export type SavedSearchRequest = Schemas['SavedSearchRequest'];
export type JobPreferenceRequest = Schemas['JobPreferenceRequest'];
export type ProfileCompleteness = Schemas['ProfileCompletenessDto'];
export type RegisterJobSeekerRequest = Schemas['RegisterJobSeekerRequest'];

export interface AppNotification {
  id: string;
  type: string;
  category: string;
  title: string;
  body: string;
  actionPath?: string;
  createdAt: string;
  readAt?: string | null;
}
