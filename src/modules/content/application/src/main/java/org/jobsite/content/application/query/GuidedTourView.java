package org.jobsite.content.application.query;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.AudienceRole;

/**
 * A guided tour, steps ordered.
 *
 * @param tourKey key
 * @param role audience
 * @param language language
 * @param steps ordered steps
 */
public record GuidedTourView(
    String tourKey, AudienceRole role, Language language, List<TourStepView> steps) {}
