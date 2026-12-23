import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '@core/auth/auth-service';

/** For login/signup: logged-in users are sent to the home of their role. */
export const noAuthGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const role = auth.role();
  return role ? inject(Router).parseUrl(auth.homeFor(role)) : true;
};
