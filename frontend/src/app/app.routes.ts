import { Routes } from '@angular/router';
import { authGuard, guestGuard, homeRedirectGuard, roleGuard } from './core/guards';

const STAFF = ['LOAN_OFFICER', 'MANAGER', 'ADMIN'] as const;

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [guestGuard],
    title: 'Sign in · LoanFlow',
    loadComponent: () => import('./features/auth/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    title: 'Create account · LoanFlow',
    loadComponent: () => import('./features/auth/register.component').then((m) => m.RegisterComponent),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./layout/shell.component').then((m) => m.ShellComponent),
    children: [
      { path: '', pathMatch: 'full', canActivate: [homeRedirectGuard], children: [] },

      // Applicant
      {
        path: 'overview',
        canActivate: [roleGuard('APPLICANT')],
        title: 'Overview · LoanFlow',
        loadComponent: () => import('./features/applicant/overview.component').then((m) => m.OverviewComponent),
      },
      {
        path: 'apply',
        canActivate: [roleGuard('APPLICANT')],
        title: 'Apply for a loan · LoanFlow',
        loadComponent: () => import('./features/applicant/apply-wizard.component').then((m) => m.ApplyWizardComponent),
      },
      {
        path: 'apply/:id',
        canActivate: [roleGuard('APPLICANT')],
        title: 'Continue application · LoanFlow',
        loadComponent: () => import('./features/applicant/apply-wizard.component').then((m) => m.ApplyWizardComponent),
      },
      {
        path: 'applications',
        canActivate: [roleGuard('APPLICANT')],
        title: 'My applications · LoanFlow',
        loadComponent: () =>
          import('./features/applicant/my-applications.component').then((m) => m.MyApplicationsComponent),
      },
      {
        path: 'applications/:id',
        canActivate: [roleGuard('APPLICANT')],
        title: 'Application · LoanFlow',
        loadComponent: () => import('./features/loan/loan-detail.component').then((m) => m.LoanDetailComponent),
      },
      {
        path: 'fairscore',
        canActivate: [roleGuard('APPLICANT')],
        title: 'FairScore · LoanFlow',
        loadComponent: () =>
          import('./features/applicant/fairscore-center.component').then((m) => m.FairScoreCenterComponent),
      },
      {
        path: 'what-if',
        canActivate: [roleGuard('APPLICANT')],
        title: 'What-if simulator · LoanFlow',
        loadComponent: () => import('./features/applicant/what-if.component').then((m) => m.WhatIfComponent),
      },

      // Staff
      {
        path: 'review',
        canActivate: [roleGuard(...STAFF)],
        title: 'Review queue · LoanFlow',
        loadComponent: () => import('./features/officer/review-queue.component').then((m) => m.ReviewQueueComponent),
      },
      {
        path: 'review/:id',
        canActivate: [roleGuard(...STAFF)],
        title: 'Review workspace · LoanFlow',
        loadComponent: () => import('./features/loan/loan-detail.component').then((m) => m.LoanDetailComponent),
      },
      {
        path: 'sla',
        canActivate: [roleGuard(...STAFF)],
        title: 'SLA monitor · LoanFlow',
        loadComponent: () => import('./features/manager/sla.component').then((m) => m.SlaComponent),
      },
      {
        path: 'manager',
        canActivate: [roleGuard('MANAGER', 'ADMIN')],
        title: 'Dashboard · LoanFlow',
        loadComponent: () => import('./features/manager/dashboard.component').then((m) => m.DashboardComponent),
      },

      // Admin
      {
        path: 'admin/products',
        canActivate: [roleGuard('ADMIN')],
        title: 'Products · LoanFlow',
        loadComponent: () => import('./features/admin/products.component').then((m) => m.ProductsComponent),
      },
      {
        path: 'admin/users',
        canActivate: [roleGuard('ADMIN')],
        title: 'Users · LoanFlow',
        loadComponent: () => import('./features/admin/users.component').then((m) => m.UsersComponent),
      },
      {
        path: 'admin/audit',
        canActivate: [roleGuard('ADMIN')],
        title: 'Audit log · LoanFlow',
        loadComponent: () => import('./features/admin/audit.component').then((m) => m.AuditComponent),
      },

      {
        path: 'profile',
        title: 'Profile · LoanFlow',
        loadComponent: () => import('./features/profile/profile.component').then((m) => m.ProfileComponent),
      },
      {
        path: 'notifications',
        title: 'Notifications · LoanFlow',
        loadComponent: () =>
          import('./features/profile/notifications.component').then((m) => m.NotificationsComponent),
      },
    ],
  },
  {
    path: '**',
    title: 'Not found · LoanFlow',
    loadComponent: () => import('./features/not-found.component').then((m) => m.NotFoundComponent),
  },
];
