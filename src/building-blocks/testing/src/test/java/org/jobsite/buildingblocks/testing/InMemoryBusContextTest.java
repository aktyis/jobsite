package org.jobsite.buildingblocks.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestEvents.ThingHappened;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Q-BC01-P02: InMemoryBus message contexts and send(command, context). */
class InMemoryBusContextTest {

  private static final ModuleId A = new ModuleId("alpha");
  private static final ModuleId B = new ModuleId("beta");
  private static final UUID CORRELATION = new UUID(0, 7);
  private static final UUID CAUSATION = new UUID(0, 8);

  record Ack() implements Command<Void> {}

  record Fail() implements Command<Void> {}

  record Nested() implements Command<Void> {}

  record Remote() implements Command<Void> {}

  record Peek() implements Query<MessageContext> {}

  private final RecordingEventPublisher events = new RecordingEventPublisher();
  private final AtomicReference<InMemoryBus> bus = new AtomicReference<>();
  private final AtomicReference<MessageContext> seen = new AtomicReference<>();

  private static <C extends Command<Void>> CommandHandler<C, Void> command(
      Class<C> type, Supplier<Result<Void>> body) {
    return new CommandHandler<>() {
      @Override
      public Class<C> commandType() {
        return type;
      }

      @Override
      public Result<Void> handle(C c) {
        return body.get();
      }
    };
  }

  private InMemoryBus bus() {
    InMemoryBus b =
        InMemoryBus.of(
            new HandlerSet(
                A,
                List.of(
                    command(
                        Ack.class,
                        () -> {
                          seen.set(bus.get().current());
                          events.publish(new ThingHappened("ack"));
                          return Result.success();
                        }),
                    command(
                        Fail.class,
                        () -> {
                          events.publish(new ThingHappened("lost"));
                          return Result.failure(Error.conflict("ALPHA_FAILED", "Failed."));
                        }),
                    command(
                        Nested.class,
                        () -> {
                          bus.get().send(new Remote());
                          return bus.get()
                              .send(new Ack(), MessageContext.system(CORRELATION, null));
                        })),
                List.of(
                    new QueryHandler<Peek, MessageContext>() {
                      @Override
                      public Class<Peek> queryType() {
                        return Peek.class;
                      }

                      @Override
                      public Result<MessageContext> handle(Peek q) {
                        return Result.success(bus.get().current());
                      }
                    }),
                List.of(
                    new IntegrationEventHandler<ThingHappened>() {
                      @Override
                      public Class<ThingHappened> eventType() {
                        return ThingHappened.class;
                      }

                      @Override
                      public String name() {
                        return "alpha.OnThing";
                      }

                      @Override
                      public Result<Void> handle(EventEnvelope<ThingHappened> envelope) {
                        return bus.get().send(new Remote());
                      }
                    })),
            new HandlerSet(
                B,
                List.of(
                    command(
                        Remote.class,
                        () -> {
                          seen.set(bus.get().current());
                          events.publish(new ThingHappened("remote"));
                          return Result.success();
                        })),
                List.of(),
                List.of()));
    bus.set(b);
    return b;
  }

  @Test
  @DisplayName("send(command, context): events carry the given correlation and causation")
  void givenContext() {
    MessageContext context = MessageContext.system(CORRELATION, CAUSATION);

    Result<Void> result = bus().send(new Ack(), context);

    assertThat(result.isSuccess()).isTrue();
    assertThat(seen.get()).isEqualTo(context);
    assertThat(events.published())
        .containsExactly(new RecordingEventPublisher.Published(new ThingHappened("ack"), context));
  }

  @Test
  @DisplayName("send(command, context): a Failure discards its events (K-41)")
  void givenContextFailure() {
    Result<Void> result = bus().send(new Fail(), MessageContext.system(CORRELATION, CAUSATION));

    assertThat(result.isFailure()).isTrue();
    assertThat(events.events()).isEmpty();
  }

  @Test
  @DisplayName("send(command, context) rejects a non-SYSTEM actor")
  void userActorRejected() {
    Actor user = Actor.user(new UserAccountId(new UUID(0, 1)), java.util.Set.of(Role.ADMIN), true);
    InMemoryBus b = bus();

    assertThatThrownBy(() -> b.send(new Ack(), new MessageContext(CORRELATION, null, user)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> b.send(new Ack(), null)).isInstanceOf(NullPointerException.class);
    assertThat(seen.get()).isNull();
  }

  @Test
  @DisplayName("send(command, context) inside a handler throws; nested sends inherit (K-47)")
  void nestedRejected() {
    InMemoryBus b = bus();
    MessageContext outer = MessageContext.system(new UUID(0, 99), CAUSATION);

    assertThatThrownBy(() -> b.send(new Nested(), outer))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("top-level only");
    assertThat(seen.get()).isEqualTo(outer);
    assertThat(events.published())
        .extracting(RecordingEventPublisher.Published::context)
        .containsExactly(outer);
  }

  @Test
  @DisplayName("a plain top-level send: new correlation, no causation, SYSTEM actor")
  void plainSend() {
    bus().send(new Ack());

    assertThat(seen.get().causationId()).isNull();
    assertThat(seen.get().correlationId()).isNotNull();
    assertThat(seen.get().actor().type()).isEqualTo(ActorType.SYSTEM);
  }

  @Test
  @DisplayName("an event delivery: envelope correlation, event id as causation, inherited by sends")
  void delivery() {
    EventEnvelope<ThingHappened> envelope =
        new EnvelopeFactory().envelope(new ThingHappened("x"), CORRELATION, null);

    bus().deliver("alpha.OnThing", envelope);

    assertThat(seen.get()).isEqualTo(MessageContext.system(CORRELATION, envelope.eventId()));
  }

  @Test
  @DisplayName("current(): the ask inherits the outer context; outside any call a fresh one")
  void current() {
    InMemoryBus b = bus();

    MessageContext inAsk = b.ask(new Peek()).value();
    MessageContext outside = b.current();

    assertThat(inAsk.causationId()).isNull();
    assertThat(outside.causationId()).isNull();
    assertThat(outside.actor()).isEqualTo(Actor.system());
    assertThat(outside.correlationId()).isNotEqualTo(b.current().correlationId());
  }

  @Test
  @DisplayName("events published outside any bus call have no context")
  void outsideBus() {
    events.publish(new ThingHappened("free"));

    assertThat(events.published())
        .extracting(RecordingEventPublisher.Published::context)
        .containsOnlyNulls();
  }
}
