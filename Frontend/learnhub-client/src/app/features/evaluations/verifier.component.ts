import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { errorMessage } from '../../core/identity';

interface Verification { valid: boolean; message: string; studentName?: string; quizTitle?: string; score?: number; issuedAt?: string; }

/** Page publique : vérifier un certificat sans compte (lien imprimé sur le PDF). */
@Component({
  selector: 'app-verifier',
  standalone: true,
  imports: [FormsModule, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
  <section class="lh-page">
    <div class="mk-panel mk-pad">
      <div class="mk-crumb">assessment-service</div>
      <h1 class="mk-h1">Vérifier un certificat</h1>
      <form class="lh-form" (ngSubmit)="verify()">
        <label class="mk-field"><span class="mk-label">Code du certificat</span>
          <input class="mk-input" name="code" [(ngModel)]="code" placeholder="LH-CERT-2026-XXXXXXXX" required></label>
        <button class="mk-btn primary" [disabled]="!code.trim()">Vérifier</button>
      </form>
    </div>
    @if (result(); as r) {
      <div [class]="'lh-msg ' + (r.valid ? 'ok' : 'ko')"><b>{{ r.message }}</b>
        @if (r.valid) { <div>{{ r.studentName }} · {{ r.quizTitle }} · {{ r.score }} % · délivré le {{ r.issuedAt | date:'dd/MM/yyyy' }}</div> }
      </div>
    }
    @if (error()) { <div class="lh-msg ko">{{ error() }}</div> }
  </section>`
})
export class VerifierComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  readonly result = signal<Verification | null>(null);
  readonly error = signal('');
  code = '';

  ngOnInit(): void {
    this.code = this.route.snapshot.queryParamMap.get('code') ?? '';
    if (this.code) this.verify();
  }

  verify(): void {
    this.result.set(null); this.error.set('');
    this.http.get<Verification>(`/api/certificates/verify/${encodeURIComponent(this.code.trim())}`).subscribe({
      next: r => this.result.set(r), error: e => this.error.set(errorMessage(e))
    });
  }
}
