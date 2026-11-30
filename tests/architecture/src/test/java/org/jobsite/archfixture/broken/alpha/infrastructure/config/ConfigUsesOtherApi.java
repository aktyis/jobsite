package org.jobsite.archfixture.broken.alpha.infrastructure.config;

import org.jobsite.archfixture.broken.beta.contracts.api.BetaReader;

/** R10 (stricter §2.2 reading): contracts.api only in infrastructure.adapter. */
public final class ConfigUsesOtherApi {
  BetaReader reader;
}
