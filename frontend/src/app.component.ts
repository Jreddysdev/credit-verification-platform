import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize } from 'rxjs';
import { VerificationApi, VerificationResult } from './verification-api';

@Component({
  selector: 'app-root',
  imports: [FormsModule],
  template: `
    <header><span class="brand">Verification / Workspace</span><span class="tag">LOCAL DEMO</span></header>
    <main>
      <h1>Verification dashboard</h1>
      <p class="muted">Submit synthetic document checks and retrieve existing results.</p>
      <section aria-labelledby="session-title">
        <h2 id="session-title">API session</h2>
        <label for="token">Development access token</label>
        <div class="inline"><input id="token" type="password" [(ngModel)]="token" autocomplete="off" placeholder="Paste a short-lived JWT" [disabled]="busy"><button class="secondary" type="button" (click)="clear()" [disabled]="busy">Clear</button></div>
        <p class="muted">Token stays in memory. Generate one using the local development script.</p>
      </section>
      <div class="columns">
        <section>
          <h2>New verification</h2>
          <form (ngSubmit)="submit()" #createForm="ngForm">
            <label for="reference">Synthetic reference</label>
            <input id="reference" name="reference" [(ngModel)]="reference" required pattern="DEMO-[A-Z0-9]{4,20}" placeholder="DEMO-1234" [disabled]="busy">
            <label class="check"><input type="checkbox" name="documentPresent" [(ngModel)]="documentPresent" [disabled]="busy"> Document present</label>
            <button type="submit" [disabled]="busy || !token.trim() || createForm.invalid">Submit verification</button>
          </form>
        </section>
        <section>
          <h2>Find verification</h2>
          <form (ngSubmit)="lookup()" #lookupForm="ngForm">
            <label for="lookup">Reference</label>
            <input id="lookup" name="lookup" [(ngModel)]="lookupReference" required pattern="DEMO-[A-Z0-9]{4,20}" placeholder="DEMO-1234" [disabled]="busy">
            <button type="submit" [disabled]="busy || !token.trim() || lookupForm.invalid">Find result</button>
          </form>
        </section>
      </div>
      <section aria-live="polite">
        <h2>Latest result</h2>
        @if (busy) { <p>Request in progress...</p> }
        @else if (error) { <p class="error" role="alert">{{error}}</p> }
        @else if (result; as current) {
          <dl><dt>Reference</dt><dd>{{current.reference}}</dd><dt>Status</dt><dd>{{current.status === 'DOCUMENT_PRESENT' ? 'Document present' : 'Review required'}}</dd></dl>
        } @else { <p class="muted">No verification selected.</p> }
      </section>
      <footer>Personal engineering lab · Synthetic data only · Not a credit decision system</footer>
    </main>
  `
})
export class AppComponent {
  private readonly api = inject(VerificationApi);
  token = '';
  reference = '';
  lookupReference = '';
  documentPresent = true;
  busy = false;
  result: VerificationResult | null = null;
  error = '';
  clear() { this.token = ''; this.result = null; this.error = ''; }
  submit() { if (this.valid(this.reference)) this.run(this.api.submit(this.reference, this.documentPresent, this.token.trim())); }
  lookup() { if (this.valid(this.lookupReference)) this.run(this.api.lookup(this.lookupReference, this.token.trim())); }
  private valid(reference: string) { return !this.busy && !!this.token.trim() && /^DEMO-[A-Z0-9]{4,20}$/.test(reference); }
  private run(request: ReturnType<VerificationApi['lookup']>) {
    this.busy = true; this.error = ''; this.result = null;
    request.pipe(finalize(() => this.busy = false)).subscribe({
      next: result => this.result = result,
      error: (e: HttpErrorResponse) => {
        const messages: Record<number, string> = {
          0: 'Cannot reach the API. Check the local backend and proxy.',
          400: 'Invalid verification request.',
          401: 'Token missing, invalid or expired. Generate a new token.',
          403: 'This token does not have the required permission.',
          404: 'No matching verification was found.',
          409: 'Reference already exists with different input.'
        };
        this.error = messages[e.status] ?? 'The service could not complete the request.';
      }
    });
  }
}
