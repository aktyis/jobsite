import { FilterValue, HomepageJobs, JobCard, JobDetail, JobFilterValues, JobSearchParams, JobSearchResult } from './models';

/**
 * Synthetic job postings for the local demo. The real database has no postings, so when the synthetic-jobs flag is on
 * the public job pages fall back to this deterministic dataset (ids start with `syn-`).
 */
const GOVERNORATES: FilterValue[] = [
  { code: 'PS-RBH', label: 'Ramallah and Al-Bireh' },
  { code: 'PS-NBS', label: 'Nablus' },
  { code: 'PS-JEN', label: 'Jenin' },
  { code: 'PS-TKM', label: 'Tulkarm' },
  { code: 'PS-QQA', label: 'Qalqilya' },
  { code: 'PS-SLT', label: 'Salfit' },
  { code: 'PS-TBS', label: 'Tubas' },
  { code: 'PS-JRH', label: 'Jericho and Al-Aghwar' },
  { code: 'PS-BTH', label: 'Bethlehem' },
  { code: 'PS-HBN', label: 'Hebron' },
];
const SECTORS: FilterValue[] = [
  { code: 'ICT', label: 'Information technology' },
  { code: 'HEALTH', label: 'Health care' },
  { code: 'EDU', label: 'Education and training' },
  { code: 'FIN', label: 'Finance and accounting' },
  { code: 'CONSTR', label: 'Construction and engineering' },
  { code: 'RETAIL', label: 'Retail and hospitality' },
  { code: 'LOGI', label: 'Logistics and transport' },
  { code: 'AGRI', label: 'Agriculture and food' },
];
const SKILLS: FilterValue[] = [
  { code: 'JAVA', label: 'Java' },
  { code: 'ANGULAR', label: 'Angular' },
  { code: 'SQL', label: 'SQL' },
  { code: 'EXCEL', label: 'Excel' },
  { code: 'ACCOUNTING', label: 'Accounting' },
  { code: 'NURSING', label: 'Nursing' },
  { code: 'TEACHING', label: 'Teaching' },
  { code: 'AUTOCAD', label: 'AutoCAD' },
  { code: 'SALES', label: 'Sales' },
  { code: 'ENGLISH', label: 'English' },
];
const EDUCATION: FilterValue[] = [
  { code: 'SECONDARY', label: 'Secondary' },
  { code: 'DIPLOMA', label: 'Diploma' },
  { code: 'BACHELOR', label: 'Bachelor' },
  { code: 'MASTER', label: 'Master' },
];
const CONTRACTS = ['FULL_TIME', 'PART_TIME', 'TRAINING', 'PROJECT_BASED'];
const ARRANGEMENTS = ['ON_SITE', 'HYBRID', 'REMOTE'];

interface Seed {
  title: string;
  sector: string;
  skills: string[];
  edu: string;
  company: number;
  min: number;
  max: number;
}

const COMPANIES = [
  'Ramallah Software House',
  'Al-Noor Engineering Co.',
  'Bethlehem Digital',
  'Nablus Health Center',
  'Gulf Logistics LLC',
  'Jenin Agri Foods',
  'Hebron Retail Group',
  'Palestine Finance Partners',
  'Jericho Hospitality',
  'Tulkarm Construction',
];

