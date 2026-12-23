package org.jobsite.kernel.integration.support;

import static org.jobsite.kernel.integration.support.AlphaHandlers.handler;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.kernel.integration.support.FixtureEvents.BetaItemCreated;
import org.jobsite.kernel.integration.support.FixtureEvents.BetaNoticed;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaItemVisible;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaContextProbe;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaCreateItem;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaItemExists;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaQueryThatPublishes;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaQueryThatWrites;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Command and query handlers of fixture module kernel-beta. */
final class BetaHandlers {

  static final String REJECTED_CODE = "KERNEL_BETA_REJECTED";

  private final JdbcClient jdbc;
  private final EventPublisher events;
  private final MessageContextHolder contexts;
  private final ContextProbe probe;

  BetaHandlers(
      JdbcClient jdbc, EventPublisher events, MessageContextHolder contexts, ContextProbe probe) {
    this.jdbc = jdbc;
    this.events = events;
    this.contexts = contexts;
    this.probe = probe;
  }

  List<CommandHandler<?, ?>> commands() {
    return List.of(
        handler(BetaCreateItem.class, this::create),
        handler(BetaContextProbe.class, this::contextProbe));
  }

  List<QueryHandler<?, ?>> queries() {
    return List.of(
        query(BetaItemExists.class, this::exists),
        query(AlphaItemVisible.class, this::alphaVisible),
        query(BetaQueryThatPublishes.class, this::publishes),
        query(BetaQueryThatWrites.class, this::writes));
  }

  private Result<UUID> create(BetaCreateItem c) {
    jdbc.sql("INSERT INTO kernel_beta.item (id, label) VALUES (:id, 'beta')")
        .param("id", c.itemId())
        .update();
    events.publish(new BetaItemCreated(c.itemId().toString()));
    return switch (c.mode()) {
      case SUCCEED -> Result.success(c.itemId());
      case FAIL -> Result.failure(Error.conflict(REJECTED_CODE, "Fixture rejects BetaCreateItem."));
      case THROW -> throw new FixtureFailure("scripted failure in BetaCreateItem");
    };
  }

  private Result<Void> contextProbe(BetaContextProbe c) {
    probe.context("beta:" + c.key(), contexts.current());
    return Result.success();
  }

  private Result<Boolean> exists(BetaItemExists q) {
    Integer n =
        jdbc.sql("SELECT count(*) FROM kernel_beta.item WHERE id = :id")
            .param("id", q.itemId())
            .query(Integer.class)
            .single();
    return Result.success(n > 0);
  }

  private Result<Boolean> alphaVisible(AlphaItemVisible q) {
    Integer n =
        jdbc.sql("SELECT count(*) FROM kernel_alpha.item WHERE id = :id")
            .param("id", q.itemId())
            .query(Integer.class)
            .single();
    return Result.success(n > 0);
  }

  private Result<String> publishes(BetaQueryThatPublishes q) {
    try {
      events.publish(new BetaNoticed(q.itemId()));
      return Result.success("published");
    } catch (RuntimeException e) {
      return Result.success(e.getClass().getName());
    }
  }

  private Result<Boolean> writes(BetaQueryThatWrites q) {
    jdbc.sql("INSERT INTO kernel_beta.item (id, label) VALUES (:id, 'written-by-query')")
        .param("id", q.itemId())
        .update();
    return Result.success(true);
  }

  static <Q extends Query<R>, R> QueryHandler<Q, R> query(
      Class<Q> type, Function<Q, Result<R>> body) {
    return new QueryHandler<>() {
      @Override
      public Class<Q> queryType() {
        return type;
      }

      @Override
      public Result<R> handle(Q query) {
        return body.apply(query);
      }
    };
  }
}
