package org.jobsite.employer.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.employer.contracts.api.EmployerAccountSummary;

/** Admin search (EmployerAdminReader, AC-30). */
public record SearchEmployersQuery(String status, int page, int size)
    implements Query<Page<EmployerAccountSummary>> {}
