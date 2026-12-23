package org.jobsite.backoffice.application.command;

import java.util.function.BiConsumer;
import java.util.function.Function;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * The handler of a routed command: access, reason, then the steps of the command body. One instance
 * per command type; the body is the only thing that differs.
 */
public final class AdminCommandHandler<C extends Command<CompositeAdminActionResult>>
    implements CommandHandler<C, CompositeAdminActionResult> {

  private final Class<C> type;
  private final AdminCommandSupport support;
  private final Function<C, Actor> actor;
  private final AdminArea area;
  private final Function<C, String> reason;
  private final BiConsumer<C, Run> body;

  /** {@code reason} is null when the command needs none. */
  public AdminCommandHandler(
      Class<C> type,
      AdminCommandSupport support,
      Function<C, Actor> actor,
      AdminArea area,
      Function<C, String> reason,
      BiConsumer<C, Run> body) {
    this.type = type;
    this.support = support;
    this.actor = actor;
    this.area = area;
    this.reason = reason;
    this.body = body;
  }

  @Override
  public Class<C> commandType() {
    return type;
  }

  @Override
  public Result<CompositeAdminActionResult> handle(C command) {
    Result<Run> run =
        support.prepare(
            actor.apply(command),
            area,
            reason != null,
            reason == null ? null : reason.apply(command));
    if (run.isFailure()) {
      return Result.failure(run.error());
    }
    return support.execute(run.value(), r -> body.accept(command, r));
  }
}
