import { DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { forkJoin } from 'rxjs';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';

export interface Course {
  id: number; title: string; description?: string; price: number; level: string; status: string;
  instructorId: string; categoryName?: string; chaptersCount?: number;
}

const DEMO_INSTRUCTOR = 'instructor-001';

/**
 * course-service (Nawres) via la Gateway : catalogue publié, cours à venir, création / publication / prix.
 * Acheter crée une commande dans marketplace-service ; « Prévenez-moi » l'inscrit en liste d'attente :
 * à la publication, course-service publie course.published sur RabbitMQ et le marketplace crée la commande.
 */
@Component({
  selector: 'app-catalogue',
  standalone: true,
  imports: [FormsModule, DecimalPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad">
      <div class="mk-crumb">course-service</div>
      <h1 class="mk-h1">Catalogue</h1>
      <p class="mk-sub">Cours publiés (GET /api/courses) et cours à venir du formateur {{ instructor() }}.</p>
    </div>

    @if (identity.isStaff()) {
      <div class="mk-panel mk-pad">
        <h3 class="mk-section-title">Nouveau cours <small>POST /api/courses (créé en DRAFT)</small></h3>
        <div class="lh-form">
          <label class="mk-field"><span class="mk-label">Titre</span><input class="mk-input" [(ngModel)]="form.title"></label>
          <label class="mk-field"><span class="mk-label">Prix (TND)</span><input class="mk-input" type="number" min="0" [(ngModel)]="form.price"></label>
          <label class="mk-field"><span class="mk-label">Niveau</span>
            <select class="mk-input" [(ngModel)]="form.level">
              <option>BEGINNER</option><option>INTERMEDIATE</option><option>ADVANCED</option>
            </select></label>
          <label class="mk-field"><span class="mk-label">Formateur</span><input class="mk-input" [(ngModel)]="form.instructorId"></label>
          <button class="mk-btn primary" [disabled]="!form.title" (click)="create()">Créer le cours</button>
        </div>
      </div>
    }

    <h3 class="mk-section-title">Cours publiés <small>{{ published().length }}</small></h3>
    @if (!published().length) { <div class="mk-panel mk-empty"><b>Aucun cours publié</b>Créez un cours (profil formateur) puis publiez-le.</div> }
    <div class="lh-grid">
      @for (c of published(); track c.id) {
        <div class="mk-panel lh-card">
          <div class="lh-row"><span class="lh-tag green">PUBLIÉ</span><span class="lh-tag">{{ c.level }}</span>
            <span class="lh-spacer"></span><span class="mk-muted">#{{ c.id }}</span></div>
          <h3>{{ c.title }}</h3>
          <div class="mk-muted">{{ c.instructorId }} · {{ c.chaptersCount ?? 0 }} chapitre(s)</div>
          <div class="lh-row">
            <b style="font-size:20px">{{ c.price | number:'1.2-2' }} TND</b><span class="lh-spacer"></span>
            @if (identity.isStudent()) { <button class="mk-btn primary sm" (click)="buy(c)">Acheter</button> }
            @if (identity.isStaff()) { <button class="mk-btn ghost sm" (click)="changePrice(c)">Changer le prix</button> }
          </div>
        </div>
      }
    </div>

    <h3 class="mk-section-title">À venir (DRAFT) <small>GET /api/courses/instructor/{{ instructor() }}</small></h3>
    @if (!drafts().length) { <div class="mk-panel mk-empty"><b>Aucun cours en préparation</b></div> }
    <div class="lh-grid">
      @for (c of drafts(); track c.id) {
        <div class="mk-panel lh-card">
          <div class="lh-row"><span class="lh-tag amber">{{ c.status }}</span><span class="lh-spacer"></span><span class="mk-muted">#{{ c.id }}</span></div>
          <h3>{{ c.title }}</h3>
          <div class="lh-row"><b>{{ c.price | number:'1.2-2' }} TND</b><span class="lh-spacer"></span>
            @if (identity.isStudent()) { <button class="mk-btn warn sm" (click)="waitlist(c)">Prévenez-moi</button> }
            @if (identity.isStaff()) {
              <button class="mk-btn ghost sm" (click)="changePrice(c)">Prix</button>
              <button class="mk-btn success sm" (click)="publish(c)">Publier</button>
            }
          </div>
        </div>
      }
    </div>
  </section>`
})
export class CatalogueComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  readonly identity = inject(IdentityService);

  readonly published = signal<Course[]>([]);
  readonly mine = signal<Course[]>([]);
  readonly drafts = computed(() => this.mine().filter(c => c.status !== 'PUBLISHED'));
  readonly instructor = computed(() =>
    this.identity.current().roles === 'INSTRUCTOR' ? this.identity.current().userId : DEMO_INSTRUCTOR);

  form = { title: '', price: 60, level: 'INTERMEDIATE', instructorId: DEMO_INSTRUCTOR };

  ngOnInit(): void { this.load(); }

  load(): void {
    forkJoin({
      page: this.http.get<{ content: Course[] }>('/api/courses', { params: { size: 50 } }),
      mine: this.http.get<Course[]>(`/api/courses/instructor/${this.instructor()}`)
    }).subscribe({
      next: r => { this.published.set(r.page.content ?? []); this.mine.set(r.mine ?? []); },
      error: e => this.toast.error('course-service', errorMessage(e))
    });
  }

  create(): void {
    this.http.post<Course>('/api/courses', { ...this.form, description: 'Créé depuis le front LearnHub' }).subscribe({
      next: c => { this.toast.success(`Cours #${c.id} créé`, 'Statut DRAFT : publiez-le pour le vendre.'); this.form.title = ''; this.load(); },
      error: e => this.toast.error('Création refusée', errorMessage(e))
    });
  }

  publish(c: Course): void {
    this.http.put<Course>(`/api/courses/${c.id}/publish`, {}).subscribe({
      next: () => { this.toast.success(`« ${c.title} » publié`, 'course.published envoyé sur RabbitMQ : les listes d\'attente sont converties en commandes.'); this.load(); },
      error: e => this.toast.error('Publication refusée', errorMessage(e))
    });
  }

  changePrice(c: Course): void {
    const value = prompt(`Nouveau prix de « ${c.title} » (TND)`, String(c.price));
    if (value === null || isNaN(Number(value))) return;
    this.http.put<Course>(`/api/courses/${c.id}`, {
      title: c.title, description: c.description, price: Number(value), level: c.level, instructorId: c.instructorId
    }).subscribe({
      next: () => { this.toast.success('Prix modifié', 'Les commandes en attente seront revérifiées au paiement (garde-prix).'); this.load(); },
      error: e => this.toast.error('Modification refusée', errorMessage(e))
    });
  }

  buy(c: Course): void {
    this.http.post<{ id: number; totalAmount: number }>('/api/orders', { courseIds: [c.id] }).subscribe({
      next: o => { this.toast.success(`Commande #${o.id} créée`, `${o.totalAmount} TND à payer avant expiration.`); this.router.navigate(['/services/garde-prix']); },
      error: e => this.toast.error('Commande refusée', errorMessage(e))
    });
  }

  waitlist(c: Course): void {
    this.http.post('/api/waitlist', { courseId: c.id }).subscribe({
      next: () => this.toast.success('Inscrit en liste d\'attente', 'La commande sera créée automatiquement à la publication.'),
      error: e => this.toast.error('Liste d\'attente', errorMessage(e))
    });
  }
}
