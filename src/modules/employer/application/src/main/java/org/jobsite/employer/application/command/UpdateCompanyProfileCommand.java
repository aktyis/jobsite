package org.jobsite.employer.application.command;

import java.net.URI;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.Address;
import org.jobsite.employer.domain.model.UserText;

/** Replaces the company profile (package §10). */
public record UpdateCompanyProfileCommand(
    EmployerId id,
    String name,
    UserText description,
    String industryCode,
    String companySizeCode,
    Address address,
    URI website,
    Actor actor)
    implements Command<Void> {}
