package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** Sets the MoL recommendation of a partner. */
public record SetPartnerRecommended(PartnerId partnerId, boolean recommended, Actor actor)
    implements Command<CompositeAdminActionResult> {}
