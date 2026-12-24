import type { Schemas } from '@core/api/types';

/**
 * View models of the employer endpoints. The contract types these responses only as `object`, so the shapes mirror the
 * API records (MyEmployerResponse, CompanyProfileResponse, JobPostingResponse, EmployerApplicationResponse,
 * CandidateCardResponse, OccupationResponse, SkillResponse). Request bodies come from the generated schema.
 */
export type JobPostingRequest = Schemas['JobPostingRequest'];
export type UpdateCompanyProfileRequest = Schemas['UpdateCompanyProfileRequest'];
export type CandidateSearchRequest = Schemas['CandidateSearchRequest'];

export interface EmployerMember {
  userAccountId: string;
  role: string;
  addedAt: string;
}

export interface MyEmployer {
  employerId: string;
  companyName: string;
  status: string;
  verificationStatus: string;
  verifiedBadge: boolean;
  registrationStep: string;
  members: EmployerMember[];
  documents: unknown[];
}

export interface CompanyProfile {
  employerId: string;
  name: string;
  description: string | null;
  descriptionLanguage: string | null;
  industryCode: string | null;
  companySizeCode: string | null;
  governorate: string | null;
  locality: string | null;
  website: string | null;
  logoUrl: string | null;
  imageUrls: string[];
  verifiedBadge: boolean;
}

export interface PostingListItem {
  id: string;
  title: string;
  status: string;
  sourceType: string;
  deadline: string | null;
  publishedAt: string | null;
  hasFlaggedCodes: boolean;
}

export interface RequiredSkillView {
  skillCode: string;
  importance: 'REQUIRED' | 'PREFERRED' | string;
}

export interface JobPosting {
  id: string;
  status: string;
  sourceType: string;
  employerId: string | null;
  title: string;
  titleLanguage: 'AR' | 'EN' | string;
  summary: string;
  summaryLanguage: 'AR' | 'EN' | string;
  occupationCode: string;
  requiredSkills: RequiredSkillView[];
  contractType: string;
  educationLevel: string | null;
  experienceMin: number | null;
  experienceMax: number | null;
  workArrangement: string;
  governorate: string | null;
  locality: string | null;
  genderRequirement: string;
  genderJustification: string | null;
  headcount: number;
  languageRequirements: { language: string; levelCode: string }[];
  salaryMin: number | null;
  salaryMax: number | null;
  salaryCurrency: string | null;
  deadline: string | null;
  autoClose: boolean;
  visibility: string;
  visibilityAudience: string | null;
  externalLink: string | null;
  publishedAt: string | null;
  version: number;
  flaggedCodes: { codeType: string; code: string; retiredInVersion: number }[];
}

export interface PostingCreated {
  id: string;
  status: string;
  version: number;
  sourceType: string;
}

export type PostingAction = 'publish' | 'pause' | 'resume' | 'archive';

export interface EmployerApplication {
  applicationId: string;
  jobPostingId: string;
  jobTitle: string;
  jobSeekerId: string;
  submittedAt: string;
  status: string;
  lastStatusChangeAt: string;
}

export interface InsightItem {
  criterion: string;
  skillCode: string | null;
  trainingProgram: string | null;
}

export interface CandidateCard {
  jobSeekerId: string;
  matchPercentage: number | null;
  fit: string | null;
  strengths: InsightItem[];
  gaps: InsightItem[];
  skillCodes: string[];
  educationLevelCode: string | null;
  totalExperienceYears: number | null;
  locations: { governorateCode?: string | null; localityCode?: string | null }[];
  salaryExpectation: { min?: number; max?: number; currency?: string } | null;
  availability: string | null;
}

export interface Occupation {
  code: string;
  labelAr: string;
  labelEn: string;
  parent: string | null;
  status: string;
  replacedBy: string | null;
}

export interface SkillItem {
  code: string;
  labelAr: string;
  labelEn: string;
  skillType: string | null;
  status: string;
}

export const POSTING_STATUSES = ['DRAFT', 'ACTIVE', 'PAUSED', 'EXPIRED', 'ARCHIVED', 'SUSPENDED'] as const;
export const APPLICATION_STATUSES = ['SUBMITTED', 'VIEWED', 'SHORTLISTED', 'HIRED', 'REJECTED', 'WITHDRAWN', 'CLOSED'] as const;
/** Statuses an employer can move an application to (the others are set by the seeker or the system). */
export const EMPLOYER_APPLICATION_TARGETS = ['VIEWED', 'SHORTLISTED', 'HIRED', 'REJECTED'] as const;
export const FINAL_APPLICATION_STATUSES = ['HIRED', 'REJECTED', 'WITHDRAWN', 'CLOSED'];
export const CONTRACT_TYPES = ['FULL_TIME', 'PART_TIME', 'TRAINING', 'PROJECT_BASED'] as const;
export const WORK_ARRANGEMENTS = ['PHYSICAL', 'ONLINE', 'HYBRID'] as const;
export const GENDER_REQUIREMENTS = ['ANY', 'MALE', 'FEMALE'] as const;
export const VISIBILITIES = ['PUBLIC', 'PRIVATE', 'TARGETED'] as const;
