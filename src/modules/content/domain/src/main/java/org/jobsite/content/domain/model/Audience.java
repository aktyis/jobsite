package org.jobsite.content.domain.model;

import java.util.Set;

/**
 * Who a content item targets (package §5.2); empty roles mean ALL (Q-BC06-PL-10).
 *
 * @param roles audience roles
 * @param sectorCodes INDUSTRY codes (empty = any sector)
 * @param governorateCodes GOVERNORATE codes (empty = any governorate)
 */
public record Audience(
    Set<AudienceRole> roles, Set<String> sectorCodes, Set<String> governorateCodes) {

  /** Copies the sets ({@code null} = empty). */
  public Audience {
    roles = roles == null ? Set.of() : Set.copyOf(roles);
    sectorCodes = sectorCodes == null ? Set.of() : Set.copyOf(sectorCodes);
    governorateCodes = governorateCodes == null ? Set.of() : Set.copyOf(governorateCodes);
  }

  /** Audience ALL without sector or governorate. */
  public static Audience everyone() {
    return new Audience(Set.of(AudienceRole.ALL), Set.of(), Set.of());
  }
}
