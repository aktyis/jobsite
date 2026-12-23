import { HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { describe, expect, it } from 'vitest';

import { AdminMockService } from './admin-mock.service';

const svc = () => new AdminMockService(0);
const reject = async (p: Promise<unknown>): Promise<HttpErrorResponse> => {
  try {
    await p;
  } catch (e) {
    return e as HttpErrorResponse;
  }
  throw new Error('expected rejection');
};

describe('AdminMockService', () => {
  it('pages results and reports the total', async () => {
    const page = await firstValueFrom(svc().employers({ page: 1, size: 4 }));
    expect(page.items.length).toBe(4);
    expect(page.page).toBe(1);
    expect(page.totalItems).toBe(10);
  });

  it('filters job seekers by status', async () => {
    const page = await firstValueFrom(svc().jobSeekers({ page: 0, size: 50, status: 'DEACTIVATED_BY_ADMIN' }));
    expect(page.items.length).toBeGreaterThan(0);
    expect(page.items.every((s) => s.status === 'DEACTIVATED_BY_ADMIN')).toBe(true);
  });

  it('requires a reason to ban and answers with a problem detail', async () => {
    const s = svc();
    const first = (await firstValueFrom(s.employers({ page: 0, size: 1 }))).items[0];
    const err = await reject(firstValueFrom(s.employerAction(first.id, 'ban', '  ')));
    expect(err.status).toBe(400);
    expect(err.error.code).toBe('BACK_OFFICE_REASON_REQUIRED');
    expect(err.error.detail).toContain('reason');
  });

  it('reports each member step of a ban independently (one rejected, others accepted)', async () => {
    const s = svc();
    const employers = (await firstValueFrom(s.employers({ page: 0, size: 50, status: 'ACTIVE' }))).items;
    const withFailure = employers.find((e) => e.displayName.startsWith('Gulf Logistics'))!;
    const res = await firstValueFrom(s.employerAction(withFailure.id, 'ban', 'Repeated fraudulent postings'));
    const memberSteps = res.steps.filter((x) => x.action === 'DISABLE_USER_ACCOUNT');
    expect(memberSteps.length).toBe(withFailure.memberCount);
    expect(memberSteps.some((x) => x.outcome === 'REJECTED' && x.ownerErrorCode === 'IAM_UNAVAILABLE')).toBe(true);
    expect(memberSteps.some((x) => x.outcome === 'ACCEPTED')).toBe(true);
    expect(res.steps[0].action).toBe('BAN_EMPLOYER');
    expect(res.outcome).toBe('PARTIAL');
    // the employer is now banned and cannot be banned again
    const again = await reject(firstValueFrom(s.employerAction(withFailure.id, 'ban', 'second try please')));
    expect(again.status).toBe(409);
  });

  it('records moderation decisions, status history and audit entries', async () => {
    const s = svc();
    const target = (await firstValueFrom(s.postings({ page: 0, size: 50, status: ['ACTIVE'] }))).items[0];
    const noCode = await reject(firstValueFrom(s.moderate({ jobPostingId: target.jobPostingId, decision: 'SUSPEND', reason: 'Misleading salary claims' })));
    expect(noCode.status).toBe(400);
    const res = await firstValueFrom(s.moderate({ jobPostingId: target.jobPostingId, decision: 'SUSPEND', reasonCode: 'MISLEADING_OR_FRAUDULENT', reason: 'Misleading salary claims' }));
    expect(res.outcome).toBe('ACCEPTED');
    expect(res.moderationCaseId).toBeTruthy();
    const history = await firstValueFrom(s.postingHistory(target.jobPostingId));
    expect(history.statusHistory.at(-1)?.toStatus).toBe('SUSPENDED');
    expect(history.cases[0].reasonCode).toBe('MISLEADING_OR_FRAUDULENT');
    const audit = await firstValueFrom(s.auditEntries({ page: 0, size: 5, action: 'SUSPEND_JOB_POSTING', targetId: target.jobPostingId }));
    expect(audit.items[0].reason).toBe('Misleading salary claims');
    const second = await reject(firstValueFrom(s.moderate({ jobPostingId: target.jobPostingId, decision: 'SUSPEND', reasonCode: 'POLICY_VIOLATION', reason: 'Another reason here' })));
    expect(second.status).toBe(409);
  });

  it('filters the audit log by action, target type and date range', async () => {
    const s = svc();
    const byAction = await firstValueFrom(s.auditEntries({ page: 0, size: 100, action: 'BAN_EMPLOYER' }));
    expect(byAction.items.length).toBeGreaterThan(0);
    expect(byAction.items.every((a) => a.action === 'BAN_EMPLOYER')).toBe(true);
    const from = new Date(Date.now() - 3 * 86_400_000).toISOString();
    const recent = await firstValueFrom(s.auditEntries({ page: 0, size: 100, from }));
    expect(recent.items.length).toBeGreaterThan(0);
    expect(recent.items.every((a) => a.at >= from)).toBe(true);
    const all = await firstValueFrom(s.auditEntries({ page: 0, size: 100 }));
    expect(recent.totalItems).toBeLessThan(all.totalItems);
  });

  it('lists follow-ups by status with retry information', async () => {
    const pending = await firstValueFrom(svc().followUps({ page: 0, size: 20, status: 'PENDING' }));
    expect(pending.items.length).toBeGreaterThan(0);
    expect(pending.items.every((f) => f.status === 'PENDING' && f.nextAttemptAt && f.attempts >= 1)).toBe(true);
  });

  it('rejects a report range whose start is after its end and exports CSV otherwise', async () => {
    const s = svc();
    const err = await reject(firstValueFrom(s.report('REGISTRATIONS', { from: '2026-12-01T00:00:00Z', to: '2026-01-01T00:00:00Z' })));
    expect(err.status).toBe(400);
    const table = await firstValueFrom(s.report('REGISTRATIONS', { from: '2026-01-01T00:00:00Z', to: '2026-12-01T00:00:00Z' }));
    expect(table.columns).toContain('job_seekers');
    const blob = await firstValueFrom(s.reportCsv('REGISTRATIONS', { from: '2026-01-01T00:00:00Z', to: '2026-12-01T00:00:00Z' }));
    const text = await blob.text();
    expect(text.split('\r\n')[0]).toBe('"month","job_seekers","employers"');
    expect(blob.type).toContain('text/csv');
  });

  it('moves a partner through approval, recommendation and suspension', async () => {
    const s = svc();
    const pending = (await firstValueFrom(s.partners({ page: 0, size: 10 }))).items.find((p) => p.status === 'PENDING_APPROVAL')!;
    await firstValueFrom(s.partnerAction(pending.partnerId, 'approval'));
    await firstValueFrom(s.partnerRecommend(pending.partnerId, true));
    const afterApproval = (await firstValueFrom(s.partners({ page: 0, size: 10 }))).items.find((p) => p.partnerId === pending.partnerId)!;
    expect(afterApproval.status).toBe('ACTIVE');
    expect(afterApproval.molRecommended).toBe(true);
    const err = await reject(firstValueFrom(s.partnerAction(pending.partnerId, 'suspension')));
    expect(err.error.code).toBe('BACK_OFFICE_REASON_REQUIRED');
    await firstValueFrom(s.partnerAction(pending.partnerId, 'suspension', 'Importing duplicated postings'));
  });

  it('answers a missing import run partner with a 404 problem', async () => {
    const err = await reject(firstValueFrom(svc().importRun('00000000-0000-4000-8000-0000000000ff', '00000000-0000-4000-8000-000000000001')));
    expect(err.status).toBe(404);
  });
});
