import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { IDENTITIES, IdentityService } from './core/identity';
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
      <nav class="lh-nav">
        @for (l of links; track l.path) {
          <a [routerLink]="l.path" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: l.path === '/' }">{{ l.label }}</a>
        }
      </nav>
      <label class="lh-who">
        <span class="mk-muted">Profil</span>
        <select class="mk-input" (change)="identity.use($any($event.target).value)">
          @for (i of identities; track i.key) { <option [value]="i.key" [selected]="i.key === identity.current().key">{{ i.label }}</option> }
        </select>
      </label>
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
  readonly identities = IDENTITIES;
  readonly trace = inject(ApiTraceService).last;
  readonly toast = inject(ToastService);

  readonly links = [
    { path: '/', label: 'Accueil' },
    { path: '/catalogue', label: 'Catalogue' },
    { path: '/parcours', label: 'Mon parcours' },
    { path: '/services', label: 'Inter-services' },
    { path: '/marketplace', label: 'Back office' },
    { path: '/load-balancing', label: 'Load balancing' }
  ];

  statusColor(status: number): string | null {
    if (status && status < 300) return null;
    return status && status < 500 ? 'var(--amber)' : 'var(--red)';
  }
}
