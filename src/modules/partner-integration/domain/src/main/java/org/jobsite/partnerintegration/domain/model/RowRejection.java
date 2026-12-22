package org.jobsite.partnerintegration.domain.model;

/** Why a row was refused: a row-only error code, the field if known, a message without values. */
public record RowRejection(String code, String field, String message) {}
