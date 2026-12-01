package org.jobsite.buildingblocks.sharedkernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Consistency rules of {@link Actor} beyond K-45. */
class ActorTest {

  private static final UserAccountId U = new UserAccountId(new UUID(0, 7));

  @Test
  @DisplayName("only USER actors carry a user account")
  void userAccountOnlyForUsers() {
    assertThatThrownBy(() -> new Actor(null, Set.of(Role.JOB_SEEKER), false, ActorType.USER))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Actor(U, Set.of(), false, ActorType.SYSTEM))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Actor(U, Set.of(), false, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("roles are copied (null = none); isAdministrative looks at every role")
  void roles() {
    assertThat(new Actor(U, null, false, ActorType.USER).roles()).isEmpty();
    assertThat(Actor.user(U, Set.of(Role.JOB_SEEKER, Role.CONTENT_EDITOR), true).isAdministrative())
        .isTrue();
    assertThat(Actor.user(U, Set.of(Role.JOB_SEEKER), true).isAdministrative()).isFalse();
  }

  @Test
  @DisplayName("taxonomy codes print their value")
  void codesToString() {
    assertThat(new SkillCode("S1")).hasToString("S1");
    assertThat(new OccupationCode("2512")).hasToString("2512");
    assertThat(new TrainingProgramCode("T-1")).hasToString("T-1");
  }
}
