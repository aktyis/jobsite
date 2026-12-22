package org.jobsite.partnerintegration.api.dto;

import java.util.List;

/** Kernel page shape: {@code items, page, size, totalItems}. */
public record PartnerPageResponse(
    List<PartnerSummaryResponse> items, int page, int size, long totalItems) {}
