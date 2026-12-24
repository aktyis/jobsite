import { HttpErrorResponse } from '@angular/common/http';
import { delay, map, Observable, throwError } from 'rxjs';

import type {
  AccountSummary,
  AdminActionResult,
  AdminStep,
  AuditEntry,
  AuditFilter,
  FollowUp,
  ImportRun,
  ModerationCaseDetail,
  ModerationCaseResult,
  ModerationRequest,
  OnboardedPartner,
  Page,
  PageQuery,
  PartnerSummary,
  PostingModerationHistory,
  PostingStatusChange,
  PostingSummary,
  ReportTable,
  ReportType,
  VerificationQueueItem,
} from '../models';
import { AdminApi, EmployerAction, PartnerAction, ReportRange, SeekerAction, VerificationAction } from './admin-api';
import { paginate } from './paging';

const uuid = (n: number): string => `00000000-0000-4000-8000-${n.toString(16).padStart(12, '0')}`;
const ago = (days: number): string => new Date(Date.now() - days * 86_400_000).toISOString();

/** Builds a problem+json style error like the API does. */
export function mockProblem(status: number, code: string, detail: string): HttpErrorResponse {
  return new HttpErrorResponse({
    status,
    error: { type: `urn:jobsite:problem:${code}`, title: status === 404 ? 'Not Found' : 'Conflict', status, detail, code },
  });
}

interface EmployerRow extends AccountSummary {
  /** Member user accounts of the employer; used to build the per-member steps of composite actions. */
  members: string[];
  /** Members whose identity-access step is rejected by the owner (simulates an IAM outage). */
  failingMembers: string[];
}

const EMPLOYER_NAMES = [
  'Al-Noor Engineering Co.',
  'شركة الأفق للتقنية',
  'Gulf Logistics LLC',
  'مستشفى الشفاء',
  'Muscat Hospitality Group',
  'مجموعة النخيل للإنشاءات',
  'Sahara Retail',
  'Oman Digital Labs',
  'مؤسسة الرواد التعليمية',
  'Blue Dune Energy',
];
const SEEKER_NAMES = [
  'Aisha Al-Harthy',
  'خالد المعمري',
  'Salim Al-Busaidi',
  'فاطمة الزدجالي',
  'Omar Al-Rawahi',
  'مريم البلوشي',
  'Yusuf Al-Kindi',
  'Huda Al-Siyabi',
  'علي الهنائي',
  'Noor Al-Balushi',
  'Zainab Al-Lawati',
  'ناصر الشكيلي',
];
const POSTING_TITLES = [
  'Senior Java Developer',
  'ممرض / ممرضة',
  'Warehouse Supervisor',
  'Marketing Specialist',
  'محاسب مالي',
  'Site Engineer',
  'Customer Support Agent',
  'مدرس لغة إنجليزية',
  'Data Analyst',
  'Chef de Partie',
  'Electrician',
  'Receptionist',
];

export class AdminMockService extends AdminApi {
  private readonly latency: number;
  private employerRows: EmployerRow[];
  private seekerRows: AccountSummary[];
  private postingRows: PostingSummary[];
  private histories = new Map<string, { changes: PostingStatusChange[]; cases: ModerationCaseDetail[] }>();
  private queue: VerificationQueueItem[];
  private partnerRows: PartnerSummary[];
  private audit: AuditEntry[];
  private followUpRows: FollowUp[];
  private counter = 1000;

