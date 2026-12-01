package org.jobsite.buildingblocks.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.testing.TestEvents.ThingHappened;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** C6 (questions.md §K P1-KRN-C6): InMemoryBus discards events recorded during a failed send. */
class InMemoryBusTransactionTest {

  private static final ModuleId A = new ModuleId("module-a");
  private static final ModuleId B = new ModuleId("module-b");
  private static final Error REJECTED = Error.conflict("MODULE_A_REJECTED", "Rejected.");

  record DoA(String mode) implements Command<String> {}

  record DoB(String mode) implements Command<String> {}

  record AskB() implements Query<String> {}

  record AskThatSends() implements Query<String> {}

  private final RecordingEventPublisher events = new RecordingEventPublisher();
  private final AtomicReference<InMemoryBus> bus = new AtomicReference<>();

  private static <C extends Command<R>, R> CommandHandler<C, R> command(
      Class<C> type, Function<C, Result<R>> body) {
    return new CommandHandler<>() {
      @Override
      public Class<C> commandType() {
        return type;
      }

      @Override
      public Result<R> handle(C c) {
        return body.apply(c);
      }
    };
  }

  private static <Q extends Query<R>, R> QueryHandler<Q, R> query(
      Class<Q> type, Function<Q, Result<R>> body) {
    return new QueryHandler<>() {
      @Override
      public Class<Q> queryType() {
        return type;
      }

      @Override
      public Result<R> handle(Q q) {
        return body.apply(q);
      }
    };
  }

  private Result<String> end(String mode, String who) {
    events.publish(new ThingHappened(who));
    return switch (mode) {
      case "fail" -> Result.failure(REJECTED);
      case "throw" -> throw new IllegalStateException("boom " + who);
      default -> Result.success(who);
    };
  }

  private InMemoryBus build() {
    HandlerSet a =
        new HandlerSet(
            A,
            List.of(
                command(
                    DoA.class,
                    c -> {
                      String[] modes = c.mode().split(">", -1);
                      if (modes.length > 1) {
                        bus.get().send(new DoB(modes[1]));
                      }
                      return end(modes[0], "a");
                    })),
            List.of(),
            List.of());
    HandlerSet b =
        new HandlerSet(
            B,
            List.of(command(DoB.class, c -> end(c.mode(), "b"))),
            List.of(
                query(
                    AskB.class,
                    q -> {
                      events.publish(new ThingHappened("query"));
                      return Result.success("never");
                    }),
                query(AskThatSends.class, q -> bus.get().send(new DoA("ok")))),
            List.of());
    InMemoryBus built = InMemoryBus.of(a, b);
    bus.set(built);
    return built;
  }

  private List<String> recorded() {
    return events.eventsOfType(ThingHappened.class).stream().map(ThingHappened::thingId).toList();
  }

  @Test
  @DisplayName("success keeps the events recorded during the send")
  void successKeeps() {
    assertThat(build().send(new DoA("ok"))).isEqualTo(Result.success("a"));
    assertThat(recorded()).containsExactly("a");
  }

  @Test
  @DisplayName("a Failure discards the events recorded during that send only")
  void failureDiscards() {
    events.publish(new ThingHappened("before"));
    assertThat(build().send(new DoA("fail")).error()).isEqualTo(REJECTED);
    assertThat(recorded()).containsExactly("before");
  }

  @Test
  @DisplayName("an exception discards the events and propagates")
  void exceptionDiscards() {
    InMemoryBus b = build();
    assertThatThrownBy(() -> b.send(new DoA("throw"))).hasMessage("boom a");
    assertThat(recorded()).isEmpty();
  }

  @Test
  @DisplayName("K-47: a successful nested send keeps its events when the caller fails")
  void nestedSurvivesOuterFailure() {
    build().send(new DoA("fail>ok"));
    assertThat(recorded()).containsExactly("b");
  }

  @Test
  @DisplayName("K-47: a failed nested send discards only its own events")
  void nestedFailureDiscardsOnlyNested() {
    assertThat(build().send(new DoA("ok>fail"))).isEqualTo(Result.success("a"));
    assertThat(recorded()).containsExactly("a");
  }

  @Test
  @DisplayName("K-42: publishing inside an ask throws IllegalStateException")
  void publishInQueryFails() {
    InMemoryBus b = build();
    assertThatThrownBy(() -> b.ask(new AskB())).isInstanceOf(IllegalStateException.class);
    assertThat(recorded()).isEmpty();
  }

  @Test
  @DisplayName("a query handler cannot send commands")
  void queryCannotSend() {
    InMemoryBus b = build();
    assertThatThrownBy(() -> b.ask(new AskThatSends())).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("frames are cleaned up: publishing after a send records outside any unit of work")
  void framesCleanedUp() {
    InMemoryBus b = build();
    b.send(new DoA("fail"));
    events.publish(new ThingHappened("after"));
    assertThat(UnitOfWork.current()).isNull();
    assertThat(recorded()).containsExactly("after");
  }
}
