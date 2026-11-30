package org.jobsite.kernel.contracts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.contracts.IntegrationEvents;
import org.jobsite.kernel.fixture.SampleIntegrationEvent;
import org.jobsite.kernel.fixture.UnannotatedIntegrationEvent;
import org.jobsite.kernel.fixture.VersionedIntegrationEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Foundations §5.4: IntegrationEvents.typeOf (K-31). */
@Tag("KERNEL")
class IntegrationEventsTest {

  @Test
  @DisplayName(
      "T-KRN-104 K-31 typeOf returns the @IntegrationEventType annotation (version defaults to 1)")
  void typeOfReturnsAnnotation() {
    IntegrationEventType type = IntegrationEvents.typeOf(SampleIntegrationEvent.class);

    assertThat(type.name()).isEqualTo("SampleHappened");
    assertThat(type.version()).isEqualTo(1);
    assertThat(type.aggregateType()).isEqualTo("Sample");
  }

  @Test
  @DisplayName("T-KRN-105 K-31 typeOf returns an explicit version")
  void typeOfExplicitVersion() {
    IntegrationEventType type = IntegrationEvents.typeOf(VersionedIntegrationEvent.class);

    assertThat(type.name()).isEqualTo("SampleChanged");
    assertThat(type.version()).isEqualTo(3);
  }

  @Test
  @DisplayName(
      "T-KRN-106 K-31 typeOf on a record without the annotation throws IllegalArgumentException")
  void typeOfWithoutAnnotation() {
    assertThatThrownBy(() -> IntegrationEvents.typeOf(UnannotatedIntegrationEvent.class))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
