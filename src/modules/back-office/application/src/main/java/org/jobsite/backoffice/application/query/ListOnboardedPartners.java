package org.jobsite.backoffice.application.query;

import org.jobsite.backoffice.domain.model.OnboardedPartnerEntry;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Partners that registered. */
public record ListOnboardedPartners(int page, int size, Actor actor)
    implements Query<Page<OnboardedPartnerEntry>> {}
