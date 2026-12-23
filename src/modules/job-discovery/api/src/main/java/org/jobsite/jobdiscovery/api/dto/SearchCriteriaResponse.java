package org.jobsite.jobdiscovery.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The criteria of a saved search, in the shape of the request. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SearchCriteriaResponse(
    String keywords,
    List<String> governorates,
    List<String> sectors,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    List<String> contractTypes,
    String postedWithin,
    LocalDate deadlineBefore,
    List<String> skills,
    String educationLevel,
    List<String> trainings,
    Integer experienceMin,
    Integer experienceMax) {}
