import { HttpClient, HttpErrorResponse, HttpInterceptorFn, HttpParams } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom, tap } from 'rxjs';

/**
 * Connexion Keycloak (realm learnhub, client public learnhub-front).
 *  - Le front demande un jeton à Keycloak (grant password) via nginx : /realms/** -> conteneur keycloak.
 *  - Chaque appel /api/** part vers la Gateway avec l'en-tête Authorization: Bearer <jeton>.
 *  - La Gateway valide le jeton et transmet l'identité aux microservices (X-User-Id, X-User-Roles,
 *    X-User-Email, X-Student-Id) à partir de ses claims : le front n'envoie plus d'identité lui-même.
 */
export const KEYCLOAK_TOKEN_URL = '/realms/learnhub/protocol/openid-connect/token';
export const KEYCLOAK_CLIENT_ID = 'learnhub-front';

export type Role = 'ADMIN' | 'STUDENT' | 'INSTRUCTOR';

export interface Identity {
  key: string;          // nom d'utilisateur Keycloak
  label: string;
  userId: string;       // claim learnhub_user_id
  roles: Role;          // rôle principal (realm_access.roles)
  email: string;
  studentId?: number;   // claim student_id
}

/** Comptes de démonstration créés par keycloak/realm-export.json (mot de passe = nom d'utilisateur). */
export const DEMO_ACCOUNTS = [
  { username: 'etudiant1', label: 'Étudiant n°1', role: 'STUDENT' },
  { username: 'etudiant2', label: 'Étudiant n°2', role: 'STUDENT' },
  { username: 'formateur', label: 'Formateur instructor-001', role: 'INSTRUCTOR' },
  { username: 'admin', label: 'Administrateur', role: 'ADMIN' }
] as const;

interface StoredToken { accessToken: string; expiresAt: number; }
interface TokenResponse { access_token: string; expires_in: number; }

const STORAGE_KEY = 'learnhub.token';

function decodeClaims(token: string): Record<string, unknown> {
  const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
  const json = decodeURIComponent(atob(payload).split('').map(c => '%' + c.charCodeAt(0).toString(16).padStart(2, '0')).join(''));
  return JSON.parse(json);
}

function readStored(): StoredToken | null {
  try {
    const t = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null') as StoredToken | null;
    return t && t.expiresAt > Date.now() + 10_000 ? t : null;
  } catch { return null; }
}

@Injectable({ providedIn: 'root' })
export class IdentityService {
  private readonly http = inject(HttpClient);
  private readonly token = signal<StoredToken | null>(readStored());

  readonly loggedIn = computed(() => this.token() !== null);
  readonly claims = computed(() => { const t = this.token(); return t ? decodeClaims(t.accessToken) : null; });

  readonly current = computed<Identity>(() => {
    const c = this.claims();
    if (!c) return { key: '', label: 'Non connecté', userId: '', roles: 'STUDENT', email: '' };
    const realmRoles = ((c['realm_access'] as { roles?: string[] })?.roles ?? []);
    const roles: Role = realmRoles.includes('ADMIN') ? 'ADMIN' : realmRoles.includes('INSTRUCTOR') ? 'INSTRUCTOR' : 'STUDENT';
    const username = String(c['preferred_username'] ?? '');
    const demo = DEMO_ACCOUNTS.find(a => a.username === username);
    return {
      key: username,
      label: demo?.label || `${c['given_name'] ?? ''} ${c['family_name'] ?? ''}`.trim() || username,
      userId: String(c['learnhub_user_id'] ?? c['sub']),
      roles,
      email: String(c['email'] ?? ''),
      studentId: c['student_id'] != null ? Number(c['student_id']) : undefined
    };
  });
  readonly isStudent = computed(() => this.current().roles === 'STUDENT');
  readonly isStaff = computed(() => this.current().roles !== 'STUDENT');
  readonly accessToken = computed(() => this.token()?.accessToken ?? null);

  /** Demande un jeton à Keycloak (grant type password, client public). */
  login(username: string, password: string): Promise<Identity> {
    const body = new HttpParams()
      .set('grant_type', 'password').set('client_id', KEYCLOAK_CLIENT_ID)
      .set('username', username).set('password', password).set('scope', 'openid');
    return firstValueFrom(this.http.post<TokenResponse>(KEYCLOAK_TOKEN_URL, body.toString(), {
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
    }).pipe(tap(r => {
      const stored = { accessToken: r.access_token, expiresAt: Date.now() + r.expires_in * 1000 };
      localStorage.setItem(STORAGE_KEY, JSON.stringify(stored));
      this.token.set(stored);
    }))).then(() => this.current());
  }

  /** Changement rapide de compte de démonstration (mot de passe = nom d'utilisateur). */
  use(username: string): Promise<Identity> {
    return this.login(username, username);
  }

  logout(): void {
    localStorage.removeItem(STORAGE_KEY);
    this.token.set(null);
  }
}

/** Ajoute le jeton Keycloak à chaque appel /api (toujours vers la Gateway). 401 -> retour à la connexion. */
export const identityInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.includes('/api/')) return next(req);
  const identity = inject(IdentityService);
  const router = inject(Router);
  const token = identity.accessToken();
  const authReq = token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
  return next(authReq).pipe(tap({
    error: (err: unknown) => {
      if (err instanceof HttpErrorResponse && err.status === 401) {
        identity.logout();
        router.navigate(['/login'], { queryParams: { expired: 1, redirect: router.url } });
      }
    }
  }));
};

/** Message lisible d'une erreur HTTP (corps JSON Spring { message } ou texte). */
export function errorMessage(err: unknown): string {
  const e = err as { status?: number; error?: { message?: string; error?: string; error_description?: string } | string; message?: string };
  if (e?.status === 0) return 'Gateway injoignable';
  const body = e?.error;
  if (body && typeof body === 'object' && body.error_description) return body.error_description;
  if (body && typeof body === 'object' && body.message) return body.message;
  if (typeof body === 'string' && body.length < 200) return body;
  return e?.status ? `Erreur HTTP ${e.status}` : (e?.message ?? 'Erreur inconnue');
}
