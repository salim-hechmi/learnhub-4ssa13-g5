import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';

interface OrderLite { id: number; status: string; totalAmount: number; createdAt: string; expiredAt?: string;
  invoiceNumber?: string; items: { courseId: number; courseTitle: string; unitPrice: number }[]; }
interface Revalidation { orderId: number; previousTotal: number; newTotal: number; difference: number; priceChanged: boolean;
  payable: boolean; message: string; lines: { courseId: number; courseTitle: string; snapshotPrice: number; currentPrice: number;
  catalogStatus: string; verdict: string }[]; }

/**
 * SYNC avec course-service : le garde-prix relit le prix réel avant d'encaisser (409 PRICE_CHANGED sinon).
 * ASYNC : le paiement publie invoice.issued, un consommateur RabbitMQ envoie la facture par e-mail (Mailpit).
 * ASYNC : une commande non payée expire automatiquement (TTL + dead-letter RabbitMQ).
 */
@Component({
  selector: 'app-checkout',
  standalone: true,
  imports: [FormsModule, DecimalPipe, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <div class="mk-panel mk-pad">
    <h3 class="mk-section-title">Mes commandes <small>GET /api/orders/my</small></h3>
    <div class="lh-row" style="margin-bottom:12px">
      <label class="mk-field" style="min-width:260px"><span class="mk-label">E-mail de facturation (facture envoyée via RabbitMQ)</span>
        <input class="mk-input" [(ngModel)]="billingEmail"></label>
      <span class="lh-spacer"></span><a class="mk-btn ghost sm" href="http://localhost:8025" target="_blank">Ouvrir Mailpit</a>
    </div>
    <div class="mk-table-wrap"><table class="mk-table">
      <thead><tr><th>#</th><th>Cours</th><th class="num">Total</th><th>Statut</th><th class="actions">Actions</th></tr></thead>
      <tbody>
        @for (o of orders(); track o.id) {
          <tr><td class="mk-id">#{{ o.id }}<div class="mk-muted">{{ o.createdAt | date:'dd/MM HH:mm' }}</div></td>
            <td>@for (i of o.items; track i.courseId) { <div>{{ i.courseTitle }} <span class="mk-muted">({{ i.unitPrice | number:'1.2-2' }})</span></div> }</td>
            <td class="num mk-amount">{{ o.totalAmount | number:'1.2-2' }}</td>
            <td><span [class]="'mk-badge ' + o.status">{{ o.status }}</span>
              @if (o.invoiceNumber) { <div class="mk-muted">{{ o.invoiceNumber }}</div> }</td>
            <td class="actions">
              @if (o.status === 'PENDING' || o.status === 'FAILED') {
                <button class="mk-btn sm ghost" (click)="revalidate(o)">Revérifier les prix</button>
                <button class="mk-btn sm primary" (click)="pay(o)">Payer</button>
              }
            </td></tr>
        } @empty { <tr><td colspan="5" class="mk-muted">Aucune commande : achetez un cours dans le catalogue.</td></tr> }
      </tbody></table></div>
    <p class="mk-help">Une commande non payée passe à EXPIRED à la fin du délai (2 min dans la démo Docker) : file RabbitMQ à TTL puis dead-letter.</p>
  </div>

  @if (check(); as r) {
    <div class="mk-panel mk-pad">
      <h3 class="mk-section-title">Garde-prix de la commande #{{ r.orderId }} <small>course-service relu par OpenFeign</small></h3>
      <div [class]="'lh-msg ' + (r.priceChanged ? 'warn' : (r.payable ? 'ok' : 'ko'))">{{ r.message }}</div>
      <div class="mk-table-wrap" style="margin-top:12px"><table class="mk-table">
        <thead><tr><th>Cours</th><th class="num">Prix commandé</th><th class="num">Prix actuel</th><th>Catalogue</th><th>Verdict</th></tr></thead>
        <tbody>@for (l of r.lines; track l.courseId) {
          <tr><td>{{ l.courseTitle }}</td><td class="num">{{ l.snapshotPrice | number:'1.2-2' }}</td><td class="num mk-strong">{{ l.currentPrice | number:'1.2-2' }}</td>
            <td>{{ l.catalogStatus }}</td><td>{{ l.verdict }}</td></tr> }</tbody></table></div>
      <div class="lh-row" style="margin-top:10px"><span>Total : {{ r.previousTotal | number:'1.2-2' }} → <b>{{ r.newTotal | number:'1.2-2' }} TND</b></span>
        <span class="lh-spacer"></span>
        @if (r.payable) { <button class="mk-btn primary sm" (click)="payId(r.orderId)">Confirmer et payer {{ r.newTotal | number:'1.2-2' }} TND</button> }</div>
    </div>
  }`
})
export class CheckoutComponent {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly identity = inject(IdentityService);
  readonly orders = signal<OrderLite[]>([]);
  readonly check = signal<Revalidation | null>(null);
  billingEmail = '';

  constructor() {
    effect(() => { this.billingEmail = this.identity.current().email; untracked(() => { this.check.set(null); this.load(); }); });
  }

  load(): void {
    this.http.get<OrderLite[]>('/api/orders/my').subscribe({
      next: list => this.orders.set([...list].sort((a, b) => b.id - a.id)),
      error: e => this.toast.error('marketplace-service', errorMessage(e))
    });
  }

  revalidate(o: OrderLite): void {
    this.http.post<Revalidation>(`/api/orders/${o.id}/revalidate-prices`, {}).subscribe({
      next: r => { this.check.set(r); this.load(); },
      error: e => this.toast.error('Garde-prix', errorMessage(e))
    });
  }

  pay(o: OrderLite): void { this.payId(o.id); }

  payId(orderId: number): void {
    this.http.post<{ invoice?: { invoiceNumber: string; emailStatus: string } }>('/api/payments/checkout',
      { orderId, method: 'PAYPAL', billingEmail: this.billingEmail || null }).subscribe({
      next: r => {
        this.check.set(null);
        this.toast.success('Paiement accepté', r.invoice ? `Facture ${r.invoice.invoiceNumber} : e-mail ${r.invoice.emailStatus} (RabbitMQ → Mailpit)` : undefined);
        this.load();
      },
      error: e => {
        if (e.status === 409 && e.error?.error === 'PRICE_CHANGED') {
          this.check.set(e.error.revalidation);
          this.toast.info('Le prix a changé', 'Aucun encaissement : confirmez le nouveau montant.');
        } else {
          this.toast.error('Paiement refusé', errorMessage(e));
        }
        this.load();
      }
    });
  }
}
