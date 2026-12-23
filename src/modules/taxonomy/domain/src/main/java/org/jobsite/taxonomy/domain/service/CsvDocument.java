package org.jobsite.taxonomy.domain.service;

import java.util.List;
import java.util.Map;

/**
 * A parsed CSV file (BC02-Q04): the header (trimmed, lower case) and the data records, numbered
 * from 1 (the header is row 0).
 *
 * @param header the column names
 * @param records the data records
 */
public record CsvDocument(List<String> header, List<CsvRecord> records) {

  public CsvDocument {
    header = List.copyOf(header);
    records = List.copyOf(records);
  }

  /** One data record. */
  public record CsvRecord(int row, Map<String, String> values) {

    public CsvRecord {
      values = Map.copyOf(values);
    }

    /** The trimmed value of a column; empty string if absent. */
    public String get(String column) {
      String v = values.get(column);
      return v == null ? "" : v.strip();
    }
  }
}
