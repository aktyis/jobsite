package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.AudienceRole;

/**
 * Dashboard news for an explicit audience role ({@code ContentQueries.dashboardNews}).
 *
 * @param role audience role
 * @param sectorCode sector (nullable)
 * @param governorateCode governorate (nullable)
 * @param lang language
 * @param limit 1-20
 */
public record GetAudienceNews(
    AudienceRole role, String sectorCode, String governorateCode, Language lang, int limit)
    implements Query<DashboardNewsView> {}
