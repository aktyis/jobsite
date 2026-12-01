package org.jobsite.buildingblocks.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rehydration guard and diagnostics of {@link AggregateRoot} / {@link Entity}. */
class AggregateRootTest {

  record ThingId(UUID value) implements TypedId {}

  static final class Thing extends AggregateRoot<ThingId> {
    Thing(ThingId id, long version) {
      super(id, version);
    }
  }

  @Test
  @DisplayName("a negative stored version is rejected")
  void negativeVersion() {
    assertThatThrownBy(() -> new Thing(new ThingId(new UUID(0, 1)), -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("toString shows class and id; an entity equals itself")
  void toStringAndIdentity() {
    Thing thing = new Thing(new ThingId(new UUID(0, 1)), 0);
    assertThat(thing.toString())
        .startsWith("Thing[")
        .contains("00000000-0000-0000-0000-000000000001");
    Object same = thing;
    assertThat(thing.equals(same)).isTrue();
  }
}
