import { inject, InjectionToken } from '@angular/core';
import { APP_MODE } from '@core/config/app-mode';

/**
 * true (runtime mode `mock`, the default): feature services use their in-memory mock implementation.
 * false (runtime mode `real`, flag `jobsite.mode` in localStorage): they call the real REST API through the dev
 * proxy (/api -> localhost:8080) with the Keycloak bearer token. Public pages always use the real API.
 */
export const USE_MOCK_API = new InjectionToken<boolean>('USE_MOCK_API', {
  providedIn: 'root',
  factory: () => inject(APP_MODE) === 'mock',
});
export const API_BASE = '/api/v1';
