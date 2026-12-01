package org.jobsite.buildingblocks.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * NFR-22 (Foundations §8.4): a caller holding an administrative role without verified MFA gets 403
 * {@code COMMON_MFA_REQUIRED} on every {@code /api/v1/admin/**} endpoint. Methods requiring an
 * administrative role elsewhere are covered by {@link ActorAuthentication} (no admin authority
 * without MFA) and the problem mapping.
 */
final class AdminMfaFilter extends OncePerRequestFilter {

  static final String ADMIN_PATH = "/api/v1/admin/";

  private final CurrentUser currentUser;
  private final ProblemResponseWriter problems;

  AdminMfaFilter(CurrentUser currentUser, ProblemResponseWriter problems) {
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
    this.problems = Objects.requireNonNull(problems, "problems");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    // servlet path + path info are decoded and normalized (a percent-encoded "admin" still matches)
    String path =
        request.getServletPath() + (request.getPathInfo() == null ? "" : request.getPathInfo());
    if (path.startsWith(ADMIN_PATH) || path.equals("/api/v1/admin")) {
      Actor actor = currentUser.actor();
      if (actor.isAdministrative() && !actor.mfaVerified()) {
        problems.write(
            request,
            response,
            HttpStatus.FORBIDDEN,
            CommonCodes.MFA_REQUIRED,
            "Multi-factor authentication is required.");
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
