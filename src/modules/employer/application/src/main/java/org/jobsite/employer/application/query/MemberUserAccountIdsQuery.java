package org.jobsite.employer.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Members, OWNERs first then by addedAt (AC-29). */
public record MemberUserAccountIdsQuery(EmployerId id) implements Query<List<UserAccountId>> {}
