package org.jobsite.jobdiscovery.api.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * The search criteria as the client sends them (query parameters of package 12 and saved searches).
 */
public record SearchCriteriaRequest(
    String keywords,
    List<String> governorates,
    List<String> sectors,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    List<String> contractTypes,
    String postedWithin,
    String deadlineBefore,
    List<String> skills,
    String educationLevel,
    List<String> trainings,
    Integer experienceMin,
    Integer experienceMax) {}
