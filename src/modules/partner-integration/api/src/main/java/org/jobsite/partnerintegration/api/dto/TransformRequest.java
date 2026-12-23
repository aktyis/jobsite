package org.jobsite.partnerintegration.api.dto;

import java.util.Map;

/**
 * A field transform on the wire (Q-BC08-P17): {@code type} DATE_FORMAT with {@code pattern},
 * ENUM_LOOKUP with {@code table}, SPLIT_LIST with {@code separator}.
 */
public record TransformRequest(
    String type, String pattern, Map<String, String> table, String separator) {}
