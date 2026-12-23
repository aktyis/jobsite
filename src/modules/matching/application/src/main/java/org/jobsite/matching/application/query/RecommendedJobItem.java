package org.jobsite.matching.application.query;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.InsightItem;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.RecommendationReason;

/** One recommended job of a seeker. */
public record RecommendedJobItem(
    JobPostingId id,
    int matchPercentage,
    OverallFit fit,
    RecommendationReason reason,
    List<InsightItem> strengths,
    List<InsightItem> gaps) {}
