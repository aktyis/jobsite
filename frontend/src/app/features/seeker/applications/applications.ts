import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { errorMessage } from '@core/api/api-client';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmTableImports } from '@spartan-ng/helm/table';

import { StatePanel } from '../../public/components/state-panel';
import { SEEKER_API } from '../data/seeker-api';
import { ApplicationStatusBadge } from './status-badge';

const PAGE_SIZE = 10;

@Component({
  selector: 'adm-seeker-applications',
  imports: [RouterLink, DatePipe, HlmButtonImports, HlmTableImports, TranslocoDirective, StatePanel, ApplicationStatusBadge],
  template: `
    <div *transloco="let t; prefix: 'seeker.applications'" class="flex flex-col gap-4">
      <header>
        <h1 class="text-2xl font-bold tracking-tight">{{ t('title') }}</h1>
        <p class="text-muted-foreground text-sm">{{ t('subtitle') }}</p>
      </header>

      @if (list.isLoading()) {
        <adm-state-panel kind="loading" [title]="t('loading')" />
      } @else if (list.error()) {
        <adm-state-panel
          kind="error"
          [title]="t('loadError')"
          [description]="message(list.error())"
          [actionLabel]="t('retry')"
          (action)="list.reload()"
        />
      } @else if (list.value(); as data) {
        @if (data.items.length) {
          <div hlmTableContainer>
            <table hlmTable>
              <thead hlmTHead>
                <tr hlmTr>
                  <th hlmTh>{{ t('job') }}</th>
                  <th hlmTh>{{ t('employer') }}</th>
                  <th hlmTh>{{ t('submitted') }}</th>
                  <th hlmTh>{{ t('lastChange') }}</th>
                  <th hlmTh>{{ t('statusLabel') }}</th>
                </tr>
              </thead>
              <tbody hlmTBody>
                @for (a of data.items; track a.applicationId) {
                  <tr hlmTr>
                    <td hlmTd>
                      <a class="font-medium hover:underline" [routerLink]="['/jobs', a.jobPostingId]">{{ a.jobTitle }}</a>
                    </td>
                    <td hlmTd>{{ a.employerName }}</td>
                    <td hlmTd>{{ a.submittedAt | date: 'mediumDate' }}</td>
                    <td hlmTd>{{ a.lastStatusChangeAt | date: 'mediumDate' }}</td>
                    <td hlmTd><adm-application-status-badge [status]="a.status" /></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <nav class="flex items-center justify-between" [attr.aria-label]="t('pagination')">
            <button type="button" hlmBtn variant="outline" [disabled]="page() === 0" (click)="page.set(page() - 1)">
              {{ t('previous') }}
            </button>
            <span class="text-muted-foreground text-sm">{{ t('pageOf', { page: page() + 1, pages: totalPages() }) }}</span>
            <button
              type="button"
              hlmBtn
              variant="outline"
              [disabled]="page() + 1 >= totalPages()"
              (click)="page.set(page() + 1)"
            >
              {{ t('next') }}
            </button>
          </nav>
        } @else {
          <adm-state-panel kind="empty" [title]="t('emptyTitle')" [description]="t('emptyDescription')" />
        }
      }
    </div>
  `,
})
export default class SeekerApplications {
  private readonly _api = inject(SEEKER_API);

  protected readonly message = errorMessage;
  protected readonly page = signal(0);
  protected readonly list = rxResource({
    params: () => this.page(),
    stream: ({ params }) => this._api.applications(params, PAGE_SIZE),
  });
  protected readonly totalPages = computed(() => Math.max(1, Math.ceil((this.list.value()?.totalItems ?? 0) / PAGE_SIZE)));
}
