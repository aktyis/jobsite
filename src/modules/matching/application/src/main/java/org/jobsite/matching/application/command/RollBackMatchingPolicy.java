package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.matching.domain.model.PolicyVersionNumber;

/** A new version with the values of an old one. */
public record RollBackMatchingPolicy(int toVersion, String reason, AdminId changedBy)
    implements Command<PolicyVersionNumber> {}
