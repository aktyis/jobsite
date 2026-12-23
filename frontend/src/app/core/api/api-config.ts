import { InjectionToken } from '@angular/core';

/**
 * true: feature services use their in-memory mock implementation (logged-in areas, no Keycloak locally).
 * false: they call the real REST API through the dev proxy (/api -> localhost:8080).
 * Public pages always use the real API.
 */
export const USE_MOCK_API = new InjectionToken<boolean>('USE_MOCK_API', {
  providedIn: 'root',
  factory: () => true,
});
export const API_BASE = '/api/v1';
