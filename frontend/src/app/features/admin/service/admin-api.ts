import { Observable } from 'rxjs';

import type {
  AccountSummary,
  AdminActionResult,
  AuditEntry,
  AuditFilter,
  FollowUp,
  ImportRun,
  ModerationCaseResult,
  ModerationRequest,
  OnboardedPartner,
  Page,
  PageQuery,
  PartnerSummary,
  PostingModerationHistory,
  PostingSummary,
  ReportTable,
  ReportType,
  VerificationQueueItem,
} from '../models';

export type EmployerAction = 'deactivation' | 'ban' | 'reinstatement' | 'verification-revocation';
export type SeekerAction = 'deactivation' | 'reactivation';
export type PartnerAction = 'approval' | 'suspension' | 'reinstatement';
export type VerificationAction = 'approval' | 'rejection' | 'contact' | 'return-to-review';

export interface ReportRange {
  from: string;
  to: string;
}

/** Back-office API contract implemented by the mock and the HTTP service. */
export abstract class AdminApi {
  abstract postings(q: PageQuery & { status?: string[] }): Observable<Page<PostingSummary>>;
  abstract postingHistory(id: string): Observable<PostingModerationHistory>;
  abstract moderate(req: ModerationRequest): Observable<ModerationCaseResult>;

  abstract employers(q: PageQuery & { status?: string }): Observable<Page<AccountSummary>>;
  abstract employerAction(id: string, action: EmployerAction, reason?: string): Observable<AdminActionResult>;
  abstract verificationQueue(q: PageQuery & { state?: string }): Observable<Page<VerificationQueueItem>>;
  abstract verificationAction(id: string, action: VerificationAction, text?: string): Observable<unknown>;

  abstract jobSeekers(q: PageQuery & { status?: string }): Observable<Page<AccountSummary>>;
  abstract seekerAction(id: string, action: SeekerAction, reason?: string): Observable<AdminActionResult>;

  abstract onboardedPartners(q: PageQuery): Observable<Page<OnboardedPartner>>;
  abstract partners(q: PageQuery): Observable<Page<PartnerSummary>>;
  abstract partnerAction(id: string, action: PartnerAction, reason?: string): Observable<AdminActionResult>;
  abstract partnerRecommend(id: string, recommended: boolean): Observable<AdminActionResult>;
  abstract importRun(partnerId: string, runId: string): Observable<ImportRun>;

  abstract auditEntries(q: PageQuery & AuditFilter): Observable<Page<AuditEntry>>;
  abstract followUps(q: PageQuery & { status?: string }): Observable<Page<FollowUp>>;
  abstract report(type: ReportType, range: ReportRange): Observable<ReportTable>;
  abstract reportCsv(type: ReportType, range: ReportRange): Observable<Blob>;
}

