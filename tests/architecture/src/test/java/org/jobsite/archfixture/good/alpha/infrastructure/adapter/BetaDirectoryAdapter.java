package org.jobsite.archfixture.good.alpha.infrastructure.adapter;

import java.util.UUID;
import org.jobsite.archfixture.good.alpha.domain.port.BetaDirectory;
import org.jobsite.archfixture.good.beta.contracts.api.BetaReader;
import org.springframework.stereotype.Component;

@Component
public class BetaDirectoryAdapter implements BetaDirectory {
  private final BetaReader betas;

  public BetaDirectoryAdapter(BetaReader betas) {
    this.betas = betas;
  }

  @Override
  public boolean betaExists(UUID betaId) {
    return betas.exists(betaId);
  }
}
