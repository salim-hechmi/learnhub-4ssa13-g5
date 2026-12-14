import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnDestroy, effect, inject, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';

interface Entry { id: number; courseId: number; courseTitle: string; status: string; createdAt: string; processedAt?: string; orderId?: number; note?: string; }
interface OrderLite { id: number; status: string; expiredAt?: string; }

/**
 * ASYNC : la liste d'attente est convertie en commande quand course-service publie course.published sur RabbitMQ.
 * ASYNC : la commande créée expire si elle n'est pas payée (file à TTL + dead-letter). La page se rafraîchit seule.
 */
@Component({
  selector: 'app-waitlist',
  standalone: true,
  imports: [DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <div class="mk-panel mk-pad">
    <h3 class="mk-section-title">Ma liste d'attente <small>GET /api/waitlist/my · rafraîchie toutes les 5 s</small></h3>
    <p class="mk-help">1. Dans le <a routerLink="/catalogue">catalogue</a>, cliquez « Prévenez-moi » sur un cours DRAFT (profil étudiant).
      2. Passez en profil formateur et publiez-le. 3. Revenez ici : la commande apparaît sans aucune action, puis expire si elle n'est pas payée.</p>
    <div class="mk-table-wrap"><table class="mk-table">
      <thead><tr><th>Cours</th><th>Inscrit le</th><th>Statut</th><th>Commande créée par RabbitMQ</th><th class="actions"></th></tr></thead>
      <tbody>
        @for (e of entries(); track e.id) {
          <tr><td class="mk-strong">{{ e.courseTitle || ('Cours #' + e.courseId) }}</td>
            <td>{{ e.createdAt | date:'dd/MM HH:mm:ss' }}</td>
            <td><span class="lh-tag" [class.green]="e.status === 'CONVERTED'" [class.amber]="e.status === 'WAITING'" [class.red]="e.status === 'CANCELLED'">{{ e.status }}</span>
              @if (e.note) { <div class="mk-muted">{{ e.note }}</div> }</td>
            <td>@if (e.orderId) {
                #{{ e.orderId }} · <span [class]="'mk-badge ' + (orderStatus()[e.orderId] ?? '')">{{ orderStatus()[e.orderId] ?? '…' }}</span>
                <div class="mk-muted">traitée le {{ e.processedAt | date:'dd/MM HH:mm:ss' }}</div>
              } @else { — }</td>
            <td class="actions">@if (e.status === 'WAITING') { <button class="mk-btn sm ghost" (click)="cancel(e)">Annuler</button> }</td></tr>
        } @empty { <tr><td colspan="5" class="mk-muted">Liste d'attente vide.</td></tr> }
      </tbody></table></div>
  </div>`
})
export class WaitlistComponent implements OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly identity = inject(IdentityService);
  readonly entries = signal<Entry[]>([]);
  readonly orderStatus = signal<Record<number, string | undefined>>({});
  private readonly timer = setInterval(() => this.load(), 5000);

  constructor() { effect(() => { this.identity.current(); untracked(() => this.load()); }); }

  ngOnDestroy(): void { clearInterval(this.timer); }

  load(): void {
    this.http.get<Entry[]>('/api/waitlist/my').subscribe({ next: l => this.entries.set(l), error: () => this.entries.set([]) });
    this.http.get<OrderLite[]>('/api/orders/my').subscribe({
      next: list => this.orderStatus.set(Object.fromEntries(list.map(o => [o.id, o.status]))),
      error: () => this.orderStatus.set({})
    });
  }

  cancel(e: Entry): void {
    this.http.delete(`/api/waitlist/${e.id}`).subscribe({
      next: () => { this.toast.success('Inscription annulée'); this.load(); },
      error: err => this.toast.error('Annulation refusée', errorMessage(err))
    });
  }
}
