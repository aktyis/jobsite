package org.jobsite.content.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * An editor's featured job pick (package §5.2, XR-18).
 *
 * @param ref CMS ref
 * @param jobPostingId the posting
 * @param displayOrder order (ascending)
 * @param featuredFrom window start, inclusive (nullable = open)
 * @param featuredUntil window end, exclusive (nullable = open)
 * @param status publication status
 */
public record FeaturedJobPick(
    ContentRef ref,
    JobPostingId jobPostingId,
    int displayOrder,
    Instant featuredFrom,
    Instant featuredUntil,
    PublicationStatus status) {}
