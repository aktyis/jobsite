package org.jobsite.kernel.integration.support;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.kernel.integration.support.FixtureEvents.AlphaItemCreated;
import org.jobsite.kernel.integration.support.FixtureEvents.AlphaNoticed;
import org.jobsite.kernel.integration.support.FixtureEvents.AlphaStepped;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaAsksBeta;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCallsAlpha;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCallsBeta;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaContextProbe;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCreateItem;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaItemVisible;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaPublishNotice;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaPublishSteps;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaContextProbe;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaCreateItem;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaItemExists;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaQueryThatPublishes;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Command handlers of fixture module kernel-alpha. */
final class AlphaHandlers {

  static final String REJECTED_CODE = "KERNEL_ALPHA_REJECTED";

  private final JdbcClient jdbc;
  private final EventPublisher events;
  private final MessageContextHolder contexts;
  private final ObjectProvider<CommandBus> commandBus;
  private final ObjectProvider<QueryBus> queryBus;
  private final ContextProbe probe;

  AlphaHandlers(
      JdbcClient jdbc,
      EventPublisher events,
      MessageContextHolder contexts,
      ObjectProvider<CommandBus> commandBus,
      ObjectProvider<QueryBus> queryBus,
      ContextProbe probe) {
    this.jdbc = jdbc;
    this.events = events;
    this.contexts = contexts;
    this.commandBus = commandBus;
    this.queryBus = queryBus;
    this.probe = probe;
  }

  List<CommandHandler<?, ?>> all() {
    return List.of(
        handler(AlphaCreateItem.class, this::create),
        handler(AlphaPublishSteps.class, this::publishSteps),
        handler(AlphaPublishNotice.class, this::publishNotice),
        handler(AlphaCallsBeta.class, this::callsBeta),
        handler(AlphaCallsAlpha.class, this::callsAlpha),
        handler(AlphaAsksBeta.class, this::asksBeta),
        handler(AlphaContextProbe.class, this::contextProbe));
  }

  private void insertItem(UUID id, String label) {
    jdbc.sql("INSERT INTO kernel_alpha.item (id, label) VALUES (:id, :label)")
        .param("id", id)
        .param("label", label)
        .update();
  }

  private static <R> Result<R> end(Mode mode, R value, String who) {
    return switch (mode) {
      case SUCCEED -> Result.success(value);
      case FAIL -> Result.failure(Error.conflict(REJECTED_CODE, "Fixture rejects " + who + "."));
      case THROW -> throw new FixtureFailure("scripted failure in " + who);
    };
  }

  private Result<UUID> create(AlphaCreateItem c) {
    probe.context("command:" + c.itemId(), contexts.current());
    insertItem(c.itemId(), c.label());
    events.publish(new AlphaItemCreated(c.itemId().toString(), c.label()));
    return end(c.mode(), c.itemId(), "AlphaCreateItem");
  }

  private Result<Void> publishSteps(AlphaPublishSteps c) {
    events.publishAll(c.steps().stream().map(s -> new AlphaStepped(c.itemId(), s)).toList());
    return Result.success();
  }

  private Result<Void> publishNotice(AlphaPublishNotice c) {
    events.publish(new AlphaNoticed(c.itemId()));
    return Result.success();
  }

  private Result<String> callsBeta(AlphaCallsBeta c) {
    insertItem(c.alphaItemId(), "calls-beta");
    events.publish(new AlphaItemCreated(c.alphaItemId().toString(), "calls-beta"));
    String key = "nested:" + c.alphaItemId();
    String summary;
    try {
      Result<UUID> beta =
          commandBus.getObject().send(new BetaCreateItem(c.betaItemId(), c.betaMode()));
      probe.result(key, beta);
      summary = beta.fold(v -> "beta-success", e -> "beta-failure:" + e.code());
    } catch (RuntimeException e) {
      probe.thrown(key, e);
      summary = "beta-threw";
    }
    return end(c.alphaMode(), summary, "AlphaCallsBeta");
  }

  private Result<Void> callsAlpha(AlphaCallsAlpha c) {
    try {
      Result<UUID> own =
          commandBus.getObject().send(new AlphaCreateItem(c.itemId(), "own-module", Mode.SUCCEED));
      probe.result("own:" + c.itemId(), own);
    } catch (RuntimeException e) {
      probe.thrown("own:" + c.itemId(), e);
    }
    return Result.success();
  }

  private Result<String> asksBeta(AlphaAsksBeta c) {
    insertItem(c.alphaItemId(), "asks-beta");
    Result<Boolean> exists = queryBus.getObject().ask(new BetaItemExists(c.betaItemId()));
    Result<String> publishAttempt =
        queryBus.getObject().ask(new BetaQueryThatPublishes(c.betaItemId().toString()));
    Result<Boolean> sawOuterRow = queryBus.getObject().ask(new AlphaItemVisible(c.alphaItemId()));
    probe.result("ask-exists:" + c.alphaItemId(), exists);
    probe.result("ask-visible:" + c.alphaItemId(), sawOuterRow);
    probe.result("ask-publish:" + c.alphaItemId(), publishAttempt);
    return Result.success("asked");
  }

  private Result<Void> contextProbe(AlphaContextProbe c) {
    probe.context("alpha:" + c.key(), contexts.current());
    Result<Void> nested = commandBus.getObject().send(new BetaContextProbe(c.key()));
    probe.result("alpha:" + c.key(), nested);
    return Result.success();
  }

  static <C extends Command<R>, R> CommandHandler<C, R> handler(
      Class<C> type, Function<C, Result<R>> body) {
    return new CommandHandler<>() {
      @Override
      public Class<C> commandType() {
        return type;
      }

      @Override
      public Result<R> handle(C command) {
        return body.apply(command);
      }
    };
  }
}
