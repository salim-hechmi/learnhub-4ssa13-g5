import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable } from 'rxjs';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';

type StatutSession = 'PLANIFIEE' | 'EN_COURS' | 'TERMINEE' | 'ANNULEE';
type StatutMentorat = 'DEMANDE' | 'CONFIRME' | 'TERMINE' | 'ANNULE';

interface LiveSession { id?: number; titre: string; description: string; formateur: string; dateDebut: string; dureeMinutes: number;
  lienVisio: string; capaciteMax: number; nbInscrits?: number; placesRestantes?: number; statut?: StatutSession; }
interface Inscription { id: number; sessionId: number; etudiantId: number; etudiantNom: string; dateInscription: string; }
interface Mentorat { id?: number; mentorNom: string; etudiantId: number; etudiantNom: string; sujet: string; dateHeure: string;
  dureeMinutes: number; statut?: StatutMentorat; notes?: string; }

/** Date locale au format attendu par <input type="datetime-local"> (yyyy-MM-ddTHH:mm). */
function inDays(days: number, hour: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  d.setHours(hour, 0, 0, 0);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:00`;
}

/** live-session-service via la Gateway : séances en direct, inscriptions et rendez-vous de mentorat. */
@Component({
  selector: 'app-live-sessions',
  standalone: true,
  imports: [FormsModule, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad">
      <div class="mk-crumb">live-session-service</div>
      <h1 class="mk-h1">Séances live & mentorat</h1>
      <p class="mk-sub">Cours en direct en visioconférence, inscriptions limitées au nombre de places, et rendez-vous individuels avec un mentor.
        Deux instances derrière la Gateway : l'en-tête X-Served-By indique celle qui a répondu.</p>
      <div class="lh-row" style="margin-top:12px">
        <div class="mk-tabs">
          <button class="mk-tab" [class.active]="tab() === 'sessions'" (click)="tab.set('sessions')">Séances live</button>
          <button class="mk-tab" [class.active]="tab() === 'mentorats'" (click)="tab.set('mentorats')">Mentorat</button>
        </div>
        <span class="lh-spacer"></span>
        @if (tab() === 'sessions' && staff()) { <button class="mk-btn primary" (click)="editSession()">Planifier une séance</button> }
        @if (tab() === 'mentorats') { <button class="mk-btn primary" (click)="newMentorat()">Demander un rendez-vous</button> }
        <button class="mk-btn ghost" (click)="load()">Actualiser</button>
      </div>
    </div>

    @if (tab() === 'sessions') {
      @if (draft(); as d) {
        <form class="mk-panel mk-pad" #f="ngForm" (ngSubmit)="saveSession(d)">
          <h3 class="mk-section-title">{{ d.id ? 'Modifier la séance' : 'Nouvelle séance' }}</h3>
          <div class="lh-form">
            <label class="mk-field"><span class="mk-label">Titre</span><input class="mk-input" name="titre" [(ngModel)]="d.titre" required maxlength="150"></label>
            <label class="mk-field"><span class="mk-label">Formateur</span><input class="mk-input" name="formateur" [(ngModel)]="d.formateur" required maxlength="100"></label>
            <label class="mk-field"><span class="mk-label">Date et heure</span><input class="mk-input" type="datetime-local" name="dateDebut" [(ngModel)]="d.dateDebut" required></label>
            <label class="mk-field"><span class="mk-label">Durée (min)</span><input class="mk-input" type="number" min="15" max="480" name="duree" [(ngModel)]="d.dureeMinutes" required></label>
            <label class="mk-field"><span class="mk-label">Places</span><input class="mk-input" type="number" min="1" max="500" name="capacite" [(ngModel)]="d.capaciteMax" required></label>
            <label class="mk-field"><span class="mk-label">Lien visio</span><input class="mk-input" name="lien" [(ngModel)]="d.lienVisio" maxlength="300"></label>
            <label class="mk-field" style="grid-column:1/-1"><span class="mk-label">Description</span><input class="mk-input" name="description" [(ngModel)]="d.description" maxlength="1000"></label>
          </div>
          <div class="lh-row" style="margin-top:16px">
            <button class="mk-btn primary" [disabled]="f.invalid">Enregistrer</button>
            <button type="button" class="mk-btn ghost" (click)="draft.set(null)">Annuler</button>
          </div>
        </form>
      }

      @if (inscrits(); as list) {
        <div class="mk-panel mk-pad">
          <div class="lh-row"><h3 class="mk-section-title" style="margin:0">Inscrits : {{ list.titre }}</h3><span class="lh-spacer"></span>
            <button class="mk-btn sm ghost" (click)="inscrits.set(null)">Fermer</button></div>
          <div class="mk-table-wrap" style="margin-top:12px"><table class="mk-table">
            <thead><tr><th>Étudiant</th><th class="num">Identifiant</th><th>Inscrit le</th><th></th></tr></thead>
            <tbody>@for (i of list.items; track i.id) {
              <tr><td>{{ i.etudiantNom }}</td><td class="num">{{ i.etudiantId }}</td><td>{{ i.dateInscription | date:'dd/MM/yyyy HH:mm' }}</td>
                <td><button class="mk-btn sm ghost" (click)="desinscrire(i)">Désinscrire</button></td></tr>
            } @empty { <tr><td colspan="4" class="mk-muted">Aucun inscrit pour le moment.</td></tr> }</tbody>
          </table></div>
        </div>
      }

      <div class="lh-grid">
        @for (s of sessions(); track s.id) {
          <div class="mk-panel lh-card">
            <div class="lh-row"><span [class]="'lh-tag ' + sessionColor(s.statut)">{{ sessionLabel(s.statut) }}</span><span class="lh-spacer"></span>
              <span class="mk-muted">{{ s.dureeMinutes }} min</span></div>
            <h3>{{ s.titre }}</h3>
            <div class="mk-muted">{{ s.description }}</div>
            <div class="mk-muted">{{ s.formateur }} · {{ s.dateDebut | date:'EEEE d MMMM, HH:mm' }}</div>
            <div class="lh-row"><span class="mk-muted">{{ s.nbInscrits }} / {{ s.capaciteMax }} inscrits</span><span class="lh-spacer"></span>
              <b>{{ s.placesRestantes }} place(s)</b></div>
            <div class="lh-progress"><span [style.width.%]="fill(s)"></span></div>
            <div class="lh-row">
              @if (staff()) {
                @if (s.statut === 'PLANIFIEE') { <button class="mk-btn sm primary" (click)="statut(s, 'EN_COURS')">Démarrer</button> }
                @if (s.statut === 'EN_COURS') { <button class="mk-btn sm primary" (click)="statut(s, 'TERMINEE')">Terminer</button> }
                @if (s.statut === 'PLANIFIEE' || s.statut === 'EN_COURS') { <button class="mk-btn sm ghost" (click)="statut(s, 'ANNULEE')">Annuler</button> }
                <button class="mk-btn sm ghost" (click)="showInscrits(s)">Inscrits</button>
                <button class="mk-btn sm ghost" (click)="editSession(s)">Modifier</button>
                <button class="mk-btn sm ghost" (click)="removeSession(s)">Supprimer</button>
              } @else {
                @if (mine(s); as i) {
                  <span class="lh-tag green">Inscrit</span>
                  @if (s.lienVisio) { <a class="mk-btn sm primary" [href]="s.lienVisio" target="_blank" rel="noopener">Rejoindre</a> }
                  <button class="mk-btn sm ghost" (click)="desinscrire(i)">Se désinscrire</button>
                } @else if (s.statut === 'PLANIFIEE') {
                  <button class="mk-btn sm primary" [disabled]="!s.placesRestantes" (click)="inscrire(s)">{{ s.placesRestantes ? "S'inscrire" : 'Complet' }}</button>
                }
              }
            </div>
          </div>
        } @empty { <div class="mk-panel mk-empty"><b>Aucune séance</b>Aucune séance live planifiée pour le moment.</div> }
      </div>
    }

    @if (tab() === 'mentorats') {
      @if (rdv(); as m) {
        <form class="mk-panel mk-pad" #g="ngForm" (ngSubmit)="saveMentorat(m)">
          <h3 class="mk-section-title">Demande de rendez-vous <small>refusée si le mentor a déjà un rendez-vous qui chevauche ce créneau</small></h3>
          <div class="lh-form">
            <label class="mk-field"><span class="mk-label">Mentor</span><input class="mk-input" name="mentor" [(ngModel)]="m.mentorNom" required maxlength="100"></label>
            <label class="mk-field"><span class="mk-label">Sujet</span><input class="mk-input" name="sujet" [(ngModel)]="m.sujet" required maxlength="300"></label>
            <label class="mk-field"><span class="mk-label">Date et heure</span><input class="mk-input" type="datetime-local" name="date" [(ngModel)]="m.dateHeure" required></label>
            <label class="mk-field"><span class="mk-label">Durée (min)</span><input class="mk-input" type="number" min="15" max="180" name="duree" [(ngModel)]="m.dureeMinutes" required></label>
          </div>
          <div class="lh-row" style="margin-top:16px">
            <button class="mk-btn primary" [disabled]="g.invalid">Envoyer la demande</button>
            <button type="button" class="mk-btn ghost" (click)="rdv.set(null)">Annuler</button>
          </div>
        </form>
      }

      <div class="mk-panel mk-pad">
        <h3 class="mk-section-title">{{ staff() ? 'Tous les rendez-vous' : 'Mes rendez-vous' }}</h3>
        <div class="mk-table-wrap"><table class="mk-table">
          <thead><tr><th>Sujet</th><th>Mentor</th><th>Étudiant</th><th>Date</th><th class="num">Durée</th><th>Statut</th><th></th></tr></thead>
          <tbody>@for (m of mentorats(); track m.id) {
            <tr>
              <td>{{ m.sujet }}@if (m.notes) { <div class="mk-muted">Notes : {{ m.notes }}</div> }</td>
              <td>{{ m.mentorNom }}</td><td>{{ m.etudiantNom }}</td>
              <td>{{ m.dateHeure | date:'dd/MM/yyyy HH:mm' }}</td><td class="num">{{ m.dureeMinutes }} min</td>
              <td><span [class]="'lh-tag ' + mentoratColor(m.statut)">{{ mentoratLabel(m.statut) }}</span></td>
              <td><div class="lh-row">
                @if (staff() && m.statut === 'DEMANDE') { <button class="mk-btn sm primary" (click)="mentoratAction(m, 'confirmer')">Confirmer</button> }
                @if (staff() && m.statut === 'CONFIRME') { <button class="mk-btn sm primary" (click)="terminer(m)">Clôturer</button> }
                @if (m.statut === 'DEMANDE' || m.statut === 'CONFIRME') { <button class="mk-btn sm ghost" (click)="mentoratAction(m, 'annuler')">Annuler</button> }
              </div></td>
            </tr>
          } @empty { <tr><td colspan="7" class="mk-muted">Aucun rendez-vous.</td></tr> }</tbody>
        </table></div>
      </div>
    }
  </section>`
})
export class LiveSessionsComponent {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly identity = inject(IdentityService);

