package org.jobsite.taxonomy.domain.service;

/**
 * One row error of an invalid import (INV-BC02-12; {@code rowErrors[]{row, code, errorCode}}).
 *
 * @param row the data row (1 = first row after the header; 0 = the header)
 * @param code the item code of the row as written (may be blank)
 * @param errorCode the reason, a {@code TAXONOMY_*} code
 */
public record CsvRowError(int row, String code, String errorCode) {}
