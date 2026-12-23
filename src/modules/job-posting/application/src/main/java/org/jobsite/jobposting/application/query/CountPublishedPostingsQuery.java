package org.jobsite.jobposting.application.query;

import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.jobposting.contracts.api.GroupCountView;

public record CountPublishedPostingsQuery(String grouping, Instant from, Instant to)
    implements Query<List<GroupCountView>> {}
