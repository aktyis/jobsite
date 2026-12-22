package org.jobsite.partnerintegration.domain.model;

/** One row error of an import run (row-only codes, Q-BC08-P10, Q-BC08-P16). */
public record RowError(int rowNumber, String code, String field, String message) {}
