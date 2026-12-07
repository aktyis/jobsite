package org.jobsite.identityaccess.application.query;

import java.util.Arrays;
import java.util.List;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.identityaccess.domain.model.RoleAssignmentPolicy;

/** {@link ListRoles}: the administrative roles and PARTNER (Q-BC01-P10). */
public final class ListRolesHandler implements QueryHandler<ListRoles, List<Role>> {

  @Override
  public Class<ListRoles> queryType() {
    return ListRoles.class;
  }

  @Override
  public Result<List<Role>> handle(ListRoles query) {
    return Result.success(
        Arrays.stream(Role.values()).filter(RoleAssignmentPolicy::isStaffRole).toList());
  }
}
