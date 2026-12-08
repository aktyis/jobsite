package org.jobsite.identityaccess.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Arch N-9: the production adapters override every non-atomic default of the repositories. */
@Tag("BC-01")
class AtomicOverridesTest {

  @Test
  @DisplayName("arch N-9 JDBC/JPA adapters declare the atomic repository methods themselves")
  void adaptersOverrideAtomicDefaults() {
    assertDeclares(JdbcOtpChallengeRepository.class, "recordFailedAttempt", "consumeIfOpen");
    assertDeclares(JdbcUserSessionRepository.class, "touchIfOpen");
    assertDeclares(JdbcMfaEnrollmentTicketRepository.class, "consumeIfOpen");
    assertDeclares(JpaUserAccountRepository.class, "lockById", "claimById", "add");
  }

  private static void assertDeclares(Class<?> adapter, String... methods) {
    assertThat(Arrays.stream(adapter.getDeclaredMethods()).map(Method::getName))
        .as(adapter.getSimpleName())
        .contains(methods);
  }
}
