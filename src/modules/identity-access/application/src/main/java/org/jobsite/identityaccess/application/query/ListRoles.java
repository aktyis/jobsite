package org.jobsite.identityaccess.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Role;

/** The roles an ADMIN may assign to STAFF accounts. */
public record ListRoles() implements Query<List<Role>> {}
