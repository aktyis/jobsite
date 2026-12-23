package org.jobsite.jobposting.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Who changed a status; {@code actorId} is null for SYSTEM. */
public record StatusActor(StatusActorType type, UUID actorId) {
  public StatusActor {
    Objects.requireNonNull(type, "type");
  }

  public static StatusActor employer(UserAccountId user) {
    return new StatusActor(StatusActorType.EMPLOYER, user.value());
  }

  public static StatusActor system() {
    return new StatusActor(StatusActorType.SYSTEM, null);
  }

  public static StatusActor admin(AdminId admin) {
    return new StatusActor(StatusActorType.ADMIN, admin.value());
  }

  public static StatusActor partnerImport(PartnerId partner) {
    return new StatusActor(StatusActorType.PARTNER_IMPORT, partner.value());
  }
}