  constructor(latency = 120) {
    super();
    this.latency = latency;
    this.employerRows = EMPLOYER_NAMES.map((name, i) => ({
      id: uuid(100 + i),
      displayName: name,
      status: i === 6 ? 'BANNED' : i === 8 ? 'DEACTIVATED_BY_ADMIN' : 'ACTIVE',
      verificationStatus: i % 3 === 0 ? 'VERIFIED' : i % 3 === 1 ? 'PENDING_REVIEW' : 'UNVERIFIED',
      memberCount: 1 + (i % 3),
      registeredAt: ago(200 - i * 17),
      members: Array.from({ length: 1 + (i % 3) }, (_, m) => uuid(5000 + i * 10 + m)),
      failingMembers: i === 2 ? [uuid(5000 + 2 * 10 + 1)] : [],
    }));
    this.seekerRows = SEEKER_NAMES.map((name, i) => ({
      id: uuid(200 + i),
      displayName: name,
      status: i === 3 || i === 9 ? 'DEACTIVATED_BY_ADMIN' : 'ACTIVE',
      verificationStatus: null,
      memberCount: 1,
      registeredAt: ago(120 - i * 7),
    }));
    this.postingRows = POSTING_TITLES.map((title, i) => ({
      jobPostingId: uuid(300 + i),
      title,
      status: i % 6 === 0 ? 'SUSPENDED' : i % 6 === 5 ? 'ARCHIVED' : 'ACTIVE',
      employerId: this.employerRows[i % this.employerRows.length].id,
      publishedAt: ago(40 - i * 3),
    }));
    for (const p of this.postingRows) {
      this.histories.set(p.jobPostingId, {
        changes: [
          { sequence: 1, fromStatus: null, toStatus: 'DRAFT', at: ago(50), actorType: 'EMPLOYER', actorId: p.employerId },
          { sequence: 2, fromStatus: 'DRAFT', toStatus: 'ACTIVE', at: p.publishedAt ?? ago(40), actorType: 'EMPLOYER', actorId: p.employerId },
        ],
        cases: [],
      });
    }
    this.queue = [0, 1, 4, 7].map((i, n) => ({
      employerId: this.employerRows[i].id,
      reason: n % 2 ? 'DOCUMENT_UNCLEAR' : 'NEW_REGISTRATION',
      state: n === 2 ? 'CONTACTED' : 'PENDING',
      enqueuedAt: ago(9 - n),
      lastOfficerId: n === 2 ? uuid(9001) : null,
      lastActionAt: n === 2 ? ago(1) : null,
    }));
    this.partnerRows = [
      ['Gulf Jobs Network', 'ACTIVE', true, 2],
      ['Tamkeen Careers', 'PENDING_APPROVAL', false, null],
      ['مكتب التوظيف الوطني', 'ACTIVE', false, 1],
      ['Horizon Staffing', 'SUSPENDED', false, 3],
    ].map(([name, status, rec, ver], i) => ({
      partnerId: uuid(400 + i),
      organizationName: name as string,
      website: `https://partner${i + 1}.example.org`,
      status: status as string,
      molRecommended: rec as boolean,
      activeMappingVersion: ver as number | null,
      registeredAt: ago(150 - i * 20),
      approvedAt: status === 'PENDING_APPROVAL' ? null : ago(140 - i * 20),
    }));
    const actions = ['APPROVE_EMPLOYER_VERIFICATION', 'BAN_EMPLOYER', 'SUSPEND_JOB_POSTING', 'DEACTIVATE_JOB_SEEKER', 'APPROVE_PARTNER', 'DOWNLOAD_REPORT'];
    const targets = ['EMPLOYER', 'EMPLOYER', 'JOB_POSTING', 'JOB_SEEKER', 'PARTNER', 'REPORT'];
    this.audit = Array.from({ length: 46 }, (_, i) => ({
      id: uuid(600 + i),
      adminId: uuid(9000 + (i % 3)),
      action: actions[i % actions.length],
      targetType: targets[i % targets.length],
      targetId: uuid(100 + (i % 10)),
      reason: i % 6 === 5 ? null : 'Policy review outcome documented in case notes.',
      before: i % 2 ? 'ACTIVE' : null,
      after: i % 2 ? 'SUSPENDED' : null,
      outcome: i % 11 === 4 ? 'PARTIAL' : 'ACCEPTED',
      ownerErrorCode: i % 11 === 4 ? 'IAM_STEP_REJECTED' : null,
      source: 'ADMIN_API',
      correlationId: uuid(700 + i),
      at: ago(i * 0.7),
    }));
    this.followUpRows = Array.from({ length: 7 }, (_, i) => ({
      id: uuid(800 + i),
      correlationId: uuid(700 + i),
      action: i % 2 ? 'DISABLE_USER_ACCOUNT' : 'ENABLE_USER_ACCOUNT',
      targetUserAccountId: uuid(5000 + i),
      adminId: uuid(9000),
      status: i < 4 ? 'PENDING' : i === 4 ? 'DONE' : 'GAVE_UP',
      attempts: i < 4 ? i + 1 : 5,
      nextAttemptAt: i < 4 ? new Date(Date.now() + (i + 1) * 600_000).toISOString() : null,
      lastErrorCode: i === 4 ? null : 'IAM_UNAVAILABLE',
      createdAt: ago(2 + i),
    }));
  }

