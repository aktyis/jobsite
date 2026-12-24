import { delay, Observable } from 'rxjs';

import type { Page, PageQuery } from '../../admin/models';
import { mockProblem } from '../../admin/service/admin-mock.service';
import { paginate } from '../../admin/service/paging';
import {
  type CandidateCard,
  type CandidateSearchRequest,
  type CompanyProfile,
  type EmployerApplication,
  FINAL_APPLICATION_STATUSES,
  type JobPosting,
  type JobPostingRequest,
  type MyEmployer,
  type PostingAction,
  type PostingCreated,
  type PostingListItem,
  type UpdateCompanyProfileRequest,
} from '../models';
import { EmployerApi } from './employer-api';

const uuid = (n: number): string => `00000000-0000-4000-8000-${n.toString(16).padStart(12, '0')}`;
const ago = (days: number): string => new Date(Date.now() - days * 86_400_000).toISOString();
const inDays = (days: number): string => new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10);

const EMPLOYER_ID = uuid(100);

const TITLES: [string, 'EN' | 'AR', string, string][] = [
  ['Senior Java Developer', 'EN', 'OCC-2512', 'FULL_TIME'],
  ['مهندس موقع', 'AR', 'OCC-2142', 'FULL_TIME'],
  ['Warehouse Supervisor', 'EN', 'OCC-1324', 'FULL_TIME'],
  ['محاسب مالي', 'AR', 'OCC-2411', 'PART_TIME'],
  ['Marketing Intern', 'EN', 'OCC-2431', 'TRAINING'],
  ['Data Analyst', 'EN', 'OCC-2511', 'PROJECT_BASED'],
  ['فني كهرباء', 'AR', 'OCC-7411', 'FULL_TIME'],
  ['Customer Support Agent', 'EN', 'OCC-4222', 'PART_TIME'],
];
const STATUSES = ['ACTIVE', 'ACTIVE', 'DRAFT', 'PAUSED', 'ACTIVE', 'DRAFT', 'ARCHIVED', 'SUSPENDED'];

const SEEKERS: { id: string; skills: string[]; years: number; governorate: string; education: string }[] = [
  { id: uuid(2001), skills: ['SKL-JAVA', 'SKL-SQL', 'SKL-SPRING'], years: 6, governorate: 'Muscat', education: 'BACHELOR' },
  { id: uuid(2002), skills: ['SKL-ACCOUNTING', 'SKL-EXCEL'], years: 4, governorate: 'Dhofar', education: 'BACHELOR' },
  { id: uuid(2003), skills: ['SKL-JAVA', 'SKL-ANGULAR'], years: 2, governorate: 'Muscat', education: 'DIPLOMA' },
  { id: uuid(2004), skills: ['SKL-LOGISTICS', 'SKL-FORKLIFT'], years: 9, governorate: 'Al Batinah', education: 'SECONDARY' },
  { id: uuid(2005), skills: ['SKL-SQL', 'SKL-PYTHON', 'SKL-STATISTICS'], years: 3, governorate: 'Muscat', education: 'MASTER' },
  { id: uuid(2006), skills: ['SKL-CUSTOMER-SERVICE', 'SKL-ARABIC', 'SKL-ENGLISH'], years: 1, governorate: 'Ad Dakhiliyah', education: 'DIPLOMA' },
  { id: uuid(2007), skills: ['SKL-ELECTRICAL'], years: 12, governorate: 'Al Sharqiyah', education: 'DIPLOMA' },
  { id: uuid(2008), skills: ['SKL-MARKETING', 'SKL-ENGLISH'], years: 5, governorate: 'Dhofar', education: 'BACHELOR' },
];

export class EmployerMockService extends EmployerApi {
  private readonly latency: number;
  private counter = 1000;
  private employer: MyEmployer;
  private profileData: CompanyProfile;
  private postingRows: JobPosting[];
  private applicationRows: EmployerApplication[];

