package org.jobsite.content.domain.model;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * A guided tour for one audience role (package §5.2).
 *
 * @param tourKey key
 * @param role audience role
 * @param language language
 * @param steps steps (any order)
 */
public record GuidedTour(
    String tourKey, AudienceRole role, Language language, List<TourStep> steps) {

  /** Copies the steps. */
  public GuidedTour {
    steps = steps == null ? List.of() : List.copyOf(steps);
  }
}