  private reply<T>(value: T | (() => T)): Observable<T> {
    return new Observable<T>((sub) => {
      try {
        const v = typeof value === 'function' ? (value as () => T)() : value;
        sub.next(v);
        sub.complete();
      } catch (e) {
        sub.error(e);
      }
    }).pipe(delay(this.latency));
  }

  private id(): string {
    return uuid(++this.counter);
  }

  private record(action: string, targetType: string, targetId: string, reason: string | null, outcome = 'ACCEPTED'): AuditEntry {
    const entry: AuditEntry = {
      id: this.id(),
      adminId: uuid(9000),
      action,
      targetType,
      targetId,
      reason,
      before: null,
      after: null,
      outcome,
      ownerErrorCode: null,
      source: 'ADMIN_API',
      correlationId: this.id(),
      at: new Date().toISOString(),
    };
    this.audit = [entry, ...this.audit];
    return entry;
  }

  private result(action: string, targetType: string, targetId: string, reason: string | null, extra: AdminStep[] = []): AdminActionResult {
    const main = this.record(action, targetType, targetId, reason);
    const first: AdminStep = { action, targetId, auditEntryId: main.id, outcome: 'ACCEPTED', ownerErrorCode: null };
    const steps = [first, ...extra];
    const failed = extra.some((s) => s.outcome === 'REJECTED');
    main.outcome = failed ? 'PARTIAL' : 'ACCEPTED';
    return { auditEntryId: main.id, outcome: main.outcome, steps };
  }

  private requireReason(reason: string | undefined): string {
    if (!reason || !reason.trim()) throw mockProblem(400, 'BACK_OFFICE_REASON_REQUIRED', 'A reason is required for this action.');
    return reason.trim();
  }

  // ----- moderation -----
  postings(q: PageQuery & { status?: string[] }): Observable<Page<PostingSummary>> {
    return this.reply(() => {
      const rows = this.postingRows.filter((p) => !q.status?.length || q.status.includes(p.status));
      return paginate(rows, q);
    });
  }

  postingHistory(id: string): Observable<PostingModerationHistory> {
    return this.reply(() => {
      const h = this.histories.get(id);
      if (!h) throw mockProblem(404, 'JOB_POSTING_NOT_FOUND', 'Job posting not found.');
      return { jobPostingId: id, statusHistory: h.changes, cases: h.cases };
    });
  }

  moderate(req: ModerationRequest): Observable<ModerationCaseResult> {
    return this.reply(() => {
      const posting = this.postingRows.find((p) => p.jobPostingId === req.jobPostingId);
      if (!posting || !req.decision) throw mockProblem(404, 'JOB_POSTING_NOT_FOUND', 'Job posting not found.');
      if (req.decision !== 'REINSTATE') {
        if (!req.reasonCode) throw mockProblem(400, 'VALIDATION_FAILED', 'A reason code is required.');
        this.requireReason(req.reason);
      }
      const to = req.decision === 'SUSPEND' ? 'SUSPENDED' : req.decision === 'REMOVE' ? 'ARCHIVED' : 'ACTIVE';
      if (posting.status === to) throw mockProblem(409, 'POSTING_INVALID_STATE', `The posting is already ${to}.`);
      const h = this.histories.get(posting.jobPostingId)!;
      h.changes.push({ sequence: h.changes.length + 1, fromStatus: posting.status, toStatus: to, at: new Date().toISOString(), actorType: 'ADMIN', actorId: uuid(9000) });
      const action = `${req.decision}_JOB_POSTING`;
      const res = this.result(action, 'JOB_POSTING', posting.jobPostingId, req.reason ?? null);
      const caseId = this.id();
      h.cases.push({ id: caseId, decision: req.decision, reasonCode: req.reasonCode ?? null, reason: req.reason ?? null, outcome: 'ACCEPTED', ownerErrorCode: null, decidedAt: new Date().toISOString() });
      posting.status = to;
      return { moderationCaseId: caseId, ...res };
    });
  }

