import type { Schemas } from '@core/api/types';

/**
 * View models of the admin endpoints. The OpenAPI contract types these responses only as `object`, so the shapes
 * mirror the back-office `api/dto` records (AccountSummaryResponse, AdminActionResponse, ...). Request bodies
 * come from the generated schema (`Schemas`).
 */
export type ReasonRequest = Schemas['ReasonRequest'];
export type ModerationRequest = Schemas['ModerationRequest'];

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
}

export interface PageQuery {
  page: number;
  size: number;
}

export type StepOutcome = 'ACCEPTED' | 'REJECTED' | string;

/** One step of a composite admin action; a failing member step is independent and reported here. */
export interface AdminStep {
  action: string;
  targetId: string;
  auditEntryId: string | null;
  outcome: StepOutcome;
  ownerErrorCode: string | null;
}

export interface AdminActionResult {
  auditEntryId: string;
  outcome: StepOutcome;
  steps: AdminStep[];
}

export interface ModerationCaseResult extends AdminActionResult {
  moderationCaseId: string;
}

export interface AccountSummary {
  id: string;
  displayName: string;
  status: string;
  verificationStatus: string | null;
  memberCount: number;
  registeredAt: string;
}

export interface PostingSummary {
  jobPostingId: string;
  title: string;
  status: string;
  employerId: string;
  publishedAt: string | null;
}

export interface PostingStatusChange {
  sequence: number;
  fromStatus: string | null;
  toStatus: string;
  at: string;
  actorType: string;
  actorId: string | null;
}

export interface ModerationCaseDetail {
  id: string;
  decision: string;
  reasonCode: string | null;
  reason: string | null;
  outcome: string;
  ownerErrorCode: string | null;
  decidedAt: string;
}

export interface PostingModerationHistory {
  jobPostingId: string;
  statusHistory: PostingStatusChange[];
  cases: ModerationCaseDetail[];
}

export interface VerificationQueueItem {
  employerId: string;
  reason: string;
  state: string;
  enqueuedAt: string;
  lastOfficerId: string | null;
  lastActionAt: string | null;
}

export interface OnboardedPartner {
  partnerId: string;
  organizationName: string;
  onboardedAt: string;
}

export interface PartnerSummary {
  partnerId: string;
  organizationName: string;
  website: string | null;
  status: string;
  molRecommended: boolean;
  activeMappingVersion: number | null;
  registeredAt: string;
  approvedAt: string | null;
}

export interface ImportRowError {
  row?: number;
  code?: string;
  message?: string;
}

export interface ImportRun {
  importRunId: string;
  status: string;
  ignoreUnchangedHash: boolean;
  totalRows: number;
  accepted: number;
  rejected: number;
  unchanged: number;
  queuedAt: string | null;
  startedAt: string | null;
  finishedAt: string | null;
  rowErrors: ImportRowError[];
}

export interface AuditEntry {
  id: string;
  adminId: string;
  action: string;
  targetType: string;
  targetId: string;
  reason: string | null;
  before: string | null;
  after: string | null;
  outcome: string;
  ownerErrorCode: string | null;
  source: string;
  correlationId: string | null;
  at: string;
}

export interface AuditFilter {
  adminId?: string;
  action?: string;
  targetType?: string;
  targetId?: string;
  from?: string;
  to?: string;
}

export interface FollowUp {
  id: string;
  correlationId: string;
  action: string;
  targetUserAccountId: string;
  adminId: string;
  status: string;
  attempts: number;
  nextAttemptAt: string | null;
  lastErrorCode: string | null;
  createdAt: string;
}

export interface ReportTable {
  columns: string[];
  rows: string[][];
}

export const REPORT_TYPES = [
  'POSTINGS_BY_GOVERNORATE',
  'POSTINGS_BY_REGION',
  'POSTINGS_BY_OCCUPATION',
  'POSTINGS_BY_CONTRACT_TYPE',
  'POSTINGS_BY_SOURCE',
  'POSTINGS_BY_SECTOR',
  'POSTINGS_BY_INDUSTRY',
  'REGISTRATIONS',
  'TOP_SEARCHES',
  'JOB_INTERACTIONS',
  'SYSTEM_METRICS',
] as const;
export type ReportType = (typeof REPORT_TYPES)[number];

export const MODERATION_REASON_CODES = [
  'INAPPROPRIATE_CONTENT',
  'MISLEADING_OR_FRAUDULENT',
  'DISCRIMINATORY_REQUIREMENT',
  'POLITICALLY_SENSITIVE_CONTENT',
  'LABOR_LAW_VIOLATION',
  'POLICY_VIOLATION',
] as const;
export const MODERATION_DECISIONS = ['SUSPEND', 'REMOVE', 'REINSTATE'] as const;
export type ModerationDecision = (typeof MODERATION_DECISIONS)[number];

export const AUDIT_ACTIONS = [
  'APPROVE_EMPLOYER_VERIFICATION',
  'REJECT_EMPLOYER_VERIFICATION',
  'MARK_EMPLOYER_CONTACTED',
  'RETURN_EMPLOYER_TO_MANUAL_REVIEW',
  'REVOKE_EMPLOYER_VERIFICATION',
  'DEACTIVATE_JOB_SEEKER',
  'REACTIVATE_JOB_SEEKER',
  'DEACTIVATE_EMPLOYER',
  'BAN_EMPLOYER',
  'REINSTATE_EMPLOYER',
  'SUSPEND_JOB_POSTING',
  'REMOVE_JOB_POSTING',
  'REINSTATE_JOB_POSTING',
  'APPROVE_PARTNER',
  'SET_PARTNER_RECOMMENDED',
  'SUSPEND_PARTNER',
  'REINSTATE_PARTNER',
  'DOWNLOAD_REPORT',
] as const;
export const AUDIT_TARGET_TYPES = [
  'JOB_SEEKER',
  'EMPLOYER',
  'USER_ACCOUNT',
  'JOB_POSTING',
  'SYSTEM_SETTING',
  'MATCHING_POLICY',
  'TAXONOMY',
  'PARTNER',
  'REPORT',
] as const;

/** The contract sets no length for a reason (the API only rejects a blank one); these are UI guard rails. */
export const REASON_MIN = 5;
export const REASON_MAX = 500;

export const POSTING_STATUSES = ['DRAFT', 'ACTIVE', 'PAUSED', 'EXPIRED', 'ARCHIVED', 'SUSPENDED'] as const;
