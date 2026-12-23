package org.jobsite.archfixture.broken.alpha.application.command;

import org.jobsite.archfixture.broken.beta.contracts.api.BetaReader;

/** R10: another module's contracts.api only in infrastructure.adapter. */
public final class UsesOtherContractsApi {
  BetaReader reader;
}
