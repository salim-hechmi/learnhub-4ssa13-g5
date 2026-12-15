import { HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';

/**
 * Profils de démonstration. Sans Keycloak, c'est le front qui envoie l'identité que la Gateway
 * transmettrait normalement aux microservices (en-têtes X-User-*).
 *  - X-User-Id / X-User-Roles / X-User-Email : lus par marketplace-service
 *  - X-Student-Id (numérique) : lu par learning-journey-service (GET /api/enrollments/me)
 */
export interface Identity {
  key: string;
  label: string;
  userId: string;
  roles: 'ADMIN' | 'STUDENT' | 'INSTRUCTOR';
  email: string;
  studentId?: number;
}

export const IDENTITIES: Identity[] = [
  { key: 'student', label: 'Étudiant n°1', userId: '1', roles: 'STUDENT', email: 'etudiant1@learnhub.tn', studentId: 1 },
  { key: 'student2', label: 'Étudiant n°2', userId: '2', roles: 'STUDENT', email: 'etudiant2@learnhub.tn', studentId: 2 },
  { key: 'instructor', label: 'Formateur instructor-001', userId: 'instructor-001', roles: 'INSTRUCTOR', email: 'formateur@learnhub.tn' },
  { key: 'admin', label: 'Administrateur', userId: 'admin-0000-4000-8000-000000000099', roles: 'ADMIN', email: 'admin@learnhub.tn' }
];

@Injectable({ providedIn: 'root' })
export class IdentityService {
  private readonly key = signal(localStorage.getItem('learnhub.identity') ?? 'student');
  readonly current = computed(() => IDENTITIES.find(i => i.key === this.key()) ?? IDENTITIES[0]);
  readonly isStudent = computed(() => this.current().roles === 'STUDENT');
  readonly isStaff = computed(() => this.current().roles !== 'STUDENT');

  use(key: string): void {
    localStorage.setItem('learnhub.identity', key);
    this.key.set(key);
  }
}

/** Ajoute l'identité choisie à chaque appel /api (toujours vers la Gateway). Un en-tête déjà posé est conservé. */
export const identityInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.includes('/api/')) return next(req);
  const id = inject(IdentityService).current();
  const headers: Record<string, string> = {};
  if (!req.headers.has('X-User-Id')) {
    headers['X-User-Id'] = id.userId;
    headers['X-User-Roles'] = id.roles;
    headers['X-User-Email'] = id.email;
  }
  if (id.studentId && !req.headers.has('X-Student-Id')) headers['X-Student-Id'] = String(id.studentId);
  return next(req.clone({ setHeaders: headers }));
};

/** Message lisible d'une erreur HTTP (corps JSON Spring { message } ou texte). */
export function errorMessage(err: unknown): string {
  const e = err as { status?: number; error?: { message?: string; error?: string } | string; message?: string };
  if (e?.status === 0) return 'Gateway injoignable';
  const body = e?.error;
  if (body && typeof body === 'object' && body.message) return body.message;
  if (typeof body === 'string' && body.length < 200) return body;
  return e?.status ? `Erreur HTTP ${e.status}` : (e?.message ?? 'Erreur inconnue');
}
