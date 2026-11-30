package org.jobsite.archfixture.good.alpha.application;

import java.time.Clock;
import org.jobsite.archfixture.good.alpha.domain.port.BetaDirectory;
import org.jobsite.archfixture.good.alpha.domain.repository.AlphaRepository;

public record AlphaDependencies(AlphaRepository alphas, BetaDirectory betas, Clock clock) {}
