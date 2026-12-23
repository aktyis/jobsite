package org.jobsite.archfixture.broken.alpha.infrastructure.adapter;

import org.jobsite.archfixture.broken.alpha.application.command.ClassCommand;
import org.jobsite.archfixture.kernel.application.CommandHandler;
import org.jobsite.archfixture.kernel.domain.Result;

/** R21: handlers live in application. */
public final class HandlerInInfrastructure implements CommandHandler<ClassCommand, Void> {
  @Override
  public Result<Void> handle(ClassCommand command) {
    return Result.success(null);
  }
}
