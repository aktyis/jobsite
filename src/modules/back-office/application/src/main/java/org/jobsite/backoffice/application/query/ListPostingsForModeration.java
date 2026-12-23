package org.jobsite.backoffice.application.query;

import java.util.Set;
import org.jobsite.backoffice.domain.model.PostingSummary;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Postings for moderation. */
public record ListPostingsForModeration(Set<String> statuses, int page, int size, Actor actor)
    implements Query<Page<PostingSummary>> {}
