import { HttpClient } from '@angular/common/http';
import { API_BASE } from '@core/api/api-config';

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
import { AdminApi, EmployerAction, PartnerAction, ReportRange, SeekerAction, VerificationAction } from './admin-api';
import { toParams } from './paging';

const ADMIN = `${API_BASE}/admin`;

/** Real endpoints. Errors surface as RFC 7807 problem+json in `HttpErrorResponse.error` (see ui/problem.ts). */
export class AdminHttpService extends AdminApi {
  constructor(private readonly http: HttpClient) {
    super();
  }

  postings(q: PageQuery & { status?: string[] }) {
    return this.http.get<Page<PostingSummary>>(`${ADMIN}/job-postings`, { params: toParams({ ...q }) });
  }
  postingHistory(id: string) {
    return this.http.get<PostingModerationHistory>(`${ADMIN}/job-postings/${id}/moderation-history`);
  }
  moderate(req: ModerationRequest) {
    return this.http.post<ModerationCaseResult>(`${ADMIN}/moderation-cases`, req);
  }

  employers(q: PageQuery & { status?: string }) {
    return this.http.get<Page<AccountSummary>>(`${ADMIN}/employers`, { params: toParams({ ...q }) });
  }
  employerAction(id: string, action: EmployerAction, reason?: string) {
    return this.http.post<AdminActionResult>(`${ADMIN}/employers/${id}/${action}`, reason === undefined ? null : { reason });
  }
  verificationQueue(q: PageQuery & { state?: string }) {
    return this.http.get<Page<VerificationQueueItem>>(`${ADMIN}/verification-queue`, { params: toParams({ ...q }) });
  }
  verificationAction(id: string, action: VerificationAction, text?: string) {
    const body = action === 'rejection' ? { reason: text } : action === 'contact' ? { note: text } : null;
    return this.http.post<unknown>(`${ADMIN}/verification-queue/${id}/${action}`, body);
  }

  jobSeekers(q: PageQuery & { status?: string }) {
    return this.http.get<Page<AccountSummary>>(`${ADMIN}/job-seekers`, { params: toParams({ ...q }) });
  }
  seekerAction(id: string, action: SeekerAction, reason?: string) {
    return this.http.post<AdminActionResult>(`${ADMIN}/job-seekers/${id}/${action}`, reason === undefined ? null : { reason });
  }

  onboardedPartners(q: PageQuery) {
    return this.http.get<Page<OnboardedPartner>>(`${ADMIN}/partners`, { params: toParams({ ...q }) });
  }
  partners(q: PageQuery) {
    return this.http.get<Page<PartnerSummary>>(`${API_BASE}/partners`, { params: toParams({ ...q }) });
  }
  partnerAction(id: string, action: PartnerAction, reason?: string) {
    return this.http.post<AdminActionResult>(`${ADMIN}/partners/${id}/${action}`, reason === undefined ? null : { reason });
  }
  partnerRecommend(id: string, recommended: boolean) {
    return this.http.post<AdminActionResult>(`${ADMIN}/partners/${id}/recommendation`, { recommended });
  }
  importRun(partnerId: string, runId: string) {
    return this.http.get<ImportRun>(`${API_BASE}/partners/${partnerId}/imports/${runId}`);
  }

  auditEntries(q: PageQuery & AuditFilter) {
    return this.http.get<Page<AuditEntry>>(`${ADMIN}/audit-entries`, { params: toParams({ ...q }) });
  }
  followUps(q: PageQuery & { status?: string }) {
    return this.http.get<Page<FollowUp>>(`${ADMIN}/follow-ups`, { params: toParams({ ...q }) });
  }
  report(type: ReportType, range: ReportRange) {
    return this.http.get<ReportTable>(`${ADMIN}/reports/${type}`, {
      params: toParams({ ...range }),
      headers: { Accept: 'application/json' },
    });
  }
  reportCsv(type: ReportType, range: ReportRange) {
    return this.http.get(`${ADMIN}/reports/${type}`, {
      params: toParams({ ...range }),
      headers: { Accept: 'text/csv' },
      responseType: 'blob',
    });
  }
}
