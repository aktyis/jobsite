package org.jobsite.buildingblocks.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.testing.TestEvents.ThingHappened;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Review arch S1: subscribers run in an EVENT frame, like the production inbox. */
class InMemoryBusEventTest {

  private static final ModuleId SUB = new ModuleId("subscriber");
  private static final ModuleId OTHER = new ModuleId("other");

  record OwnCommand() implements Command<Void> {}

  record OtherCommand() implements Command<Void> {}

  private final RecordingEventPublisher subEvents = new RecordingEventPublisher(SUB);
  private final RecordingEventPublisher otherEvents = new RecordingEventPublisher(OTHER);
  private final AtomicReference<InMemoryBus> bus = new AtomicReference<>();
  private final EnvelopeFactory envelopes = new EnvelopeFactory();

  private static <C extends Command<Void>> CommandHandler<C, Void> command(
      Class<C> type, Runnable body) {
    return new CommandHandler<>() {
      @Override
      public Class<C> commandType() {
        return type;
      }

      @Override
      public Result<Void> handle(C c) {
        body.run();
        return Result.success();
      }
    };
  }

  private static IntegrationEventHandler<ThingHappened> subscriber(
      String name, Function<EventEnvelope<ThingHappened>, Result<Void>> body) {
    return new IntegrationEventHandler<>() {
      @Override
      public Class<ThingHappened> eventType() {
        return ThingHappened.class;
      }

      @Override
      public String name() {
        return name;
      }

      @Override
      public Result<Void> handle(EventEnvelope<ThingHappened> envelope) {
        return body.apply(envelope);
      }
    };
  }

  private InMemoryBus build(Function<EventEnvelope<ThingHappened>, Result<Void>> body) {
    InMemoryBus b =
        InMemoryBus.of(
            new HandlerSet(
                SUB,
                List.of(command(OwnCommand.class, () -> {})),
                List.of(),
                List.of(
                    subscriber("subscriber.OnThingHappened", body),
                    subscriber(
                        "subscriber.AuditThingHappened",
                        e -> {
                          subEvents.publish(new ThingHappened("audit"));
                          return Result.success();
                        }))),
            new HandlerSet(
                OTHER,
                List.of(
                    command(
                        OtherCommand.class, () -> otherEvents.publish(new ThingHappened("other")))),
                List.of(),
                List.of()));
    bus.set(b);
    return b;
  }

  private EventEnvelope<ThingHappened> event() {
    return envelopes.envelope(new ThingHappened("t-1"));
  }

  @Test
  @DisplayName(
      "a failing subscriber's events are discarded; a nested send to another module survives")
  void failureDiscards() {
    InMemoryBus b =
        build(e -> {
          subEvents.publish(new ThingHappened("sub"));
          bus.get().send(new OtherCommand());
          return Result.failure(Error.unavailable("SUBSCRIBER_DOWN", "Down."));
        });

    Result<Void> result = b.deliver("subscriber.OnThingHappened", event());

    assertThat(result.isFailure()).isTrue();
    assertThat(subEvents.events()).isEmpty();
    assertThat(otherEvents.events()).hasSize(1);
  }

  @Test
  @DisplayName("a subscriber sending a command of its own module gets IllegalStateException")
  void ownModuleSend() {
    InMemoryBus b = build(e -> bus.get().send(new OwnCommand()));

    assertThatThrownBy(() -> b.deliver("subscriber.OnThingHappened", event()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("publish runs every subscription; a module-bound recorder rejects foreign frames")
  void publishAll() {
    InMemoryBus b = build(e -> Result.success());

    assertThat(b.publish(event())).hasSize(2).allMatch(Result::isSuccess);
    assertThat(subEvents.events()).hasSize(1);
    assertThat(b.publish(envelopes.envelope(new TestEvents.ThingHappened("x")))).hasSize(2);
  }

  @Test
  @DisplayName("unknown handler names and exceptions are reported")
  void errors() {
    InMemoryBus b =
        build(e -> {
          subEvents.publish(new ThingHappened("sub"));
          throw new IllegalArgumentException("boom");
        });

    assertThatThrownBy(() -> b.deliver("subscriber.Nope", event()))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> b.deliver("subscriber.OnThingHappened", event())).hasMessage("boom");
    assertThat(subEvents.events()).isEmpty();
  }

  @Test
  @DisplayName("a module-bound recorder used in another module's frame throws")
  void moduleBoundRecorder() {
    InMemoryBus b =
        InMemoryBus.of(
            new HandlerSet(
                OTHER,
                List.of(
                    command(OtherCommand.class, () -> subEvents.publish(new ThingHappened("x")))),
                List.of(),
                List.of()));

    assertThatThrownBy(() -> b.send(new OtherCommand())).isInstanceOf(IllegalStateException.class);
  }
}
