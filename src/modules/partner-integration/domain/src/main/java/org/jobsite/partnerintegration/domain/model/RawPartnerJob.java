package org.jobsite.partnerintegration.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** One data row of a partner file: partner field name to raw string (package §5.1). */
public record RawPartnerJob(int rowNumber, Map<String, String> fields) {
  public RawPartnerJob {
    fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
  }
}
