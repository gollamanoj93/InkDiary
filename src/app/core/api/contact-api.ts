import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Contact, ContactDraft } from '../models';
import { ContactDto, ContactRequest } from './api-types';

/** The form uses '' for an empty follow-up date; the API uses null. */
const fromDto = (dto: ContactDto): Contact => ({ ...dto, followUp: dto.followUp ?? '' });
const toRequest = (draft: ContactDraft): ContactRequest => ({ ...draft, followUp: draft.followUp || null });

@Injectable({ providedIn: 'root' })
export class ContactApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiBaseUrl}/contacts`;

  list() {
    return this.http.get<ContactDto[]>(this.base).pipe(map((list) => list.map(fromDto)));
  }

  create(draft: ContactDraft) {
    return this.http.post<ContactDto>(this.base, toRequest(draft)).pipe(map(fromDto));
  }

  update(id: string, draft: ContactDraft) {
    return this.http.put<ContactDto>(`${this.base}/${encodeURIComponent(id)}`, toRequest(draft)).pipe(map(fromDto));
  }

  remove(id: string) {
    return this.http.delete<void>(`${this.base}/${encodeURIComponent(id)}`);
  }
}
