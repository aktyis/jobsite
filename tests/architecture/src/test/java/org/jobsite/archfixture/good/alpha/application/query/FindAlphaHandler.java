package org.jobsite.archfixture.good.alpha.application.query;

import org.jobsite.archfixture.good.alpha.contracts.api.AlphaView;
import org.jobsite.archfixture.good.alpha.domain.model.AlphaId;
import org.jobsite.archfixture.good.alpha.domain.repository.AlphaRepository;
import org.jobsite.archfixture.kernel.application.QueryHandler;
import org.jobsite.archfixture.kernel.domain.Result;

public final class FindAlphaHandler implements QueryHandler<FindAlpha, AlphaView> {
  private final AlphaRepository alphas;

  public FindAlphaHandler(AlphaRepository alphas) {
    this.alphas = alphas;
  }

  @Override
  public Result<AlphaView> handle(FindAlpha query) {
    return Result.success(
        alphas
            .findById(new AlphaId(query.alphaId()))
            .map(a -> new AlphaView(a.id().value(), a.name().value()))
            .orElse(null));
  }
}
