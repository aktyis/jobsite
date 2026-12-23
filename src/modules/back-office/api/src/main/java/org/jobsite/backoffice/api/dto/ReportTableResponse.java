package org.jobsite.backoffice.api.dto;

import java.util.List;

/** A generated report. */
public record ReportTableResponse(List<String> columns, List<List<String>> rows) {}
