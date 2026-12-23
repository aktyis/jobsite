package org.jobsite.jobdiscovery.api.dto;

import java.util.List;

/** The values of the search filters. */
public record FilterValuesResponse(
    List<FilterValueResponse> governorates,
    List<FilterValueResponse> sectors,
    List<FilterValueResponse> skills,
    List<FilterValueResponse> educationLevels,
    List<FilterValueResponse> contractTypes,
    List<FilterValueResponse> trainings) {}
