package org.jobsite.employer.application.command;

import java.net.URI;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.Address;
import org.jobsite.employer.domain.model.UserText;
import org.jobsite.buildingblocks.application.Command;

/** Registration Step 2 by an OWNER (package §10). */
public record CompleteRegistrationStep2Command(EmployerId id, URI website, String industryCode, String companySizeCode, Address address, UserText description, Actor actor) implements Command<Void> {}
