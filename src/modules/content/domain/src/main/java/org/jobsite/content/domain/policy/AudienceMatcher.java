package org.jobsite.content.domain.policy;

import java.util.Optional;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.AudienceRole;

/**
 * Specification of package §7: role in roles or ALL (empty = ALL); a sector or governorate
 * constraint applies only when the article sets it, and then the user must give a matching value.
 */
public final class AudienceMatcher {

  private AudienceMatcher() {}

  public static boolean matches(
      Audience audience, AudienceRole role, Optional<String> sector, Optional<String> governorate) {
    boolean roleOk =
        audience.roles().isEmpty()
            || audience.roles().contains(AudienceRole.ALL)
            || audience.roles().contains(role);
    boolean sectorOk =
        audience.sectorCodes().isEmpty()
            || sector.map(audience.sectorCodes()::contains).orElse(false);
    boolean governorateOk =
        audience.governorateCodes().isEmpty()
            || governorate.map(audience.governorateCodes()::contains).orElse(false);
    return roleOk && sectorOk && governorateOk;
  }

  /**
   * General platform news: audience ALL (or none) with no sector or governorate. It is the
   * dashboard fallback and does not count as an audience match (AC-04 reading, P3-BC06-T-PAGE).
   */
  public static boolean isGeneral(Audience audience) {
    boolean allRoles =
        audience.roles().isEmpty()
            || (audience.roles().size() == 1 && audience.roles().contains(AudienceRole.ALL));
    return allRoles && audience.sectorCodes().isEmpty() && audience.governorateCodes().isEmpty();
  }

  /** An article targeted at this user: a match that is not general news (INV-04). */
  public static boolean targets(
      Audience audience, AudienceRole role, Optional<String> sector, Optional<String> governorate) {
    return !isGeneral(audience) && matches(audience, role, sector, governorate);
  }
}