const SEEDS: Seed[] = [
  { title: 'Backend Developer (Java)', sector: 'ICT', skills: ['JAVA', 'SQL'], edu: 'BACHELOR', company: 0, min: 1800, max: 2800 },
  { title: 'Frontend Developer (Angular)', sector: 'ICT', skills: ['ANGULAR', 'ENGLISH'], edu: 'BACHELOR', company: 2, min: 1500, max: 2400 },
  { title: 'QA Engineer', sector: 'ICT', skills: ['SQL', 'ENGLISH'], edu: 'BACHELOR', company: 2, min: 1300, max: 2000 },
  { title: 'Data Analyst', sector: 'ICT', skills: ['SQL', 'EXCEL'], edu: 'BACHELOR', company: 7, min: 1400, max: 2200 },
  { title: 'Registered Nurse', sector: 'HEALTH', skills: ['NURSING'], edu: 'BACHELOR', company: 3, min: 1100, max: 1600 },
  { title: 'Pharmacy Assistant', sector: 'HEALTH', skills: ['ENGLISH'], edu: 'DIPLOMA', company: 3, min: 800, max: 1100 },
  { title: 'Primary School Teacher', sector: 'EDU', skills: ['TEACHING', 'ENGLISH'], edu: 'BACHELOR', company: 8, min: 900, max: 1300 },
  { title: 'Vocational Trainer (Electrical)', sector: 'EDU', skills: ['TEACHING'], edu: 'DIPLOMA', company: 1, min: 900, max: 1400 },
  { title: 'Accountant', sector: 'FIN', skills: ['ACCOUNTING', 'EXCEL'], edu: 'BACHELOR', company: 7, min: 1200, max: 1800 },
  { title: 'Junior Auditor', sector: 'FIN', skills: ['ACCOUNTING', 'EXCEL'], edu: 'BACHELOR', company: 7, min: 1000, max: 1500 },
  { title: 'Civil Engineer', sector: 'CONSTR', skills: ['AUTOCAD'], edu: 'BACHELOR', company: 9, min: 1500, max: 2300 },
  { title: 'Site Supervisor', sector: 'CONSTR', skills: ['AUTOCAD'], edu: 'DIPLOMA', company: 9, min: 1200, max: 1700 },
  { title: 'Sales Representative', sector: 'RETAIL', skills: ['SALES', 'ENGLISH'], edu: 'SECONDARY', company: 6, min: 700, max: 1200 },
  { title: 'Store Manager', sector: 'RETAIL', skills: ['SALES', 'EXCEL'], edu: 'DIPLOMA', company: 6, min: 1100, max: 1700 },
  { title: 'Hotel Receptionist', sector: 'RETAIL', skills: ['ENGLISH'], edu: 'SECONDARY', company: 8, min: 700, max: 1000 },
  { title: 'Warehouse Coordinator', sector: 'LOGI', skills: ['EXCEL'], edu: 'DIPLOMA', company: 4, min: 900, max: 1300 },
  { title: 'Delivery Driver', sector: 'LOGI', skills: [], edu: 'SECONDARY', company: 4, min: 600, max: 900 },
  { title: 'Logistics Planner', sector: 'LOGI', skills: ['EXCEL', 'SQL'], edu: 'BACHELOR', company: 4, min: 1200, max: 1800 },
  { title: 'Agricultural Technician', sector: 'AGRI', skills: [], edu: 'DIPLOMA', company: 5, min: 800, max: 1200 },
  { title: 'Food Quality Inspector', sector: 'AGRI', skills: ['ENGLISH'], edu: 'BACHELOR', company: 5, min: 1000, max: 1500 },
];

const DAY = 86_400_000;
const iso = (offsetDays: number): string => new Date(Date.now() + offsetDays * DAY).toISOString();