  // ----- employers -----
  employers(q: PageQuery & { status?: string }): Observable<Page<AccountSummary>> {
    return this.reply(() => paginate(this.employerRows.filter((e) => !q.status || e.status === q.status).map(({ members, failingMembers, ...rest }) => (void members, void failingMembers, rest)), q));
  }

  employerAction(id: string, action: EmployerAction, reason?: string): Observable<AdminActionResult> {
    return this.reply(() => {
      const e = this.employerRows.find((r) => r.id === id);
      if (!e) throw mockProblem(404, 'EMPLOYER_NOT_FOUND', 'Employer not found.');
      if (action !== 'reinstatement') this.requireReason(reason);
      const names: Record<EmployerAction, [string, string]> = {
        deactivation: ['DEACTIVATE_EMPLOYER', 'DEACTIVATED_BY_ADMIN'],
        ban: ['BAN_EMPLOYER', 'BANNED'],
        reinstatement: ['REINSTATE_EMPLOYER', 'ACTIVE'],
        'verification-revocation': ['REVOKE_EMPLOYER_VERIFICATION', e.status],
      };
      const [audit, next] = names[action];
      if (action === 'reinstatement' && e.status === 'ACTIVE') throw mockProblem(409, 'EMPLOYER_INVALID_STATE', 'The employer is already active.');
      if ((action === 'ban' || action === 'deactivation') && e.status !== 'ACTIVE') throw mockProblem(409, 'EMPLOYER_INVALID_STATE', `The employer is ${e.status}.`);
      const memberAction = action === 'reinstatement' ? 'ENABLE_USER_ACCOUNT' : 'DISABLE_USER_ACCOUNT';
      const steps: AdminStep[] =
        action === 'verification-revocation'
          ? []
          : e.members.map((m) => {
              const fails = e.failingMembers.includes(m);
              return { action: memberAction, targetId: m, auditEntryId: this.id(), outcome: fails ? 'REJECTED' : 'ACCEPTED', ownerErrorCode: fails ? 'IAM_UNAVAILABLE' : null };
            });
      e.status = next;
      if (action === 'verification-revocation') e.verificationStatus = 'REVOKED';
      return this.result(audit, 'EMPLOYER', id, reason?.trim() ?? null, steps);
    });
  }

  verificationQueue(q: PageQuery & { state?: string }): Observable<Page<VerificationQueueItem>> {
    return this.reply(() => paginate(this.queue.filter((i) => !q.state || i.state === q.state), q));
  }

  verificationAction(id: string, action: VerificationAction, text?: string): Observable<unknown> {
    return this.reply(() => {
      const item = this.queue.find((i) => i.employerId === id);
      if (!item) throw mockProblem(404, 'VERIFICATION_CASE_NOT_FOUND', 'No open verification case for this employer.');
      const employer = this.employerRows.find((e) => e.id === id);
      if (action === 'rejection') this.requireReason(text);
      if (action === 'approval' || action === 'rejection') {
        this.queue = this.queue.filter((i) => i.employerId !== id);
        if (employer) employer.verificationStatus = action === 'approval' ? 'VERIFIED' : 'REJECTED';
        this.record(action === 'approval' ? 'APPROVE_EMPLOYER_VERIFICATION' : 'REJECT_EMPLOYER_VERIFICATION', 'EMPLOYER', id, text ?? null);
      } else if (action === 'contact') {
        item.state = 'CONTACTED';
        item.lastActionAt = new Date().toISOString();
        this.record('MARK_EMPLOYER_CONTACTED', 'EMPLOYER', id, text ?? null);
      } else {
        item.state = 'PENDING';
        this.record('RETURN_EMPLOYER_TO_MANUAL_REVIEW', 'EMPLOYER', id, null);
      }
      return { employerId: id, state: item.state };
    });
  }

