package org.jobsite.partnerintegration.domain.port;

/** Where a {@link PartnerJobFeed} reads from. Phase 1: an uploaded file; push and pull later. */
public sealed interface FeedSource permits UploadedFile {}