  constructor(latency = 120) {
    super();
    this.latency = latency;
    this.employer = {
      employerId: EMPLOYER_ID,
      companyName: 'Al-Noor Engineering Co.',
      status: 'ACTIVE',
      verificationStatus: 'VERIFIED',
      verifiedBadge: true,
      registrationStep: 'COMPLETED',
      members: [
        { userAccountId: uuid(5000), role: 'OWNER', addedAt: ago(190) },
        { userAccountId: uuid(5001), role: 'RECRUITER', addedAt: ago(120) },
      ],
      documents: [],
    };
    this.profileData = {
      employerId: EMPLOYER_ID,
      name: 'Al-Noor Engineering Co.',
      description: 'Engineering and construction services across the Sultanate. شركة هندسية رائدة.',
      descriptionLanguage: 'EN',
      industryCode: 'IND-CONSTRUCTION',
      companySizeCode: 'SIZE-51-200',
      governorate: 'Muscat',
      locality: 'Al Khuwair',
      website: 'https://alnoor.example.om',
      logoUrl: null,
      imageUrls: [],
      verifiedBadge: true,
    };
    this.postingRows = TITLES.map(([title, lang, occ, contract], i) => ({
      id: uuid(300 + i),
      status: STATUSES[i],
      sourceType: 'EMPLOYER',
      employerId: EMPLOYER_ID,
      title,
      titleLanguage: lang,
      summary: lang === 'AR' ? 'نبحث عن موظف متحمس للانضمام إلى فريقنا.' : 'We are looking for a motivated professional to join our team.',
      summaryLanguage: lang,
      occupationCode: occ,
      requiredSkills: [
        { skillCode: 'SKL-ENGLISH', importance: 'REQUIRED' },
        { skillCode: 'SKL-EXCEL', importance: 'PREFERRED' },
      ],
      contractType: contract,
      educationLevel: 'BACHELOR',
      experienceMin: 1,
      experienceMax: 5,
      workArrangement: i % 3 === 0 ? 'HYBRID' : 'PHYSICAL',
      governorate: 'Muscat',
      locality: 'Seeb',
      genderRequirement: 'ANY',
      genderJustification: null,
      headcount: 1 + (i % 3),
      languageRequirements: [{ language: 'EN', levelCode: 'B2' }],
      salaryMin: 400 + i * 50,
      salaryMax: 700 + i * 50,
      salaryCurrency: 'OMR',
      deadline: STATUSES[i] === 'ARCHIVED' ? null : inDays(10 + i * 4),
      autoClose: true,
      visibility: 'PUBLIC',
      visibilityAudience: null,
      externalLink: null,
      publishedAt: STATUSES[i] === 'DRAFT' ? null : ago(30 - i * 2),
      version: 1,
      flaggedCodes: i === 3 ? [{ codeType: 'SKILL', code: 'SKL-LEGACY', retiredInVersion: 4 }] : [],
    }));
    const seekerStatus = ['SUBMITTED', 'VIEWED', 'SHORTLISTED', 'HIRED', 'REJECTED', 'SUBMITTED', 'WITHDRAWN'];
    this.applicationRows = Array.from({ length: 14 }, (_, i) => {
      const p = this.postingRows[i % 5];
      return {
        applicationId: uuid(900 + i),
        jobPostingId: p.id,
        jobTitle: p.title,
        jobSeekerId: SEEKERS[i % SEEKERS.length].id,
        submittedAt: ago(14 - i),
        status: seekerStatus[i % seekerStatus.length],
        lastStatusChangeAt: ago(13 - i),
      };
    });
  }

  private reply<T>(fn: () => T): Observable<T> {
    return new Observable<T>((sub) => {
      try {
        sub.next(fn());
        sub.complete();
      } catch (e) {
        sub.error(e);
      }
    }).pipe(delay(this.latency));
  }

  me(): Observable<MyEmployer> {
    return this.reply(() => structuredClone(this.employer));
  }

  profile(employerId: string): Observable<CompanyProfile> {
    return this.reply(() => {
      this.assertEmployer(employerId);
      return structuredClone(this.profileData);
    });
  }

  updateProfile(employerId: string, req: UpdateCompanyProfileRequest): Observable<CompanyProfile> {
    return this.reply(() => {
      this.assertEmployer(employerId);
      if (req.name !== undefined && !req.name.trim()) throw mockProblem(400, 'VALIDATION_FAILED', 'name: must not be blank');
      const p = this.profileData;
      if (req.name) p.name = req.name.trim();
      if (req.description) {
        p.description = req.description.text ?? null;
        p.descriptionLanguage = req.description.language ?? p.descriptionLanguage;
      }
      if (req.industryCode !== undefined) p.industryCode = req.industryCode || null;
      if (req.companySizeCode !== undefined) p.companySizeCode = req.companySizeCode || null;
      if (req.address) {
        p.governorate = req.address.governorate ?? p.governorate;
        p.locality = req.address.locality ?? p.locality;
      }
      if (req.website !== undefined) p.website = req.website || null;
      this.employer.companyName = p.name;
      return structuredClone(p);
    });
  }

