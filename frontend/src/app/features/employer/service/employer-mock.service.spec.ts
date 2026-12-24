import { HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { describe, expect, it } from 'vitest';

import type { JobPostingRequest } from '../models';
import { EmployerMockService } from './employer-mock.service';

const svc = () => new EmployerMockService(0);
const reject = async (p: Promise<unknown>): Promise<HttpErrorResponse> => {
  try {
    await p;
  } catch (e) {
    return e as HttpErrorResponse;
  }
  throw new Error('expected rejection');
};
const valid: JobPostingRequest = { title: 'QA Engineer', titleLanguage: 'EN', summary: 'Test our product.', summaryLanguage: 'EN', occupationCode: 'OCC-2519', contractType: 'FULL_TIME', headcount: 1 };

describe('EmployerMockService', () => {
  it('returns the employer account and profile', async () => {
    const s = svc();
    const me = await firstValueFrom(s.me());
    expect(me.verifiedBadge).toBe(true);
    const profile = await firstValueFrom(s.profile(me.employerId));
    expect(profile.name).toBe(me.companyName);
  });

  it('updates the profile and rejects a blank name', async () => {
    const s = svc();
    const { employerId } = await firstValueFrom(s.me());
    const err = await reject(firstValueFrom(s.updateProfile(employerId, { name: ' ' })));
    expect(err.status).toBe(400);
    const updated = await firstValueFrom(s.updateProfile(employerId, { name: 'شركة النور', description: { text: 'وصف', language: 'AR' }, website: 'https://x.example' }));
    expect(updated.name).toBe('شركة النور');
    expect(updated.descriptionLanguage).toBe('AR');
    expect((await firstValueFrom(s.me())).companyName).toBe('شركة النور');
  });

  it('creates a draft posting that shows up first in the list', async () => {
    const s = svc();
    const created = await firstValueFrom(s.createPosting(valid));
    expect(created.status).toBe('DRAFT');
    const list = await firstValueFrom(s.postings({ page: 0, size: 3 }));
    expect(list.items[0].id).toBe(created.id);
  });

  it('validates postings: salary range, gender justification and past deadline', async () => {
    const s = svc();
    expect((await reject(firstValueFrom(s.createPosting({ ...valid, salaryMin: 900, salaryMax: 500 })))).error.detail).toContain('salaryMax');
    expect((await reject(firstValueFrom(s.createPosting({ ...valid, genderRequirement: 'FEMALE' })))).error.detail).toContain('genderJustification');
    expect((await reject(firstValueFrom(s.createPosting({ ...valid, deadline: '2020-01-01' })))).error.detail).toContain('deadline');
    expect((await reject(firstValueFrom(s.createPosting({ ...valid, title: ' ' })))).status).toBe(400);
  });

  it('edits with optimistic locking (If-Match version)', async () => {
    const s = svc();
    const { id, version } = await firstValueFrom(s.createPosting(valid));
    await firstValueFrom(s.editPosting(id, version, { ...valid, title: 'Senior QA Engineer' }));
    const conflict = await reject(firstValueFrom(s.editPosting(id, version, { ...valid, title: 'Stale edit' })));
    expect(conflict.status).toBe(409);
    expect((await firstValueFrom(s.posting(id))).title).toBe('Senior QA Engineer');
  });

  it('publishes, pauses, resumes and archives, refusing invalid transitions', async () => {
    const s = svc();
    const { id } = await firstValueFrom(s.createPosting(valid));
    const early = await reject(firstValueFrom(s.postingAction(id, 'pause')));
    expect(early.status).toBe(409);
    await firstValueFrom(s.postingAction(id, 'publish'));
    expect((await firstValueFrom(s.posting(id))).status).toBe('ACTIVE');
    expect((await firstValueFrom(s.posting(id))).publishedAt).toBeTruthy();
    await firstValueFrom(s.postingAction(id, 'pause'));
    await firstValueFrom(s.postingAction(id, 'resume'));
    await firstValueFrom(s.postingAction(id, 'archive'));
    expect((await reject(firstValueFrom(s.postingAction(id, 'publish')))).status).toBe(409);
    expect((await reject(firstValueFrom(s.editPosting(id, 5, valid)))).status).toBe(409);
  });

  it('flags postings that use retired codes and only allows publishing a draft', async () => {
    const s = svc();
    const paused = (await firstValueFrom(s.postings({ page: 0, size: 50, status: ['PAUSED'] }))).items.find((p) => p.hasFlaggedCodes)!;
    expect(paused).toBeTruthy();
    expect((await reject(firstValueFrom(s.postingAction(paused.id, 'publish')))).status).toBe(409);
    expect((await firstValueFrom(s.posting(paused.id))).flaggedCodes[0].code).toBe('SKL-LEGACY');
  });

  it('changes application status and refuses to change a final one', async () => {
    const s = svc();
    const submitted = (await firstValueFrom(s.applications({ page: 0, size: 50, status: 'SUBMITTED' }))).items[0];
    await firstValueFrom(s.changeApplicationStatus(submitted.applicationId, 'SHORTLISTED'));
    await firstValueFrom(s.changeApplicationStatus(submitted.applicationId, 'HIRED'));
    const err = await reject(firstValueFrom(s.changeApplicationStatus(submitted.applicationId, 'REJECTED')));
    expect(err.status).toBe(409);
    expect(err.error.detail).toContain('HIRED');
    const hired = await firstValueFrom(s.applications({ page: 0, size: 50, status: 'HIRED' }));
    expect(hired.items.some((a) => a.applicationId === submitted.applicationId)).toBe(true);
  });

  it('ranks candidates by matched skills and applies experience and location filters', async () => {
    const s = svc();
    const res = await firstValueFrom(s.searchCandidates({ skillCodes: ['SKL-JAVA', 'SKL-SQL'] }, { page: 0, size: 10 }));
    const pcts = res.items.map((c) => c.matchPercentage ?? 0);
    expect(pcts).toEqual([...pcts].sort((a, b) => b - a));
    expect(res.items[0].strengths.map((x) => x.skillCode)).toContain('SKL-JAVA');
    const senior = await firstValueFrom(s.searchCandidates({ minYearsExperience: 8 }, { page: 0, size: 10 }));
    expect(senior.items.every((c) => (c.totalExperienceYears ?? 0) >= 8)).toBe(true);
    const dhofar = await firstValueFrom(s.searchCandidates({ governorateCodes: ['Dhofar'] }, { page: 0, size: 10 }));
    expect(dhofar.items.every((c) => c.locations[0].governorateCode === 'Dhofar')).toBe(true);
  });
});
