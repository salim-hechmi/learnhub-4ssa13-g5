import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { catchError, map, of } from 'rxjs';

interface Probe { service: string; owner: string; url: string; algo: string; state: 'wait' | 'up' | 'down'; servedBy?: string | null; status?: number; ms?: number; }

/** Accueil : vérifie en direct chaque microservice, toujours en passant par la Gateway. */
@Component({
  selector: 'app-home',
  standalone: true,
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad lh-hero">
      <div class="mk-crumb">4SSA13 · Groupe G5 · ESPRIT</div>
      <h1>LearnHub, plateforme d'apprentissage en microservices</h1>
      <p class="mk-sub">Ce front n'appelle qu'une seule adresse : l'API Gateway. Elle trouve les instances dans Eureka,
        répartit la charge et renvoie dans l'en-tête <code>X-Served-By</code> l'instance qui a répondu.</p>
      <div class="lh-row" style="margin-top:12px">
        <button class="mk-btn primary" (click)="probeAll()">Revérifier les services</button>
        <a class="mk-btn ghost" routerLink="/load-balancing">Tester le load balancing</a>
      </div>
    </div>

    <div class="lh-grid">
      @for (p of probes(); track p.service) {
        <div class="mk-panel lh-card">
          <div class="lh-row">
            <h3>{{ p.service }}</h3><span class="lh-spacer"></span>
            @switch (p.state) {
              @case ('up') { <span class="lh-tag green">EN LIGNE</span> }
              @case ('down') { <span class="lh-tag red">INDISPONIBLE</span> }
              @default { <span class="lh-tag">…</span> }
            }
          </div>
          <div class="mk-muted">{{ p.owner }}</div>
          <code class="mk-muted">GET {{ p.url }}</code>
          <div class="lh-row"><span class="lh-tag purple">{{ p.algo }}</span>
            @if (p.status !== undefined) { <span class="mk-muted">HTTP {{ p.status }} · {{ p.ms }} ms</span> }</div>
          @if (p.servedBy) { <div>Instance : <b class="lh-served">{{ p.servedBy }}</b></div> }
        </div>
      }
    </div>

    <div class="lh-grid">
      <a class="mk-panel lh-card" routerLink="/catalogue" style="text-decoration:none;color:inherit">
        <h3>Catalogue</h3><span class="mk-muted">course-service : cours publiés, création, publication, achat et liste d'attente.</span></a>
      <a class="mk-panel lh-card" routerLink="/parcours" style="text-decoration:none;color:inherit">
        <h3>Mon parcours</h3><span class="mk-muted">learning-journey-service : inscriptions et progression leçon par leçon.</span></a>
      <a class="mk-panel lh-card" routerLink="/seances-live" style="text-decoration:none;color:inherit">
        <h3>Séances live</h3><span class="mk-muted">live-session-service : cours en direct, inscriptions limitées aux places disponibles et rendez-vous de mentorat.</span></a>
      <a class="mk-panel lh-card" routerLink="/services" style="text-decoration:none;color:inherit">
        <h3>Inter-services</h3><span class="mk-muted">marketplace ↔ course ↔ learning-journey (Feign) et RabbitMQ : bibliothèque, garde-prix, remboursement, liste d'attente, rapport formateur.</span></a>
      <a class="mk-panel lh-card" routerLink="/marketplace" style="text-decoration:none;color:inherit">
        <h3>Back office</h3><span class="mk-muted">marketplace-service : commandes, transactions et factures (profil administrateur).</span></a>
    </div>
  </section>`
})
export class HomeComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly probes = signal<Probe[]>([
    { service: 'course-service', owner: 'Nawres Soua · catalogue', url: '/api/courses?size=1', algo: 'Random', state: 'wait' },
    { service: 'learning-journey-service', owner: 'Mohamed Aziz Ben Mami · parcours', url: '/api/enrollments/me', algo: 'Round Robin', state: 'wait' },
    { service: 'marketplace-service', owner: 'Selim Hechmi · commandes, paiements, factures', url: '/api/orders/my', algo: 'Weighted 3:1', state: 'wait' },
    { service: 'live-session-service', owner: 'Adam Nsiri · séances live et mentorat', url: '/api/live-sessions', algo: 'Round Robin', state: 'wait' }
  ]);

  ngOnInit(): void { this.probeAll(); }

  probeAll(): void {
    this.probes().forEach((p, i) => {
      this.patch(i, { state: 'wait', servedBy: null, status: undefined });
      const t0 = performance.now();
      this.http.get(p.url, { observe: 'response' }).pipe(
        map(r => ({ state: 'up' as const, status: r.status, servedBy: r.headers.get('X-Served-By') })),
        catchError(e => of({ state: (e.status && e.status < 500 ? 'up' : 'down') as Probe['state'], status: e.status,
          servedBy: e.headers?.get('X-Served-By') ?? null }))
      ).subscribe(r => this.patch(i, { ...r, ms: Math.round(performance.now() - t0) }));
    });
  }

  private patch(i: number, change: Partial<Probe>): void {
    this.probes.update(list => list.map((p, j) => (j === i ? { ...p, ...change } : p)));
  }
}
