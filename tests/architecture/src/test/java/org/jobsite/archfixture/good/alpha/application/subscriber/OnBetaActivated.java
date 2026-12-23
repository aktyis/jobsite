package org.jobsite.archfixture.good.alpha.application.subscriber;

import org.jobsite.archfixture.good.beta.contracts.events.BetaActivated;
import org.jobsite.archfixture.kernel.application.IntegrationEventHandler;
import org.jobsite.archfixture.kernel.domain.Result;

public final class OnBetaActivated implements IntegrationEventHandler<BetaActivated> {
  @Override
  public Result<Void> handle(BetaActivated event) {
    return Result.success(null);
  }
}
