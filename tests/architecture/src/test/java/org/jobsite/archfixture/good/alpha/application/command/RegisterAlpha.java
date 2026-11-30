package org.jobsite.archfixture.good.alpha.application.command;

import java.util.UUID;
import org.jobsite.archfixture.kernel.application.Command;

public record RegisterAlpha(UUID alphaId, String name) implements Command<UUID> {}
