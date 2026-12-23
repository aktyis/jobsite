package org.jobsite.kernel.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Foundations §5.5, §5.6, §5.9: command/query routing through {@code InMemoryBus.of(HandlerSet...)}
 * (K-40, K-41 result propagation, K-47 own-module rule). The JDBC buses are covered by the
 * integration tests.
 */
@Tag("KERNEL")
class InMemoryBusTest {

  private static final ModuleId ALPHA = new ModuleId("kernel-alpha");
  private static final ModuleId BETA = new ModuleId("kernel-beta");

  record Ping(String text) implements Command<String> {}

  record Pong(String text) implements Command<String> {}

  record Unrouted() implements Command<Void> {}

  record BetaPing(String text) implements Command<String> {}

  record Lookup(String key) implements Query<Integer> {}

  record OtherLookup(String key) implements Query<Integer> {}

  record UnroutedQuery() implements Query<Integer> {}

  /** Command handler fixture with an invocation counter and a scripted body. */
  static final class Handler<C extends Command<R>, R> implements CommandHandler<C, R> {
    private final Class<C> type;
    private final Function<C, Result<R>> body;
    final AtomicInteger calls = new AtomicInteger();

    Handler(Class<C> type, Function<C, Result<R>> body) {
      this.type = type;
      this.body = body;
    }

    @Override
    public Class<C> commandType() {
      return type;
    }

    @Override
    public Result<R> handle(C command) {
      calls.incrementAndGet();
      return body.apply(command);
    }
  }

  /** Query handler fixture with an invocation counter. */
  static final class QHandler<Q extends Query<R>, R> implements QueryHandler<Q, R> {
    private final Class<Q> type;
    private final Function<Q, Result<R>> body;
    final AtomicInteger calls = new AtomicInteger();

    QHandler(Class<Q> type, Function<Q, Result<R>> body) {
      this.type = type;
      this.body = body;
    }

    @Override
    public Class<Q> queryType() {
      return type;
    }

    @Override
    public Result<R> handle(Q query) {
      calls.incrementAndGet();
      return body.apply(query);
    }
  }

  private static HandlerSet commands(ModuleId module, CommandHandler<?, ?>... handlers) {
    return new HandlerSet(module, List.of(handlers), List.of(), List.of());
  }

  private static HandlerSet queries(ModuleId module, QueryHandler<?, ?>... handlers) {
    return new HandlerSet(module, List.of(), List.of(handlers), List.of());
  }

  @Test
  @DisplayName(
      "T-KRN-116 K-40 send routes to exactly the one handler registered for the command's class")
  void sendRoutesToOneHandler() {
    Handler<Ping, String> ping = new Handler<>(Ping.class, c -> Result.success("ping:" + c.text()));
    Handler<Pong, String> pong = new Handler<>(Pong.class, c -> Result.success("pong:" + c.text()));
    CommandBus bus = InMemoryBus.of(commands(ALPHA, ping, pong));

    Result<String> result = bus.send(new Ping("x"));

    assertThat(result).isEqualTo(Result.success("ping:x"));
    assertThat(ping.calls).hasValue(1);
    assertThat(pong.calls).hasValue(0);
  }

  @Test
  @DisplayName("T-KRN-117 K-40 routing works across several HandlerSets")
  void routesAcrossHandlerSets() {
    Handler<Ping, String> ping = new Handler<>(Ping.class, c -> Result.success("alpha"));
    Handler<BetaPing, String> betaPing = new Handler<>(BetaPing.class, c -> Result.success("beta"));
    CommandBus bus = InMemoryBus.of(commands(ALPHA, ping), commands(BETA, betaPing));

    assertThat(bus.send(new BetaPing("y"))).isEqualTo(Result.success("beta"));
    assertThat(betaPing.calls).hasValue(1);
    assertThat(ping.calls).hasValue(0);
  }

