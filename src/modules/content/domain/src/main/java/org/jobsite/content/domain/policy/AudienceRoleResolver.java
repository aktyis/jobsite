package org.jobsite.content.domain.policy;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.content.domain.model.AudienceRole;

/** Package §7: kernel Actor roles to the content audience role (XR-03, no BC-01 call). */
public final class AudienceRoleResolver {

  private AudienceRoleResolver() {}

  public static Optional<AudienceRole> fromActor(Actor actor) {
    if (actor == null) {
      return Optional.empty();
    }
    if (actor.hasRole(Role.JOB_SEEKER)) {
      return Optional.of(AudienceRole.JOB_SEEKER);
    }
    if (actor.hasAnyRole(Role.EMPLOYER_OWNER, Role.EMPLOYER_RECRUITER)) {
      return Optional.of(AudienceRole.EMPLOYER);
    }
    if (actor.hasRole(Role.PARTNER)) {
      return Optional.of(AudienceRole.PARTNER);
    }
    return Optional.empty();
  }
}
