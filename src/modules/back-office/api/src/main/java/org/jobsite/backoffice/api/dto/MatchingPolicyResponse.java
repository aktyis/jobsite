package org.jobsite.backoffice.api.dto;

import java.util.List;

/** The matching policy. */
public record MatchingPolicyResponse(
    MatchingPolicyVersionResponse active, List<MatchingPolicyVersionResponse> history) {}
