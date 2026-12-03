package org.jobsite.buildingblocks.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/** Applies the {@link AuthenticatedRequestRefiner} to authenticated requests (§L P1-REV-HOOK). */
final class RequestRefinementFilter extends OncePerRequestFilter {

  private final AuthenticatedRequestRefiner refiner;
  private final ProblemResponseWriter problems;
  private final SecurityContextHolderStrategy contexts =
      SecurityContextHolder.getContextHolderStrategy();

  RequestRefinementFilter(AuthenticatedRequestRefiner refiner, ProblemResponseWriter problems) {
    this.refiner = Objects.requireNonNull(refiner, "refiner");
    this.problems = Objects.requireNonNull(problems, "problems");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication auth = contexts.getContext().getAuthentication();
    if (!(auth instanceof ActorAuthentication current)) {
      chain.doFilter(request, response);
      return;
    }
    Result<Actor> refined =
        Objects.requireNonNull(
            refiner.refine(current.actor(), current.sessionRef()), "refiner returned null");
    if (refined.isFailure()) {
      Error error = refined.error();
      if (error.kind() == ErrorKind.UNAUTHENTICATED) {
        // Q-BC01-P01: a module code is allowed for 401 (Foundations §9.1)
        boolean moduleCode = error.code() != null && !error.code().isBlank();
        problems.write(
            request,
            response,
            HttpStatus.UNAUTHORIZED,
            moduleCode ? error.code() : CommonCodes.UNAUTHENTICATED,
            moduleCode ? error.message() : "Authentication is required.");
      } else {
        problems.write(
            request,
            response,
            ProblemFactory.statusOf(error.kind()),
            error.code(),
            error.message());
      }
      return;
    }
    Actor actor = refined.value();
    if (actor == null
        || actor.type() != ActorType.USER
        || !actor.userAccountId().equals(current.actor().userAccountId())) {
      throw new IllegalStateException(
          "AuthenticatedRequestRefiner must keep the authenticated user account");
    }
    SecurityContext context = contexts.createEmptyContext();
    context.setAuthentication(new ActorAuthentication(actor, current.sessionRef().orElse(null)));
    contexts.setContext(context);
    chain.doFilter(request, response);
  }
}
