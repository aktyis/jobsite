package org.jobsite.activitytracking.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;

/** The retention rule of every activity type. */
public record GetRetentionPolicyQuery() implements Query<List<RetentionRuleView>> {}
