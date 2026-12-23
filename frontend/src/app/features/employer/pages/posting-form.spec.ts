import { describe, expect, it } from 'vitest';

import { emptyForm, formFromPosting, toRequest, validatePosting } from './posting-form';

const occ = [{ code: 'OCC-1', label: 'Nurse' }];
const filled = () => ({ ...emptyForm(), title: 'Nurse', summary: 'Care for patients.' });

describe('posting form helpers', () => {
  it('requires title, summary and an occupation', () => {
    const errors = validatePosting(emptyForm(), []);
    expect(Object.keys(errors).sort()).toEqual(['occupation', 'summary', 'title']);
    expect(validatePosting(filled(), occ)).toEqual({});
  });

  it('checks ranges, justification, audience, deadline and link', () => {
    const f = { ...filled(), salaryMin: '900', salaryMax: '500', experienceMin: '5', experienceMax: '2', genderRequirement: 'MALE', visibility: 'TARGETED', deadline: '2020-01-01', externalLink: 'ftp://x' };
    const errors = validatePosting(f, occ, '2026-12-23');
    expect(errors).toMatchObject({ salaryMax: 'range', experienceMax: 'range', genderJustification: 'required', visibilityAudience: 'required', deadline: 'past', externalLink: 'url' });
  });

  it('builds the request from the generated schema fields', () => {
    const req = toRequest(
      { ...filled(), titleLanguage: 'AR', salaryMin: '400', salaryMax: '700', headcount: '3', languages: [{ language: 'EN', levelCode: 'B2' }, { language: 'AR', levelCode: ' ' }], visibility: 'PUBLIC', visibilityAudience: 'ignored' },
      occ,
      [{ code: 'SKL-1', label: 'First aid', importance: 'PREFERRED' }],
    );
    expect(req).toMatchObject({
      occupationCode: 'OCC-1',
      titleLanguage: 'AR',
      salaryMin: 400,
      salaryMax: 700,
      salaryCurrency: 'OMR',
      headcount: 3,
      requiredSkills: [{ skillCode: 'SKL-1', importance: 'PREFERRED' }],
      languageRequirements: [{ language: 'EN', levelCode: 'B2' }],
      visibilityAudience: undefined,
      genderJustification: undefined,
    });
  });

  it('round-trips a posting into form values', () => {
    const form = formFromPosting({ title: 'T', titleLanguage: 'AR', summary: 'S', summaryLanguage: 'AR', contractType: 'PART_TIME', workArrangement: 'ONLINE', genderRequirement: 'ANY', headcount: 2, languageRequirements: [{ language: 'AR', levelCode: 'C1' }], salaryMin: 100, salaryMax: null, autoClose: false, visibility: 'PRIVATE', experienceMin: 0, requiredSkills: [] } as never);
    expect(form).toMatchObject({ title: 'T', headcount: '2', salaryMin: '100', salaryMax: '', experienceMin: '0', visibility: 'PRIVATE' });
    expect(form.languages).toEqual([{ language: 'AR', levelCode: 'C1' }]);
  });
});
