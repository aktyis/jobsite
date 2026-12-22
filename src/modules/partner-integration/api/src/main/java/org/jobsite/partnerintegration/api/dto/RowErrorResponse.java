package org.jobsite.partnerintegration.api.dto;

/** A rejected row of an import run. */
public record RowErrorResponse(int rowNumber, String code, String field, String message) {}