  @Test
  @DisplayName(
      "T-KRN-118 K-40 two handlers for the same command type fail at construction with IllegalStateException")
  void duplicateCommandHandlerFails() {
    Handler<Ping, String> first = new Handler<>(Ping.class, c -> Result.success("1"));
    Handler<Ping, String> second = new Handler<>(Ping.class, c -> Result.success("2"));

    assertThatThrownBy(() -> InMemoryBus.of(commands(ALPHA, first), commands(BETA, second)))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> InMemoryBus.of(commands(ALPHA, first, second)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("T-KRN-119 K-40 sending an unregistered command throws IllegalStateException")
  void unregisteredCommandFails() {
    CommandBus bus =
        InMemoryBus.of(commands(ALPHA, new Handler<>(Ping.class, c -> Result.success("p"))));

    assertThatThrownBy(() -> bus.send(new Unrouted())).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName(
      "T-KRN-120 K-40 ask routes to exactly the one handler registered for the query's class")
  void askRoutesToOneHandler() {
    QHandler<Lookup, Integer> lookup =
        new QHandler<>(Lookup.class, q -> Result.success(q.key().length()));
    QHandler<OtherLookup, Integer> other =
        new QHandler<>(OtherLookup.class, q -> Result.success(-1));
    QueryBus bus = InMemoryBus.of(queries(ALPHA, lookup, other));

    assertThat(bus.ask(new Lookup("four"))).isEqualTo(Result.success(4));
    assertThat(lookup.calls).hasValue(1);
    assertThat(other.calls).hasValue(0);
  }

  @Test
  @DisplayName(
      "T-KRN-121 K-40 two handlers for the same query type fail at construction with IllegalStateException")
  void duplicateQueryHandlerFails() {
    QHandler<Lookup, Integer> first = new QHandler<>(Lookup.class, q -> Result.success(1));
    QHandler<Lookup, Integer> second = new QHandler<>(Lookup.class, q -> Result.success(2));

    assertThatThrownBy(() -> InMemoryBus.of(queries(ALPHA, first), queries(BETA, second)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("T-KRN-122 K-40 asking an unregistered query throws IllegalStateException")
  void unregisteredQueryFails() {
    QueryBus bus =
        InMemoryBus.of(queries(ALPHA, new QHandler<>(Lookup.class, q -> Result.success(1))));

    assertThatThrownBy(() -> bus.ask(new UnroutedQuery()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("T-KRN-123 K-41 a handler Failure is returned unchanged by send")
  void failureReturned() {
    Error error = Error.conflict("KERNEL_ALPHA_TAKEN", "Already taken.");
    CommandBus bus =
        InMemoryBus.of(commands(ALPHA, new Handler<>(Ping.class, c -> Result.failure(error))));

    Result<String> result = bus.send(new Ping("x"));

    assertThat(result.isFailure()).isTrue();
    assertThat(result.error()).isEqualTo(error);
  }

  @Test
  @DisplayName("T-KRN-124 K-41 an exception thrown by a handler propagates out of send")
  void exceptionPropagates() {
    IllegalArgumentException boom = new IllegalArgumentException("boom");
    CommandBus bus =
        InMemoryBus.of(
            commands(
                ALPHA,
                new Handler<Ping, String>(
                    Ping.class,
                    c -> {
                      throw boom;
                    })));

    assertThatThrownBy(() -> bus.send(new Ping("x"))).isSameAs(boom);
  }

  @Test
  @DisplayName(
      "T-KRN-125 K-47 a nested cross-module send returns the callee's Result to the caller")
  void nestedCrossModuleSend() {
    AtomicReference<CommandBus> busRef = new AtomicReference<>();
    Handler<BetaPing, String> beta =
        new Handler<>(BetaPing.class, c -> Result.success("beta:" + c.text()));
    Handler<Ping, String> alpha =
        new Handler<>(
            Ping.class,
            c -> busRef.get().send(new BetaPing(c.text())).map(v -> "alpha<" + v + ">"));
    InMemoryBus bus = InMemoryBus.of(commands(ALPHA, alpha), commands(BETA, beta));
    busRef.set(bus);

    assertThat(bus.send(new Ping("n"))).isEqualTo(Result.success("alpha<beta:n>"));
    assertThat(beta.calls).hasValue(1);
  }

  @Test
  @DisplayName(
      "T-KRN-126 K-47 a handler sending a command of its own module gets IllegalStateException")
  void ownModuleSendFails() {
    AtomicReference<CommandBus> busRef = new AtomicReference<>();
    AtomicReference<Throwable> caught = new AtomicReference<>();
    Handler<Pong, String> pong = new Handler<>(Pong.class, c -> Result.success("pong"));
    Handler<Ping, String> ping =
        new Handler<>(
            Ping.class,
            c -> {
              try {
                return busRef.get().send(new Pong(c.text()));
              } catch (RuntimeException e) {
                caught.set(e);
                return Result.success("caught");
              }
            });
    InMemoryBus bus = InMemoryBus.of(commands(ALPHA, ping, pong));
    busRef.set(bus);

    bus.send(new Ping("x"));

    assertThat(caught.get()).isInstanceOf(IllegalStateException.class);
    assertThat(pong.calls).hasValue(0);
  }
}
