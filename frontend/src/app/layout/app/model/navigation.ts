import { Role } from '@core/auth/auth.model';

export interface NavGroup {
  /** Translation key under `nav.groups` */
  label: string;
  items: NavigationItem[];
}

export interface NavigationItem {
  /** Translation key under `nav` */
  key: string;
  url: string;
  icon: string;
  /** Only highlight on exact URL match (for the area's overview link) */
  exact?: boolean;
}

const PUBLIC: NavGroup = {
  label: 'public',
  items: [
    { key: 'home', url: '/home', icon: 'lucideHome' },
    { key: 'jobs', url: '/jobs', icon: 'lucideBriefcase' },
    { key: 'news', url: '/news', icon: 'lucideNewspaper' },
    { key: 'help', url: '/help', icon: 'lucideLifeBuoy' },
    { key: 'taxonomy', url: '/taxonomy', icon: 'lucideNetwork' },
  ],
};

const ADMIN: NavGroup = {
  label: 'admin',
  items: [
    { key: 'overview', url: '/admin', icon: 'lucideLayoutDashboard', exact: true },
    { key: 'moderation', url: '/admin/moderation', icon: 'lucideShieldCheck' },
    { key: 'employers', url: '/admin/employers', icon: 'lucideBuilding2' },
    { key: 'jobSeekers', url: '/admin/job-seekers', icon: 'lucideUsers' },
    { key: 'partners', url: '/admin/partners', icon: 'lucideHandshake' },
    { key: 'audit', url: '/admin/audit', icon: 'lucideScrollText' },
    { key: 'reports', url: '/admin/reports', icon: 'lucideBarChart3' },
    { key: 'followUps', url: '/admin/follow-ups', icon: 'lucideListChecks' },
  ],
};

const EMPLOYER: NavGroup = {
  label: 'employer',
  items: [
    { key: 'overview', url: '/employer', icon: 'lucideLayoutDashboard', exact: true },
    { key: 'employerProfile', url: '/employer/profile', icon: 'lucideBuilding2' },
    { key: 'postings', url: '/employer/postings', icon: 'lucideFileText' },
    { key: 'employerApplications', url: '/employer/applications', icon: 'lucideInbox' },
    { key: 'candidates', url: '/employer/candidates', icon: 'lucideUserSearch' },
  ],
};

const SEEKER: NavGroup = {
  label: 'seeker',
  items: [
    { key: 'overview', url: '/seeker', icon: 'lucideLayoutDashboard', exact: true },
    { key: 'seekerProfile', url: '/seeker/profile', icon: 'lucideUser' },
    { key: 'applications', url: '/seeker/applications', icon: 'lucideInbox' },
    { key: 'savedSearches', url: '/seeker/saved-searches', icon: 'lucideBookmark' },
    { key: 'notifications', url: '/seeker/notifications', icon: 'lucideBell' },
  ],
};

const BY_ROLE: Record<Role, NavGroup> = { ADMIN, EMPLOYER, JOB_SEEKER: SEEKER };

/** Role-aware sidebar: the public section is always there, the role section is added when logged in. */
export function navGroupsFor(role: Role | null): NavGroup[] {
  return role ? [BY_ROLE[role], PUBLIC] : [PUBLIC];
}
