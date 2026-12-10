package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.PolicyPageKey;

/**
 * A policy page (US-03 AC3, AC-BC06-21).
 *
 * @param key page
 * @param lang language
 */
public record GetPolicyPage(PolicyPageKey key, Language lang) implements Query<PolicyPageView> {}