function build(): JobDetail[] {
  const jobs: JobDetail[] = [];
  for (let i = 0; i < 40; i++) {
    const seed = SEEDS[i % SEEDS.length];
    const gov = GOVERNORATES[(i * 3 + 1) % GOVERNORATES.length];
    const company = COMPANIES[(seed.company + Math.floor(i / SEEDS.length)) % COMPANIES.length];
    const level = i >= SEEDS.length ? ' II' : '';
    jobs.push({
      jobPostingId: `syn-${String(i + 1).padStart(3, '0')}`,
      title: seed.title + level,
      companyName: company,
      hasVerifiedBadge: i % 3 !== 1,
      governorate: gov.code,
      locality: gov.label,
      workArrangement: ARRANGEMENTS[i % ARRANGEMENTS.length],
      contractType: CONTRACTS[i % 7 === 0 ? 1 : i % 11 === 0 ? 2 : 0],
      salaryMin: seed.min + (i % 3) * 50,
      salaryMax: seed.max + (i % 3) * 100,
      salaryCurrency: 'USD',
      deadline: iso(7 + ((i * 5) % 45)),
      publishedAt: iso(-1 - ((i * 2) % 28)),
      postingSourceType: 'DIRECT',
      matchPercentage: 55 + ((i * 7) % 40),
      summary:
        `${company} is hiring a ${seed.title.toLowerCase()} in ${gov.label}. ` +
        'You will join a small team, work with clear goals and get training on the job. ' +
        'Applicants should upload a CV and a short cover note. This is a synthetic demo posting.',
      skillCodes: seed.skills,
      educationLevel: seed.edu,
      experienceMin: i % 4,
      experienceMax: (i % 4) + 3,
      sectorCode: seed.sector,
      occupationCode: `OCC-${seed.sector}-${(i % SEEDS.length) + 1}`,
    });
  }
  return jobs;
}

export const SYNTHETIC_JOBS: readonly JobDetail[] = build();

const card = (j: JobDetail): JobCard => {
  const { summary, skillCodes, educationLevel, experienceMin, experienceMax, occupationCode, sectorCode, seo, ...c } = j;
  void [summary, skillCodes, educationLevel, experienceMin, experienceMax, occupationCode, sectorCode, seo];
  return c;
};

export function syntheticFilterValues(): JobFilterValues {
  return {
    governorates: GOVERNORATES,
    sectors: SECTORS,
    skills: SKILLS,
    educationLevels: EDUCATION,
    contractTypes: CONTRACTS.map((code) => ({ code, label: code })),
    trainings: [],
  };
}

export function syntheticHomepage(limit: number): HomepageJobs {
  const byDate = [...SYNTHETIC_JOBS].sort((a, b) => (b.publishedAt ?? '').localeCompare(a.publishedAt ?? ''));
  return {
    latest: byDate.slice(0, limit).map(card),
    featured: SYNTHETIC_JOBS.filter((j) => j.hasVerifiedBadge)
      .slice(0, limit)
      .map(card),
  };
}

export function syntheticDetail(id: string): JobDetail | undefined {
  return SYNTHETIC_JOBS.find((j) => j.jobPostingId === id);
}

export function syntheticSearch(p: JobSearchParams): JobSearchResult {
  const q = (p.keywords ?? '').trim().toLowerCase();
  const has = (list: string[] | undefined, v: string | undefined): boolean =>
    !list?.length || (v !== undefined && list.includes(v));
  let items = SYNTHETIC_JOBS.filter(
    (j) =>
      (!q || `${j.title} ${j.companyName} ${j.locality ?? ''}`.toLowerCase().includes(q)) &&
      has(p.governorates, j.governorate) &&
      has(p.sectors, j.sectorCode) &&
      has(p.contractTypes, j.contractType) &&
      (!p.skills?.length || p.skills.some((s) => j.skillCodes?.includes(s))) &&
      (!p.educationLevel || j.educationLevel === p.educationLevel) &&
      (!p.salaryMin || (j.salaryMax ?? 0) >= p.salaryMin),
  );
  if (p.sort === 'SALARY') items = [...items].sort((a, b) => (b.salaryMax ?? 0) - (a.salaryMax ?? 0));
  else items = [...items].sort((a, b) => (b.publishedAt ?? '').localeCompare(a.publishedAt ?? ''));
  const size = p.size ?? 20;
  const page = p.page ?? 0;
  return {
    items: items.slice(page * size, page * size + size).map(card),
    total: items.length,
    page,
    size,
    recommendedForYou: [],
    suggestions: [],
    activeFilters: {},
    matchDegraded: false,
    expansionDegraded: false,
  };
}
