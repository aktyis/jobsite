import { Routes } from '@angular/router';

/** Employer area. Paths linked from the sidebar: '', profile, postings, applications, candidates. */
export default [
  { path: '', title: 'employer.overview.title', data: { breadcrumb: 'employer.overview.title' }, loadComponent: () => import('./pages/overview') },
  { path: 'profile', title: 'employer.profile.title', data: { breadcrumb: 'employer.profile.title' }, loadComponent: () => import('./pages/profile') },
  {
    path: 'postings',
    title: 'employer.postings.title',
    data: { breadcrumb: 'employer.postings.title' },
    children: [
      { path: '', loadComponent: () => import('./pages/postings') },
      { path: 'new', title: 'employer.postings.form.createTitle', data: { breadcrumb: 'employer.postings.form.createTitle' }, loadComponent: () => import('./pages/posting-form') },
      { path: ':id/edit', title: 'employer.postings.form.editTitle', data: { breadcrumb: 'employer.postings.form.editTitle' }, loadComponent: () => import('./pages/posting-form') },
    ],
  },
  { path: 'applications', title: 'employer.applications.title', data: { breadcrumb: 'employer.applications.title' }, loadComponent: () => import('./pages/applications') },
  { path: 'candidates', title: 'employer.candidates.title', data: { breadcrumb: 'employer.candidates.title' }, loadComponent: () => import('./pages/candidates') },
] as Routes;
