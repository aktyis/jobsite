package org.jobsite.archfixture.good.alpha.application.query;

import java.util.UUID;
import org.jobsite.archfixture.good.alpha.contracts.api.AlphaView;
import org.jobsite.archfixture.kernel.application.Query;

public record FindAlpha(UUID alphaId) implements Query<AlphaView> {}
