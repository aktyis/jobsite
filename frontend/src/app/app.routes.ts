import { Routes } from '@angular/router';

import { roleGuard } from './core/guards/auth-guard';
import { MainLayout } from './layout/app/layout';
import { EmptyLayout } from './layout/empty/empty';

export const routes: Routes = [
  {
    path: '',
    component: EmptyLayout,
    loadChildren: () => import('./features/auth/routes'),
  },

  {
    path: '',
    component: MainLayout,
    children: [
      // Public pages: no login needed.
      { path: '', loadChildren: () => import('./features/public/routes') },

      {
        path: 'seeker',
        title: 'seeker',
        data: { breadcrumb: 'nav.seeker' },
        canActivate: [roleGuard('JOB_SEEKER')],
        canActivateChild: [roleGuard('JOB_SEEKER')],
        loadChildren: () => import('./features/seeker/routes'),
      },
      {
        path: 'admin',
        title: 'admin',
        data: { breadcrumb: 'nav.admin' },
        canActivate: [roleGuard('ADMIN')],
        canActivateChild: [roleGuard('ADMIN')],
        loadChildren: () => import('./features/admin/routes'),
      },
      {
        path: 'employer',
        title: 'employer',
        data: { breadcrumb: 'nav.employer' },
        canActivate: [roleGuard('EMPLOYER')],
        canActivateChild: [roleGuard('EMPLOYER')],
        loadChildren: () => import('./features/employer/routes'),
      },
    ],
  },

  {
    path: '',
    component: EmptyLayout,
    loadChildren: () => import('./features/errors/routes'),
  },

  { path: '**', redirectTo: '404-not-found' },
];
