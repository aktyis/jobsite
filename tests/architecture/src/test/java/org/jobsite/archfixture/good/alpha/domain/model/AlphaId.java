package org.jobsite.archfixture.good.alpha.domain.model;

import java.util.UUID;
import org.jobsite.archfixture.kernel.domain.TypedId;

public record AlphaId(UUID value) implements TypedId {}
