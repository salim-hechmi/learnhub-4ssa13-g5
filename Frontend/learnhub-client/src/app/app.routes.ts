import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { IdentityService } from './core/identity';

/** Toutes les pages exigent une connexion Keycloak. */
const authGuard: CanActivateFn = (_route, state) => {
  const identity = inject(IdentityService);
  return identity.loggedIn() ? true : inject(Router).createUrlTree(['/login'], { queryParams: { redirect: state.url } });
};

/** Le back office marketplace exige le rôle ADMIN : on se connecte avec le compte admin de démonstration. */
const asAdmin: CanActivateFn = async () => {
  const identity = inject(IdentityService);
  if (identity.current().roles !== 'ADMIN') await identity.use('admin');
  return true;
};

export const routes: Routes = [
  { path: 'login', title: 'LearnHub — Connexion',
    loadComponent: () => import('./features/login/login.component').then(m => m.LoginComponent) },
  // Publique : un recruteur vérifie un certificat sans compte
  { path: 'verifier', title: 'LearnHub — Vérifier un certificat',
    loadComponent: () => import('./features/evaluations/verifier.component').then(m => m.VerifierComponent) },
  { path: '', canActivateChild: [authGuard], children: [
    { path: '', title: 'LearnHub', loadComponent: () => import('./features/home/home.component').then(m => m.HomeComponent) },
    { path: 'catalogue', title: 'LearnHub — Catalogue',
      loadComponent: () => import('./features/catalogue/catalogue.component').then(m => m.CatalogueComponent) },
    { path: 'seances-live', title: 'LearnHub — Séances live',
      loadComponent: () => import('./features/live-sessions/live-sessions.component').then(m => m.LiveSessionsComponent) },
    { path: 'coach', title: 'LearnHub — Coach',
      loadComponent: () => import('./features/coach/coach.component').then(m => m.CoachComponent) },
    { path: 'parcours', title: 'LearnHub — Mon parcours',
      loadComponent: () => import('./features/parcours/parcours.component').then(m => m.ParcoursComponent) },
    { path: 'evaluations', title: 'LearnHub — Évaluations',
      loadComponent: () => import('./features/evaluations/evaluations.component').then(m => m.EvaluationsComponent) },
    { path: 'services', loadChildren: () => import('./features/interservices/interservices.routes').then(m => m.INTERSERVICES_ROUTES) },
    { path: 'load-balancing', title: 'LearnHub — Load balancing',
      loadComponent: () => import('./features/load-balancing/load-balancing.component').then(m => m.LoadBalancingComponent) },
    { path: 'marketplace', canActivate: [asAdmin],
      loadChildren: () => import('./features/marketplace/marketplace.routes').then(m => m.MARKETPLACE_ROUTES) }
  ] },
  { path: '**', redirectTo: '' }
];
