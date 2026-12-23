package org.jobsite.archfixture.broken.alpha.application.command;

import org.jobsite.archfixture.broken.beta.contracts.events.BetaHappened;

/** R10: other modules' events only in application.subscriber/process or infrastructure. */
public final class UsesOtherEventsOutsideSubscriber {
  BetaHappened event;
}
