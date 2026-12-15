import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

/** Les 7 fonctionnalités de communication du marketplace (4 synchrones Feign, 3 asynchrones RabbitMQ). */
@Component({
  selector: 'app-interservices-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad">
      <div class="mk-crumb">marketplace-service ↔ course-service ↔ learning-journey-service</div>
      <h1 class="mk-h1">Communication inter-services</h1>
      <p class="mk-sub">Synchrone : OpenFeign via Eureka (avec circuit breaker). Asynchrone : RabbitMQ.</p>
    </div>
    <nav class="mk-tabs">
      @for (t of tabs; track t.path) {
        <a class="mk-tab" [routerLink]="t.path" routerLinkActive="active">{{ t.label }} <span class="lh-tag" [class.purple]="t.kind === 'ASYNC'">{{ t.kind }}</span></a>
      }
    </nav>
    <router-outlet />
  </section>`
})
export class InterservicesShellComponent {
  readonly tabs = [
    { path: 'bibliotheque', label: 'Bibliothèque', kind: 'SYNC ×2' },
    { path: 'garde-prix', label: 'Paiement & garde-prix', kind: 'SYNC' },
    { path: 'remboursement', label: 'Remboursement', kind: 'SYNC ×2' },
    { path: 'liste-attente', label: 'Liste d\'attente & expiration', kind: 'ASYNC' },
    { path: 'rapport-formateur', label: 'Rapport formateur', kind: 'SYNC' }
  ];
}
