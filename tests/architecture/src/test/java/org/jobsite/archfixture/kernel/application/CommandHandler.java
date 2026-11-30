package org.jobsite.archfixture.kernel.application;

import org.jobsite.archfixture.kernel.domain.Result;

public interface CommandHandler<C extends Command<R>, R> {
  Result<R> handle(C command);
}
