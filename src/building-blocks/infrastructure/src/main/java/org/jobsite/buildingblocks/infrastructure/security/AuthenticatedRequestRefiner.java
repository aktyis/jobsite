package org.jobsite.buildingblocks.infrastructure.security;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * Kernel request hook (BC-01 C-1, accepted at G0; questions.md §L P1-REV-HOOK). Zero or one bean of
 * this type may exist (more than one fails at startup). It runs once per request, after
 * authentication and before the admin MFA filter, only for authenticated users.
 *
 * <p>Typical implementation (BC-01 infrastructure): refresh the actor's roles from the account
 * (US-60 AC3, "roles effective on the next request") and enforce the idle-session timeout (US-64
 * AC1) keyed by {@code sessionRef}.
 *
 * <ul>
 *   <li>{@code Success(actor)}: the request continues as {@code actor}; it must be the same user
 *       account (a different account is a bug and fails the request).
 *   <li>{@code Failure} of kind {@code UNAUTHENTICATED}: 401 with the failure's module code and
 *       message (e.g. {@code IDENTITY_ACCESS_SESSION_EXPIRED}); {@code COMMON_UNAUTHENTICATED} only
 *       if the code is blank (Q-BC01-P01, Foundations §9.1).
 *   <li>Any other {@code Failure}: problem+json with the status of its kind and its code.
 * </ul>
 *
 * JDK and kernel types only.
 */
public interface AuthenticatedRequestRefiner {

  /**
   * Refines the authenticated actor for this request.
   *
   * @param fromCredentials the actor derived from the credentials (stub header or JWT)
   * @param sessionRef the session reference: JWT {@code sid} (else {@code jti}), the stub header's
   *     {@code sid=} part, or empty
   */
  Result<Actor> refine(Actor fromCredentials, Optional<String> sessionRef);
}
