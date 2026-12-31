import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin, of } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';
import { Course } from '../catalogue/catalogue.component';

interface Enrollment { id: number; studentId: number; courseId: number; courseTitle: string; enrolledAt: string; status: string; suspensionReason?: string; }
interface Progress { enrollmentId: number; completedLessons: number; totalLessons: number; progressPercent: number; status: string; }
type Row = Enrollment & { progress?: Progress };
interface Lesson { id: number; title: string; durationMin?: number; }
interface Session { enrollmentId: number; courseTitle: string; availableMinutes: number; plannedMinutes: number; partialLesson: boolean;
  lessons: Lesson[]; remainingLessons: number; remainingMinutes: number; }
interface Insight { enrollmentId: number; courseTitle: string; progressPercent: number; daysInactive: number; remainingMinutes?: number;
  recommendedMinutesPerDay?: number; refundDaysLeft?: number; riskScore: number; riskLevel: string; warnings: string[]; }
interface Report { enrollmentId: number; lessonsCompleted: number; durationDays: number; activeDays: number; lessonsPerActiveDay: number;
  totalStudyMinutes?: number; mention: string; }

/** learning-journey-service (Aziz) via la Gateway : inscriptions de l'étudiant et progression. */
@Component({
  selector: 'app-parcours',
  standalone: true,
  imports: [FormsModule, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad">
      <div class="mk-crumb">learning-journey-service</div>
      <h1 class="mk-h1">Mon parcours</h1>
      <p class="mk-sub">Un cours acheté apparaît ici tout seul (RabbitMQ : payment.completed) ; un cours remboursé est suspendu (order.refunded).</p>
    </div>

    @if (!studentId()) {
      <div class="lh-msg warn">Choisissez un profil étudiant (en haut à droite) : learning-journey identifie les étudiants par un id numérique.</div>
    } @else {
      <div class="mk-panel mk-pad">
        <h3 class="mk-section-title">S'inscrire à un cours <small>course-service (publié ?) + marketplace-service (acheté ?)</small></h3>
        <div class="lh-form">
          <label class="mk-field"><span class="mk-label">Cours publié</span>
            <select class="mk-input" [(ngModel)]="courseId">
              @for (c of courses(); track c.id) { <option [ngValue]="c.id">#{{ c.id }} · {{ c.title }}</option> }
            </select></label>
          <button class="mk-btn primary" [disabled]="!courseId" (click)="enroll()">S'inscrire</button>
          <button class="mk-btn ghost" (click)="load()">Actualiser</button>
        </div>
      </div>

      @if (insights().length) {
        <div class="mk-panel mk-pad">
          <h3 class="mk-section-title">Suivi de mes cours <small>risque d'abandon et rythme conseillé</small></h3>
          <div class="mk-table-wrap"><table class="mk-table">
            <thead><tr><th>Cours</th><th>Risque</th><th class="num">Inactif</th><th class="num">Temps restant</th><th class="num">Rythme conseillé</th><th class="num">Remboursable encore</th></tr></thead>
            <tbody>@for (i of insights(); track i.enrollmentId) {
              <tr><td>{{ i.courseTitle }}@for (w of i.warnings; track w) { <div class="mk-muted">{{ w }}</div> }</td>
                <td><span [class]="'lh-tag ' + riskColor(i.riskLevel)">{{ i.riskLevel }} · {{ i.riskScore }}</span></td>
                <td class="num">{{ i.daysInactive }} j</td>
                <td class="num">{{ i.remainingMinutes != null ? i.remainingMinutes + ' min' : 'inconnu' }}</td>
                <td class="num">{{ i.recommendedMinutesPerDay != null ? i.recommendedMinutesPerDay + ' min/j' : '—' }}</td>
                <td class="num">{{ i.refundDaysLeft != null ? i.refundDaysLeft + ' j' : '—' }}</td></tr>
            }</tbody></table></div>
        </div>
      }

      @if (session(); as s) {
        <div class="mk-panel mk-pad">
          <h3 class="mk-section-title">Séance d'étude : {{ s.courseTitle }} <small>{{ s.plannedMinutes }} min sur {{ s.availableMinutes }}</small></h3>
          @if (s.partialLesson) { <div class="lh-msg warn">La prochaine leçon dépasse le temps disponible : commencez-la seulement.</div> }
          @for (l of s.lessons; track l.id) {
            <div class="lh-row" style="padding:8px 0"><span>{{ l.title }}</span><span class="mk-muted">{{ l.durationMin ?? 10 }} min</span><span class="lh-spacer"></span>
              <button class="mk-btn sm primary" (click)="complete(s.enrollmentId, l.id)">Terminée</button></div>
          } @empty { <div class="mk-muted">Aucune leçon restante dans le programme.</div> }
          <p class="mk-help">Reste en tout : {{ s.remainingLessons }} leçon(s), {{ s.remainingMinutes }} min.</p>
        </div>
      }

      @if (report(); as b) {
        <div class="lh-msg ok">Bilan : {{ b.lessonsCompleted }} leçon(s) en {{ b.durationDays }} jour(s), dont {{ b.activeDays }} jour(s) actif(s),
          {{ b.lessonsPerActiveDay }} leçon(s) par jour actif. Mention {{ b.mention }}.</div>
      }

      @if (!rows().length) { <div class="mk-panel mk-empty"><b>Aucune inscription</b>Inscrivez-vous à un cours ci-dessus.</div> }
      <div class="lh-grid">
        @for (r of rows(); track r.id) {
          <div class="mk-panel lh-card">
            <div class="lh-row"><span class="lh-tag">{{ r.progress?.status ?? '…' }}</span><span class="lh-spacer"></span>
              <span class="mk-muted">cours #{{ r.courseId }}</span></div>
            <h3>{{ r.courseTitle }}</h3>
            <div class="mk-muted">Inscrit le {{ r.enrolledAt | date:'dd/MM/yyyy HH:mm' }}</div>
            @if (r.suspensionReason) { <div class="lh-msg ko">Accès suspendu : commande remboursée. Votre progression est conservée.</div> }
            @if (r.progress; as p) {
              <div class="lh-progress"><span [style.width.%]="p.progressPercent"></span></div>
              <div class="lh-row"><b>{{ p.progressPercent }} %</b><span class="mk-muted">{{ p.completedLessons }} / {{ p.totalLessons }} leçons</span></div>
            }
            @if (!r.suspensionReason) {
              <div class="lh-row">
                <input class="mk-input" type="number" min="5" max="480" style="width:80px" [(ngModel)]="minutes" aria-label="Minutes disponibles">
                <button class="mk-btn sm primary" (click)="plan(r.id)">Planifier (min)</button>
                <button class="mk-btn sm ghost" (click)="sync(r)">Synchroniser</button>
                @if (r.status === 'COMPLETED') { <button class="mk-btn sm ghost" (click)="showReport(r.id)">Bilan</button> }
              </div>
            }
          </div>
        }
      </div>
    }
  </section>`
})
export class ParcoursComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly identity = inject(IdentityService);

  readonly studentId = computed(() => this.identity.current().studentId);
  readonly rows = signal<Row[]>([]);
  readonly courses = signal<Course[]>([]);
  readonly insights = signal<Insight[]>([]);
  readonly session = signal<Session | null>(null);
  readonly report = signal<Report | null>(null);
  courseId: number | null = null;
  minutes = 45;

  constructor() {
    // Recharger quand on change de profil
    effect(() => { this.studentId(); untracked(() => { this.session.set(null); this.report.set(null); this.load(); }); });
  }

  ngOnInit(): void {
    this.http.get<{ content: Course[] }>('/api/courses', { params: { size: 50 } }).subscribe({
      next: p => { this.courses.set(p.content ?? []); this.courseId ??= p.content?.[0]?.id ?? null; },
      error: () => this.courses.set([])
    });
  }

  load(): void {
    if (!this.identity.current().studentId) { this.rows.set([]); this.insights.set([]); return; }
    this.http.get<Insight[]>('/api/enrollments/me/insights').subscribe({
      next: list => this.insights.set(list), error: () => this.insights.set([])
    });
    this.http.get<Enrollment[]>('/api/enrollments/me').pipe(
      switchMap(list => list.length
        ? forkJoin(list.map(e => this.http.get<Progress>(`/api/enrollments/${e.id}/progress`).pipe(
            map(progress => ({ ...e, progress } as Row)), catchError(() => of(e as Row)))))
        : of([] as Row[]))
    ).subscribe({ next: rows => this.rows.set(rows), error: e => this.toast.error('learning-journey-service', errorMessage(e)) });
  }

  enroll(): void {
    this.http.post<Enrollment>(`/api/enrollments/courses/${this.courseId}`, {}, { params: { studentName: this.identity.current().label } }).subscribe({
      next: e => { this.toast.success('Inscription créée', e.courseTitle); this.load(); },
      error: e => this.toast.error('Inscription refusée', errorMessage(e))
    });
  }

  plan(id: number): void {
    this.http.get<Session>(`/api/enrollments/${id}/study-session`, { params: { minutes: this.minutes } }).subscribe({
      next: s => this.session.set(s), error: e => this.toast.error("Séance d'étude", errorMessage(e))
    });
  }

  complete(id: number, lessonId: number): void {
    this.http.put(`/api/enrollments/${id}/lessons/${lessonId}/complete`, {}).subscribe({
      next: () => { this.load(); this.plan(id); }, error: e => this.toast.error('Leçon', errorMessage(e))
    });
  }

  sync(r: Row): void {
    this.http.post<{ lessonsBefore: number; lessonsAfter: number; progressAfter: number }>(`/api/enrollments/${r.id}/sync-curriculum`, {}).subscribe({
      next: s => { this.toast.success('Programme synchronisé', `${s.lessonsBefore} → ${s.lessonsAfter} leçons, ${s.progressAfter} %`); this.load(); },
      error: e => this.toast.error('Synchronisation', errorMessage(e))
    });
  }

  showReport(id: number): void {
    this.http.get<Report>(`/api/enrollments/${id}/completion-report`).subscribe({
      next: b => this.report.set(b), error: e => this.toast.error('Bilan', errorMessage(e))
    });
  }

  riskColor(level: string): string {
    return level === 'ELEVE' ? 'red' : level === 'MOYEN' ? 'amber' : 'green';
  }
}
