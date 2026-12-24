/** Roles of the JobSite API (Keycloak-style realm roles). */
export const ROLES = ['ADMIN', 'JOB_SEEKER', 'EMPLOYER'] as const;
export type Role = (typeof ROLES)[number];

/** Realm roles returned by `GET /api/v1/sessions/current`. */
export const API_ROLES = [
  'JOB_SEEKER',
  'EMPLOYER_OWNER',
  'EMPLOYER_RECRUITER',
  'ADMIN',
  'VERIFICATION_OFFICER',
  'CONTENT_EDITOR',
  'MATCHING_POLICY_OWNER',
  'PARTNER',
] as const;
export type ApiRole = (typeof API_ROLES)[number];

export interface SessionUser {
  id: string;
  name: string;
  email: string;
  /** Primary UI area of the user (mapped from `roles` in live mode). */
  role: Role;
  /** Full list of API roles (live mode only). */
  roles?: readonly string[];
}

const ADMIN_AREA_ROLES: readonly string[] = ['ADMIN', 'VERIFICATION_OFFICER', 'CONTENT_EDITOR', 'MATCHING_POLICY_OWNER'];
const EMPLOYER_AREA_ROLES: readonly string[] = ['EMPLOYER_OWNER', 'EMPLOYER_RECRUITER'];

/** Maps API roles to the UI area (admin > employer > seeker); null when the account has no web area (e.g. PARTNER). */
export function areaForRoles(roles: readonly string[]): Role | null {
  if (roles.some((r) => ADMIN_AREA_ROLES.includes(r))) return 'ADMIN';
  if (roles.some((r) => EMPLOYER_AREA_ROLES.includes(r))) return 'EMPLOYER';
  if (roles.includes('JOB_SEEKER')) return 'JOB_SEEKER';
  return null;
}

/** Demo users offered by the mock login (no Keycloak in the local setup). */
export const DEMO_USERS: readonly SessionUser[] = [
  { id: '00000000-0000-4000-8000-000000000001', name: 'Layla Admin', email: 'admin@jobsite.test', role: 'ADMIN' },
  { id: '00000000-0000-4000-8000-000000000002', name: 'Omar Seeker', email: 'seeker@jobsite.test', role: 'JOB_SEEKER' },
  { id: '00000000-0000-4000-8000-000000000003', name: 'Nadia Employer', email: 'employer@jobsite.test', role: 'EMPLOYER' },
];

export const ROLE_HOME: Record<Role, string> = {
  ADMIN: '/admin',
  JOB_SEEKER: '/seeker',
  EMPLOYER: '/employer',
};