  // ----- job seekers -----
  jobSeekers(q: PageQuery & { status?: string }): Observable<Page<AccountSummary>> {
    return this.reply(() => paginate(this.seekerRows.filter((s) => !q.status || s.status === q.status), q));
  }

  seekerAction(id: string, action: SeekerAction, reason?: string): Observable<AdminActionResult> {
    return this.reply(() => {
      const s = this.seekerRows.find((r) => r.id === id);
      if (!s) throw mockProblem(404, 'JOB_SEEKER_NOT_FOUND', 'Job seeker not found.');
      if (action === 'deactivation') {
        this.requireReason(reason);
        if (s.status !== 'ACTIVE') throw mockProblem(409, 'JOB_SEEKER_INVALID_STATE', 'The job seeker is not active.');
        s.status = 'DEACTIVATED_BY_ADMIN';
        return this.result('DEACTIVATE_JOB_SEEKER', 'JOB_SEEKER', id, reason!.trim(), [{ action: 'DISABLE_USER_ACCOUNT', targetId: uuid(5900), auditEntryId: this.id(), outcome: 'ACCEPTED', ownerErrorCode: null }]);
      }
      if (s.status === 'ACTIVE') throw mockProblem(409, 'JOB_SEEKER_INVALID_STATE', 'The job seeker is already active.');
      s.status = 'ACTIVE';
      return this.result('REACTIVATE_JOB_SEEKER', 'JOB_SEEKER', id, null);
    });
  }

  // ----- partners -----
  onboardedPartners(q: PageQuery): Observable<Page<OnboardedPartner>> {
    return this.reply(() => paginate(this.partnerRows.map((p) => ({ partnerId: p.partnerId, organizationName: p.organizationName, onboardedAt: p.registeredAt })), q));
  }

  partners(q: PageQuery): Observable<Page<PartnerSummary>> {
    return this.reply(() => paginate(this.partnerRows, q));
  }

  partnerAction(id: string, action: PartnerAction, reason?: string): Observable<AdminActionResult> {
    return this.reply(() => {
      const p = this.partnerRows.find((r) => r.partnerId === id);
      if (!p) throw mockProblem(404, 'PARTNER_NOT_FOUND', 'Partner not found.');
      if (action === 'suspension') {
        this.requireReason(reason);
        p.status = 'SUSPENDED';
        return this.result('SUSPEND_PARTNER', 'PARTNER', id, reason!.trim());
      }
      if (action === 'approval') {
        if (p.status !== 'PENDING_APPROVAL') throw mockProblem(409, 'PARTNER_INVALID_STATE', 'Only a pending partner can be approved.');
        p.status = 'ACTIVE';
        p.approvedAt = new Date().toISOString();
        return this.result('APPROVE_PARTNER', 'PARTNER', id, null);
      }
      if (p.status !== 'SUSPENDED') throw mockProblem(409, 'PARTNER_INVALID_STATE', 'Only a suspended partner can be reinstated.');
      p.status = 'ACTIVE';
      return this.result('REINSTATE_PARTNER', 'PARTNER', id, null);
    });
  }

  partnerRecommend(id: string, recommended: boolean): Observable<AdminActionResult> {
    return this.reply(() => {
      const p = this.partnerRows.find((r) => r.partnerId === id);
      if (!p) throw mockProblem(404, 'PARTNER_NOT_FOUND', 'Partner not found.');
      p.molRecommended = recommended;
      return this.result('SET_PARTNER_RECOMMENDED', 'PARTNER', id, null);
    });
  }

  importRun(partnerId: string, runId: string): Observable<ImportRun> {
    if (!this.partnerRows.some((p) => p.partnerId === partnerId)) return throwError(() => mockProblem(404, 'PARTNER_NOT_FOUND', 'Partner not found.'));
    return this.reply(() => {
      const n = parseInt(runId.slice(-2), 16) || 7;
      const total = 120 + n;
      const rejected = n % 9;
      return {
        importRunId: runId,
        status: n % 5 === 0 ? 'FAILED' : 'COMPLETED',
        ignoreUnchangedHash: false,
        totalRows: total,
        accepted: total - rejected - 10,
        rejected,
        unchanged: 10,
        queuedAt: ago(1),
        startedAt: ago(1),
        finishedAt: ago(0.99),
        rowErrors: Array.from({ length: rejected }, (_, i) => ({ row: 3 + i * 7, code: 'IMPORT_FIELD_INVALID', message: 'Field "deadline" must be an ISO date.' })),
      };
    });
  }

