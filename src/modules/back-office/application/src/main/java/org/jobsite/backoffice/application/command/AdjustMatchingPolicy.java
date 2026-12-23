package org.jobsite.backoffice.application.command;

import java.math.BigDecimal;
import java.util.Map;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.MatchingFactor;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Adjusts weights and threshold (BC-11). */
public record AdjustMatchingPolicy(
    int threshold, Map<MatchingFactor, BigDecimal> weights, String reason, Actor actor)
    implements Command<CompositeAdminActionResult> {}
