package org.jobsite.employer.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** The public company page of an ACTIVE employer (package §10). */
public record GetCompanyProfileQuery(EmployerId id) implements Query<CompanyProfileDto> {}
