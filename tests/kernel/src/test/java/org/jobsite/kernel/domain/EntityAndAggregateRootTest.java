package org.jobsite.kernel.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.kernel.fixture.DerivedSampleEntity;
import org.jobsite.kernel.fixture.OtherEntity;
import org.jobsite.kernel.fixture.SampleAggregate;
import org.jobsite.kernel.fixture.SampleEntity;
import org.jobsite.kernel.fixture.SampleEvent;
import org.jobsite.kernel.fixture.SampleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Foundations §5.1: Entity and AggregateRoot (K-01 … K-06). */
@Tag("KERNEL")
class EntityAndAggregateRootTest {

  private static final Instant T0 = Instant.parse("2026-11-30T09:00:00Z");

  private static SampleId id(String uuid) {
    return new SampleId(UUID.fromString(uuid));
  }

  private static final SampleId ID_1 = id("00000000-0000-0000-0000-000000000001");
  private static final SampleId ID_2 = id("00000000-0000-0000-0000-000000000002");

  @Test
  @DisplayName("T-KRN-01 K-01 Entity constructor rejects a null id with NullPointerException")
  void entityRejectsNullId() {
    assertThatThrownBy(() -> new SampleEntity(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName(
      "T-KRN-02 K-01 AggregateRoot constructors reject a null id with NullPointerException")
  void aggregateRejectsNullId() {
    assertThatThrownBy(() -> new SampleAggregate(null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new SampleAggregate(null, 3L))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("T-KRN-03 K-01 id() returns the id given to the constructor")
  void idIsExposed() {
    assertThat(new SampleEntity(ID_1).id()).isEqualTo(ID_1);
    assertThat(new SampleAggregate(ID_2).id()).isEqualTo(ID_2);
  }

  @Test
  @DisplayName("T-KRN-04 K-02 entities of the same concrete class with equal ids are equal")
  void sameClassSameIdIsEqual() {
    SampleEntity a = new SampleEntity(ID_1);
    SampleEntity b = new SampleEntity(id("00000000-0000-0000-0000-000000000001"));

    assertThat(a).isEqualTo(b);
    assertThat(b).isEqualTo(a);
    assertThat(a.hashCode()).isEqualTo(b.hashCode());
  }

  @Test
  @DisplayName("T-KRN-05 K-02 entities of the same class with different ids are not equal")
  void sameClassDifferentIdIsNotEqual() {
    assertThat(new SampleEntity(ID_1)).isNotEqualTo(new SampleEntity(ID_2));
  }

  @Test
  @DisplayName("T-KRN-06 K-02 an entity is never equal to a different class with the same id")
  void differentClassSameIdIsNotEqual() {
    Object other = new OtherEntity(ID_1);
    Object derived = new DerivedSampleEntity(ID_1);
    SampleEntity entity = new SampleEntity(ID_1);

    assertThat(entity.equals(other)).isFalse();
    assertThat(other.equals(entity)).isFalse();
    assertThat(entity.equals(derived)).isFalse();
    assertThat(derived.equals(entity)).isFalse();
  }

  @Test
  @DisplayName("T-KRN-07 K-02 an entity is not equal to null or to its bare id")
  void notEqualToNullOrId() {
    SampleEntity entity = new SampleEntity(ID_1);
    Object bareId = ID_1;

    assertThat(entity.equals(null)).isFalse();
    assertThat(entity.equals(bareId)).isFalse();
  }

  @Test
  @DisplayName("T-KRN-08 K-02 hashCode is derived from the id only (state changes do not alter it)")
  void hashCodeFromIdOnly() {
    SampleAggregate aggregate = new SampleAggregate(ID_1);
    int before = aggregate.hashCode();

    aggregate.record(new SampleEvent("changed", T0));

    assertThat(aggregate.hashCode()).isEqualTo(before);
    assertThat(aggregate).isEqualTo(new SampleAggregate(ID_1, 9L));
    assertThat(aggregate.hashCode()).isEqualTo(new SampleAggregate(ID_1, 9L).hashCode());
  }

  @Test
  @DisplayName("T-KRN-09 K-03 raise(null) throws NullPointerException and records nothing")
  void raiseNullThrows() {
    SampleAggregate aggregate = new SampleAggregate(ID_1);

    assertThatThrownBy(() -> aggregate.record(null)).isInstanceOf(NullPointerException.class);
    assertThat(aggregate.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-KRN-10 K-03 raised events are kept in call order")
  void raisedEventsKeepOrder() {
    SampleAggregate aggregate = new SampleAggregate(ID_1);
    SampleEvent first = new SampleEvent("first", T0);
    SampleEvent second = new SampleEvent("second", T0.plusSeconds(1));
    SampleEvent third = new SampleEvent("third", T0.plusSeconds(2));

    aggregate.record(first);
    aggregate.record(second);
    aggregate.record(third);

    assertThat(aggregate.domainEvents()).containsExactly(first, second, third);
  }

  @Test
  @DisplayName("T-KRN-11 K-04 domainEvents() is unmodifiable")
  void domainEventsUnmodifiable() {
    SampleAggregate aggregate = new SampleAggregate(ID_1);
    aggregate.record(new SampleEvent("first", T0));
    List<DomainEvent> events = aggregate.domainEvents();

    assertThatThrownBy(() -> events.add(new SampleEvent("sneaky", T0)))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> events.remove(0)).isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(events::clear).isInstanceOf(UnsupportedOperationException.class);
    assertThat(aggregate.domainEvents()).hasSize(1);
  }

  @Test
  @DisplayName("T-KRN-12 K-04 domainEvents() does not clear the recorded events")
  void domainEventsDoesNotClear() {
    SampleAggregate aggregate = new SampleAggregate(ID_1);
    SampleEvent first = new SampleEvent("first", T0);
    aggregate.record(first);

    assertThat(aggregate.domainEvents()).containsExactly(first);
    assertThat(aggregate.domainEvents()).containsExactly(first);
  }

  @Test
  @DisplayName("T-KRN-13 K-04 domainEvents() is a snapshot: later raises do not change it")
  void domainEventsIsSnapshot() {
    SampleAggregate aggregate = new SampleAggregate(ID_1);
    SampleEvent first = new SampleEvent("first", T0);
    aggregate.record(first);
    List<DomainEvent> snapshot = aggregate.domainEvents();

    aggregate.record(new SampleEvent("second", T0));

    assertThat(snapshot).containsExactly(first);
    assertThat(aggregate.domainEvents()).hasSize(2);
  }

  @Test
  @DisplayName("T-KRN-14 K-05 pullDomainEvents() returns all events in order, then an empty list")
  void pullReturnsAndClears() {
    SampleAggregate aggregate = new SampleAggregate(ID_1);
    SampleEvent first = new SampleEvent("first", T0);
    SampleEvent second = new SampleEvent("second", T0);
    aggregate.record(first);
    aggregate.record(second);

    List<DomainEvent> pulled = aggregate.pullDomainEvents();

    assertThat(pulled).containsExactly(first, second);
    assertThat(aggregate.pullDomainEvents()).isEmpty();
    assertThat(aggregate.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-KRN-15 K-05 events raised after a pull are returned by the next pull only")
  void pullAfterPull() {
    SampleAggregate aggregate = new SampleAggregate(ID_1);
    aggregate.record(new SampleEvent("first", T0));
    aggregate.pullDomainEvents();
    SampleEvent later = new SampleEvent("later", T0);

    aggregate.record(later);

    assertThat(aggregate.pullDomainEvents()).containsExactly(later);
  }

  @Test
  @DisplayName("T-KRN-16 K-06 version() of a new aggregate is 0")
  void newAggregateVersionZero() {
    assertThat(new SampleAggregate(ID_1).version()).isZero();
  }

  @Test
  @DisplayName(
      "T-KRN-17 K-06 the rehydration constructor sets the version; raising does not change it")
  void rehydrationSetsVersion() {
    SampleAggregate aggregate = new SampleAggregate(ID_1, 7L);

    aggregate.record(new SampleEvent("changed", T0));
    aggregate.pullDomainEvents();

    assertThat(aggregate.version()).isEqualTo(7L);
  }
}
