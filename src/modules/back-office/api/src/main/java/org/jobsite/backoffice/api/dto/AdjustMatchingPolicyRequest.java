package org.jobsite.backoffice.api.dto;

import java.math.BigDecimal;
import java.util.Map;

/** New weights and threshold. */
public record AdjustMatchingPolicyRequest(
    Integer threshold, Map<String, BigDecimal> weights, String reason) {}
