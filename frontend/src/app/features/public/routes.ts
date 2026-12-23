import { Routes } from '@angular/router';

/** Public pages: no login required. All data comes from the real API. */
export default [
  { path: '', pathMatch: 'full', redirectTo: 'home' },
  { path: 'home', title: 'home', data: { breadcrumb: 'nav.home' }, loadComponent: () => import('./home/home') },
  {
    path: 'jobs',
    title: 'jobs',
    data: { breadcrumb: 'nav.jobs' },
    children: [
      { path: '', loadComponent: () => import('./jobs/jobs') },
      {
        path: ':id',
        title: 'jobDetail',
        data: { breadcrumb: 'nav.jobDetail' },
        loadComponent: () => import('./jobs/job-detail'),
      },
    ],
  },
  {
    path: 'news',
    title: 'news',
    data: { breadcrumb: 'nav.news' },
    children: [
      { path: '', loadComponent: () => import('./news/news-list') },
      {
        path: ':slug',
        title: 'article',
        data: { breadcrumb: 'nav.article' },
        loadComponent: () => import('./news/news-detail'),
      },
    ],
  },
  {
    path: 'help',
    title: 'help',
    data: { breadcrumb: 'nav.help' },
    children: [
      { path: '', loadComponent: () => import('./help/help-list') },
      {
        path: ':ref',
        title: 'article',
        data: { breadcrumb: 'nav.article' },
        loadComponent: () => import('./help/help-detail'),
      },
    ],
  },
  {
    path: 'taxonomy',
    title: 'taxonomy',
    data: { breadcrumb: 'nav.taxonomy' },
    loadComponent: () => import('./taxonomy/taxonomy'),
  },
] as Routes;
