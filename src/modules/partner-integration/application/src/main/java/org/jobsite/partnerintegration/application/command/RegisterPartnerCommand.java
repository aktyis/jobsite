package org.jobsite.partnerintegration.application.command;

import java.net.URI;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** A PARTNER user registers its job site (US-49). */
public record RegisterPartnerCommand(
    Actor actor,
    String organizationName,
    URI website,
    String contactName,
    String contactEmail,
    String contactPhone)
    implements Command<PartnerId> {}
