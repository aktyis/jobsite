package org.jobsite.partnerintegration.application.query;

/** A rejected row of an import run (never a raw value, Q-BC08-P16). */
public record RowErrorView(int rowNumber, String code, String field, String message) {}
