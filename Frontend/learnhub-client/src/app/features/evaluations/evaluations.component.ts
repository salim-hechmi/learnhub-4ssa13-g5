import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';

interface QuizSummary { id: number; courseId: number; title: string; description?: string; passScore: number; maxAttempts: number;
  timeLimitMinutes: number; status: 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'; }
interface Quiz extends QuizSummary { questions: { id: number; text: string; points: number; multiple: boolean; choices: { id: number; text: string }[] }[]; }
interface Attempt { id: number; quizTitle: string; attemptNumber: number; score: number; passScore: number; passed: boolean; submittedAt: string;
  certificate?: { id: number; code: string }; corrections?: { questionId: number; question: string; correct: boolean }[]; topicsToReview?: string[]; }
interface Stats { title: string; attempts: number; students: number; averageScore: number; passRate: number;
  questions: { questionId: number; text: string; successRate: number }[]; }
interface DraftQuestion { text: string; points: number; topic: string; choices: { text: string; correct: boolean }[]; }
interface Draft { id?: number; courseId: number; title: string; description: string; passScore: number; maxAttempts: number; timeLimitMinutes: number; questions: DraftQuestion[]; }

const newQuestion = (): DraftQuestion => ({ text: '', points: 1, topic: '', choices: [{ text: '', correct: true }, { text: '', correct: false }] });

/** assessment-service via la Gateway : l'étudiant passe les quiz, le formateur les gère. */
@Component({
  selector: 'app-evaluations',
  standalone: true,
  imports: [FormsModule, DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad">
      <div class="mk-crumb">assessment-service</div>
      <h1 class="mk-h1">Évaluations</h1>
      <p class="mk-sub">L'inscription est vérifiée auprès de learning-journey (OpenFeign). Un quiz réussi publie certificate.issued sur RabbitMQ.</p>
      <div class="lh-row">
        @if (staff()) { <button class="mk-btn primary" (click)="edit()">Créer un quiz</button> }
        <button class="mk-btn ghost" (click)="load()">Actualiser</button>
        <a class="mk-btn ghost" routerLink="/verifier">Vérifier un certificat</a>
      </div>
    </div>

    @if (draft(); as d) {
      <form class="mk-panel mk-pad" #f="ngForm" (ngSubmit)="save(d)">
        <h3 class="mk-section-title">{{ d.id ? 'Modifier le quiz' : 'Nouveau quiz' }}</h3>
        <div class="lh-form">
          <label class="mk-field"><span class="mk-label">Titre</span><input class="mk-input" name="title" [(ngModel)]="d.title" required maxlength="150"></label>
          <label class="mk-field"><span class="mk-label">Description</span><input class="mk-input" name="description" [(ngModel)]="d.description" maxlength="1000"></label>
          <label class="mk-field"><span class="mk-label">Identifiant du cours</span><input class="mk-input" type="number" min="1" name="courseId" [(ngModel)]="d.courseId" required></label>
          <label class="mk-field"><span class="mk-label">Seuil de réussite (%)</span><input class="mk-input" type="number" min="1" max="100" name="passScore" [(ngModel)]="d.passScore" required></label>
          <label class="mk-field"><span class="mk-label">Tentatives maximum</span><input class="mk-input" type="number" min="1" max="10" name="maxAttempts" [(ngModel)]="d.maxAttempts" required></label>
          <label class="mk-field"><span class="mk-label">Durée conseillée (min)</span><input class="mk-input" type="number" min="1" max="180" name="time" [(ngModel)]="d.timeLimitMinutes" required></label>
        </div>
        @for (q of d.questions; track q; let i = $index) {
          <h3 class="mk-section-title" style="margin-top:20px">Question {{ i + 1 }} <small>cochez les bonnes réponses</small></h3>
          <div class="lh-form">
            <label class="mk-field"><span class="mk-label">Énoncé</span><input class="mk-input" [name]="'q' + i" [(ngModel)]="q.text" required maxlength="500"></label>
            <label class="mk-field"><span class="mk-label">Thème</span><input class="mk-input" [name]="'t' + i" [(ngModel)]="q.topic" maxlength="80"></label>
            <label class="mk-field"><span class="mk-label">Points</span><input class="mk-input" type="number" min="1" max="100" [name]="'p' + i" [(ngModel)]="q.points" required></label>
          </div>
          @for (c of q.choices; track c; let j = $index) {
            <div class="lh-row" style="margin-top:8px">
              <input type="checkbox" [name]="'k' + i + '-' + j" [(ngModel)]="c.correct" [attr.aria-label]="'Choix ' + (j + 1) + ' correct'">
              <input class="mk-input" style="flex:1" [name]="'c' + i + '-' + j" [(ngModel)]="c.text" required maxlength="300" [attr.aria-label]="'Choix ' + (j + 1)">
              @if (q.choices.length > 2) { <button type="button" class="mk-btn sm ghost" (click)="q.choices.splice(j, 1)">Retirer</button> }
            </div>
          }
          <div class="lh-row" style="margin-top:8px">
            <button type="button" class="mk-btn sm ghost" (click)="q.choices.push({ text: '', correct: false })">Ajouter un choix</button>
            @if (d.questions.length > 1) { <button type="button" class="mk-btn sm ghost" (click)="d.questions.splice(i, 1)">Retirer la question</button> }
          </div>
        }
        <div class="lh-row" style="margin-top:20px">
          <button type="button" class="mk-btn ghost" (click)="addQuestion(d)">Ajouter une question</button>
          <button class="mk-btn primary" [disabled]="f.invalid">Enregistrer</button>
          <button type="button" class="mk-btn ghost" (click)="draft.set(null)">Annuler</button>
        </div>
      </form>
    }

    @if (stats(); as s) {
      <div class="mk-panel mk-pad">
        <h3 class="mk-section-title">{{ s.title }} <small>{{ s.attempts }} tentative(s), {{ s.students }} étudiant(s), moyenne {{ s.averageScore }} %, réussite {{ s.passRate }} %</small></h3>
        @for (q of s.questions; track q.questionId) {
          <div class="lh-row"><span>{{ q.text }}</span><span class="lh-spacer"></span><b>{{ q.successRate }} %</b></div>
          <div class="lh-progress"><span [style.width.%]="q.successRate"></span></div>
        } @empty { <div class="mk-muted">Aucune tentative pour le moment.</div> }
      </div>
    }

    @if (quiz(); as q) {
      <form class="mk-panel mk-pad" (ngSubmit)="submit(q)">
        <h3 class="mk-section-title">{{ q.title }} <small>réussite à {{ q.passScore }} %, durée conseillée {{ q.timeLimitMinutes }} min</small></h3>
        @for (x of q.questions; track x.id; let i = $index) {
          <fieldset style="border:0;padding:0;margin:16px 0"><legend><b>{{ i + 1 }}. {{ x.text }}</b> <span class="mk-muted">{{ x.points }} pt</span></legend>
            @for (c of x.choices; track c.id) {
              <label class="lh-row" style="padding:6px 0;cursor:pointer">
                <input [type]="x.multiple ? 'checkbox' : 'radio'" [name]="'q' + x.id" (change)="choose(x.id, c.id, x.multiple, $any($event.target).checked)"> {{ c.text }}</label>
            }
          </fieldset>
        }
        <div class="lh-row"><button class="mk-btn primary" [disabled]="sending()">Envoyer mes réponses</button>
          <button type="button" class="mk-btn ghost" (click)="quiz.set(null)">Annuler</button></div>
      </form>
    }

    @if (result(); as a) {
      <div [class]="'lh-msg ' + (a.passed ? 'ok' : 'warn')">
        <b>{{ a.passed ? 'Quiz réussi' : 'Pas encore réussi' }} : {{ a.score }} %</b> (seuil {{ a.passScore }} %)
        @if (a.certificate; as c) { <div>Certificat {{ c.code }} <button class="mk-btn sm primary" (click)="pdf(c.id)">Télécharger le PDF</button></div> }
        @if (a.topicsToReview?.length) { <div>À revoir : {{ a.topicsToReview!.join(', ') }}</div> }
        @for (c of a.corrections; track c.questionId) { <div>{{ c.correct ? '✓' : '✗' }} {{ c.question }}</div> }
      </div>
    }

    <div class="lh-grid">
      @for (q of quizzes(); track q.id) {
        <div class="mk-panel lh-card">
          <div class="lh-row"><span [class]="'lh-tag ' + color(q.status)">{{ label(q.status) }}</span><span class="lh-spacer"></span><span class="mk-muted">cours #{{ q.courseId }}</span></div>
          <h3>{{ q.title }}</h3>
          <div class="mk-muted">{{ q.description }}</div>
          <div class="mk-muted">Réussite à {{ q.passScore }} %, {{ q.maxAttempts }} tentative(s)</div>
          <div class="lh-row">
            @if (staff()) {
              @if (q.status === 'PUBLISHED') { <button class="mk-btn sm ghost" (click)="status(q, 'ARCHIVED')">Archiver</button> }
              @else { <button class="mk-btn sm primary" (click)="status(q, 'PUBLISHED')">Publier</button> }
              <button class="mk-btn sm ghost" (click)="showStats(q)">Statistiques</button>
              <button class="mk-btn sm ghost" (click)="edit(q)">Modifier</button>
              <button class="mk-btn sm ghost" (click)="remove(q)">Supprimer</button>
            } @else { <button class="mk-btn sm primary" (click)="start(q)">Commencer</button> }
          </div>
        </div>
      } @empty { <div class="mk-panel mk-empty"><b>Aucun quiz</b>Aucun quiz disponible pour le moment.</div> }
    </div>

    @if (attempts().length) {
      <div class="mk-panel mk-pad">
        <h3 class="mk-section-title">Mes résultats</h3>
        <div class="mk-table-wrap"><table class="mk-table">
          <thead><tr><th>Quiz</th><th class="num">Tentative</th><th class="num">Score</th><th>Date</th><th>Certificat</th></tr></thead>
          <tbody>@for (a of attempts(); track a.id) {
            <tr><td>{{ a.quizTitle }}</td><td class="num">{{ a.attemptNumber }}</td>
              <td class="num"><span [class]="'lh-tag ' + (a.passed ? 'green' : 'red')">{{ a.score }} %</span></td>
              <td>{{ a.submittedAt | date:'dd/MM/yyyy HH:mm' }}</td>
              <td>@if (a.certificate; as c) { {{ c.code }} <button class="mk-btn sm ghost" (click)="pdf(c.id)">PDF</button> }</td></tr>
          }</tbody></table></div>
      </div>
    }
  </section>`
})
export class EvaluationsComponent {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly identity = inject(IdentityService);

  readonly staff = computed(() => this.identity.isStaff());
  readonly quizzes = signal<QuizSummary[]>([]);
  readonly attempts = signal<Attempt[]>([]);
  readonly quiz = signal<Quiz | null>(null);
  readonly result = signal<Attempt | null>(null);
  readonly stats = signal<Stats | null>(null);
  readonly draft = signal<Draft | null>(null);
  readonly sending = signal(false);
  private answers = new Map<number, Set<number>>();

  constructor() {
    // Recharger quand on change de compte
    effect(() => { this.identity.current().key; untracked(() => { this.closeAll(); this.load(); }); });
  }

  load(): void {
    this.http.get<{ content: QuizSummary[] }>('/api/quizzes', { params: { size: 100 } }).subscribe({
      next: p => this.quizzes.set(p.content), error: e => this.toast.error('Quiz', errorMessage(e))
    });
    if (this.staff()) { this.attempts.set([]); return; }
    this.http.get<Attempt[]>('/api/attempts/me').subscribe({ next: a => this.attempts.set(a), error: () => this.attempts.set([]) });
  }

  // ---------- Étudiant ----------

  start(q: QuizSummary): void {
    this.closeAll();
    this.run(this.http.get<Quiz>(`/api/quizzes/${q.id}`), 'Quiz', full => { this.answers.clear(); this.quiz.set(full); });
  }

  choose(questionId: number, choiceId: number, multiple: boolean, checked: boolean): void {
    const chosen = multiple ? this.answers.get(questionId) ?? new Set<number>() : new Set<number>();
    if (checked) chosen.add(choiceId); else chosen.delete(choiceId);
    this.answers.set(questionId, chosen);
  }

  submit(q: Quiz): void {
    const answers = q.questions.map(x => ({ questionId: x.id, choiceIds: [...(this.answers.get(x.id) ?? [])] }));
    this.sending.set(true);
    this.http.post<Attempt>(`/api/quizzes/${q.id}/attempts`, { answers }).subscribe({
      next: a => { this.sending.set(false); this.quiz.set(null); this.result.set(a); this.load(); },
      error: e => { this.sending.set(false); this.toast.error('Tentative refusée', errorMessage(e)); }
    });
  }

  pdf(id: number): void {
    this.run(this.http.get(`/api/certificates/${id}/pdf`, { responseType: 'blob' }), 'Certificat', blob => {
      const link = document.createElement('a');
      link.href = URL.createObjectURL(blob);
      link.download = `certificat-${id}.pdf`;
      link.click();
      setTimeout(() => URL.revokeObjectURL(link.href), 1000);
    });
  }

  // ---------- Formateur ----------

  edit(q?: QuizSummary): void {
    this.closeAll();
    if (!q) { this.draft.set({ courseId: 1, title: '', description: '', passScore: 80, maxAttempts: 3, timeLimitMinutes: 10, questions: [newQuestion()] }); return; }
    this.run(this.http.get<Draft>(`/api/quizzes/${q.id}/edition`), 'Quiz', d => this.draft.set(d));
  }

  addQuestion(d: Draft): void { d.questions.push(newQuestion()); }

  save(d: Draft): void {
    const call = d.id ? this.http.put(`/api/quizzes/${d.id}`, d) : this.http.post('/api/quizzes', d);
    this.run(call, 'Enregistrement refusé', () => { this.draft.set(null); this.toast.success('Quiz enregistré', d.title); this.load(); });
  }

  status(q: QuizSummary, status: string): void {
    this.run(this.http.patch(`/api/quizzes/${q.id}/status`, { status }), 'Statut', () => this.load());
  }

  remove(q: QuizSummary): void {
    if (!confirm(`Supprimer « ${q.title} » ?`)) return;
    this.run(this.http.delete(`/api/quizzes/${q.id}`), 'Suppression refusée', () => this.load());
  }

  showStats(q: QuizSummary): void {
    this.closeAll();
    this.run(this.http.get<Stats>(`/api/quizzes/${q.id}/stats`), 'Statistiques', s => this.stats.set(s));
  }

  label(s: QuizSummary['status']): string { return { DRAFT: 'Brouillon', PUBLISHED: 'Publié', ARCHIVED: 'Archivé' }[s]; }
  color(s: QuizSummary['status']): string { return { DRAFT: 'amber', PUBLISHED: 'green', ARCHIVED: '' }[s]; }

  private closeAll(): void { this.quiz.set(null); this.result.set(null); this.stats.set(null); this.draft.set(null); }

  private run<T>(call: Observable<T>, title: string, done: (value: T) => void): void {
    call.subscribe({ next: done, error: e => this.toast.error(title, errorMessage(e)) });
  }
}
