package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Dashboard news for the caller's role (US-73; AC-BC06-03, -04, -24).
 *
 * @param actor caller (role via AudienceRoleResolver)
 * @param sectorCode INDUSTRY code (nullable)
 * @param governorateCode GOVERNORATE code (nullable)
 * @param lang language
 * @param limit 1-20
 */
public record GetDashboardNews(
    Actor actor, String sectorCode, String governorateCode, Language lang, int limit)
    implements Query<DashboardNewsView> {}
