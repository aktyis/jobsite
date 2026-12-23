/** Roles of the JobSite API (Keycloak-style realm roles). */
export const ROLES = ['ADMIN', 'JOB_SEEKER', 'EMPLOYER'] as const;
export type Role = (typeof ROLES)[number];

export interface SessionUser {
  id: string;
  name: string;
  email: string;
  role: Role;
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
