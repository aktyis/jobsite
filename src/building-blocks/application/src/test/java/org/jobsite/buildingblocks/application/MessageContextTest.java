package org.jobsite.buildingblocks.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Q-BC01-P02: the context of a scheduled send. */
class MessageContextTest {

  private static final UUID C = new UUID(0, 1);
  private static final UUID K = new UUID(0, 2);

  @Test
  @DisplayName("system(correlation, causation) uses Actor.system()")
  void system() {
    MessageContext context = MessageContext.system(C, K);

    assertThat(context).isEqualTo(new MessageContext(C, K, Actor.system()));
    assertThat(MessageContext.system(C, null).causationId()).isNull();
    assertThatThrownBy(() -> MessageContext.system(null, K))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("requireSystem accepts SYSTEM and returns the same context")
  void requireSystemAccepts() {
    MessageContext context = MessageContext.system(C, K);

    assertThat(MessageContext.requireSystem(context)).isSameAs(context);
  }

  @Test
  @DisplayName("requireSystem rejects null, GUEST and USER actors")
  void requireSystemRejects() {
    Actor user = Actor.user(new UserAccountId(new UUID(0, 3)), Set.of(), false);

    assertThatThrownBy(() -> MessageContext.requireSystem(null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> MessageContext.requireSystem(new MessageContext(C, null, Actor.guest())))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("GUEST");
    assertThatThrownBy(() -> MessageContext.requireSystem(new MessageContext(C, null, user)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("USER");
  }
}
