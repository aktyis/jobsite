package org.jobsite.buildingblocks.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Stub-mode authentication (Foundations §8.2; profiles local, docker, it only): the {@code
 * X-Stub-User} header becomes an {@link ActorAuthentication}. No header: the request continues as
 * GUEST (anonymous). A malformed header: 401 {@code COMMON_UNAUTHENTICATED}.
 */
final class StubAuthenticationFilter extends OncePerRequestFilter {

  private final ProblemResponseWriter problems;
  private final SecurityContextHolderStrategy contexts =
      SecurityContextHolder.getContextHolderStrategy();

  StubAuthenticationFilter(ProblemResponseWriter problems) {
    this.problems = Objects.requireNonNull(problems, "problems");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader(StubUserHeader.NAME);
    if (header == null) {
      chain.doFilter(request, response);
      return;
    }
    Optional<Actor> actor = StubUserHeader.parse(header);
    if (actor.isEmpty()) {
      problems.write(
          request,
          response,
          HttpStatus.UNAUTHORIZED,
          CommonCodes.UNAUTHENTICATED,
          "The credentials are invalid.");
      return;
    }
    SecurityContext context = contexts.createEmptyContext();
    context.setAuthentication(new ActorAuthentication(actor.get()));
    contexts.setContext(context);
    chain.doFilter(request, response);
  }
}
