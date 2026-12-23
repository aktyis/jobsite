package org.jobsite.archfixture.kernel.sharedkernel;

import java.util.UUID;
import org.jobsite.archfixture.kernel.domain.TypedId;

public record UserAccountId(UUID value) implements TypedId {}
