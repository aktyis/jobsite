package org.jobsite.employer.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Reconciler candidates (SAGA-EV-4). */
public record FindMisalignedEmployersQuery(int limit) implements Query<List<EmployerId>> {}
