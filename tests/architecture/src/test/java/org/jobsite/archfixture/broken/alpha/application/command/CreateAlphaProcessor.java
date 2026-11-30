package org.jobsite.archfixture.broken.alpha.application.command;

import org.jobsite.archfixture.kernel.application.CommandHandler;
import org.jobsite.archfixture.kernel.domain.Result;

/** N03: command handlers are named <Command>Handler. */
public final class CreateAlphaProcessor implements CommandHandler<ClassCommand, Void> {
  @Override
  public Result<Void> handle(ClassCommand command) {
    return Result.success(null);
  }
}
