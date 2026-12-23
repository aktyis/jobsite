package org.jobsite.archfixture.good.beta.contracts.api;

import java.util.UUID;

public interface BetaReader {
  boolean exists(UUID betaId);
}
