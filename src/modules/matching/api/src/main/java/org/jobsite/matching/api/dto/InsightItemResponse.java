package org.jobsite.matching.api.dto;

/** One strength or gap of a fit explanation: the criterion and, if any, the code involved. */
public record InsightItemResponse(String criterion, String skillCode, String trainingProgram) {}