  // ----- audit, follow-ups, reports -----
  auditEntries(q: PageQuery & AuditFilter): Observable<Page<AuditEntry>> {
    return this.reply(() => {
      const from = q.from ? Date.parse(q.from) : -Infinity;
      const to = q.to ? Date.parse(q.to) : Infinity;
      const rows = this.audit.filter(
        (a) =>
          (!q.adminId || a.adminId === q.adminId) &&
          (!q.action || a.action === q.action) &&
          (!q.targetType || a.targetType === q.targetType) &&
          (!q.targetId || a.targetId.includes(q.targetId)) &&
          Date.parse(a.at) >= from &&
          Date.parse(a.at) <= to,
      );
      return paginate(rows, q);
    });
  }

  followUps(q: PageQuery & { status?: string }): Observable<Page<FollowUp>> {
    return this.reply(() => paginate(this.followUpRows.filter((f) => !q.status || f.status === q.status), q));
  }

  report(type: ReportType, range: ReportRange): Observable<ReportTable> {
    return this.reply(() => {
      if (Date.parse(range.from) > Date.parse(range.to)) throw mockProblem(400, 'VALIDATION_FAILED', 'The start of the range must not be after its end.');
      return this.table(type);
    });
  }

  reportCsv(type: ReportType, range: ReportRange): Observable<Blob> {
    return this.report(type, range).pipe(
      map((t) => {
        const csv = [t.columns, ...t.rows].map((r) => r.map((c) => `"${c.replaceAll('"', '""')}"`).join(',')).join('\r\n');
        return new Blob([csv], { type: 'text/csv;charset=utf-8' });
      }),
    );
  }

  private table(type: ReportType): ReportTable {
    const rows = (labels: string[], seed: number): string[][] => labels.map((l, i) => [l, String(((i + 3) * seed * 7) % 90 + 10)]);
    switch (type) {
      case 'REGISTRATIONS':
        return { columns: ['month', 'job_seekers', 'employers'], rows: ['2026-07', '2026-08', '2026-09', '2026-10', '2026-11', '2026-12'].map((m, i) => [m, String(120 + i * 35), String(14 + i * 4)]) };
      case 'TOP_SEARCHES':
        return { columns: ['term', 'count'], rows: rows(['nurse', 'مهندس', 'driver', 'accountant', 'مبرمج', 'teacher'], 13) };
      case 'JOB_INTERACTIONS':
        return { columns: ['interaction', 'count'], rows: [['JOB_VIEWED', '5120'], ['JOB_SAVED', '830'], ['JOB_APPLIED', '412']] };
      case 'SYSTEM_METRICS':
        return { columns: ['metric', 'value'], rows: [['active_postings', '186'], ['active_employers', '64'], ['active_job_seekers', '1290'], ['applications_today', '37']] };
      case 'POSTINGS_BY_GOVERNORATE':
      case 'POSTINGS_BY_REGION':
        return { columns: ['governorate', 'postings'], rows: rows(['Muscat', 'Dhofar', 'Al Batinah', 'Ad Dakhiliyah', 'Musandam', 'Al Sharqiyah'], 11) };
      case 'POSTINGS_BY_CONTRACT_TYPE':
        return { columns: ['contract_type', 'postings'], rows: [['FULL_TIME', '120'], ['PART_TIME', '34'], ['TRAINING', '18'], ['PROJECT_BASED', '14']] };
      case 'POSTINGS_BY_SOURCE':
        return { columns: ['source', 'postings'], rows: [['EMPLOYER', '140'], ['PARTNER', '46']] };
      default:
        return { columns: ['category', 'postings'], rows: rows(['Health', 'Construction', 'ICT', 'Education', 'Hospitality', 'Logistics'], 17) };
    }
  }
}
