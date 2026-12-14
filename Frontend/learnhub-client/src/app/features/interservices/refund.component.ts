import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IdentityService, errorMessage } from '../../core/identity';
import { ToastService } from '../marketplace/services/toast.service';

interface OrderLite { id: number; status: string; totalAmount: number; paidAt?: string; refundedAmount?: number;
  items: { courseId: number; courseTitle: string }[]; }
interface Quote { orderId: number; orderStatus: string; daysSincePayment: number; refundWindowDays: number; orderTotal: number;
  refundableAmount: number; currency: string; refundable: boolean; executed: boolean; decision: string; warnings: string[];
  lines: { courseId: number; courseTitle: string; pricePaid: number; catalogStatus: string; progressPercent?: number;
    refundRatePercent: number; refundAmount: number; reason: string }[]; }

/** SYNC avec 2 microservices : statut du cours (course-service) + progression (learning-journey) décident du montant. */
@Component({
  selector: 'app-refund',
  standalone: true,
  imports: [FormsModule, DecimalPipe, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <div class="mk-panel mk-pad">
    <h3 class="mk-section-title">Commandes payées <small>politique : cours archivé = 100 % ; sinon sous 14 jours, progression ≤ 20 % = 100 %, ≤ 50 % = 50 %, au-delà 0 %</small></h3>
    <div class="mk-table-wrap"><table class="mk-table">
      <thead><tr><th>#</th><th>Cours</th><th class="num">Total</th><th>Statut</th><th class="actions"></th></tr></thead>
      <tbody>
        @for (o of orders(); track o.id) {
          <tr><td class="mk-id">#{{ o.id }}<div class="mk-muted">{{ o.paidAt | date:'dd/MM HH:mm' }}</div></td>
            <td>@for (i of o.items; track i.courseId) { <div>{{ i.courseTitle }}</div> }</td>
            <td class="num">{{ o.totalAmount | number:'1.2-2' }}@if (o.refundedAmount) { <div class="mk-muted">remboursé {{ o.refundedAmount | number:'1.2-2' }}</div> }</td>
            <td><span [class]="'mk-badge ' + o.status">{{ o.status }}</span></td>
            <td class="actions">@if (o.status === 'PAID') { <button class="mk-btn sm ghost" (click)="simulate(o.id)">Simuler le remboursement</button> }</td></tr>
        } @empty { <tr><td colspan="5" class="mk-muted">Aucune commande payée ou remboursée.</td></tr> }
      </tbody></table></div>
  </div>

  @if (quote(); as q) {
    <div class="mk-panel mk-pad">
      <h3 class="mk-section-title">Commande #{{ q.orderId }} <small>GET /api/orders/{{ q.orderId }}/refund-quote</small></h3>
      @for (w of q.warnings; track w) { <div class="lh-msg warn" style="margin-bottom:8px">{{ w }}</div> }
      <div [class]="'lh-msg ' + (q.refundable ? 'ok' : 'ko')">{{ q.decision }}</div>
      <div class="mk-table-wrap" style="margin-top:12px"><table class="mk-table">
        <thead><tr><th>Cours</th><th>Catalogue</th><th>Progression</th><th class="num">Payé</th><th class="num">Taux</th><th class="num">Rendu</th><th>Raison</th></tr></thead>
        <tbody>@for (l of q.lines; track l.courseId) {
          <tr><td>{{ l.courseTitle }}</td><td>{{ l.catalogStatus }}</td><td>{{ l.progressPercent ?? '—' }} %</td>
            <td class="num">{{ l.pricePaid | number:'1.2-2' }}</td><td class="num">{{ l.refundRatePercent }} %</td>
            <td class="num mk-strong">{{ l.refundAmount | number:'1.2-2' }}</td><td class="mk-muted">{{ l.reason }}</td></tr> }</tbody></table></div>
      <div class="lh-row" style="margin-top:12px">
        <span>Payé il y a {{ q.daysSincePayment }} jour(s) · remboursable : <b>{{ q.refundableAmount | number:'1.2-2' }} {{ q.currency }}</b></span>
        <span class="lh-spacer"></span>
        @if (q.refundable && !q.executed) {
          <input class="mk-input" style="max-width:280px" placeholder="Motif (facultatif)" [(ngModel)]="reason">
          <button class="mk-btn danger sm" (click)="request(q.orderId)">Demander le remboursement</button>
        }
      </div>
    </div>
  }`
})
export class RefundComponent {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly identity = inject(IdentityService);
  readonly orders = signal<OrderLite[]>([]);
  readonly quote = signal<Quote | null>(null);
  reason = '';

  constructor() { effect(() => { this.identity.current(); untracked(() => { this.quote.set(null); this.load(); }); }); }

  load(): void {
    this.http.get<OrderLite[]>('/api/orders/my').subscribe({
      next: list => this.orders.set(list.filter(o => o.status === 'PAID' || o.status === 'REFUNDED').sort((a, b) => b.id - a.id)),
      error: e => this.toast.error('marketplace-service', errorMessage(e))
    });
  }

  simulate(id: number): void {
    this.http.get<Quote>(`/api/orders/${id}/refund-quote`).subscribe({
      next: q => this.quote.set(q),
      error: e => this.toast.error('Simulation impossible', errorMessage(e))
    });
  }

  request(id: number): void {
    this.http.post<Quote>(`/api/orders/${id}/refund-request`, { reason: this.reason || null }).subscribe({
      next: q => { this.quote.set(q); this.toast.success('Remboursement effectué', `${q.refundableAmount} ${q.currency} rendus · order.refunded publié sur RabbitMQ`); this.load(); },
      error: e => this.toast.error('Remboursement refusé', errorMessage(e))
    });
  }
}
