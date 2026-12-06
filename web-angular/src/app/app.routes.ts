import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', loadComponent: () => import('./dashboard/dashboard.component').then(m => m.DashboardComponent) },
  { path: 'patients/:id', loadComponent: () => import('./patient/patient-detail.component').then(m => m.PatientDetailComponent) },
  { path: 'copilot', loadComponent: () => import('./copilot/copilot.component').then(m => m.CopilotComponent) },
  { path: '**', redirectTo: '' },
];
