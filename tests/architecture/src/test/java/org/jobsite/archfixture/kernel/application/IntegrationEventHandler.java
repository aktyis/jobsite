package org.jobsite.archfixture.kernel.application;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.domain.Result;

public interface IntegrationEventHandler<E extends IntegrationEvent> {
  Result<Void> handle(E event);
}