  readonly staff = computed(() => this.identity.isStaff());
  /** Identifiant étudiant transmis par Keycloak (claim student_id). */
  private readonly studentId = computed(() => this.identity.current().studentId ?? 0);

  readonly tab = signal<'sessions' | 'mentorats'>('sessions');
  readonly sessions = signal<LiveSession[]>([]);
  readonly myInscriptions = signal<Inscription[]>([]);
  readonly mentorats = signal<Mentorat[]>([]);
  readonly draft = signal<LiveSession | null>(null);
  readonly rdv = signal<Mentorat | null>(null);
  readonly inscrits = signal<{ titre: string; items: Inscription[] } | null>(null);

  constructor() {
    // Recharger quand on change de compte Keycloak
    effect(() => { this.identity.current().key; untracked(() => { this.draft.set(null); this.rdv.set(null); this.inscrits.set(null); this.load(); }); });
  }

  load(): void {
    this.run(this.http.get<LiveSession[]>('/api/live-sessions'), 'Séances', s => this.sessions.set(s));
    if (this.staff()) {
      this.myInscriptions.set([]);
      this.run(this.http.get<Mentorat[]>('/api/mentorats'), 'Mentorat', m => this.mentorats.set(m));
    } else {
      this.run(this.http.get<Inscription[]>(`/api/live-sessions/etudiants/${this.studentId()}/inscriptions`), 'Inscriptions',
        i => this.myInscriptions.set(i));
      this.run(this.http.get<Mentorat[]>('/api/mentorats', { params: { etudiantId: this.studentId() } }), 'Mentorat',
        m => this.mentorats.set(m));
    }
  }