  private assertEmployer(id: string): void {
    if (id !== EMPLOYER_ID) throw mockProblem(404, 'EMPLOYER_NOT_FOUND', 'Employer not found.');
  }

  postings(q: PageQuery & { status?: string[] }): Observable<Page<PostingListItem>> {
    return this.reply(() => {
      const rows = this.postingRows
        .filter((p) => !q.status?.length || q.status.includes(p.status))
        .map<PostingListItem>((p) => ({
          id: p.id,
          title: p.title,
          status: p.status,
          sourceType: p.sourceType,
          deadline: p.deadline,
          publishedAt: p.publishedAt,
          hasFlaggedCodes: p.flaggedCodes.length > 0,
        }));
      return paginate(rows, q);
    });
  }

  posting(id: string): Observable<JobPosting> {
    return this.reply(() => structuredClone(this.find(id)));
  }

  private find(id: string): JobPosting {
    const p = this.postingRows.find((r) => r.id === id);
    if (!p) throw mockProblem(404, 'JOB_POSTING_NOT_FOUND', 'Job posting not found.');
    return p;
  }

  /** Mirrors the main validation rules of the API so the form's error display can be exercised. */
  private validate(req: JobPostingRequest): void {
    const bad = (detail: string) => mockProblem(400, 'VALIDATION_FAILED', detail);
    if (!req.title?.trim()) throw bad('title: is required');
    if (!req.summary?.trim()) throw bad('summary: is required');
    if (!req.occupationCode) throw bad('occupationCode: is required');
    if (!req.contractType) throw bad('contractType: is required');
    if (req.salaryMin != null && req.salaryMax != null && req.salaryMax < req.salaryMin) throw bad('salaryMax: must not be below salaryMin');
    if (req.experienceMin != null && req.experienceMax != null && req.experienceMax < req.experienceMin) throw bad('experienceMax: must not be below experienceMin');
    if (req.genderRequirement && req.genderRequirement !== 'ANY' && !req.genderJustification?.trim()) throw bad('genderJustification: is required for a gender requirement');
    if (req.deadline && req.deadline < new Date().toISOString().slice(0, 10)) throw bad('deadline: must not be in the past');
  }

  private apply(target: JobPosting, req: JobPostingRequest): void {
    Object.assign(target, {
      title: req.title ?? target.title,
      titleLanguage: req.titleLanguage ?? target.titleLanguage,
      summary: req.summary ?? target.summary,
      summaryLanguage: req.summaryLanguage ?? target.summaryLanguage,
      occupationCode: req.occupationCode ?? target.occupationCode,
      requiredSkills: (req.requiredSkills ?? []).map((s) => ({ skillCode: s.skillCode ?? '', importance: s.importance ?? 'REQUIRED' })),
      contractType: req.contractType ?? target.contractType,
      educationLevel: req.educationLevel ?? null,
      experienceMin: req.experienceMin ?? null,
      experienceMax: req.experienceMax ?? null,
      workArrangement: req.workArrangement ?? target.workArrangement,
      governorate: req.governorate ?? null,
      locality: req.locality ?? null,
      genderRequirement: req.genderRequirement ?? 'ANY',
      genderJustification: req.genderJustification ?? null,
      headcount: req.headcount ?? 1,
      languageRequirements: (req.languageRequirements ?? []).map((l) => ({ language: l.language ?? '', levelCode: l.levelCode ?? '' })),
      salaryMin: req.salaryMin ?? null,
      salaryMax: req.salaryMax ?? null,
      salaryCurrency: req.salaryCurrency ?? null,
      deadline: req.deadline ?? null,
      autoClose: req.autoClose ?? false,
      visibility: req.visibility ?? 'PUBLIC',
      visibilityAudience: req.visibilityAudience ?? null,
      externalLink: req.externalLink ?? null,
    });
  }

  createPosting(req: JobPostingRequest): Observable<PostingCreated> {
    return this.reply(() => {
      this.validate(req);
      const posting = { id: uuid(++this.counter), status: 'DRAFT', sourceType: 'EMPLOYER', employerId: EMPLOYER_ID, publishedAt: null, version: 1, flaggedCodes: [] } as unknown as JobPosting;
      this.apply(posting, req);
      this.postingRows = [posting, ...this.postingRows];
      return { id: posting.id, status: posting.status, version: posting.version, sourceType: posting.sourceType };
    });
  }

