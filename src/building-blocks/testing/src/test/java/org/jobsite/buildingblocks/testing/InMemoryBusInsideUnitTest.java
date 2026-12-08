package org.jobsite.buildingblocks.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.testing.TestEvents.ThingHappened;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Q-BC05-P10: {@link InMemoryBus#insideUnit()} tells fakes whether a unit of work is open. */
class InMemoryBusInsideUnitTest {

  private static final ModuleId A = new ModuleId("module-a");
  private static final ModuleId B = new ModuleId("module-b");
  private static final Error REJECTED = Error.conflict("MODULE_A_REJECTED", "Rejected.");

  /** Mode: "ok", "fail", "throw", "nested" (sends DoB first), "worker" (probes another thread). */
  record DoA(String mode) implements Command<Void> {}

  record DoB() implements Command<Void> {}

  record AskA() implements Query<Void> {}

  private final List<String> probes = new ArrayList<>();
  private InMemoryBus bus;

  private void probe(String where) {
    probes.add(where + "=" + bus.insideUnit());
  }

  private static <C extends Command<Void>> CommandHandler<C, Void> command(
      Class<C> type, Function<C, Result<Void>> body) {
    return new CommandHandler<>() {
      @Override
      public Class<C> commandType() {
        return type;
      }

      @Override
      public Result<Void> handle(C c) {
        return body.apply(c);
      }
    };
  }

  private static QueryHandler<AskA, Void> query(Supplier<Result<Void>> body) {
    return new QueryHandler<>() {
      @Override
      public Class<AskA> queryType() {
        return AskA.class;
      }

      @Override
      public Result<Void> handle(AskA q) {
        return body.get();
      }
    };
  }

  private static IntegrationEventHandler<ThingHappened> subscriber(Supplier<Result<Void>> body) {
    return new IntegrationEventHandler<>() {
      @Override
      public Class<ThingHappened> eventType() {
        return ThingHappened.class;
      }

      @Override
      public String name() {
        return "module-a.OnThingHappened";
      }

      @Override
      public Result<Void> handle(EventEnvelope<ThingHappened> envelope) {
        return body.get();
      }
    };
  }

  private Result<Void> handleA(DoA c) {
    probe("a");
    return switch (c.mode()) {
      case "fail" -> Result.failure(REJECTED);
      case "throw" -> throw new IllegalStateException("boom");
      case "nested" -> {
        bus.send(new DoB());
        probe("a-after-nested");
        yield Result.success();
      }
      case "worker" -> {
        boolean onWorker = CompletableFuture.supplyAsync(bus::insideUnit).join();
        probes.add("worker=" + onWorker);
        yield Result.success();
      }
      default -> Result.success();
    };
  }

  private InMemoryBus build() {
    bus =
        InMemoryBus.of(
            new HandlerSet(
                A,
                List.of(command(DoA.class, this::handleA)),
                List.of(
                    query(() -> {
                      probe("ask");
                      return Result.success();
                    })),
                List.of(
                    subscriber(() -> {
                      probe("event");
                      return Result.success();
                    }))),
            new HandlerSet(
                B,
                List.of(
                    command(
                        DoB.class,
                        c -> {
                          probe("b");
                          return Result.success();
                        })),
                List.of(),
                List.of()));
    return bus;
  }

  @Test
  @DisplayName("false outside any unit, true inside a command handler, false after it returns")
  void commandHandler() {
    InMemoryBus b = build();
    assertThat(b.insideUnit()).isFalse();

    b.send(new DoA("ok"));

    assertThat(probes).containsExactly("a=true");
    assertThat(b.insideUnit()).isFalse();
  }

  @Test
  @DisplayName("true in a nested send and in the caller after the nested send returns")
  void nestedSend() {
    InMemoryBus b = build();

    b.send(new DoA("nested"));

    assertThat(probes).containsExactly("a=true", "b=true", "a-after-nested=true");
    assertThat(b.insideUnit()).isFalse();
  }

  @Test
  @DisplayName("false again after a Failure")
  void afterFailure() {
    InMemoryBus b = build();

    assertThat(b.send(new DoA("fail")).error()).isEqualTo(REJECTED);

    assertThat(probes).containsExactly("a=true");
    assertThat(b.insideUnit()).isFalse();
  }

  @Test
  @DisplayName("false again after an exception")
  void afterException() {
    InMemoryBus b = build();

    assertThatThrownBy(() -> b.send(new DoA("throw"))).hasMessage("boom");

    assertThat(probes).containsExactly("a=true");
    assertThat(b.insideUnit()).isFalse();
  }

  @Test
  @DisplayName("true inside an ask and inside an event delivery")
  void askAndEvent() {
    InMemoryBus b = build();

    b.ask(new AskA());
    assertThat(b.insideUnit()).isFalse();
    b.deliver("module-a.OnThingHappened", new EnvelopeFactory().envelope(new ThingHappened("t")));
    assertThat(b.insideUnit()).isFalse();
    b.publish(new EnvelopeFactory().envelope(new ThingHappened("t")));

    assertThat(probes).containsExactly("ask=true", "event=true", "event=true");
    assertThat(b.insideUnit()).isFalse();
  }

  @Test
  @DisplayName("false on a worker thread while the calling thread is inside a unit")
  void workerThread() {
    InMemoryBus b = build();

    b.send(new DoA("worker"));

    assertThat(probes).containsExactly("a=true", "worker=false");
  }
}
