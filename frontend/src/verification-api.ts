import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';

export interface VerificationResult {
  reference: string;
  status: 'DOCUMENT_PRESENT' | 'REVIEW_REQUIRED';
}
@Injectable({ providedIn: 'root' })
export class VerificationApi {
  private readonly http = inject(HttpClient);
  private headers(token: string) {
    return new HttpHeaders({ Authorization: 'Bearer ' + token });
  }
  submit(reference: string, documentPresent: boolean, token: string) {
    return this.http.post<VerificationResult>('/api/verifications',
      { reference, documentPresent }, { headers: this.headers(token) });
  }
  lookup(reference: string, token: string) {
    return this.http.get<VerificationResult>('/api/verifications/' + encodeURIComponent(reference),
      { headers: this.headers(token) });
  }
}