  editPosting(id: string, version: number, req: JobPostingRequest): Observable<unknown> {
    return this.reply(() => {
      const p = this.find(id);
      if (p.version !== version) throw mockProblem(409, 'JOB_POSTING_VERSION_CONFLICT', 'The posting was changed by someone else; reload and try again.');
      if (p.status === 'ARCHIVED' || p.status === 'SUSPENDED') throw mockProblem(409, 'JOB_POSTING_INVALID_STATE', `A ${p.status} posting cannot be edited.`);
      this.validate(req);
      this.apply(p, req);
      p.version += 1;
      return structuredClone(p);
    });
  }

  postingAction(id: string, action: PostingAction): Observable<unknown> {
    return this.reply(() => {
      const p = this.find(id);
      const allowed: Record<PostingAction, [string[], string]> = {
        publish: [['DRAFT'], 'ACTIVE'],
        pause: [['ACTIVE'], 'PAUSED'],
        resume: [['PAUSED'], 'ACTIVE'],
        archive: [['DRAFT', 'ACTIVE', 'PAUSED', 'EXPIRED'], 'ARCHIVED'],
      };
      const [from, to] = allowed[action];
      if (!from.includes(p.status)) throw mockProblem(409, 'JOB_POSTING_INVALID_STATE', `Cannot ${action} a ${p.status} posting.`);
      if (action === 'publish') {
        if (p.flaggedCodes.length) throw mockProblem(409, 'JOB_POSTING_RETIRED_CODES', 'The posting uses retired taxonomy codes; edit it first.');
        p.publishedAt = new Date().toISOString();
      }
      p.status = to;
      p.version += 1;
      return { id: p.id, status: p.status, version: p.version };
    });
  }

  applications(q: PageQuery & { status?: string; jobPostingId?: string }): Observable<Page<EmployerApplication>> {
    return this.reply(() => paginate(this.applicationRows.filter((a) => (!q.status || a.status === q.status) && (!q.jobPostingId || a.jobPostingId === q.jobPostingId)), q));
  }

  changeApplicationStatus(applicationId: string, status: string): Observable<unknown> {
    return this.reply(() => {
      const a = this.applicationRows.find((r) => r.applicationId === applicationId);
      if (!a) throw mockProblem(404, 'APPLICATION_NOT_FOUND', 'Application not found.');
      if (FINAL_APPLICATION_STATUSES.includes(a.status)) throw mockProblem(409, 'APPLICATION_INVALID_TRANSITION', `The application is already ${a.status}.`);
      a.status = status;
      a.lastStatusChangeAt = new Date().toISOString();
      return null;
    });
  }

  searchCandidates(req: CandidateSearchRequest, q: PageQuery): Observable<Page<CandidateCard>> {
    return this.reply(() => {
      const skills = req.skillCodes ?? [];
      const rows = SEEKERS.filter((s) => (req.minYearsExperience ?? 0) <= s.years && (!req.governorateCodes?.length || req.governorateCodes.includes(s.governorate)))
        .map<CandidateCard>((s) => {
          const matched = s.skills.filter((k) => skills.includes(k));
          const missing = skills.filter((k) => !s.skills.includes(k));
          const pct = skills.length ? Math.round((matched.length / skills.length) * 100) : 50;
          return {
            jobSeekerId: s.id,
            matchPercentage: pct,
            fit: pct >= 75 ? 'STRONG' : pct >= 40 ? 'PARTIAL' : 'WEAK',
            strengths: matched.map((k) => ({ criterion: 'SKILL', skillCode: k, trainingProgram: null })),
            gaps: missing.map((k) => ({ criterion: 'SKILL', skillCode: k, trainingProgram: null })),
            skillCodes: s.skills,
            educationLevelCode: s.education,
            totalExperienceYears: s.years,
            locations: [{ governorateCode: s.governorate }],
            salaryExpectation: { min: 450, max: 800, currency: 'OMR' },
            availability: s.years > 8 ? 'ONE_MONTH' : 'IMMEDIATE',
          };
        })
        .filter((c) => !skills.length || (c.matchPercentage ?? 0) > 0)
        .sort((a, b) => (b.matchPercentage ?? 0) - (a.matchPercentage ?? 0));
      return paginate(rows, q);
    });
  }
}
