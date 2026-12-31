import { DecimalPipe, PercentPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IdentityService, errorMessage } from '../../core/identity';

interface CourseSales { courseId: number; courseTitle: string; catalogStatus: string; currentPrice: number; salesCount: number;
  refundsCount: number; refundRate: number; grossRevenue: number; refundedAmount: number; netRevenue: number;
  instructorEarnings: number; averageSellingPrice: number; }
interface Report { instructorId: string; currency: string; instructorShareRate: number; coursesInCatalog: number; coursesWithSales: number;
  totalSales: number; totalRefunds: number; grossRevenue: number; refundedAmount: number; netRevenue: number;
  instructorEarnings: number; platformCommission: number; courses: CourseSales[]; }

/** SYNC avec course-service : catalogue du formateur croisé avec les ventes et remboursements du marketplace. */
@Component({
  selector: 'app-sales-report',
  standalone: true,
  imports: [FormsModule, DecimalPipe, PercentPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <div class="mk-panel mk-pad">
    <h3 class="mk-section-title">Rapport de ventes <small>GET /api/instructors/{{ '{' }}id{{ '}' }}/sales-report (formateur lui-même ou administrateur)</small></h3>
    <div class="lh-form">
      <label class="mk-field"><span class="mk-label">Formateur</span><input class="mk-input" [(ngModel)]="instructorId"></label>
      <button class="mk-btn primary" (click)="load()">Générer</button>
    </div>
    @if (error()) { <div class="lh-msg ko" style="margin-top:12px">{{ error() }}</div> }
  </div>
  @if (report(); as r) {
    <section class="mk-kpis">
      <div class="mk-panel mk-kpi blue"><div class="label">Ventes</div><div class="value">{{ r.totalSales }}</div>
        <div class="hint">{{ r.coursesWithSales }} / {{ r.coursesInCatalog }} cours vendus · {{ r.totalRefunds }} remboursement(s)</div></div>
      <div class="mk-panel mk-kpi emerald"><div class="label">CA net</div><div class="value">{{ r.netRevenue | number:'1.2-2' }}</div>
        <div class="hint">brut {{ r.grossRevenue | number:'1.2-2' }} − remboursé {{ r.refundedAmount | number:'1.2-2' }}</div></div>
      <div class="mk-panel mk-kpi purple"><div class="label">Part formateur ({{ r.instructorShareRate | percent }})</div>
        <div class="value">{{ r.instructorEarnings | number:'1.2-2' }}</div><div class="hint">{{ r.currency }}</div></div>
      <div class="mk-panel mk-kpi amber"><div class="label">Commission plateforme</div><div class="value">{{ r.platformCommission | number:'1.2-2' }}</div>
        <div class="hint">{{ r.currency }}</div></div>
    </section>
    <div class="mk-panel mk-pad"><div class="mk-table-wrap"><table class="mk-table">
      <thead><tr><th>Cours</th><th>Catalogue</th><th class="num">Prix actuel</th><th class="num">Prix moyen vendu</th><th class="num">Ventes</th>
        <th class="num">Rembours.</th><th class="num">CA net</th><th class="num">Part formateur</th></tr></thead>
      <tbody>@for (c of r.courses; track c.courseId) {
        <tr><td class="mk-strong">{{ c.courseTitle }} <span class="mk-muted">#{{ c.courseId }}</span></td><td>{{ c.catalogStatus }}</td>
          <td class="num">{{ c.currentPrice | number:'1.2-2' }}</td><td class="num">{{ c.averageSellingPrice | number:'1.2-2' }}</td>
          <td class="num">{{ c.salesCount }}</td><td class="num">{{ c.refundsCount }} ({{ c.refundRate }} %)</td>
          <td class="num">{{ c.netRevenue | number:'1.2-2' }}</td><td class="num mk-strong">{{ c.instructorEarnings | number:'1.2-2' }}</td></tr>
      }</tbody></table></div></div>
  }`
})
export class SalesReportComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly identity = inject(IdentityService);
  readonly report = signal<Report | null>(null);
  readonly error = signal<string | null>(null);
  instructorId = 'instructor-001';

  ngOnInit(): void {
    if (this.identity.current().roles === 'INSTRUCTOR') this.instructorId = this.identity.current().userId;
    this.load();
  }

  load(): void {
    this.error.set(null);
    this.http.get<Report>(`/api/instructors/${encodeURIComponent(this.instructorId)}/sales-report`).subscribe({
      next: r => this.report.set(r),
      error: e => { this.report.set(null); this.error.set(e.status === 403 ? 'Accès refusé : choisissez le profil Administrateur ou ce formateur.' : errorMessage(e)); }
    });
  }
}
