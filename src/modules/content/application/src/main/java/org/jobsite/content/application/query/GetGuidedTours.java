package org.jobsite.content.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.AudienceRole;

/**
 * Guided tours for a role plus ALL (Q-BC06-PL-13).
 *
 * @param role audience role
 * @param lang language
 */
public record GetGuidedTours(AudienceRole role, Language lang)
    implements Query<List<GuidedTourView>> {}