  // ---------- Séances ----------

  mine(s: LiveSession): Inscription | undefined { return this.myInscriptions().find(i => i.sessionId === s.id); }

  fill(s: LiveSession): number { return s.capaciteMax ? Math.round(100 * (s.nbInscrits ?? 0) / s.capaciteMax) : 0; }

  inscrire(s: LiveSession): void {
    const body = { etudiantId: this.studentId(), etudiantNom: this.identity.current().label };
    this.run(this.http.post(`/api/live-sessions/${s.id}/inscriptions`, body), 'Inscription refusée', () => {
      this.toast.success('Inscription confirmée', s.titre);
      this.load();
    });
  }

  desinscrire(i: Inscription): void {
    this.run(this.http.delete(`/api/live-sessions/${i.sessionId}/inscriptions/${i.id}`), 'Désinscription refusée', () => {
      const list = this.inscrits();
      if (list) this.inscrits.set({ ...list, items: list.items.filter(x => x.id !== i.id) });
      this.load();
    });
  }

  editSession(s?: LiveSession): void {
    this.inscrits.set(null);
    this.draft.set(s ? { ...s, dateDebut: s.dateDebut.slice(0, 16) }
      : { titre: '', description: '', formateur: this.identity.current().label, dateDebut: inDays(1, 10), dureeMinutes: 60, lienVisio: '', capaciteMax: 30 });
  }

