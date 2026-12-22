package org.jobsite.matching.api.dto;

import java.util.List;

/** A page of candidate cards. */
public record CandidatePageResponse(
    List<CandidateCardResponse> items, int page, int size, long totalItems) {}
