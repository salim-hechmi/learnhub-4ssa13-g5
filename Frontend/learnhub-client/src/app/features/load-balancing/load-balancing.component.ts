import { HttpClient, HttpHeaders } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';

interface Target { service: string; algo: string; expected: string; url: string; headers?: Record<string, string>; }
interface Hit { n: number; instance: string; status: number; ms: number; }

const COLORS = ['#2563eb', '#059669', '#db2777', '#ea580c', '#7c3aed', '#0891b2'];

/**
 * Envoie N requêtes à la Gateway et compte l'instance qui a répondu (en-tête X-Served-By ajouté par la Gateway).
 * Les 3 algorithmes configurés dans la Gateway sont visibles : Weighted 3:1, Random et Round Robin.
 */
@Component({
  selector: 'app-load-balancing',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad">
      <div class="mk-crumb">API Gateway · Spring Cloud LoadBalancer · Eureka</div>
      <h1 class="mk-h1">Load balancing</h1>
      <p class="mk-sub">Chaque microservice tourne en 2 instances enregistrées dans les 2 serveurs Eureka.
        Le front n'appelle que la Gateway ; elle choisit l'instance et l'indique dans <code>X-Served-By</code>.</p>
      <div class="lh-form" style="margin-top:12px">
        <label class="mk-field"><span class="mk-label">Microservice</span>
          <select class="mk-input" [(ngModel)]="targetIndex">
            @for (t of targets; track t.service; let i = $index) { <option [ngValue]="i">{{ t.service }} : {{ t.algo }}</option> }
          </select></label>
        <label class="mk-field"><span class="mk-label">Requêtes</span><input class="mk-input" type="number" min="1" max="200" [(ngModel)]="count"></label>
        <button class="mk-btn primary" [disabled]="running()" (click)="run()">{{ running() ? 'En cours…' : 'Lancer' }}</button>
        <a class="mk-btn ghost" href="http://localhost:8761" target="_blank">Eureka 8761</a>
      </div>
    </div>

    @if (hits().length) {
      <div class="mk-panel mk-pad">
        <h3 class="mk-section-title">{{ current().service }} <small>GET {{ current().url }} · attendu : {{ current().expected }}</small></h3>
        <div class="mk-bars">
          @for (s of stats(); track s.instance) {
            <div class="mk-bar-row" style="display:grid;grid-template-columns:260px 1fr 90px;gap:12px;align-items:center;margin:6px 0">
              <code>{{ s.instance }}</code>
              <div class="mk-bar"><span [style.width.%]="s.pct" [style.background]="s.color"></span></div>
              <b>{{ s.count }} ({{ s.pct }} %)</b>
            </div>
          }
        </div>
        <h3 class="mk-section-title" style="margin-top:16px">Ordre des réponses</h3>
        <div class="lh-strip">
          @for (h of hits(); track h.n) {
            <span [style.background]="color(h.instance)" [title]="'#' + h.n + ' → ' + h.instance + ' (' + h.status + ', ' + h.ms + ' ms)'">{{ short(h.instance) }}</span>
          }
        </div>
      </div>
    }
  </section>`
})
export class LoadBalancingComponent {
  private readonly http = inject(HttpClient);

  readonly targets: Target[] = [
    { service: 'marketplace-service', algo: 'Weighted (poids 3 et 1)', expected: '≈ 75 % / 25 %', url: '/api/orders/stats',
      headers: { 'X-User-Id': 'admin-0000-4000-8000-000000000099', 'X-User-Roles': 'ADMIN' } },
    { service: 'course-service', algo: 'Random', expected: 'répartition aléatoire, ≈ 50 / 50 sur beaucoup de requêtes', url: '/api/courses?size=1' },
    { service: 'learning-journey-service', algo: 'Round Robin', expected: 'alternance stricte 1, 2, 1, 2…', url: '/api/enrollments' }
  ];
  targetIndex = 0;
  count = 20;

  readonly running = signal(false);
  readonly hits = signal<Hit[]>([]);
  readonly current = signal<Target>(this.targets[0]);
  private palette = new Map<string, string>();

  readonly stats = computed(() => {
    const total = this.hits().length || 1;
    const counts = new Map<string, number>();
    this.hits().forEach(h => counts.set(h.instance, (counts.get(h.instance) ?? 0) + 1));
    return [...counts.entries()].sort().map(([instance, count]) =>
      ({ instance, count, pct: Math.round((count * 100) / total), color: this.color(instance) }));
  });

  async run(): Promise<void> {
    const target = this.targets[this.targetIndex];
    this.current.set(target);
    this.hits.set([]);
    this.palette.clear();
    this.running.set(true);
    for (let n = 1; n <= this.count; n++) {
      const t0 = performance.now();
      let hit: Hit;
      try {
        const res = await firstValueFrom(this.http.get(target.url, { observe: 'response', headers: new HttpHeaders(target.headers ?? {}) }));
        hit = { n, instance: res.headers.get('X-Served-By') ?? 'inconnue', status: res.status, ms: Math.round(performance.now() - t0) };
      } catch (e) {
        const err = e as { status: number; headers?: HttpHeaders };
        hit = { n, instance: err.headers?.get('X-Served-By') ?? 'échec', status: err.status, ms: Math.round(performance.now() - t0) };
      }
      this.hits.update(list => [...list, hit]);
    }
    this.running.set(false);
  }

  color(instance: string): string {
    if (!this.palette.has(instance)) this.palette.set(instance, COLORS[this.palette.size % COLORS.length]);
    return this.palette.get(instance)!;
  }

  /** « course-service:course-2 » → « 2 » ; « marketplace-service:8095 » → « 8095 » */
  short(instance: string): string {
    const last = instance.split(':').pop() ?? instance;
    const m = last.match(/(\d+)$/);
    return m ? m[1] : last.slice(0, 3);
  }
}