  saveSession(d: LiveSession): void {
    const call = d.id ? this.http.put(`/api/live-sessions/${d.id}`, d) : this.http.post('/api/live-sessions', d);
    this.run(call, 'Enregistrement refusé', () => { this.draft.set(null); this.toast.success('Séance enregistrée', d.titre); this.load(); });
  }

  statut(s: LiveSession, statut: StatutSession): void {
    this.run(this.http.patch(`/api/live-sessions/${s.id}/statut`, null, { params: { statut } }), 'Statut refusé', () => this.load());
  }

  showInscrits(s: LiveSession): void {
    this.draft.set(null);
    this.run(this.http.get<Inscription[]>(`/api/live-sessions/${s.id}/inscriptions`), 'Inscrits',
      items => this.inscrits.set({ titre: s.titre, items }));
  }

  removeSession(s: LiveSession): void {
    if (!confirm(`Supprimer « ${s.titre} » et ses inscriptions ?`)) return;
    this.run(this.http.delete(`/api/live-sessions/${s.id}`), 'Suppression refusée', () => this.load());
  }

  sessionLabel(s?: StatutSession): string {
    return { PLANIFIEE: 'Planifiée', EN_COURS: 'En cours', TERMINEE: 'Terminée', ANNULEE: 'Annulée' }[s ?? 'PLANIFIEE'];
  }
  sessionColor(s?: StatutSession): string {
    return { PLANIFIEE: '', EN_COURS: 'green', TERMINEE: 'purple', ANNULEE: 'red' }[s ?? 'PLANIFIEE'];
  }

  // ---------- Mentorat ----------

  newMentorat(): void {
    const who = this.identity.current();
    this.rdv.set({ mentorNom: '', sujet: '', dateHeure: inDays(2, 14), dureeMinutes: 30, etudiantId: this.studentId(), etudiantNom: who.label });
  }

  saveMentorat(m: Mentorat): void {
    this.run(this.http.post('/api/mentorats', m), 'Demande refusée', () => {
      this.rdv.set(null);
      this.toast.success('Demande envoyée', `Rendez-vous avec ${m.mentorNom}`);
      this.load();
    });
  }

  mentoratAction(m: Mentorat, action: 'confirmer' | 'annuler'): void {
    this.run(this.http.patch(`/api/mentorats/${m.id}/${action}`, null), 'Action refusée', () => this.load());
  }

  terminer(m: Mentorat): void {
    const notes = prompt('Notes du mentor (facultatif)') ?? '';
    this.run(this.http.patch(`/api/mentorats/${m.id}/terminer`, notes, { headers: { 'Content-Type': 'text/plain' } }),
      'Clôture refusée', () => this.load());
  }

  mentoratLabel(s?: StatutMentorat): string {
    return { DEMANDE: 'Demandé', CONFIRME: 'Confirmé', TERMINE: 'Terminé', ANNULE: 'Annulé' }[s ?? 'DEMANDE'];
  }
  mentoratColor(s?: StatutMentorat): string {
    return { DEMANDE: 'amber', CONFIRME: 'green', TERMINE: 'purple', ANNULE: 'red' }[s ?? 'DEMANDE'];
  }

  private run<T>(call: Observable<T>, title: string, done: (value: T) => void): void {
    call.subscribe({ next: done, error: e => this.toast.error(title, errorMessage(e)) });
  }
}
