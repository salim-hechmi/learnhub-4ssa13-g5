import { Routes } from '@angular/router';

export const INTERSERVICES_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./interservices-shell.component').then(m => m.InterservicesShellComponent),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'bibliotheque' },
      { path: 'bibliotheque', title: 'LearnHub — Bibliothèque',
        loadComponent: () => import('./library.component').then(m => m.LibraryComponent) },
      { path: 'garde-prix', title: 'LearnHub — Paiement et garde-prix',
        loadComponent: () => import('./checkout.component').then(m => m.CheckoutComponent) },
      { path: 'remboursement', title: 'LearnHub — Remboursement',
        loadComponent: () => import('./refund.component').then(m => m.RefundComponent) },
      { path: 'liste-attente', title: 'LearnHub — Liste d\'attente',
        loadComponent: () => import('./waitlist.component').then(m => m.WaitlistComponent) },
      { path: 'rapport-formateur', title: 'LearnHub — Rapport formateur',
        loadComponent: () => import('./sales-report.component').then(m => m.SalesReportComponent) }
    ]
  }
];
