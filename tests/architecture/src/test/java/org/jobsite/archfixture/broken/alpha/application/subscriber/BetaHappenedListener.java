package org.jobsite.archfixture.broken.alpha.application.subscriber;

import org.jobsite.archfixture.broken.beta.contracts.events.BetaHappened;
import org.jobsite.archfixture.kernel.application.IntegrationEventHandler;
import org.jobsite.archfixture.kernel.domain.Result;

/** N03: subscribers are named On<Event>. */
public final class BetaHappenedListener implements IntegrationEventHandler<BetaHappened> {
  @Override
  public Result<Void> handle(BetaHappened event) {
    return Result.success(null);
  }
}
