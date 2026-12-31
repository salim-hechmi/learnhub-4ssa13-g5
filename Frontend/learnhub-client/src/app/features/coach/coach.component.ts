import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';

interface Enrollment { id: number; courseId: number; courseTitle: string; status: string; suspensionReason?: string; }
interface Session { week: number; day: number; minutes: number; lessons: { lessonId: number; title: string; minutes: number }[]; }
interface Plan { id: string; courseTitle: string; status: string; hoursPerWeek: number; daysPerWeek: number;
  remainingMinutes: number; weeks: number; sessions: Session[]; }
interface Advice { courseId: number; title: string; score: number; reason: string; }
interface Recommendations { current: Advice[]; afterCompletion?: { items: Advice[] }; }

/** ai-learning-coach-service (Python / FastAPI / MongoDB) via la Gateway : plans d'étude et cours conseillés. */
@Component({
  selector: 'app-coach',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad">
      <div class="mk-crumb">ai-learning-coach-service · Python</div>
      <h1 class="mk-h1">Mon coach</h1>
      <p class="mk-sub">Un planning selon votre temps libre, et des cours proches de ceux que vous suivez.</p>
    </div>
    @if (!studentId()) {
      <div class="lh-msg warn">Choisissez un profil étudiant (en haut à droite).</div>
    } @else {
      <div class="mk-panel mk-pad">
        <h3 class="mk-section-title">Créer un plan d'étude <small>learning-journey + course-service</small></h3>
        <div class="lh-form">
          <label class="mk-field"><span class="mk-label">Cours suivi</span>
            <select class="mk-input" [(ngModel)]="courseId">
              @for (c of courses(); track c.id) { <option [ngValue]="c.courseId">{{ c.courseTitle }}</option> }
            </select></label>
          <label class="mk-field"><span class="mk-label">Heures par semaine</span><input class="mk-input" type="number" min="1" max="60" [(ngModel)]="hours"></label>
          <label class="mk-field"><span class="mk-label">Jours par semaine</span><input class="mk-input" type="number" min="1" max="7" [(ngModel)]="days"></label>
          <button class="mk-btn primary" [disabled]="!courseId" (click)="create()">Générer le plan</button>
        </div>
      </div>

      @for (p of plans(); track p.id) {
        <div class="mk-panel mk-pad">
          <div class="lh-row"><h3 class="mk-section-title" style="margin:0">{{ p.courseTitle }}</h3>
            <span [class]="'lh-tag ' + (p.status === 'ACTIVE' ? 'green' : p.status === 'CANCELLED' ? 'red' : '')">{{ p.status }}</span>
            <span class="lh-spacer"></span><button class="mk-btn sm ghost" (click)="remove(p)">Supprimer</button></div>
          <p class="mk-help">{{ p.remainingMinutes }} min restantes, {{ p.weeks }} semaine(s) à {{ p.hoursPerWeek }} h sur {{ p.daysPerWeek }} jour(s).</p>
          @if (p.status === 'ACTIVE') {
            <div class="mk-table-wrap"><table class="mk-table">
              <thead><tr><th>Semaine</th><th>Séance</th><th>Leçons</th><th class="num">Durée</th></tr></thead>
              <tbody>@for (s of p.sessions; track $index) {
                <tr><td>{{ s.week }}</td><td>{{ s.day }}</td><td>@for (l of s.lessons; track $index) { <div>{{ l.title }} <span class="mk-muted">{{ l.minutes }} min</span></div> }</td>
                  <td class="num">{{ s.minutes }} min</td></tr> }</tbody></table></div>
          }
        </div>
      } @empty { <div class="mk-panel mk-empty"><b>Aucun plan</b>Choisissez un cours ci-dessus.</div> }

      @if (advice(); as a) {
        <div class="mk-panel mk-pad">
          <h3 class="mk-section-title">Cours conseillés</h3>
          @for (c of a.current; track c.courseId) {
            <div class="lh-row" style="padding:8px 0"><b>{{ c.title }}</b><span class="mk-muted">{{ c.reason }}</span></div>
          } @empty { <div class="mk-muted">Aucun autre cours publié.</div> }
          @if (a.afterCompletion?.items?.length) {
            <div class="lh-msg ok" style="margin-top:12px">Préparé à la fin de votre dernier cours : {{ a.afterCompletion!.items[0].title }}</div>
          }
        </div>
      }
    }
  </section>`
})
export class CoachComponent {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly identity = inject(IdentityService);

  readonly studentId = computed(() => this.identity.current().studentId);
  readonly courses = signal<Enrollment[]>([]);
  readonly plans = signal<Plan[]>([]);
  readonly advice = signal<Recommendations | null>(null);
  courseId: number | null = null;
  hours = 4;
  days = 3;

  constructor() {
    effect(() => { const id = this.studentId(); untracked(() => this.load(id)); });
  }

  private load(id: number | undefined): void {
    this.courses.set([]); this.plans.set([]); this.advice.set(null); this.courseId = null;
    if (!id) return;
    this.http.get<Enrollment[]>('/api/enrollments/me').subscribe({
      next: list => { this.courses.set(list.filter(e => e.status === 'ACTIVE' && !e.suspensionReason)); this.courseId = this.courses()[0]?.courseId ?? null; },
      error: e => this.toast.error('Mes cours', errorMessage(e))
    });
    this.loadPlans(id);
    this.http.get<Recommendations>(`/api/students/${id}/recommendations`).subscribe({
      next: a => this.advice.set(a), error: e => this.toast.error('Cours conseillés', errorMessage(e))
    });
  }

  private loadPlans(id: number): void {
    this.http.get<Plan[]>('/api/study-plans', { params: { studentId: id } }).subscribe({
      next: list => this.plans.set(list.filter(p => p.status !== 'REPLACED')), error: e => this.toast.error("Plans d'étude", errorMessage(e))
    });
  }

  create(): void {
    const id = this.studentId()!;
    this.http.post<Plan>('/api/study-plans', { studentId: id, courseId: this.courseId, hoursPerWeek: this.hours, daysPerWeek: this.days }).subscribe({
      next: p => { this.toast.success('Plan créé', `${p.weeks} semaine(s)`); this.loadPlans(id); },
      error: e => this.toast.error('Plan refusé', errorMessage(e))
    });
  }

  remove(p: Plan): void {
    this.http.delete(`/api/study-plans/${p.id}`).subscribe({
      next: () => this.loadPlans(this.studentId()!), error: e => this.toast.error('Suppression', errorMessage(e))
    });
  }
}
