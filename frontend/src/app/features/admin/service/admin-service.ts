import { HttpClient } from '@angular/common/http';
import { inject, InjectionToken } from '@angular/core';
import { USE_MOCK_API } from '@core/api/api-config';

import { AdminApi } from './admin-api';
import { AdminHttpService } from './admin-http.service';
import { AdminMockService } from './admin-mock.service';

/** Back-office API: mock by default (no Keycloak locally); real `/api/v1/admin/**` when USE_MOCK_API is false. */
export const ADMIN_API = new InjectionToken<AdminApi>('ADMIN_API', {
  providedIn: 'root',
  factory: () => (inject(USE_MOCK_API) ? new AdminMockService() : new AdminHttpService(inject(HttpClient))),
});
