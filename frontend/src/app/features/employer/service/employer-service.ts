import { HttpClient } from '@angular/common/http';
import { inject, InjectionToken } from '@angular/core';
import { USE_MOCK_API } from '@core/api/api-config';

import { EmployerApi, TaxonomyApi } from './employer-api';
import { EmployerHttpService, TaxonomyHttpService } from './employer-http.service';
import { EmployerMockService } from './employer-mock.service';

/** Employer API: mock by default (no Keycloak locally); real endpoints when USE_MOCK_API is false. */
export const EMPLOYER_API = new InjectionToken<EmployerApi>('EMPLOYER_API', {
  providedIn: 'root',
  factory: () => (inject(USE_MOCK_API) ? new EmployerMockService() : new EmployerHttpService(inject(HttpClient))),
});

/** Taxonomy pickers always use the real public endpoints. */
export const TAXONOMY_API = new InjectionToken<TaxonomyApi>('TAXONOMY_API', {
  providedIn: 'root',
  factory: () => new TaxonomyHttpService(inject(HttpClient)),
});
