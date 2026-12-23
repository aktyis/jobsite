package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** The values the UI offers for the search filters. */
public record FilterValues(
    List<FilterValue> governorates,
    List<FilterValue> sectors,
    List<FilterValue> skills,
    List<FilterValue> educationLevels,
    List<FilterValue> contractTypes,
    List<FilterValue> trainings) {}
