import { inject } from '@angular/core';
import { Routes } from '@angular/router';
import { IdentityService } from './core/identity';

/** Le back office marketplace est réservé à l'administrateur : on bascule sur ce profil en y entrant. */
const asAdmin = () => { inject(IdentityService).use('admin'); return true; };

export const routes: Routes = [
  { path: '', title: 'LearnHub', loadComponent: () => import('./features/home/home.component').then(m => m.HomeComponent) },
  { path: 'catalogue', title: 'LearnHub — Catalogue',
    loadComponent: () => import('./features/catalogue/catalogue.component').then(m => m.CatalogueComponent) },
  { path: 'parcours', title: 'LearnHub — Mon parcours',
    loadComponent: () => import('./features/parcours/parcours.component').then(m => m.ParcoursComponent) },
  { path: 'services', loadChildren: () => import('./features/interservices/interservices.routes').then(m => m.INTERSERVICES_ROUTES) },
  { path: 'load-balancing', title: 'LearnHub — Load balancing',
    loadComponent: () => import('./features/load-balancing/load-balancing.component').then(m => m.LoadBalancingComponent) },
  { path: 'marketplace', canActivate: [asAdmin],
    loadChildren: () => import('./features/marketplace/marketplace.routes').then(m => m.MARKETPLACE_ROUTES) },
  { path: '**', redirectTo: '' }
];
