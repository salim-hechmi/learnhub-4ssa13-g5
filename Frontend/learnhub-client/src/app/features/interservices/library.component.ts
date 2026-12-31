import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { IdentityService, errorMessage } from '../../core/identity';

interface LibraryItem {
  courseId: number; courseTitle: string; orderId: number; pricePaid: number; purchasedAt: string;
  totalLessons?: number; totalDurationMin?: number; enrollmentId?: number; progressPercent?: number;
  remainingLessons?: number; remainingMinutes?: number; learningStatus: string;
}
interface Library {
  studentId: string; warnings: string[]; courses: LibraryItem[];
  summary: { coursesOwned: number; completed: number; inProgress: number; notStarted: number; awaitingActivation: number;
    totalSpent: number; currency: string; averageProgress?: number; remainingMinutes?: number };
}

/** SYNC avec 2 microservices : achats (marketplace) + programme (course-service) + progression (learning-journey). */
@Component({
  selector: 'app-library',
  standalone: true,
  imports: [DecimalPipe, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <div class="mk-panel mk-pad">
    <h3 class="mk-section-title">Ma bibliothèque <small>GET /api/library/me</small></h3>
    @if (error()) { <div class="lh-msg ko">{{ error() }}</div> }
    @if (lib(); as l) {
      @for (w of l.warnings; track w) { <div class="lh-msg warn" style="margin-bottom:8px">{{ w }}</div> }
      <section class="mk-kpis" style="margin:12px 0">
        <div class="mk-panel mk-kpi blue"><div class="label">Cours achetés</div><div class="value">{{ l.summary.coursesOwned }}</div>
          <div class="hint">{{ l.summary.totalSpent | number:'1.2-2' }} {{ l.summary.currency }} dépensés</div></div>
        <div class="mk-panel mk-kpi emerald"><div class="label">En cours / terminés</div><div class="value">{{ l.summary.inProgress }} / {{ l.summary.completed }}</div>
          <div class="hint">Progression moyenne : {{ l.summary.averageProgress ?? 0 }} %</div></div>
        <div class="mk-panel mk-kpi amber"><div class="label">Pas commencés</div><div class="value">{{ l.summary.notStarted }}</div>
          <div class="hint">{{ l.summary.awaitingActivation }} en attente d'activation</div></div>
        <div class="mk-panel mk-kpi purple"><div class="label">Temps restant</div><div class="value">{{ l.summary.remainingMinutes ?? 0 }} min</div>
          <div class="hint">d'après le programme de course-service</div></div>
      </section>
      <div class="mk-table-wrap"><table class="mk-table">
        <thead><tr><th>Cours</th><th>Commande</th><th>Payé</th><th>Programme</th><th>Progression</th><th>Statut</th></tr></thead>
        <tbody>
          @for (c of l.courses; track c.courseId) {
            <tr><td class="mk-strong">{{ c.courseTitle }} <span class="mk-muted">#{{ c.courseId }}</span></td>
              <td>#{{ c.orderId }}<div class="mk-muted">{{ c.purchasedAt | date:'dd/MM/yyyy' }}</div></td>
              <td>{{ c.pricePaid | number:'1.2-2' }}</td>
              <td>{{ c.totalLessons ?? '—' }} leçons · {{ c.totalDurationMin ?? '—' }} min</td>
              <td style="min-width:140px">@if (c.progressPercent !== null && c.progressPercent !== undefined) {
                  <div class="lh-progress"><span [style.width.%]="c.progressPercent"></span></div>{{ c.progressPercent }} %
                } @else { — }</td>
              <td><span class="lh-tag" [class.green]="c.learningStatus === 'TERMINE'" [class.amber]="c.learningStatus === 'EN_ATTENTE_ACTIVATION'">{{ c.learningStatus }}</span></td></tr>
          } @empty { <tr><td colspan="6" class="mk-muted">Aucun cours payé pour ce profil.</td></tr> }
        </tbody></table></div>
    }
  </div>`
})
export class LibraryComponent {
  private readonly http = inject(HttpClient);
  private readonly identity = inject(IdentityService);
  readonly lib = signal<Library | null>(null);
  readonly error = signal<string | null>(null);

  constructor() {
    effect(() => { this.identity.current(); untracked(() => this.load()); });
  }

  load(): void {
    this.error.set(null);
    this.http.get<Library>('/api/library/me').subscribe({
      next: l => this.lib.set(l),
      error: e => { this.lib.set(null); this.error.set(errorMessage(e)); }
    });
  }
}
