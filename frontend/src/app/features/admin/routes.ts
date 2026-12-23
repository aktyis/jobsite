import { Routes } from '@angular/router';

/** Admin back-office. Paths linked from the sidebar: '', moderation, employers, job-seekers, partners, audit, reports, follow-ups. */
export default [
  { path: '', title: 'admin.overview.title', data: { breadcrumb: 'admin.overview.title' }, loadComponent: () => import('./pages/overview') },
  { path: 'moderation', title: 'admin.moderation.title', data: { breadcrumb: 'admin.moderation.title' }, loadComponent: () => import('./pages/moderation') },
  { path: 'employers', title: 'admin.employers.title', data: { breadcrumb: 'admin.employers.title' }, loadComponent: () => import('./pages/employers') },
  { path: 'job-seekers', title: 'admin.jobSeekers.title', data: { breadcrumb: 'admin.jobSeekers.title' }, loadComponent: () => import('./pages/job-seekers') },
  { path: 'partners', title: 'admin.partners.title', data: { breadcrumb: 'admin.partners.title' }, loadComponent: () => import('./pages/partners') },
  { path: 'audit', title: 'admin.audit.title', data: { breadcrumb: 'admin.audit.title' }, loadComponent: () => import('./pages/audit') },
  { path: 'reports', title: 'admin.reports.title', data: { breadcrumb: 'admin.reports.title' }, loadComponent: () => import('./pages/reports') },
  { path: 'follow-ups', title: 'admin.followUps.title', data: { breadcrumb: 'admin.followUps.title' }, loadComponent: () => import('./pages/follow-ups') },
] as Routes;
