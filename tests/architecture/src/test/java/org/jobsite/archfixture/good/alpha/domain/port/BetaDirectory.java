package org.jobsite.archfixture.good.alpha.domain.port;

import java.util.UUID;

public interface BetaDirectory {
  boolean betaExists(UUID betaId);
}
