import { Routes } from '@angular/router';

/** Job seeker area (guarded by roleGuard('JOB_SEEKER') in app.routes). Data via SEEKER_API (mock by default). */
export default [
  {
    path: '',
    pathMatch: 'full',
    title: 'seekerOverview',
    data: { breadcrumb: 'nav.overview' },
    loadComponent: () => import('./overview/seeker-overview'),
  },
  {
    path: 'profile',
    title: 'seekerProfile',
    data: { breadcrumb: 'nav.seekerProfile' },
    loadComponent: () => import('./profile/seeker-profile'),
  },
  {
    path: 'applications',
    title: 'seekerApplications',
    data: { breadcrumb: 'nav.applications' },
    loadComponent: () => import('./applications/applications'),
  },
  {
    path: 'saved-searches',
    title: 'savedSearches',
    data: { breadcrumb: 'nav.savedSearches' },
    loadComponent: () => import('./saved-searches/saved-searches'),
  },
  {
    path: 'notifications',
    title: 'notifications',
    data: { breadcrumb: 'nav.notifications' },
    loadComponent: () => import('./notifications/seeker-notifications'),
  },
] as Routes;
