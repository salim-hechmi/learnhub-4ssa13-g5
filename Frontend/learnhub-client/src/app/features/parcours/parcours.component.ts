import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnInit, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin, of } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';
import { Course } from '../catalogue/catalogue.component';

interface Enrollment { id: number; studentId: number; courseId: number; courseTitle: string; enrolledAt: string; }
interface Progress { enrollmentId: number; completedLessons: number; totalLessons: number; progressPercent: number; status: string; }
type Row = Enrollment & { progress?: Progress };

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
      <p class="mk-sub">GET /api/enrollments/me (en-tête X-Student-Id) puis la progression de chaque inscription.
        Cette progression décide du remboursement côté marketplace.</p>
    </div>

    @if (!studentId()) {
      <div class="lh-msg warn">Choisissez un profil étudiant (en haut à droite) : learning-journey identifie les étudiants par un id numérique.</div>
    } @else {
      <div class="mk-panel mk-pad">
        <h3 class="mk-section-title">S'inscrire à un cours <small>POST /api/enrollments</small></h3>
        <div class="lh-form">
          <label class="mk-field"><span class="mk-label">Cours publié</span>
            <select class="mk-input" [(ngModel)]="courseId">
              @for (c of courses(); track c.id) { <option [ngValue]="c.id">#{{ c.id }} · {{ c.title }}</option> }
            </select></label>
          <label class="mk-field"><span class="mk-label">Nombre de leçons</span><input class="mk-input" type="number" min="1" [(ngModel)]="lessons"></label>
          <button class="mk-btn primary" [disabled]="!courseId" (click)="enroll()">S'inscrire</button>
        </div>
      </div>

      @if (!rows().length) { <div class="mk-panel mk-empty"><b>Aucune inscription</b>Inscrivez-vous à un cours ci-dessus.</div> }
      <div class="lh-grid">
        @for (r of rows(); track r.id) {
          <div class="mk-panel lh-card">
            <div class="lh-row"><span class="lh-tag">{{ r.progress?.status ?? '…' }}</span><span class="lh-spacer"></span>
              <span class="mk-muted">cours #{{ r.courseId }}</span></div>
            <h3>{{ r.courseTitle }}</h3>
            <div class="mk-muted">Inscrit le {{ r.enrolledAt | date:'dd/MM/yyyy HH:mm' }}</div>
            @if (r.progress; as p) {
              <div class="lh-progress"><span [style.width.%]="p.progressPercent"></span></div>
              <div class="lh-row"><b>{{ p.progressPercent }} %</b><span class="mk-muted">{{ p.completedLessons }} / {{ p.totalLessons }} leçons</span>
                <span class="lh-spacer"></span>
                <button class="mk-btn sm primary" [disabled]="p.completedLessons >= p.totalLessons" (click)="next(r)">Leçon suivante terminée</button>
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

  readonly studentId = signal<number | undefined>(undefined);
  readonly rows = signal<Row[]>([]);
  readonly courses = signal<Course[]>([]);
  courseId: number | null = null;
  lessons = 10;

  constructor() {
    // Recharger quand on change de profil
    effect(() => { this.studentId.set(this.identity.current().studentId); untracked(() => this.load()); });
  }

  ngOnInit(): void {
    this.http.get<{ content: Course[] }>('/api/courses', { params: { size: 50 } }).subscribe({
      next: p => { this.courses.set(p.content ?? []); this.courseId ??= p.content?.[0]?.id ?? null; },
      error: () => this.courses.set([])
    });
  }

  load(): void {
    if (!this.identity.current().studentId) { this.rows.set([]); return; }
    this.http.get<Enrollment[]>('/api/enrollments/me').pipe(
      switchMap(list => list.length
        ? forkJoin(list.map(e => this.http.get<Progress>(`/api/enrollments/${e.id}/progress`).pipe(
            map(progress => ({ ...e, progress } as Row)), catchError(() => of(e as Row)))))
        : of([] as Row[]))
    ).subscribe({ next: rows => this.rows.set(rows), error: e => this.toast.error('learning-journey-service', errorMessage(e)) });
  }

  enroll(): void {
    const c = this.courses().find(x => x.id === this.courseId);
    if (!c) return;
    this.http.post('/api/enrollments', {
      studentId: this.identity.current().studentId, studentName: this.identity.current().label,
      courseId: c.id, courseTitle: c.title, totalLessons: this.lessons
    }).subscribe({
      next: () => { this.toast.success('Inscription créée', c.title); this.load(); },
      error: e => this.toast.error('Inscription refusée', errorMessage(e))
    });
  }

  next(r: Row): void {
    const lesson = (r.progress?.completedLessons ?? 0) + 1;
    this.http.put(`/api/enrollments/${r.id}/lessons/${lesson}/complete`, {}).subscribe({
      next: () => this.load(),
      error: e => this.toast.error('Leçon', errorMessage(e))
    });
  }
}
