package org.jobsite.taxonomy.application.query;

/**
 * One row error of a rejected import ({@code rowErrors[]{row, code, errorCode}}, Q-BC02-T01).
 *
 * @param row the data row (1 = first row after the header)
 * @param code the item code of the row as written
 * @param errorCode the reason
 */
public record ImportRowError(int row, String code, String errorCode) {}
