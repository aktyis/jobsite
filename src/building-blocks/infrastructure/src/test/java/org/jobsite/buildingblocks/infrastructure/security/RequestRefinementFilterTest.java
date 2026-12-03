package org.jobsite.buildingblocks.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

/** questions.md §L P1-REV-HOOK: the AuthenticatedRequestRefiner filter. */
class RequestRefinementFilterTest {

  private static final UserAccountId U = new UserAccountId(new UUID(0, 42));
  private static final Actor SEEKER = Actor.user(U, Set.of(Role.JOB_SEEKER), false);

  private final ProblemResponseWriter problems =
      new ProblemResponseWriter(
          new ProblemFactory(new StaticMessageSource(), () -> new UUID(0, 1)), new ObjectMapper());
  private final AtomicReference<Optional<String>> seenSession = new AtomicReference<>();

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  private MockHttpServletResponse run(AuthenticatedRequestRefiner refiner, MockFilterChain chain)
      throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    new RequestRefinementFilter(refiner, problems)
        .doFilter(new MockHttpServletRequest("GET", "/api/v1/x"), response, chain);
    return response;
  }

  private static void authenticate(Actor actor, String session) {
    SecurityContextHolder.getContext().setAuthentication(new ActorAuthentication(actor, session));
  }

  @Test
  @DisplayName("success replaces the actor (roles refreshed) and keeps the session reference")
  void success() throws Exception {
    authenticate(SEEKER, "s-1");
    MockFilterChain chain = new MockFilterChain();

    run(
        (actor, session) -> {
          seenSession.set(session);
          return Result.success(Actor.user(U, Set.of(Role.EMPLOYER_OWNER), false));
        },
        chain);

    assertThat(chain.getRequest()).isNotNull();
    assertThat(seenSession.get()).contains("s-1");
    ActorAuthentication now =
        (ActorAuthentication) SecurityContextHolder.getContext().getAuthentication();
    assertThat(now.actor().roles()).containsExactly(Role.EMPLOYER_OWNER);
    assertThat(now.sessionRef()).contains("s-1");
  }

  @Test
  @DisplayName("UNAUTHENTICATED failure: 401 with the module code (Q-BC01-P01), chain stops")
  void unauthenticated() throws Exception {
    authenticate(SEEKER, null);
    MockFilterChain chain = new MockFilterChain();

    MockHttpServletResponse response =
        run(
            (a, s) ->
                Result.failure(
                    Error.unauthenticated("IDENTITY_ACCESS_SESSION_EXPIRED", "Session expired.")),
            chain);

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getContentAsString())
        .contains("\"code\":\"IDENTITY_ACCESS_SESSION_EXPIRED\"")
        .doesNotContain("COMMON_UNAUTHENTICATED");
    assertThat(chain.getRequest()).isNull();
  }

  @Test
  @DisplayName("another failure kind: its status and its code")
  void forbidden() throws Exception {
    authenticate(SEEKER, null);

    MockHttpServletResponse response =
        run(
            (a, s) -> Result.failure(Error.forbidden("IDENTITY_ACCESS_LOCKED", "Locked.")),
            new MockFilterChain());

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(response.getContentAsString()).contains("IDENTITY_ACCESS_LOCKED");
  }

  @Test
  @DisplayName("a refiner may not switch the user account")
  void accountSwitchIsABug() {
    authenticate(SEEKER, null);
    Actor other = Actor.user(new UserAccountId(new UUID(0, 99)), Set.of(), false);

    assertThatThrownBy(() -> run((a, s) -> Result.success(other), new MockFilterChain()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("anonymous requests are not refined")
  void anonymousUntouched() throws Exception {
    MockFilterChain chain = new MockFilterChain();

    run(
        (a, s) -> {
          throw new AssertionError("must not be called");
        },
        chain);

    assertThat(chain.getRequest()).isNotNull();
  }

  @Test
  @DisplayName("stub header sid= becomes the session reference")
  void stubSession() {
    assertThat(
            StubUserHeader.authenticate(new UUID(0, 42) + ";roles=JOB_SEEKER;sid=abc")
                .orElseThrow()
                .sessionRef())
        .contains("abc");
    assertThat(StubUserHeader.parse(new UUID(0, 42) + ";sid=")).isEmpty();
  }
}
