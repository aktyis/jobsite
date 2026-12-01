package org.jobsite.buildingblocks.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ModuleId and HandlerSet details beyond K-46. */
class SmallTypesTest {

  @Test
  @DisplayName("ModuleId.toString is the folder; HandlerSet copies null lists to empty")
  void smallTypes() {
    ModuleId a = new ModuleId("module-a");
    assertThat(a).hasToString("module-a");
    HandlerSet set = new HandlerSet(a, null, null, null);
    assertThat(set.commandHandlers()).isEmpty();
    assertThat(set.queryHandlers()).isEmpty();
    assertThat(set.eventHandlers()).isEmpty();
  }
}
