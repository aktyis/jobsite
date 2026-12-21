package org.jobsite.employer.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.CompanyDocumentView;

/** Company documents for the OWNER and staff (Q-BC05-P13). */
public record ListCompanyDocumentsQuery(EmployerId id, Actor actor)
    implements Query<List<CompanyDocumentView>> {}
