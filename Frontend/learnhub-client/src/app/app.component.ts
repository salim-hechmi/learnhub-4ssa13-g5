import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { DEMO_ACCOUNTS, IdentityService, errorMessage } from './core/identity';
import { ApiTraceService } from './features/marketplace/services/api-trace';
import { ToastService } from './features/marketplace/services/toast.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <div class="mk">
    <header class="mk-panel lh-top">
      <a routerLink="/" class="lh-brand"><span class="lh-logo">L</span> LearnHub <small>via API Gateway</small></a>
      @if (identity.loggedIn()) {
      <nav class="lh-nav">
        @for (l of links; track l.path) {
          <a [routerLink]="l.path" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: l.path === '/' }">{{ l.label }}</a>
        }
      </nav>
      }
      @if (identity.loggedIn()) {
        <label class="lh-who" title="Jeton Keycloak : changer de compte de démonstration">
          <span class="lh-kc">Keycloak</span>
          <select class="mk-input" (change)="switchTo($any($event.target).value)">
            @for (a of accounts; track a.username) {
              <option [value]="a.username" [selected]="a.username === identity.current().key">{{ a.username }}</option>
            }
          </select>
          <span class="lh-role">{{ identity.current().roles }}</span>
          <button class="mk-btn ghost sm" type="button" (click)="logout()">Déconnexion</button>
        </label>
      }
    </header>

    <router-outlet />

    <div class="mk-inspector" title="Dernier appel à l'API (toujours via la Gateway)">
      <span>{{ trace().method }}</span>
      <span class="path">{{ trace().path }}</span>
      <span [style.color]="statusColor(trace().status)">{{ trace().status || 'erreur' }}</span>
      <span>{{ trace().ms }} ms</span>
      @if (trace().servedBy) { <span class="lh-served">← {{ trace().servedBy }}</span> }
    </div>

    <div class="mk-toasts">
      @for (t of toast.toasts(); track t.id) {
        <div [class]="'mk-toast ' + t.kind" (click)="toast.dismiss(t.id)">
          <div><b>{{ t.title }}</b>@if (t.detail) {<span>{{ t.detail }}</span>}</div>
        </div>
      }
    </div>
  </div>`
})
export class AppComponent {
  readonly identity = inject(IdentityService);
  readonly accounts = DEMO_ACCOUNTS;
  private readonly router = inject(Router);
  readonly trace = inject(ApiTraceService).last;
  readonly toast = inject(ToastService);

  readonly links = [
    { path: '/', label: 'Accueil' },
    { path: '/catalogue', label: 'Catalogue' },
    { path: '/parcours', label: 'Mon parcours' },
    { path: '/evaluations', label: 'Évaluations' },
    { path: '/seances-live', label: 'Séances live' },
    { path: '/coach', label: 'Mon coach' },
    { path: '/services', label: 'Inter-services' },
    { path: '/marketplace', label: 'Back office' },
    { path: '/load-balancing', label: 'Load balancing' }
  ];

  async switchTo(username: string): Promise<void> {
    try {
      const who = await this.identity.use(username);
      this.toast.success('Connecté via Keycloak', `${who.label} · rôle ${who.roles}`);
    } catch (e) {
      this.toast.error('Connexion refusée', errorMessage(e));
    }
  }

  logout(): void {
    this.identity.logout();
    this.router.navigate(['/login']);
  }

  statusColor(status: number): string | null {
    if (status && status < 300) return null;
    return status && status < 500 ? 'var(--amber)' : 'var(--red)';
  }
}
