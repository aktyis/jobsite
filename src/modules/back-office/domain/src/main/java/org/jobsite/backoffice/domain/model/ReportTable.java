package org.jobsite.backoffice.domain.model;

import java.util.List;

/** A generated report: column names and string rows. */
public record ReportTable(List<String> columns, List<List<String>> rows) {

  public ReportTable {
    columns = List.copyOf(columns);
    rows = rows.stream().map(List::copyOf).toList();
  }
}
