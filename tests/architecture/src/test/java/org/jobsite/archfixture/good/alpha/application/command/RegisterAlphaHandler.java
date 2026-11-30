package org.jobsite.archfixture.good.alpha.application.command;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.archfixture.good.alpha.domain.model.Alpha;
import org.jobsite.archfixture.good.alpha.domain.model.AlphaId;
import org.jobsite.archfixture.good.alpha.domain.model.AlphaName;
import org.jobsite.archfixture.good.alpha.domain.repository.AlphaRepository;
import org.jobsite.archfixture.kernel.application.CommandHandler;
import org.jobsite.archfixture.kernel.domain.Result;

public final class RegisterAlphaHandler implements CommandHandler<RegisterAlpha, UUID> {
  private final AlphaRepository alphas;
  private final Clock clock;

  public RegisterAlphaHandler(AlphaRepository alphas, Clock clock) {
    this.alphas = alphas;
    this.clock = clock;
  }

  @Override
  public Result<UUID> handle(RegisterAlpha command) {
    Alpha alpha = new Alpha(new AlphaId(command.alphaId()), new AlphaName(command.name()), null);
    alpha.rename(new AlphaName(command.name()), Instant.now(clock));
    alphas.save(alpha);
    return Result.success(command.alphaId());
  }
}
